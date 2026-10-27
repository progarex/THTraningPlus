package dev.trainingplus.feature.workouts

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.URLEncoder
import java.util.UUID

data class PublicClub(
    val id: String,
    val name: String,
    val city: String,
    val country: String,
    val description: String,
    val kind: String,
    val timeZone: String,
    val hasLogo: Boolean = false,
    val version: String = "",
)

data class PublicClubPage(val items: List<PublicClub>, val nextCursor: String?)

data class ClubHttpResponse(val status: Int, val body: String, val cacheControl: String = "")

fun interface ClubTransport {
    fun get(path: String): ClubHttpResponse
}

/** Authenticated club responses are never persisted in the public cache. */
class PublicClubTransport(
    private val client: PasswordAccountClient? = null,
    private val config: OnlineApiConfig = OnlineApiConfig.configured(),
) : ClubTransport {
    override fun get(path: String): ClubHttpResponse {
        require(path.startsWith("/clubs") && !path.contains("://"))
        if (!config.enabled) return ClubHttpResponse(0, "")
        val response = client?.request("GET", path) ?: return ClubHttpResponse(401, "")
        return ClubHttpResponse(response.status, response.body, "private, no-store")
    }

    companion object {
        val BASE_URL: String get() = OnlineApiConfig.configured().baseUrl
    }
}

object PublicClubCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun page(body: String): PublicClubPage {
        val value = json.parseToJsonElement(body).jsonObject
        val items = value.getValue("items").jsonArray.map { club(it.jsonObject) }
        val cursor =
            value.getValue("nextCursor").let {
                if (it == JsonNull) {
                    null
                } else {
                    it.jsonPrimitive.also { primitive -> require(primitive.isString) }.content.also { token ->
                        require(token.isNotBlank() && token.length <= 4096)
                    }
                }
            }
        require(items.map { it.id }.distinct().size == items.size)
        return PublicClubPage(items, cursor)
    }

    fun detail(body: String): PublicClub = club(json.parseToJsonElement(body).jsonObject, requireListed = false)

    internal fun club(
        value: JsonObject,
        requireListed: Boolean = true,
    ): PublicClub {
        fun text(key: String) = value.getValue(key).jsonPrimitive.also { require(it.isString) }.content
        val id = text("id")
        require(UUID.fromString(id).toString().equals(id, ignoreCase = true))
        require(!value.getValue("archived").jsonPrimitive.boolean)
        require(!requireListed || value.getValue("isListed").jsonPrimitive.boolean)
        val name = text("name").also { require(it.isNotBlank() && it.length <= 120) }
        java.time.ZoneId.of(text("timeZone"))
        return PublicClub(
            id, name, text("city"), "", text("description"), "CLUB", text("timeZone"),
            value["hasLogo"]?.jsonPrimitive?.also { require(!it.isString) }?.boolean ?: false,
            value["version"]?.jsonPrimitive?.also { require(it.isString && it.content.length in 1..100) }?.content.orEmpty(),
        )
    }

    fun directoryPath(
        query: String,
        cursor: String? = null,
    ): String {
        require(query.length <= 100)
        require(cursor == null || cursor.length in 1..4096)

        fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
        return "/clubs?limit=25" + (if (query.isBlank()) "" else "&query=${encode(query.trim())}") +
            (if (cursor == null) "" else "&cursor=${encode(cursor)}")
    }

    fun detailPath(id: String): String {
        require(UUID.fromString(id).toString().equals(id, ignoreCase = true))
        return "/clubs/$id"
    }
}

enum class ClubFailure { UNAVAILABLE, INVALID_RESPONSE, NOT_FOUND, SIGN_IN_REQUIRED, CURSOR_EXPIRED, DISABLED }

data class PublicClubLoad<T>(
    val value: T? = null,
    val cachedAt: Long? = null,
    val failure: ClubFailure? = null,
)

data class PublicClubCacheEntry(val body: String, val savedAt: Long)

interface PublicClubCache {
    fun read(key: String): PublicClubCacheEntry?

    fun write(
        key: String,
        entry: PublicClubCacheEntry,
    )

    fun remove(key: String)
}

/** This cache holds public projections only; authenticated endpoints must never use it. */
class PublicClubRepository(
    private val transport: ClubTransport,
    private val cache: PublicClubCache,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    fun directory(
        query: String,
        cursor: String? = null,
    ) = load(PublicClubCodec.directoryPath(query, cursor), PublicClubCodec::page)

    fun detail(id: String) = load(PublicClubCodec.detailPath(id), PublicClubCodec::detail)

    private fun <T> load(
        path: String,
        decode: (String) -> T,
    ): PublicClubLoad<T> {
        val response =
            try {
                transport.get(path)
            } catch (_: IOException) {
                null
            }
        if (response?.status == 200) {
            val value =
                try {
                    decode(response.body)
                } catch (_: Exception) {
                    cache.remove(path)
                    return PublicClubLoad(failure = ClubFailure.INVALID_RESPONSE)
                }
            if (response.cacheControl.contains("no-store", ignoreCase = true) ||
                response.cacheControl.contains("private", ignoreCase = true)
            ) {
                cache.remove(path)
            } else {
                cache.write(path, PublicClubCacheEntry(response.body, clock()))
            }
            return PublicClubLoad(value)
        }
        val failure =
            when (response?.status) {
                0 -> ClubFailure.DISABLED
                401, 403 -> ClubFailure.SIGN_IN_REQUIRED
                404 -> ClubFailure.NOT_FOUND
                400, 410 -> ClubFailure.CURSOR_EXPIRED
                else -> ClubFailure.UNAVAILABLE
            }
        if (failure != ClubFailure.UNAVAILABLE || response?.status in 200..499) {
            cache.remove(path)
            return PublicClubLoad(failure = failure)
        }
        val stored = cache.read(path)
        if (stored != null && clock() - stored.savedAt in 0..MAX_CACHE_AGE_MS) {
            val value =
                try {
                    decode(stored.body)
                } catch (_: Exception) {
                    null
                }
            // An old empty directory is not evidence that an unavailable service has no clubs.
            if (value != null && (value !is PublicClubPage || value.items.isNotEmpty())) {
                return PublicClubLoad(value, stored.savedAt, failure)
            }
        }
        cache.remove(path)
        return PublicClubLoad(failure = failure)
    }

    companion object {
        const val MAX_CACHE_AGE_MS = 24 * 60 * 60 * 1000L
    }
}
