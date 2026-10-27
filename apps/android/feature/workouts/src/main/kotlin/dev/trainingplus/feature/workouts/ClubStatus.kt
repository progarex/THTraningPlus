package dev.trainingplus.feature.workouts

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class ClubStatusState(
    val configured: Boolean,
    val visible: Boolean = false,
    val checking: Boolean = false,
    val failure: Boolean = false,
    val disabled: Boolean = false,
    val live: Boolean = false,
) {
    fun received(response: AccountHttpResponse): ClubStatusState {
        val enabled =
            try {
                require(response.status == 200)
                val value = Json.parseToJsonElement(response.body).jsonObject
                require(value.getValue("status").jsonPrimitive.content == "ok")
                value.getValue("features").jsonObject.getValue("clubs").jsonPrimitive.also { require(!it.isString) }.boolean
            } catch (_: Exception) {
                return copy(checking = false, failure = true, live = false)
            }

        return copy(visible = configured && enabled, checking = false, failure = false, disabled = !enabled, live = configured && enabled)
    }
}

fun clubNavigationTargets(status: ClubStatusState): List<String> =
    listOf("home", "programs", "library", "history") +
        (if (status.configured && status.visible) listOf("clubs") else emptyList()) +
        "settings"

class ClubStatusPersistence(
    private val config: OnlineApiConfig,
    private val read: (String) -> Boolean,
    private val write: (String, Boolean) -> Boolean,
    version: String = OnlineApiConfig.CLIENT_VERSION,
) {
    private val key =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest((config.baseUrl + "\n" + config.appKey + "\n" + version).toByteArray())
            .joinToString("") { "%02x".format(it) }

    fun initial(): ClubStatusState =
        try {
            ClubStatusState(config.enabled, config.enabled && read(key))
        } catch (_: Exception) {
            ClubStatusState(config.enabled, failure = true)
        }

    fun received(
        current: ClubStatusState,
        response: AccountHttpResponse,
    ): ClubStatusState {
        val updated = current.received(response)
        if (updated.failure || !config.enabled) return updated
        return try {
            if (write(key, updated.visible)) updated else updated.copy(failure = true)
        } catch (_: Exception) {
            updated.copy(failure = true)
        }
    }
}
