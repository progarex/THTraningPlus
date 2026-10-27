package dev.trainingplus.feature.workouts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

class ClubMembershipTest {
    private val clubId = "c1c40526-b908-4f09-ac5e-682df787c812"
    private val otherClub = "c1c40526-b908-4f09-ac5e-682df787c899"
    private val userId = "a1c40526-b908-4f09-ac5e-682df787c812"
    private val now = Instant.parse("2026-10-23T12:00:00Z")

    private data class Call(val method: String, val path: String, val body: String?, val authorization: String?, val version: String?)

    private class Fake(private val responses: MutableMap<String, ArrayDeque<AccountHttpResponse>>) : AccountTransport {
        val calls = mutableListOf<Call>()

        override fun request(
            method: String,
            path: String,
            body: ByteArray?,
            authorization: String?,
        ) = conditional(method, path, body, authorization, null)

        override fun conditional(
            method: String,
            path: String,
            body: ByteArray?,
            authorization: String?,
            version: String?,
        ): AccountHttpResponse {
            calls += Call(method, path, body?.toString(Charsets.UTF_8), authorization, version)
            return responses["$method $path"]?.removeFirstOrNull() ?: AccountHttpResponse(500)
        }
    }

    private fun client(vararg responses: Pair<String, AccountHttpResponse>): Pair<PasswordAccountClient, Fake> {
        val map = mutableMapOf<String, ArrayDeque<AccountHttpResponse>>()
        responses.forEach { (key, value) -> map.getOrPut(key) { ArrayDeque() }.addLast(value) }
        val fake = Fake(map)
        val store =
            MemoryAccountTokenStore().apply {
                write(PasswordAccount("a".repeat(40), userId, "athlete.one", Long.MAX_VALUE, "r".repeat(43)))
            }
        return PasswordAccountClient(fake, store) to fake
    }

    private fun membership(
        status: String,
        club: String = clubId,
        id: String = "b1c40526-b908-4f09-ac5e-682df787c81${status.length % 10}",
        created: String = "2026-10-20T10:00:00Z",
        retryAt: String? = null,
        user: String = userId,
    ) = """{"id":"$id","clubId":"$club","userId":"$user","username":"athlete.one","status":"$status","message":null,
        "createdAt":"$created","decidedAt":null,"retryAt":${retryAt?.let { "\"$it\"" } ?: "null"},"version":"AAAAAAAAB1E="}"""

    private fun me(
        role: String = "MEMBER",
        favourite: String? = null,
        owned: List<String> = emptyList(),
        version: String = "AAAAAAAAC1E=",
    ) = """{"id":"$userId","username":"athlete.one","displayName":"Athlete","role":"$role","mustChangePassword":false,
        "favouriteClubId":${favourite?.let { "\"$it\"" } ?: "null"},"enabled":true,"version":"$version","memberships":[],
        "ownedClubs":[${owned.joinToString(",") { "{\"id\":\"$it\",\"name\":\"Owned\"}" }}]}"""

    private fun snapshot(
        vararg items: String,
        role: String = "MEMBER",
        owned: List<String> = emptyList(),
    ) = ClubMembershipSnapshot(
        ClubMembershipCodec.profile(me(role, owned = owned)),
        ClubMembershipCodec.memberships("""{"items":[${items.joinToString(",")}],"nextCursor":null}"""),
    )

    private fun expectFailure(
        expected: MembershipFailure,
        block: () -> Unit,
    ): MembershipException {
        try {
            block()
        } catch (error: MembershipException) {
            assertEquals(expected, error.failure)
            return error
        }
        fail("Expected $expected")
        throw AssertionError()
    }

    @Test fun handleIsNormalizedValidatedAndBlankMessageOmitted() {
        assertEquals("athlete.one", ClubMembershipCodec.normalizeHandle("  Athlete.One "))
        assertEquals("abc", ClubMembershipCodec.normalizeHandle("ＡＢＣ"))
        assertTrue(ClubMembershipCodec.validHandle(" Athlete_1 "))
        assertFalse(ClubMembershipCodec.validHandle("ab"))
        assertFalse(ClubMembershipCodec.validHandle("has space"))
        assertFalse(ClubMembershipCodec.validHandle("a".repeat(21)))
        assertEquals("""{"handle":"athlete.one"}""", ClubMembershipCodec.requestBody(" Athlete.One", "   ").toString(Charsets.UTF_8))
        assertEquals(
            """{"handle":"athlete.one","message":"Hi coach"}""",
            ClubMembershipCodec.requestBody("athlete.one", " Hi coach ").toString(Charsets.UTF_8),
        )
        expectFailure(MembershipFailure.VALIDATION) { ClubMembershipCodec.requestBody("athlete.one", "x".repeat(1001)) }
        expectFailure(MembershipFailure.VALIDATION) { ClubMembershipCodec.requestBody("x", "") }
        assertEquals("""{"clubId":null}""", ClubMembershipCodec.favouriteBody(null).toString(Charsets.UTF_8))
    }

    @Test fun joinPostsAuthenticatedNormalizedRequestAndRequiresPendingForSameClub() {
        val (client, fake) = client("POST /clubs/$clubId/membership-requests" to AccountHttpResponse(201, membership("PENDING")))
        val created = ClubMembershipApi(client).requestJoin(clubId, "Athlete.One", "Let me in")
        assertEquals(MembershipStatus.PENDING, created.status)
        assertEquals(clubId, created.clubId)
        val call = fake.calls.single()
        assertEquals("POST", call.method)
        assertEquals("""{"handle":"athlete.one","message":"Let me in"}""", call.body)
        assertTrue(call.authorization!!.startsWith("Bearer "))

        val (wrong, _) =
            client(
                "POST /clubs/$clubId/membership-requests" to AccountHttpResponse(201, membership("PENDING", club = otherClub)),
            )
        expectFailure(MembershipFailure.INVALID_RESPONSE) { ClubMembershipApi(wrong).requestJoin(clubId, "athlete.one", "") }
        val (approved, _) = client("POST /clubs/$clubId/membership-requests" to AccountHttpResponse(201, membership("APPROVED")))
        expectFailure(MembershipFailure.INVALID_RESPONSE) { ClubMembershipApi(approved).requestJoin(clubId, "athlete.one", "") }
    }

    @Test fun joinConflictsAndRateLimitsAreExplicit() {
        fun problem(
            status: Int,
            code: String,
            retry: Long? = null,
        ) = AccountHttpResponse(status, """{"type":"about:blank","title":"x","status":$status,"code":"$code","traceId":"t"}""", retry)
        val cases =
            listOf(
                problem(409, "COOLDOWN_ACTIVE") to MembershipFailure.COOLDOWN_ACTIVE,
                problem(409, "HANDLE_TAKEN") to MembershipFailure.HANDLE_TAKEN,
                problem(409, "CLUB_ARCHIVED") to MembershipFailure.CLUB_ARCHIVED,
                problem(429, "RATE_LIMITED", 60) to MembershipFailure.RATE_LIMITED,
                problem(404, "NOT_FOUND") to MembershipFailure.NOT_FOUND,
                AccountHttpResponse(503) to MembershipFailure.UNAVAILABLE,
            )
        cases.forEach { (response, expected) ->
            val (client, _) = client("POST /clubs/$clubId/membership-requests" to response)
            val error = expectFailure(expected) { ClubMembershipApi(client).requestJoin(clubId, "athlete.one", "") }
            if (expected == MembershipFailure.RATE_LIMITED) assertEquals(60L, error.retryAfterSeconds)
        }
        val (signedOut, fake) = client()
        signedOut.logout()
        expectFailure(MembershipFailure.SIGN_IN_REQUIRED) { ClubMembershipApi(signedOut).requestJoin(clubId, "athlete.one", "") }
        assertTrue(fake.calls.none { it.path.contains("membership-requests") })
    }

    @Test fun loadReadsProfileThenAllMembershipsAndRejectsForeignRows() {
        val (client, fake) =
            client(
                "GET /me" to AccountHttpResponse(200, me(favourite = clubId)),
                "GET /me/memberships" to
                    AccountHttpResponse(
                        200,
                        """{"items":[${membership("REJECTED", retryAt = "2026-10-30T00:00:00Z")}],"nextCursor":null}""",
                    ),
            )
        val snapshot = ClubMembershipApi(client).load()
        assertEquals(listOf("/me", "/me/memberships"), fake.calls.map { it.path })
        assertEquals(clubId, snapshot.profile.favouriteClubId)
        assertEquals(MembershipStatus.REJECTED, snapshot.memberships.single().status)

        val (foreign, _) =
            client(
                "GET /me" to AccountHttpResponse(200, me()),
                "GET /me/memberships" to
                    AccountHttpResponse(
                        200,
                        """{"items":[${membership("APPROVED", user = "d1c40526-b908-4f09-ac5e-682df787c812")}],"nextCursor":null}""",
                    ),
            )
        expectFailure(MembershipFailure.INVALID_RESPONSE) { ClubMembershipApi(foreign).load() }
        val (broken, _) = client("GET /me" to AccountHttpResponse(200, """{"id":"nope"}"""))
        expectFailure(MembershipFailure.INVALID_RESPONSE) { ClubMembershipApi(broken).load() }
    }

    @Test fun accessDerivationPreservesPendingRejectedCooldownAndOnlyUnlocksFeedForApprovalOrManagement() {
        assertEquals(ClubAccess.Unknown, ClubMembershipCodec.access(clubId, null, now))
        assertFalse(ClubAccess.Unknown.canViewFeed)
        assertFalse(ClubAccess.Unknown.canRequest)
        assertEquals(ClubAccess.None, ClubMembershipCodec.access(clubId, snapshot(), now))
        assertTrue(ClubAccess.None.canRequest)

        val pending = ClubMembershipCodec.access(clubId, snapshot(membership("PENDING")), now)
        assertTrue(pending is ClubAccess.Pending)
        assertFalse(pending.canViewFeed || pending.canRequest || pending.canFavourite)

        val cooldown = ClubMembershipCodec.access(clubId, snapshot(membership("REJECTED", retryAt = "2026-10-30T00:00:00Z")), now)
        assertTrue(cooldown is ClubAccess.Cooldown)
        assertEquals(Instant.parse("2026-10-30T00:00:00Z"), (cooldown as ClubAccess.Cooldown).retryAt)
        assertFalse(cooldown.canViewFeed || cooldown.canRequest)

        val expired = ClubMembershipCodec.access(clubId, snapshot(membership("REJECTED", retryAt = "2026-10-01T00:00:00Z")), now)
        assertTrue(expired is ClubAccess.Rejected)
        assertTrue(expired.canRequest)
        assertFalse(expired.canViewFeed)

        val ended = ClubMembershipCodec.access(clubId, snapshot(membership("LEFT")), now)
        assertTrue(ended is ClubAccess.Ended && ended.canRequest && !ended.canViewFeed)

        val approved =
            ClubMembershipCodec.access(
                clubId,
                snapshot(
                    membership("REJECTED", id = "b1c40526-b908-4f09-ac5e-682df787c801", created = "2026-01-01T00:00:00Z"),
                    membership("APPROVED", id = "b1c40526-b908-4f09-ac5e-682df787c802"),
                ),
                now,
            )
        assertTrue(approved is ClubAccess.Approved && approved.canViewFeed && approved.canFavourite && !approved.canRequest)

        assertEquals(ClubAccess.None, ClubMembershipCodec.access(clubId, snapshot(membership("APPROVED", club = otherClub)), now))
        val owner = ClubMembershipCodec.access(clubId, snapshot(owned = listOf(clubId), role = "CLUB_OWNER"), now)
        assertTrue(owner is ClubAccess.Manager && owner.canViewFeed && owner.canRequest && !owner.canFavourite)
        val admin = ClubMembershipCodec.access(clubId, snapshot(membership("PENDING"), role = "ADMIN"), now)
        assertTrue(admin is ClubAccess.Manager && admin.canViewFeed && !admin.canRequest)
        val state = ClubsState(membership = MembershipLoad(snapshot(membership("PENDING"))))
        assertFalse(state.access(clubId).canViewFeed)
    }

    @Test fun favouriteSendsUserRowVersionAndMapsConflicts() {
        val profile = ClubMembershipCodec.profile(me(version = "AAAAAAAAC1E="))
        val (client, fake) = client("PUT /me/favourite-club" to AccountHttpResponse(200, me(favourite = clubId, version = "AAAAAAAAC1F=")))
        val updated = ClubMembershipApi(client).setFavourite(clubId, profile)
        assertEquals(clubId, updated.favouriteClubId)
        assertEquals("AAAAAAAAC1F=", updated.version)
        val call = fake.calls.single()
        assertEquals("AAAAAAAAC1E=", call.version)
        assertEquals("""{"clubId":"$clubId"}""", call.body)

        val (cleared, clearFake) = client("PUT /me/favourite-club" to AccountHttpResponse(200, me()))
        assertNull(ClubMembershipApi(cleared).setFavourite(null, profile).favouriteClubId)
        assertEquals("""{"clubId":null}""", clearFake.calls.single().body)

        listOf(412 to MembershipFailure.VERSION_CONFLICT, 428 to MembershipFailure.VERSION_CONFLICT, 403 to MembershipFailure.FORBIDDEN)
            .forEach { (status, expected) ->
                val (failing, _) = client("PUT /me/favourite-club" to AccountHttpResponse(status))
                expectFailure(expected) { ClubMembershipApi(failing).setFavourite(clubId, profile) }
            }
        val (mismatch, _) = client("PUT /me/favourite-club" to AccountHttpResponse(200, me(favourite = otherClub)))
        expectFailure(MembershipFailure.INVALID_RESPONSE) { ClubMembershipApi(mismatch).setFavourite(clubId, profile) }
    }
}
