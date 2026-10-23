package dev.trainingplus.feature.workouts

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import javax.crypto.KeyGenerator

class PasswordAccountTest {
    private val id = "c1c40526-b908-4f09-ac5e-682df787c812"
    private val token = "access.token.signature.with.enough.characters"
    private val refresh = "r".repeat(43)
    private val session = """{"accessToken":"$token","refreshToken":"$refresh","expiresIn":900,
        "user":{"id":"$id","username":"athlete"}}"""

    private fun client(
        transport: AccountTransport,
        store: AccountTokenStore = MemoryAccountTokenStore(),
    ) = PasswordAccountClient(transport, store) { 1_000L }

    @Test fun authenticatesContractAndPersistsRotatableSession() {
        val store = MemoryAccountTokenStore()
        val password = "correct password".toCharArray()
        val client =
            client(
                AccountTransport { method, path, body, auth ->
                    assertEquals("POST", method)
                    assertEquals("/auth/login", path)
                    assertNull(auth)
                    val json = Json.parseToJsonElement(requireNotNull(body).toString(Charsets.UTF_8)).jsonObject
                    assertEquals("android", json.getValue("client").jsonPrimitive.content)
                    AccountHttpResponse(200, session)
                },
                store,
            )
        assertNull(client.authenticate(" Athlete ", password).failure)
        assertTrue(password.all { it == '\u0000' })
        assertEquals("Bearer $token", client.account?.bearer())
        assertEquals(refresh, store.read()?.refreshToken)
        assertNotNull(client(AccountTransport { _, _, _, _ -> error("unused") }, store).account)
    }

    @Test fun refreshesOn401OnceAndRetriesWithRotatedAccessToken() {
        var calls = 0
        val client =
            client(
                AccountTransport { _, path, body, auth ->
                    calls++
                    when (calls) {
                        1 -> AccountHttpResponse(200, session)
                        2 -> AccountHttpResponse(401)
                        3 -> {
                            assertEquals("/auth/refresh", path)
                            assertNull(auth)
                            assertTrue(requireNotNull(body).toString(Charsets.UTF_8).contains(refresh))
                            AccountHttpResponse(200, session.replace(token, "rotated.$token"))
                        }
                        else -> {
                            assertEquals("Bearer rotated.$token", auth)
                            AccountHttpResponse(200)
                        }
                    }
                },
            )
        client.authenticate("athlete", "secret".toCharArray())
        assertNull(client.verify().failure)
        assertEquals(4, calls)
    }

    @Test fun repeated401AndRefreshFailureClearPersistedTokens() {
        listOf(200, 401, 503).forEach { refreshStatus ->
            val store = MemoryAccountTokenStore()
            val client =
                client(
                    AccountTransport { _, path, _, _ ->
                        when (path) {
                            "/auth/login" -> AccountHttpResponse(200, session)
                            "/auth/refresh" -> AccountHttpResponse(refreshStatus, session)
                            else -> AccountHttpResponse(401)
                        }
                    },
                    store,
                )
            client.authenticate("athlete", "secret".toCharArray())
            assertEquals(AccountFailure.SESSION_EXPIRED, client.verify().failure)
            assertNull(client.account)
            assertNull(store.read())
        }
    }

    @Test fun logoutClearsEvenWhenRemoteRevocationFails() {
        val store = MemoryAccountTokenStore()
        val client =
            client(
                AccountTransport { _, path, body, auth ->
                    if (path == "/auth/login") {
                        AccountHttpResponse(200, session)
                    } else {
                        assertEquals("/auth/logout", path)
                        assertNull(auth)
                        assertTrue(requireNotNull(body).toString(Charsets.UTF_8).contains(refresh))
                        throw IOException()
                    }
                },
                store,
            )
        client.authenticate("athlete", "secret".toCharArray())
        assertEquals(AccountFailure.LOGOUT_UNCONFIRMED, client.logout().failure)
        assertNull(store.read())
        assertNull(client.account)
    }

    @Test fun invalidInputsNeverReachTransportAndPasswordsAreErased() {
        val client = client(AccountTransport { _, _, _, _ -> error("must not send") })
        val password = "short".toCharArray()
        assertEquals(AccountFailure.VALIDATION, client.authenticate("athlete", password, "Athlete").failure)
        assertTrue(password.all { it == '\u0000' })
    }

    @Test fun aesGcmRoundTripUsesRandomIvAndRejectsTampering() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cipher = TokenCipher { key }
        val encrypted = cipher.encrypt(session)
        assertEquals(session, cipher.decrypt(encrypted))
        assertFalse(encrypted.contains(token))
        assertFalse(encrypted == cipher.encrypt(session))
        assertTrue(runCatching { cipher.decrypt(encrypted.dropLast(8) + "AAAAAAAA") }.isFailure)
    }

    @Test fun unsetBuildConfigDisablesOnlineWithoutOpeningConnection() {
        assertFalse(OnlineApiConfig("", "").enabled)
        assertFalse(OnlineApiConfig("https://example.invalid/api/app/v1", "").enabled)
        assertFalse(OnlineApiConfig("http://example.invalid/api/app/v1", "key").enabled)
        assertTrue(OnlineApiConfig("https://example.invalid/api/app/v1", "key").enabled)
        val transport = PasswordAccountTransport(OnlineApiConfig("", "")) { error("must not connect") }
        assertTrue(runCatching { transport.request("GET", "/me", null, null) }.exceptionOrNull() is IOException)
    }

    @Test fun onlineDeletionUsesFreshVersionAndExplicitConfirmationThenClearsTokens() {
        val store = MemoryAccountTokenStore()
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
                        "/me" -> AccountHttpResponse(200, """{"version":"version-one"}""")
                        else -> error("unexpected path")
                    }

                override fun conditional(
                    method: String,
                    path: String,
                    body: ByteArray?,
                    authorization: String?,
                    version: String?,
                ): AccountHttpResponse {
                    if (method != "DELETE") return request(method, path, body, authorization)
                    assertEquals("/me", path)
                    assertEquals("version-one", version)
                    assertEquals("""{"confirmation":"DELETE"}""", requireNotNull(body).toString(Charsets.UTF_8))
                    assertEquals("Bearer $token", authorization)
                    return AccountHttpResponse(204)
                }
            }
        val client = client(transport, store)
        client.authenticate("athlete", "secret".toCharArray())
        assertNull(client.deleteAccount().failure)
        assertNull(store.read())
    }

    @Test fun gdprExportAndLibraryMetadataUseAuthenticatedAppPaths() {
        val paths = mutableListOf<String>()
        val client =
            client(
                AccountTransport { _, path, _, _ ->
                    paths += path
                    AccountHttpResponse(200, session)
                },
            )
        client.authenticate("athlete", "secret".toCharArray())
        assertEquals(200, client.exportData().status)
        assertEquals(200, client.libraryMetadata().status)
        assertEquals(listOf("/auth/login", "/me/export", "/library/metadata"), paths)
    }
}
