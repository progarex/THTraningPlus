package dev.trainingplus.core.featureflags

/** Single source of truth for build-time features. Values are fixed per build and cannot change at runtime. */
object FeatureFlags {
    /**
     * Clubs and the online account (the only features that talk to the OpenTraining+ web service).
     * Off by default; rebuild with `-Ptrainingplus.online=true` to restore them. Maps, GPS and sharing are not affected.
     */
    val ONLINE_ENABLED: Boolean = BuildConfig.ONLINE_ENABLED

    /**
     * On-device agent tools (Android 16 AppFunctions facade and the pending-review Inbox).
     * Off by default; rebuild with `-Ptrainingplus.appFunctions=true`.
     */
    val APP_FUNCTIONS_ENABLED: Boolean = BuildConfig.APP_FUNCTIONS_ENABLED
}
