package dev.trainingplus.feature.workouts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PublicClubTransportTest {
    @Test fun unsetConfigurationDisablesClubs() {
        val response = PublicClubTransport(config = OnlineApiConfig("", "")).get("/clubs?limit=25")
        assertEquals(0, response.status)
    }

    @Test fun configuredClubsRequireUserAuthentication() {
        val response =
            PublicClubTransport(config = OnlineApiConfig("https://example.invalid/api/app/v1", "key"))
                .get("/clubs?limit=25")
        assertEquals(401, response.status)
    }

    @Test fun androidSourcesDoNotReferenceRetiredHost() {
        val root =
            generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
                .first { File(it, "feature/workouts").isDirectory }
        val retired = listOf("func-opentraining-qyp4vgtbdj", "azurewebsites", "net").joinToString(".")
        val sources =
            root.walkTopDown().onEnter { it.name !in setOf("build", ".gradle", ".kotlin", ".idea") }
                .filter { it.isFile && it.extension in setOf("kt", "xml", "kts", "properties", "md") }.toList()
        assertTrue(sources.isNotEmpty())
        assertFalse(sources.any { it.readText().contains(retired) })
    }

    @Test fun transportUsesConfiguredAppBoundaryAndSecurityHeaders() {
        val connection =
            object : java.net.HttpURLConnection(java.net.URL("https://example.invalid")) {
                var disconnected = false

                override fun connect() = Unit

                override fun disconnect() {
                    disconnected = true
                }

                override fun usingProxy() = false

                override fun getResponseCode() = 200

                override fun getInputStream() = "{}".byteInputStream()
            }
        var requested = ""
        val transport =
            PasswordAccountTransport(OnlineApiConfig("https://example.invalid/api/app/v1", "configured-key")) {
                requested = it.toString()
                connection
            }
        val response = transport.request("GET", "/clubs?limit=25", null, "Bearer test")
        assertEquals("https://example.invalid/api/app/v1/clubs?limit=25", requested)
        assertEquals("configured-key", connection.getRequestProperty("X-OT-App-Key"))
        assertEquals(OnlineApiConfig.CLIENT_VERSION, connection.getRequestProperty("X-OT-App-Version"))
        assertEquals("Bearer test", connection.getRequestProperty("Authorization"))
        assertFalse(connection.instanceFollowRedirects)
        assertFalse(connection.useCaches)
        assertTrue(connection.disconnected)
        assertEquals(200, response.status)
    }
}
