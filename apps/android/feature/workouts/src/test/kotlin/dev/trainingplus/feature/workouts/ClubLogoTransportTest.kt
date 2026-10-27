package dev.trainingplus.feature.workouts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL

class ClubLogoTransportTest {
    private val clubId = "c1c40526-b908-4f09-ac5e-682df787c812"

    private class Connection(
        private val bytes: ByteArray,
        private val status: Int = 200,
        private val declaredLength: Long = bytes.size.toLong(),
    ) : HttpURLConnection(URL("https://example.invalid")) {
        var disconnected = false

        override fun connect() = Unit

        override fun disconnect() {
            disconnected = true
        }

        override fun usingProxy() = false

        override fun getResponseCode() = status

        override fun getContentLengthLong() = declaredLength

        override fun getContentType() = "image/webp"

        override fun getHeaderField(name: String?) = if (name == "ETag") "\"club-version\"" else null

        override fun getInputStream() = bytes.inputStream()
    }

    @Test fun logoDownloadUsesBuildAndUserAuthorizationNoRedirectOrPublicCache() {
        val connection = Connection("image".toByteArray())
        val transport =
            PasswordAccountTransport(OnlineApiConfig("https://example.invalid/api/app/v1", "build-key")) { uri ->
                assertEquals("https://example.invalid/api/app/v1/clubs/$clubId/logo", uri.toString())
                connection
            }
        val result = transport.download("/clubs/$clubId/logo", "test-authorization")
        assertEquals(200, result.status)
        assertEquals("image/webp", result.contentType)
        assertEquals("club-version", result.version)
        assertEquals("test-authorization", connection.getRequestProperty("Authorization"))
        assertEquals("build-key", connection.getRequestProperty("X-OT-App-Key"))
        assertEquals(OnlineApiConfig.CLIENT_VERSION, connection.getRequestProperty("X-OT-App-Version"))
        assertEquals("no-store", connection.getRequestProperty("Cache-Control"))
        assertFalse(connection.useCaches)
        assertFalse(connection.instanceFollowRedirects)
        assertTrue(connection.disconnected)
    }

    @Test fun downloadRejectsDeclaredAndStreamingOversizeAndDoesNotFollowRedirects() {
        listOf(102401L, -1L).forEach { length ->
            val connection = Connection(ByteArray(102401), declaredLength = length)
            val transport = PasswordAccountTransport(OnlineApiConfig("https://example.invalid/api/app/v1", "key")) { connection }
            assertTrue(runCatching { transport.download("/clubs/$clubId/logo", "auth") }.isFailure)
            assertTrue(connection.disconnected)
        }
        val connection = Connection(byteArrayOf(), 302)
        val transport = PasswordAccountTransport(OnlineApiConfig("https://example.invalid/api/app/v1", "key")) { connection }
        assertEquals(302, transport.download("/clubs/$clubId/logo", "auth").status)
        assertFalse(connection.instanceFollowRedirects)
    }

    @Test fun unauthenticatedLogoNeverCallsNetwork() {
        var called = false
        val client =
            PasswordAccountClient(
                AccountTransport { _, _, _, _ ->
                    called = true
                    AccountHttpResponse(500)
                },
            )
        assertEquals(401, client.logo(clubId).status)
        assertFalse(called)
        assertNull(client.account)
        assertTrue(runCatching { client.logo("../me") }.isFailure)
    }

    @Test fun expiredLogoAuthorizationUsesExistingRefreshAndClearsRepeatedUnauthorizedSession() {
        listOf(200, 401).forEach { retryStatus ->
            var downloadCount = 0
            var meCount = 0
            val authorizations = mutableListOf<String>()
            val session = """{"accessToken":"access.token.with.enough.characters","refreshToken":"${"r".repeat(43)}",
                "expiresIn":900,"user":{"id":"$clubId","username":"athlete"}}"""
            val transport =
                object : AccountTransport {
                    override fun request(
                        method: String,
                        path: String,
                        body: ByteArray?,
                        authorization: String?,
                    ): AccountHttpResponse =
                        when (path) {
                            "/auth/login" -> AccountHttpResponse(200, session)
                            "/auth/refresh" -> AccountHttpResponse(200, session.replace("access.token", "rotated.token"))
                            "/me" -> AccountHttpResponse(if (meCount++ == 0) 401 else 200, "{}")
                            else -> error("Unexpected request $path")
                        }

                    override fun download(
                        path: String,
                        authorization: String,
                    ): AccountBinaryResponse {
                        assertEquals("/clubs/$clubId/logo", path)
                        authorizations += authorization
                        return AccountBinaryResponse(if (downloadCount++ == 0) 401 else retryStatus)
                    }
                }
            val store = MemoryAccountTokenStore()
            val client = PasswordAccountClient(transport, store)
            assertNull(client.authenticate("athlete", "password".toCharArray()).failure)
            assertEquals(retryStatus, client.logo(clubId).status)
            assertEquals(2, downloadCount)
            assertTrue(authorizations.first() != authorizations.last())
            if (retryStatus == 401) {
                assertNull(client.account)
                assertNull(store.read())
            } else {
                assertTrue(client.account != null)
            }
        }
    }
}
