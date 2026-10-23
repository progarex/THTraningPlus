package dev.trainingplus.feature.workouts

import java.net.URI

data class OnlineApiConfig(val baseUrl: String, val appKey: String) {
    val enabled: Boolean get() =
        runCatching {
            val uri = URI(baseUrl)
            uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null &&
                uri.query == null && uri.fragment == null && uri.path == "/api/app/v1" && appKey.isNotBlank()
        }.getOrDefault(false)

    companion object {
        const val CLIENT_VERSION = "1.0.0"
        fun configured() = OnlineApiConfig(BuildConfig.APP_API_BASE_URL.trimEnd('/'), BuildConfig.APP_API_KEY)
    }
}
