package dev.trainingplus.feature.workouts

import dev.trainingplus.core.featureflags.FeatureFlags
import java.net.URI

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.
data class OnlineApiConfig(val baseUrl: String, val appKey: String) {
    val enabled: Boolean get() =
        runCatching {
            val uri = URI(baseUrl)
            uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
                uri.query == null && uri.fragment == null && uri.path == "/api/app/v1" && appKey.isNotBlank()
        }.getOrDefault(false)

    companion object {
        const val CLIENT_VERSION = "1.0.0"

        fun configured() =
            if (FeatureFlags.ONLINE_ENABLED) {
                OnlineApiConfig(BuildConfig.APP_API_BASE_URL.trimEnd('/'), BuildConfig.APP_API_KEY)
            } else {
                // Offline build: an empty config is never `enabled`, so no club/account request can be made.
                OnlineApiConfig("", "")
            }
    }
}
