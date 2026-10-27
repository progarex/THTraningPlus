# Online feature (clubs and online account)

The Android app ships **offline by default**. The only parts that talk to the OpenTraining+ web service — **clubs** (directory, club WODs, logos, membership, status) and the **online account** (sign-in, session refresh, account deletion) — are switched off at build time.

Everything else is unchanged and may still use the network where it already did, for example the optional OpenStreetMap route basemap. The `INTERNET` permission therefore stays in the manifest.

## How it is switched off

- `core/featureflags` exposes `FeatureFlags.ONLINE_ENABLED`, generated into `BuildConfig` from the Gradle property `trainingplus.online` (default `false`). It is fixed per build and cannot change at runtime.
- When it is `false`:
  - `OnlineApiConfig.configured()` returns an empty, never-`enabled` config, so no club or account request can be built anywhere.
  - `OpenTrainingApp` never creates `ClubsViewModel` or `OnlineAccountViewModel`, so no connectivity callback, status refresh or session verification runs.
  - The Clubs bottom-navigation tab, the Settings rows (`settings-online-account`, `settings-clubs`, club status notice), the Home "Discover clubs" card and the `clubs` / `online-account` routes are not composed. The header always shows the **On device** chip.
  - The live online instrumented tests (`LiveOnlineIntegrationTest`, `LiveClubMemberWodTest`) are skipped.
- Online-only source files carry the marker comment `// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED.` and keep compiling in every build. Nothing was deleted.

## Re-enabling

1. Configure the endpoint as before (`APP_API_BASE_URL`, `APP_API_KEY` as Gradle properties, environment variables or `local.properties`).
2. Build with the flag:

   ```powershell
   .\apps\android\gradlew.bat -p apps\android -Ptrainingplus.online=true :app:assembleDebug
   ```

   For a release that must have a valid endpoint, also pass `-PREQUIRE_ONLINE_RELEASE=true`.
3. To run the live acceptance tests, add `-Ptrainingplus.online=true` plus the existing `liveOnline=true` / `liveMemberWod=true` instrumentation arguments.

To make online the default again, change the default in `apps/android/core/featureflags/build.gradle.kts` (or set `trainingplus.online=true` in `apps/android/gradle.properties`).

## Verification

- Unit: `FeatureFlagsTest` asserts `ONLINE_ENABLED == false` for default builds.
- UI: `OfflineModeUiTest` asserts that `nav-clubs`, `settings-online-account` and `settings-clubs` are absent and the header shows **On device**.
