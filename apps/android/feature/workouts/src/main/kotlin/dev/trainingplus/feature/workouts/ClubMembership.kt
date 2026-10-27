package dev.trainingplus.feature.workouts

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.text.Normalizer
import java.time.Instant
import java.util.Locale
import java.util.UUID

enum class MembershipStatus { PENDING, APPROVED, REJECTED, LEFT, REMOVED }

data class ClubMembership(
    val id: String,
    val clubId: String,
    val userId: String,
    val handle: String,
    val status: MembershipStatus,
    val message: String?,
    val createdAt: Instant,
    val decidedAt: Instant?,
    val retryAt: Instant?,
    val version: String,
)

data class MemberProfile(
    val userId: String,
    val role: String,
    val favouriteClubId: String?,
    val version: String,
    val ownedClubIds: Set<String>,
)

data class ClubMembershipSnapshot(val profile: MemberProfile, val memberships: List<ClubMembership>)

/** Server-confirmed relationship between the signed-in user and one club. */
sealed interface ClubAccess {
    val membership: ClubMembership?

    data object Unknown : ClubAccess {
        override val membership: ClubMembership? = null
    }

    data object None : ClubAccess {
        override val membership: ClubMembership? = null
    }

    data class Approved(override val membership: ClubMembership) : ClubAccess

    data class Manager(override val membership: ClubMembership?) : ClubAccess

    data class Pending(override val membership: ClubMembership) : ClubAccess

    data class Cooldown(override val membership: ClubMembership, val retryAt: Instant) : ClubAccess

    data class Rejected(override val membership: ClubMembership) : ClubAccess

    data class Ended(override val membership: ClubMembership) : ClubAccess

    /** Published WODs are only requested after approval (or for club managers). */
    val canViewFeed: Boolean get() = this is Approved || this is Manager
    val canRequest: Boolean get() = this is None || this is Rejected || this is Ended || (this is Manager && membership == null)
    val canFavourite: Boolean get() = this is Approved
}

enum class MembershipFailure {
    VALIDATION,
    SIGN_IN_REQUIRED,
    HANDLE_TAKEN,
    COOLDOWN_ACTIVE,
    CLUB_ARCHIVED,
    RATE_LIMITED,
    FORBIDDEN,
    NOT_FOUND,
    VERSION_CONFLICT,
    INVALID_RESPONSE,
    UNAVAILABLE,
}

class MembershipException(val failure: MembershipFailure, val retryAfterSeconds: Long? = null) : Exception(failure.name)

object ClubMembershipCodec {
    private val HANDLE = Regex("[a-z0-9._-]{3,20}")
    const val MESSAGE_LIMIT = 1000

    fun normalizeHandle(raw: String): String = Normalizer.normalize(raw, Normalizer.Form.NFKC).trim().lowercase(Locale.ROOT)

    fun validHandle(raw: String): Boolean = raw.length <= 100 && HANDLE.matches(normalizeHandle(raw))

    fun requestBody(
        handle: String,
        message: String,
    ): ByteArray {
        val normalized = normalizeHandle(handle)
        val text = message.trim()
        if (handle.length > 100 || !HANDLE.matches(normalized) || text.length > MESSAGE_LIMIT) {
            throw MembershipException(MembershipFailure.VALIDATION)
        }
        return buildJsonObject {
            put("handle", JsonPrimitive(normalized))
            if (text.isNotEmpty()) put("message", JsonPrimitive(text))
        }.toString().toByteArray(Charsets.UTF_8)
    }

    fun favouriteBody(clubId: String?): ByteArray {
        clubId?.let(::uuid)
        return buildJsonObject { put("clubId", clubId?.let(::JsonPrimitive) ?: JsonNull) }.toString().toByteArray(Charsets.UTF_8)
    }

    private fun uuid(value: String): String = value.also { require(UUID.fromString(it).toString().equals(it, true)) }

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.also { require(it.isString) }.content

    private fun JsonObject.optionalText(key: String): String? =
        get(key)?.let { if (it == JsonNull) null else it.jsonPrimitive.also { value -> require(value.isString) }.content }

    fun membership(value: JsonObject): ClubMembership =
        ClubMembership(
            uuid(value.text("id")),
            uuid(value.text("clubId")),
            uuid(value.text("userId")),
            value.text("username").also { require(HANDLE.matches(it)) },
            MembershipStatus.valueOf(value.text("status")),
            value.optionalText("message")?.also { require(it.length <= MESSAGE_LIMIT) },
            Instant.parse(value.text("createdAt")),
            value.optionalText("decidedAt")?.let(Instant::parse),
            value.optionalText("retryAt")?.let(Instant::parse),
            value.text("version").also { require(it.length in 1..100) },
        )

    fun memberships(body: String): List<ClubMembership> =
        Json.parseToJsonElement(body).jsonObject.getValue("items").jsonArray
            .map { membership(it.jsonObject) }
            .also { items -> require(items.map(ClubMembership::id).distinct().size == items.size) }

    fun profile(body: String): MemberProfile {
        val value = Json.parseToJsonElement(body).jsonObject
        return MemberProfile(
            uuid(value.text("id")),
            value.text("role").also { require(it in setOf("ADMIN", "CLUB_OWNER", "MEMBER")) },
            value.optionalText("favouriteClubId")?.let(::uuid),
            value.text("version").also { require(it.length in 1..100) },
            value["ownedClubs"]?.jsonArray.orEmpty().map { uuid(it.jsonObject.text("id")) }.toSet(),
        )
    }

    fun problemCode(body: String): String? =
        runCatching { Json.parseToJsonElement(body).jsonObject["code"]?.jsonPrimitive?.content }.getOrNull()

    fun failure(response: AccountHttpResponse): MembershipException =
        MembershipException(
            when (response.status) {
                400 -> MembershipFailure.VALIDATION
                401 -> MembershipFailure.SIGN_IN_REQUIRED
                403 -> MembershipFailure.FORBIDDEN
                404 -> MembershipFailure.NOT_FOUND
                409 ->
                    when (problemCode(response.body)) {
                        "COOLDOWN_ACTIVE" -> MembershipFailure.COOLDOWN_ACTIVE
                        "HANDLE_TAKEN", "USERNAME_TAKEN" -> MembershipFailure.HANDLE_TAKEN
                        "CLUB_ARCHIVED" -> MembershipFailure.CLUB_ARCHIVED
                        else -> MembershipFailure.INVALID_RESPONSE
                    }
                412, 428 -> MembershipFailure.VERSION_CONFLICT
                429 -> MembershipFailure.RATE_LIMITED
                else -> MembershipFailure.UNAVAILABLE
            },
            response.retryAfterSeconds,
        )

    /** Derives access from server data only; an unknown snapshot never unlocks the feed. */
    fun access(
        clubId: String,
        snapshot: ClubMembershipSnapshot?,
        now: Instant = Instant.now(),
    ): ClubAccess {
        snapshot ?: return ClubAccess.Unknown
        val history = snapshot.memberships.filter { it.clubId == clubId }.sortedByDescending(ClubMembership::createdAt)
        history.firstOrNull { it.status == MembershipStatus.APPROVED }?.let { return ClubAccess.Approved(it) }
        val manager = snapshot.profile.role == "ADMIN" || clubId in snapshot.profile.ownedClubIds
        val pending = history.firstOrNull { it.status == MembershipStatus.PENDING }
        if (manager) return ClubAccess.Manager(pending)
        pending?.let { return ClubAccess.Pending(it) }
        history.firstOrNull { it.retryAt?.isAfter(now) == true }?.let { return ClubAccess.Cooldown(it, requireNotNull(it.retryAt)) }
        val latest = history.firstOrNull() ?: return ClubAccess.None
        return if (latest.status == MembershipStatus.REJECTED) ClubAccess.Rejected(latest) else ClubAccess.Ended(latest)
    }
}

/** Membership onboarding over the existing authenticated account client (refresh and session invalidation included). */
class ClubMembershipApi(private val client: PasswordAccountClient) {
    private fun call(
        method: String,
        path: String,
        body: ByteArray? = null,
        version: String? = null,
    ): AccountHttpResponse =
        try {
            client.request(method, path, body, version)
        } catch (_: IOException) {
            throw MembershipException(MembershipFailure.UNAVAILABLE)
        } finally {
            body?.fill(0)
        }

    private fun <T> parse(block: () -> T): T =
        try {
            block()
        } catch (error: MembershipException) {
            throw error
        } catch (_: Exception) {
            throw MembershipException(MembershipFailure.INVALID_RESPONSE)
        }

    fun load(): ClubMembershipSnapshot {
        val me = call("GET", "/me")
        if (me.status != 200) throw ClubMembershipCodec.failure(me)
        val profile = parse { ClubMembershipCodec.profile(me.body) }
        val list = call("GET", "/me/memberships")
        if (list.status != 200) throw ClubMembershipCodec.failure(list)
        val items =
            parse {
                ClubMembershipCodec.memberships(list.body).also {
                        items ->
                    require(items.all { it.userId == profile.userId })
                }
            }
        return ClubMembershipSnapshot(profile, items)
    }

    fun requestJoin(
        clubId: String,
        handle: String,
        message: String,
    ): ClubMembership {
        require(UUID.fromString(clubId).toString().equals(clubId, true))
        val body = ClubMembershipCodec.requestBody(handle, message)
        val response = call("POST", "/clubs/$clubId/membership-requests", body)
        if (response.status != 201) throw ClubMembershipCodec.failure(response)
        return parse {
            ClubMembershipCodec.membership(Json.parseToJsonElement(response.body).jsonObject).also {
                require(
                    it.clubId == clubId &&
                        it.status == MembershipStatus.PENDING &&
                        it.handle == ClubMembershipCodec.normalizeHandle(handle),
                )
            }
        }
    }

    /** Uses the user row version as If-Match so concurrent account changes surface as [MembershipFailure.VERSION_CONFLICT]. */
    fun setFavourite(
        clubId: String?,
        profile: MemberProfile,
    ): MemberProfile {
        val response = call("PUT", "/me/favourite-club", ClubMembershipCodec.favouriteBody(clubId), profile.version)
        if (response.status != 200) throw ClubMembershipCodec.failure(response)
        return parse {
            ClubMembershipCodec.profile(response.body).also { require(it.userId == profile.userId && it.favouriteClubId == clubId) }
        }
    }
}
