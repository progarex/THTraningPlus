# Android single-origin online API and privacy actions

Android uses only the one-origin app API (`/api/app/v1`), matching
`apps/web/src/server/app.ts` and `src/shared/schemas.ts`. Local training remains
offline and is never uploaded by these clients.

## Build configuration

Set these in the ignored `apps/android/local.properties`, or pass equivalent
Gradle project properties (`-PAPP_API_BASE_URL=...`, `-PAPP_API_KEY=...`):

```properties
APP_API_BASE_URL=https://your-app-origin.example/api/app/v1
APP_API_KEY=your-issued-android-app-key
```

Both default to empty; missing/invalid settings disable online account/clubs
with a clear EN/ES message. Only HTTPS is accepted, with no credentials, query,
fragment or alternate API path. No app key or deployed origin is checked in.
`feature:workouts` generates the two BuildConfig fields. Each request includes
`X-OT-App-Key`, `X-OT-App-Version: 0.2.0` (the current Android version) and,
for user operations, the bearer access token. APK keys remain extractable;
they do not replace server-side authorization. Redirects, cookies and disk HTTP
caching are disabled. Responses are size bounded.

## Authentication and clubs

Login/register send `client: android` and consume `{accessToken, refreshToken,
expiresIn, user}`. Validation matches the new username/password/display-name
limits. Logout submits the refresh token to revoke the family. A user request
receiving 401 rotates the refresh token once and retries once. Failed refresh
or repeated 401 clears the session; remote logout failure still clears locally.

`EncryptedAccountTokenStore` persists only AES/GCM ciphertext plus its random IV
in app-private SharedPreferences. A nonexportable AES key is generated/reused in
Android Keystore (minSdk 26); authentication tags detect tampering. Corrupt or
unreadable stored sessions are discarded. App backup is disabled. A shared
application session is used by the online account and club clients. Passwords
are never persisted; submitted character/byte buffers are cleared.

The directory and club detail now require a signed-in user as the server does.
The codec uses the new `archived`/`isListed` projection (no old country/kind/status
fields). Authenticated club responses are not persisted or read from the old
anonymous cache. Membership/favourite/WOD UI remains explicitly unavailable;
no fake mutation controls are shown.

## Data rights

The local profile screen offers **Export my data** via the Storage Access
Framework `CreateDocument(application/json)`; no new permission is requested.
JSON includes the full local/metabolic profile, results (including their
snapshots/energy fields), and GPS track summaries, not coordinates or online
credentials. Export assembly is independently JVM-testable. The selected
provider owns the exported file; users must keep it private.

**Delete all local data** requires confirmation, refuses while a GPS session is
active, clears Room user/settings/custom/GPS data and app-private share cache,
and reloads only the bundled library. The online account is separate and stays
signed in. User-exported files cannot be deleted by this action.

**Delete online account** requires confirmation, fetches `/me` for its current
version, then sends `DELETE /me` with quoted `If-Match` and
`{"confirmation":"DELETE"}`. Tokens are cleared on success. Local training
and exported files are unaffected. The client also exposes authenticated
`GET /me/export` and `GET /library/metadata`; these endpoints existed when read.
No deployment, real-account mutation or emulator test was performed.

## Validation

JVM coverage includes token encryption round-trip/tamper detection, request
headers/configuration, refresh-on-401/retry limits, logout clearing, online
deletion preconditions, export/metadata paths, new club JSON and local export.
A source regression test rejects the retired host. Required checks:

```powershell
.\apps\android\gradlew.bat -p apps\android :feature:workouts:testDebugUnitTest :feature:workouts:ktlintCheck :app:lintDebug :app:detekt :app:assembleDebug --offline --console=plain
```

Use JDK 17 and the configured Android SDK. Device validation (Keystore lifecycle,
SAF provider behavior and UI confirmations) remains the coordinator's lane;
JVM fake transport tests do not prove live server/SQL integration.
