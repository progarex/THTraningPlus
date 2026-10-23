package dev.trainingplus.feature.workouts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class PublicClubsTest {
    private val id = "c1c40526-b908-4f09-ac5e-682df787c812"
    private val club = """{"id":"$id","name":"Real API Club","city":"Madrid",
        "description":"Public profile","timeZone":"Europe/Madrid","isListed":true,"archived":false}"""
    private val page = """{"items":[$club],"nextCursor":null}"""

    private class MemoryCache : PublicClubCache {
        val values = mutableMapOf<String, PublicClubCacheEntry>()

        override fun read(key: String) = values[key]

        override fun write(
            key: String,
            entry: PublicClubCacheEntry,
        ) {
            values[key] = entry
        }

        override fun remove(key: String) {
            values.remove(key)
        }
    }

    @Test fun parsesContractPageAndDetailIgnoringAdditionalFields() {
        assertEquals("Real API Club", PublicClubCodec.page(page).items.single().name)
        assertNull(PublicClubCodec.page(page).nextCursor)
        assertEquals(id, PublicClubCodec.detail(club).id)
    }

    @Test fun encodesSearchAndOpaqueCursorAsSeparateParameters() {
        assertEquals(
            "/clubs?limit=25&query=Box+%26+Gym&cursor=a%2Fb%2B%3D",
            PublicClubCodec.directoryPath(" Box & Gym ", "a/b+="),
        )
        assertEquals("/clubs/$id", PublicClubCodec.detailPath(id))
        assertTrue(runCatching { PublicClubCodec.detailPath("../me") }.isFailure)
        assertTrue(runCatching { PublicClubCodec.directoryPath("a".repeat(101)) }.isFailure)
    }

    @Test fun rejectsMalformedOrNonPublicRepresentationsInsteadOfPretendingEmpty() {
        listOf(
            "{}",
            """{"items":[]}""",
            """{"items":[{}],"nextCursor":null}""",
            page.replace("\"archived\":false", "\"archived\":true"),
            page.replace("\"isListed\":true", "\"isListed\":false"),
        ).forEach { invalid -> assertTrue(invalid, runCatching { PublicClubCodec.page(invalid) }.isFailure) }
    }

    @Test fun networkUnavailableWithoutCacheIsNotEmptySuccess() {
        val result = PublicClubRepository(ClubTransport { throw IOException() }, MemoryCache()).directory("")
        assertNull(result.value)
        assertEquals(ClubFailure.UNAVAILABLE, result.failure)
    }

    @Test fun successfulLiveLoadThenOfflineReturnsExplicitlyDatedPublicCache() {
        val cache = MemoryCache()
        var now = 100L
        var online = true
        val repository =
            PublicClubRepository(
                ClubTransport {
                    if (online) ClubHttpResponse(200, page) else throw IOException()
                },
                cache,
            ) { now }
        val live = repository.directory("")
        assertNull(live.failure)
        assertNull(live.cachedAt)
        online = false
        now = 200
        val saved = repository.directory("")
        assertEquals(100L, saved.cachedAt)
        assertEquals(ClubFailure.UNAVAILABLE, saved.failure)
        assertEquals(id, saved.value?.items?.single()?.id)
        now += PublicClubRepository.MAX_CACHE_AGE_MS
        assertNull(repository.directory("").value)
    }

    @Test fun emptyCacheNeverTurnsServiceFailureIntoNoClubs() {
        val cache = MemoryCache()
        val key = PublicClubCodec.directoryPath("")
        cache.write(key, PublicClubCacheEntry("""{"items":[],"nextCursor":null}""", 100))
        val result = PublicClubRepository(ClubTransport { ClubHttpResponse(503, "") }, cache) { 200 }.directory("")
        assertNull(result.value)
        assertEquals(ClubFailure.UNAVAILABLE, result.failure)
    }

    @Test fun withdrawnOrUnauthorizedDetailPurgesCacheWithoutFallback() {
        listOf(401, 403, 404).forEach { status ->
            val cache = MemoryCache()
            val key = PublicClubCodec.detailPath(id)
            cache.write(key, PublicClubCacheEntry(club, 100))
            val result = PublicClubRepository(ClubTransport { ClubHttpResponse(status, "") }, cache) { 200 }.detail(id)
            assertNull(result.value)
            assertNull(cache.read(key))
            assertEquals(if (status == 404) ClubFailure.NOT_FOUND else ClubFailure.SIGN_IN_REQUIRED, result.failure)
        }
    }

    @Test fun liveEmptyIsValidAndNoStoreDoesNotPersist() {
        val cache = MemoryCache()
        val result =
            PublicClubRepository(
                ClubTransport { ClubHttpResponse(200, """{"items":[],"nextCursor":null}""", "private, no-store") },
                cache,
            ).directory("")
        assertTrue(requireNotNull(result.value).items.isEmpty())
        assertNull(result.failure)
        assertTrue(cache.values.isEmpty())
    }

    @Test fun malformedLiveResponseInvalidatesOldCache() {
        val cache = MemoryCache()
        val key = PublicClubCodec.directoryPath("")
        cache.write(key, PublicClubCacheEntry(page, 100))
        val result = PublicClubRepository(ClubTransport { ClubHttpResponse(200, "<html>error</html>") }, cache) { 200 }.directory("")
        assertEquals(ClubFailure.INVALID_RESPONSE, result.failure)
        assertNull(result.value)
        assertNull(cache.read(key))
    }

    @Test fun cursorExpiryRequiresRefreshAndQueryCachesNeverCross() {
        val cache = MemoryCache()
        cache.write(PublicClubCodec.directoryPath("Madrid"), PublicClubCacheEntry(page, 100))
        val offline = PublicClubRepository(ClubTransport { throw IOException() }, cache) { 200 }
        assertNull(offline.directory("Barcelona").value)
        val expired = PublicClubRepository(ClubTransport { ClubHttpResponse(410, "") }, cache).directory("", "old")
        assertEquals(ClubFailure.CURSOR_EXPIRED, expired.failure)
    }
}
