package dev.trainingplus.feature.workouts

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference

class PasswordAccount(
    private val accessToken: String,
    val userId: String,
    val username: String,
    val expiresAt: Long,
    internal val refreshToken: String = "",
) {
    internal fun bearer() = listOf("Bearer", accessToken).joinToString(" ")
}

data class AccountHttpResponse(val status: Int, val body: String = "", val retryAfterSeconds: Long? = null)

data class AccountBinaryResponse(
    val status: Int,
    val bytes: ByteArray = byteArrayOf(),
    val contentType: String = "",
    val version: String? = null,
)

fun interface AccountTransport {
    fun request(
        method: String,
        path: String,
        body: ByteArray?,
        authorization: String?,
    ): AccountHttpResponse

    fun conditional(
        method: String,
        path: String,
        body: ByteArray?,
        authorization: String?,
        version: String?,
    ): AccountHttpResponse = request(method, path, body, authorization)

    fun download(
        path: String,
        authorization: String,
    ): AccountBinaryResponse = throw IOException("Binary transport unavailable")
}

class PasswordAccountTransport(
    private val config: OnlineApiConfig = OnlineApiConfig.configured(),
    private val openConnection: (URI) -> HttpURLConnection = { it.toURL().openConnection() as HttpURLConnection },
) : AccountTransport {
    override fun download(
        path: String,
        authorization: String,
    ): AccountBinaryResponse {
        check(config.enabled) { "Online features are not configured" }
        require(path.matches(Regex("/clubs/[0-9a-fA-F-]{36}/logo")))
        val connection = openConnection(URI(config.baseUrl + path))
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "image/webp")
            connection.setRequestProperty("X-OT-App-Key", config.appKey)
            connection.setRequestProperty("X-OT-App-Version", OnlineApiConfig.CLIENT_VERSION)
            connection.setRequestProperty("Authorization", authorization)
            connection.setRequestProperty("Cache-Control", "no-store")
            val status = connection.responseCode
            if (status != 200) return AccountBinaryResponse(status)
            require(connection.contentLengthLong <= 102400) { "Club logo too large" }
            val bytes =
                connection.inputStream.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        require(output.size() + count <= 102400) { "Club logo too large" }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
            return AccountBinaryResponse(
                status,
                bytes,
                connection.contentType.orEmpty().substringBefore(';').trim(),
                connection.getHeaderField("ETag")?.removePrefix("W/")?.trim('"'),
            )
        } finally {
            connection.disconnect()
        }
    }

    override fun request(
        method: String,
        path: String,
        body: ByteArray?,
        authorization: String?,
    ): AccountHttpResponse = conditional(method, path, body, authorization, null)

    override fun conditional(
        method: String,
        path: String,
        body: ByteArray?,
        authorization: String?,
        version: String?,
    ): AccountHttpResponse {
        if (!config.enabled) throw IOException("Online features are not configured")
        require(path.startsWith("/") && !path.contains("://") && !path.contains(".."))
        val connection = openConnection(URI(config.baseUrl + path))
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.useCaches = false
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("X-OT-App-Key", config.appKey)
            connection.setRequestProperty("X-OT-App-Version", OnlineApiConfig.CLIENT_VERSION)
            connection.setRequestProperty("Cache-Control", "no-store")
            if (version != null) connection.setRequestProperty("If-Match", "\"$version\"")
            if (authorization != null) connection.setRequestProperty("Authorization", authorization)
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body) }
            }
            val status = connection.responseCode
            val response =
                (if (status in 200..299) connection.inputStream else connection.errorStream)?.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        val limit =
                            if (path.startsWith("/clubs") || path.contains("/wods") || path == "/me" ||
                                path == "/me/memberships" || path == "/me/favourite-club"
                            ) {
                                2_097_152
                            } else {
                                65_536
                            }
                        if (output.size() + count > limit) throw IOException("Account response too large")
                        output.write(buffer, 0, count)
                    }
                    output.toString("UTF-8")
                }.orEmpty()
            return AccountHttpResponse(status, response, connection.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1, 3600))
        } finally {
            body?.fill(0)
            connection.disconnect()
        }
    }
}

enum class AccountFailure {
    VALIDATION,
    INVALID_CREDENTIALS,
    USERNAME_TAKEN,
    RATE_LIMITED,
    UNAVAILABLE,
    INVALID_RESPONSE,
    SESSION_EXPIRED,
    LOGOUT_UNCONFIRMED,
}

data class AccountOutcome(val failure: AccountFailure? = null, val retryAfterSeconds: Long? = null)

interface AccountTokenStore {
    fun read(): PasswordAccount?

    fun write(account: PasswordAccount?)
}

class MemoryAccountTokenStore : AccountTokenStore {
    private var value: PasswordAccount? = null

    override fun read() = value

    override fun write(account: PasswordAccount?) {
        value = account
    }
}

class PasswordAccountClient(
    private val transport: AccountTransport,
    private val store: AccountTokenStore = MemoryAccountTokenStore(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val session = AtomicReference(store.read())
    val account: PasswordAccount? get() = session.get()

    /** Status is build-authorized and must not depend on a user session. */
    fun status(): AccountHttpResponse = transport.request("GET", "/status", null, null)

    fun logo(clubId: String): AccountBinaryResponse {
        require(UUID.fromString(clubId).toString().equals(clubId, true))
        val current = account ?: return AccountBinaryResponse(401)
        val path = "/clubs/$clubId/logo"
        val response = transport.download(path, current.bearer())
        if (response.status != 401) return response
        // Reuse the same refresh/session invalidation path as JSON requests.
        val verified = request("GET", "/me")
        if (verified.status != 200) return AccountBinaryResponse(verified.status)
        val retried = account?.let { transport.download(path, it.bearer()) } ?: AccountBinaryResponse(401)
        if (retried.status == 401) save(null)
        return retried
    }

    private fun save(value: PasswordAccount?) {
        store.write(value)
        session.set(value)
    }

    @Synchronized
    fun authenticate(
        username: String,
        password: CharArray,
        displayName: String? = null,
    ): AccountOutcome {
        save(null)
        val normalized = username.trim().lowercase(Locale.ROOT)
        if (!USERNAME.matches(normalized) || password.size !in (if (displayName == null) 1 else 10)..128 ||
            (displayName != null && (displayName.isBlank() || displayName.length > 100))
        ) {
            password.fill('\u0000')
            return AccountOutcome(AccountFailure.VALIDATION)
        }
        val body =
            try {
                buildJsonObject {
                    put("username", JsonPrimitive(normalized))
                    put("password", JsonPrimitive(String(password)))
                    put("client", JsonPrimitive("android"))
                    if (displayName != null) put("displayName", JsonPrimitive(displayName.trim()))
                }.toString().toByteArray(Charsets.UTF_8)
            } finally {
                password.fill('\u0000')
            }
        val response =
            try {
                transport.request("POST", if (displayName == null) "/auth/login" else "/auth/register", body, null)
            } catch (_: IOException) {
                return AccountOutcome(AccountFailure.UNAVAILABLE)
            } finally {
                body.fill(0)
            }
        if (response.status != if (displayName == null) 200 else 201) return failed(response)
        return accept(response)
    }

    private fun accept(response: AccountHttpResponse): AccountOutcome =
        try {
            val value = Json.parseToJsonElement(response.body).jsonObject
            val user = value.getValue("user").jsonObject
            val token = value.getValue("accessToken").jsonPrimitive.content.also { require(it.matches(Regex("[A-Za-z0-9._-]{20,8192}"))) }
            val refresh = value.getValue("refreshToken").jsonPrimitive.content.also { require(REFRESH.matches(it)) }
            val id = user.getValue("id").jsonPrimitive.content.also { UUID.fromString(it) }
            val username = user.getValue("username").jsonPrimitive.content.also { require(USERNAME.matches(it)) }
            val seconds = value.getValue("expiresIn").jsonPrimitive.content.toLong().also { require(it in 1..900) }
            save(PasswordAccount(token, id, username, clock() + seconds * 1000, refresh))
            AccountOutcome()
        } catch (_: Exception) {
            save(null)
            AccountOutcome(AccountFailure.INVALID_RESPONSE)
        }

    private fun refreshBody(token: String) =
        buildJsonObject {
            put("refreshToken", JsonPrimitive(token))
            put("client", JsonPrimitive("android"))
        }.toString().toByteArray(Charsets.UTF_8)

    @Synchronized
    fun request(
        method: String,
        path: String,
        payload: ByteArray? = null,
        version: String? = null,
    ): AccountHttpResponse {
        val current = account ?: return AccountHttpResponse(401)
        var response = transport.conditional(method, path, payload?.copyOf(), current.bearer(), version)
        if (response.status == 401) {
            val body = refreshBody(current.refreshToken)
            val refreshed =
                try {
                    transport.request("POST", "/auth/refresh", body, null)
                } catch (
                    _: IOException,
                ) {
                    AccountHttpResponse(503)
                } finally {
                    body.fill(0)
                }
            if (refreshed.status != 200 || accept(refreshed).failure != null) {
                save(null)
                return AccountHttpResponse(401)
            }
            response = transport.conditional(method, path, payload?.copyOf(), account?.bearer(), version)
            if (response.status == 401) save(null)
        }
        return response
    }

    fun verify(): AccountOutcome =
        try {
            val response = request("GET", "/me")
            if (response.status == 401) {
                AccountOutcome(AccountFailure.SESSION_EXPIRED)
            } else if (response.status == 200) {
                AccountOutcome()
            } else {
                failed(response)
            }
        } catch (_: IOException) {
            AccountOutcome(AccountFailure.UNAVAILABLE)
        }

    @Synchronized
    fun logout(): AccountOutcome {
        val previous = account
        save(null)
        if (previous == null) return AccountOutcome()
        val body = refreshBody(previous.refreshToken)
        val response =
            try {
                transport.request("POST", "/auth/logout", body, null)
            } catch (
                _: IOException,
            ) {
                return AccountOutcome(AccountFailure.LOGOUT_UNCONFIRMED)
            } finally {
                body.fill(0)
            }
        return if (response.status == 204) AccountOutcome() else AccountOutcome(AccountFailure.LOGOUT_UNCONFIRMED)
    }

    fun exportData(): AccountHttpResponse = request("GET", "/me/export")

    fun libraryMetadata(): AccountHttpResponse = request("GET", "/library/metadata")

    fun deleteAccount(): AccountOutcome =
        try {
            val me = request("GET", "/me")
            require(me.status == 200)
            val version = Json.parseToJsonElement(me.body).jsonObject.getValue("version").jsonPrimitive.content
            val response = request("DELETE", "/me", """{"confirmation":"DELETE"}""".toByteArray(Charsets.UTF_8), version)
            if (response.status == 204) {
                save(null)
                AccountOutcome()
            } else {
                failed(response)
            }
        } catch (_: Exception) {
            AccountOutcome(AccountFailure.UNAVAILABLE)
        }

    private fun failed(response: AccountHttpResponse) =
        AccountOutcome(
            when (response.status) {
                400 -> AccountFailure.VALIDATION
                401, 403 -> AccountFailure.INVALID_CREDENTIALS
                409 -> AccountFailure.USERNAME_TAKEN
                429 -> AccountFailure.RATE_LIMITED
                else -> AccountFailure.UNAVAILABLE
            },
            response.retryAfterSeconds,
        )

    companion object {
        private val USERNAME = Regex("[a-z0-9._-]{3,30}")
        private val REFRESH = Regex("[A-Za-z0-9_-]{43}")
    }
}
