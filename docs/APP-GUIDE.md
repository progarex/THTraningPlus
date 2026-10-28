# OpenTraining+ complete application guide

## 1. Product and current status

OpenTraining+ is a native Android, offline-first personal training journal.
Package ID: `dev.trainingplus.journal`; activity: `dev.trainingplus.MainActivity`.
The last prepared signed release is **1.2.0, version code 4**.
Minimum Android is 8.0/API 26; target and compile SDK are 36. Health Connect
requires Android 9/API 28 or later and an available provider; competition
recording requires Android 10/API 29 or later.

This repository cleanup does not modify anything inside `apps/android`, change
its version, build it or publish it. The external club SPA/API/backend projects
are removed. Native club/account code, build flags and historical club metadata
remain unchanged, disabled by default. Existing native module READMEs describe
those implementation details, not a currently available hosted club service.
Never enable that integration without rebuilding an authorized server first.

A signed local artifact is not evidence that Google Play has accepted or
published a release. See [milestones](MILESTONES.md) for verified scope and open
acceptance gates; see [release notes](releases/) for historical build evidence.

## 2. Daily use

### Local profile and Home

First use requires a device-local profile, not an email/password account.
The profile holds name, Rx prescription, optional metabolic demographics,
units and language. Historical results preserve the profile used when saved.
Home offers Create workout, Find workout, Track live, recent results, drafts,
today's program session and statistics for 7/30/90 days.

Home's header shows the on-device indicator and Health Connect refresh/status
action. Permission or refresh failure must not block ordinary local training.
Settings includes the local profile, appearance, language dropdown, Health
Connect, data/sharing, Help, privacy and optional developer support.

### Library and custom workouts

The bundled catalog and expansion pipeline provide training across strength,
functional conditioning, running, cycling, gymnastics and hybrid disciplines.
Search, category/equipment/duration/score filters and sorting operate locally.
Custom workouts do not overwrite immutable bundled content.

Workouts contain ordered blocks and movement prescriptions, warm-ups,
descriptions, optional rounds, rest, caps and rep schemes. Formats are For time,
AMRAP, EMOM, Intervals, Tabata, Strength, Max reps, Death by and Endurance.
Thirteen score types represent time, capped time/reps, rounds/reps, counts,
loads/load sets, distance, distance/time, per-round reps/times and completion.
Canonical quantities use kg, metres and seconds; display converts kg/lb and
formats time as `mm:ss` or `hh:mm:ss`.

The primary seed is not the full runtime catalog: preserve
`assets/opentraining_workout_library.json`, content translations, the Android
expansion sources and program-linked workouts. Do not copy stale catalog totals
from older design documents. The offline seed generator has its own schema
and explicit Node dependencies under repository tooling.

### Logging, results and personal bests

Logging records actual scores, Rx/scaled choices, modifications, duration,
effort and notes as supported by each block. Durable drafts survive restart.
Results embed frozen workout/profile snapshots so future edits cannot rewrite
completed history. Repeat starts another entry rather than changing the old one.

Results has exactly **List, Calendar and Personal Bests**. Results can be
reviewed, repeated, deleted and shared. Personal-best comparisons must respect
the workout, score type and comparable distances; do not rank incompatible
prescriptions or turn missing values into zero.

### Programs

There are 27 bundled program JSON files under
`apps/android/app/src/main/assets/programs`. Programs cover running, strength,
gymnastics and hybrid/endurance goals, with levels, weeks and scheduled sessions.
Start with a date, follow Today's workout, skip, pause, resume or leave.
Saving an explicitly started program session completes the corresponding
session transactionally. A Health Connect import never completes a program
session automatically.

Built-in/generated content is not a personalized prescription and remains
subject to qualified-coach and fitness-language review. Preserve the
`reviewed: false`/not-coach-reviewed distinctions rather than presenting it as
professional individualized advice.

### Live GPS

Free run, Hike, Bike, Walk and Trail run use optional foreground location.
The service starts from a visible user action and shows a notification; location
is used only for the active session. No background-location permission is needed
for the implemented location foreground service.

The recorder persists accepted points and accumulated facts atomically.
Distance/moving time come from accepted movement, not wall-clock subtraction.
Pauses, provider gaps and recovery create distinct segments. Manual pause,
optional sport-specific auto-pause, locking controls, finish/discard/undo and
interruption recovery are supported; unobserved downtime is not invented.
Persistent maintenance handles long pauses subject to Android scheduling.

Summaries expose measured distance, elapsed/moving time, speed/pace, elevation,
route and kilometre splits where supported. Missing historical moving time or
elevation remains unknown. Routes are trimmed by at least 200 m at both ends
plus saved privacy zones, without drawing bridges across hidden gaps.

The optional OpenStreetMap basemap downloads tiles, revealing an IP address and
tile area to that provider. It does not upload the route/account. Renderers use
locally frozen tiles; keep OpenStreetMap attribution and cache policies.
Physical GPS accuracy, battery, Doze and OEM behavior require real-device testing.

### Offline scan, timers and competition recording

The scanner uses bundled Tesseract models to read a reviewed photo on-device;
users may also paste text. Quick log preserves the reviewed text and asks for
score details. Full-workout parsing matches movements and formats, leaving
unrecognized portions visible for correction. It does not call an AI/OCR server.

The standalone timer supports count up, count down, Tabata, work/rest intervals
and EMOM, with rounds, optional caps, preparation from 0 to 120 seconds and
audible cues. Advanced panels use the shared localized bottom sheet.

Competition recording uses CameraX with a burned-in workout/athlete/category
and frame-timed clock overlay. Timer placement, supported interval phases and
audio choices are frozen with the recording. Explicit playback/review precedes
linking an athlete-entered result; recording time never manufactures a score.
Published gallery MP4s are not removed when local attempt metadata is deleted.
Camera/microphone permissions are contextual; denied audio is not silently
substituted with success-shaped silent recording.

### Workout insights and appearance

Muscle maps derive qualitative primary/secondary groups from movement IDs,
not translated names. Primary wins over secondary across a session.
Unknown/custom movements remain unknown. Four stylized body views come from
`assets/body_map/body_map.json`; preserve generated path data and accessible
legends. This is educational, not an activation or medical measurement.

Optional calorie estimates preserve the input/profile snapshot and method.
Supported running with distance uses approximately `kg * km` active kcal;
other supported activities use reference MET values, with
`active = (MET - 1) * kg * hours`. Gross and resting metabolism are separate.
Missing weight is explicitly a 70 kg reference, not a personalized measurement.
Unsupported ages/activities or missing performed time remain unavailable.
Do not treat machine calorie scores, prescribed caps, load/reps or timestamps
as measured energy. Provider health calories are never added to an app estimate.

Appearance supports system/light/dark modes, eight accent palettes, three
app-text scales and optional static procedural backgrounds. Native theme and
component references remain in the untouched
[design-system README](../apps/android/core/designsystem/README.md).

## 3. Health Connect and wearable data

Health Connect is optional and read-only. Read completed exercise sessions and
available session distance, average/maximum heart rate, active calories and
steps. Do not read routes, use direct Bluetooth, connect a Garmin account or call
a wearable cloud API. Garmin works only when its app writes compatible records
to the phone; that source app may itself use cloud services.

Initial accessible history is normally the standard recent 30-day window.
Refresh occurs in the foreground on app entry or through the header action.
Import management is under **Settings > Health Connect**, not a fourth Results
view. Each permission is optional except exercise-session access.

- Runs/trail runs with positive measured distance become Free run; walks with
  distance become Walk. A run without distance keeps its activity name/duration.
- Other activity names reuse one compatible local workout, or create a
  duration-only template. Never invent repetitions, loads or rounds.
- Updates preserve result identity. Pagination/checkpoints and journal changes
  commit atomically. Duplicate/mirror handling must not double-count sources.
- Display source attribution, not internal package names or record IDs.
- At most four supplementary readings: average/maximum heart rate, active kcal
  and steps. Missing values are absent; real reported zeroes stay zero.
- Similar-distance whole-session pace comparisons use a 1% tolerance against
  the shorter distance. Duration-only imports are not ranked as running PRs.
- Standard running efforts inside a longer run use continuous detailed source
  laps/distance intervals, including pauses. Do not bridge gaps, sum overlaps or
  infer 1/5/10 km performances from a whole-run average.
- Interpolation inside intervals no longer than 1 km is labelled estimated.
  Complete lap coverage can supply a missing total; partial laps cannot.
- Explicit manual linking removes the automatic duplicate, not the manual
  result. Imports do not complete program sessions.
- Revocation clears affected cached/journal metrics and record eligibility.
  Disconnect stops reads. Removing local imports never deletes provider data;
  deletion/suppression prevents immediately recreating a deliberately removed
  local result. Delete all local data also disables importing.

Health-derived data/workouts stay out of JSON/CSV/exchange backups and AI prompts.
**Explicitly reviewed image/video cards are allowed**: available metrics and
source attribution are rendered locally. Nothing is sent automatically.
Once the user sends a file to another app, that app's policy applies.

## 4. Share Studio

The same Share action is available on imported and manual result surfaces.
Applicable layouts include Score Hero, Breakdown, Splits, Route and minimal/stats
overlays. Do not invent routes, splits, Rx divisions or PR badges for imported
health cards. The health summary shows available metrics and source.

Ratios export at 1080x1920, 1080x1350, 1080x1080 or 1920x1080; previews are bounded
to a maximum edge of 360 px. Designed backgrounds, photos, videos and transparent
overlays use the same renderer. Text contrast, cropping, palette, footer/logo
and attribution apply consistently to preview, PNG and video.

Selected media is copied privately, maximum 512 MB. Source clips are 3-60 seconds;
trim to 3-15 seconds, default first 10 seconds, audio muted by default.
Media3 produces H264 video, optionally retaining AAC audio, with a transparent
30 fps composition clock rather than an invalid source frame-drop shortcut.
Codec failure allows one 720p retry and an explicit image fallback.

Creation is local and can continue in a foreground service after closing Studio.
Save to gallery and Android's Share chooser are explicit actions. Private
temporary copies expire after 24 hours; shared/gallery copies may outlive local
metadata. See the untouched [module contract](../apps/android/feature/share/README.md).

## 5. Data exchange and AI

Settings > Data & sharing supports user-controlled files, CSV as applicable,
text paste/share and small `opentraining://import?d=` payloads.
Canonical JSON uses `format: "opentraining"` and `schemaVersion: 1`; the actual
contract is the bundled
[exchange schema](../apps/android/app/src/main/assets/schema/opentraining.schema.json).
This is different from the standalone seed generator's workout schema.

Incoming text is untrusted: size limits, strict domain validation, preview and
conflict decisions precede one transactional import. AI prose/fences can surround
the JSON; unresolved movement names remain reviewable freeform blocks.
Imports can be undone for 24 hours. Limits include 5 MB text/files, 200 workouts,
20 programs, 10,000 results, 20 blocks/workout and 50 items/block; program schedules
use 1-52 weeks and 1-7 sessions/week. Deep-link payloads are limited to 32 KB.
Results/profile/settings are opt-in backup content, never assumed safe defaults.

There is **no embedded AI model or AI service connection**. The app builds a
prompt that a user may copy/share, then previews a reply supplied by that user.
Keep the runtime
[prompt template](../apps/android/app/src/main/assets/ai/instructions.md).
An optional local AppFunctions/Inbox capability is build-time gated off by
default; it is not permission for automatic imports, external AI calls or uploads.

## 6. Localization and privacy

The language dropdown offers English, Spanish, Catalan and Italian. Content
localization preserves IDs, units, numeric prescriptions and workout semantics.
Some legacy UI branches remain English/Spanish-only; do not claim complete
four-language coverage. The website additionally has French.

No analytics/advertising or implicit training upload is introduced. Android
cloud backup/device transfer is disabled. User-driven files, optional map
requests, Google Play purchases and source-app cloud sync have distinct
boundaries; "local-first" must not imply that these third parties never receive
technical or user-shared information.

Public privacy policies are under `apps/site/{en,es,ca,it,fr}/privacy.html`.
The four app-language copies must match their in-app sections; the existing
`PrivacyPolicyDocumentTest` checks parity. Android was frozen for this cleanup,
so no app policy or website policy text was changed.

## 7. Technology and repository structure

| Component | Current implementation |
| --- | --- |
| UI | Kotlin 2.1.20, Jetpack Compose, Material 3, lifecycle-aware state/flows |
| Build | JDK 17, Gradle wrapper 8.11.1, AGP 8.9.2, KSP, shared convention plugins |
| Persistence | Room 2.7.1, private SQLite journal schema 13, forward migrations, serialized immutable snapshots |
| Domain | JVM Kotlin model/domain modules, kotlinx.serialization, deterministic rules/tests |
| Location | Fused location provider, foreground service, WorkManager maintenance |
| Media | CameraX 1.4.2, Media3 1.6.1, Canvas renderers, scoped media/provider access |
| Health | AndroidX Health Connect client 1.1.0 |
| OCR | Tesseract4Android and bundled licensed models |
| Tips | Google Play Billing 9.1.0, consumable products |
| Tests | JUnit 4/5, AndroidX/Compose/device tests, lint, ktlint, detekt, coverage |
| Website | Static HTML/CSS/JavaScript, Cloudflare Worker assets |
| Repository tools | Node 24 with explicit Ajv/YAML development dependencies; no web server |

`apps/android` retains app, core, feature and build-logic modules unchanged.
Hilt bootstraps the application/activity; existing view models use the current
repository/Room patterns. Navigation is managed by the app's Compose route/state
logic, not a new navigation framework. Some modules remain historical shells.

Canonical source assets and licensed fonts are in `assets`; Android-specific
runtime content remains under its existing assets directories. Preserve
`assets/licenses`, OCR LICENSE/NOTICE, icon/logo geometry, body-map source JSON,
content translations and store artwork. Current theme typography is documented
in the design-system README; share/competition output also uses bundled fonts.

Room migrations must preserve results, routes, preferences, custom workouts and
program progress. No destructive migration, profile reset or data rewrite is
part of repository cleanup. Do not remove dormant club provenance from strict
serialized models without a separately designed compatibility change.

## 8. Development and verification commands

These are instructions for a **future authorized development run**. None were
run during the no-Android-changes cleanup.

Install JDK 17 and the Android SDK; set `JAVA_HOME`, `ANDROID_HOME` and the local
SDK path using ignored `local.properties` as appropriate.
From `apps\android` on Windows:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat lintDebug testDebugUnitTest :core:domain:test :core:model:test :app:detekt ktlintCheck
.\gradlew.bat :core:database:connectedDebugAndroidTest :app:connectedDebugAndroidTest :feature:share:connectedDebugAndroidTest
```

Linux CI uses `./gradlew`. Device tests require an emulator/device; do not run
fixture seeders against a personal phone or reset/uninstall an app containing
valuable data. Old test counts are not a fresh pass of the entire repository.
Preserve exported Room schemas and test supported upgrades with fixtures.

The two GitHub workflows perform Android development checks and protected
manual signed release builds. They do not deploy a web backend, generate a
server app key or upload to Google Play. No workflow was triggered by cleanup.

Foreground-service declarations correspond to user-triggered work:
`FOREGROUND_SERVICE_LOCATION` records an active GPS session;
`FOREGROUND_SERVICE_MEDIA_PROCESSING` performs local video export on API35+;
`FOREGROUND_SERVICE_DATA_SYNC` is the compatible local export/import processing
type on older supported systems, not automatic health or cloud synchronization.
Reviewer demonstration files are retained under `assets/store/review-videos`;
use actual hosted accessible video URLs when completing Play Console forms.
Preserve notification/cancel behavior and explain the actual permission use.

## 9. Signing key, releases and recovery

The existing local **upload keystore** is outside the Git repository:

```text
C:\Personal\Trainingplus\keys\opentraining-upload.jks
```

Keep its original alias/password privately with a secure backup. Never commit
the key, passwords or base64 contents. There is intentionally no password in
this guide. The existing private credential note is beside the keystore at
`C:\Personal\Trainingplus\keys\upload-key-password.txt`; open it privately and
never copy its contents into source, logs or support messages.
Google Play's app-signing certificate can differ from this upload
certificate; Digital Asset Links JSON contains a public certificate fingerprint,
not a usable private signing key.

Verified upload certificate SHA-256:

```text
D7:78:EE:0F:2D:71:93:8E:9B:4F:7B:27:CB:A8:37:6A:77:E4:38:36:32:8E:A0:36:2C:7A:5A:2E:AA:5B:30:D6
```

Gradle's existing signing inputs are `ANDROID_KEYSTORE_FILE`,
`ANDROID_STORE_PASSWORD`, `ANDROID_KEY_ALIAS` and `ANDROID_KEY_PASSWORD`.
CI uses protected secrets for the base64 keystore/passwords, the production
`ANDROID_KEY_ALIAS` variable and an expected upload-certificate fingerprint.
Restore the **same key**, never
generate a replacement silently. No Azure credentials or API server is required.
If branch protection requires deleted/renamed web/backend checks, update those
required-check rules deliberately before merging a future cleanup commit.

For a future release, intentionally increment Android's version name/code,
write locale-tagged Play notes under 500 characters/language, provide signing
inputs privately and run:

```powershell
.\gradlew.bat :app:bundleRelease :app:assembleRelease :app:lintRelease --no-configuration-cache
```

Without signing inputs the existing Gradle file can produce unsigned artifacts;
never label them upload-ready. The release workflow therefore fails before
building if signing configuration is missing, verifies both signatures and the
certificate, and publishes version-labelled AAB/APK/checksums.

Validate APKs with Android `apksigner verify --verbose --print-certs`, inspect
their binary manifest with `aapt2 dump badging`, and verify AAB signatures with
JDK `jarsigner -verify` and `keytool -printcert -jarfile`. Android upload
certificates normally are self-signed; do not confuse that trust warning with
an invalid archive signature. Keep the R8 mapping, embedded in the bundle.

The prepared 1.2.0 files remain under the existing Android build outputs:
`bundle/release/OpenTrainingPlus-1.2.0-4-signed.aab` and
`apk/release/OpenTrainingPlus-1.2.0-4-signed.apk`.
Do not run `clean` to perform a documentation cleanup or delete these files.

## 10. Website operations

The live website is <https://opentrainingplus.opentrainingplus.workers.dev/>.
The public privacy URL is
<https://opentrainingplus.opentrainingplus.workers.dev/en/privacy>.
Files live in `apps/site`; no compilation, account backend or SPA is needed.
Cloudflare's `.html` redirects/trailing slash behavior is configured in
`wrangler.jsonc` and the static redirect/header files.

For a future authorized deployment, authenticate with Cloudflare privately and
run `npx wrangler deploy` at the repository root. Only `apps/site` is an asset
directory. A configured Cloudflare Git integration may redeploy on a later push;
there is no separate website GitHub Actions workflow. No deployment or push was
performed during this cleanup.

Keep EN/ES/CA/IT/FR feature descriptions and policies synchronized. Verify mobile
and desktop layouts, no horizontal overflow, image links, strict CSP and contact
links. CSS is cached for one day; bump its query-version when changing it.
Store screenshots under `assets/store/screenshots/{en,es}` are source materials;
the site uses smaller copies under its own assets directory. Screenshot seeders
replace fixture data: use disposable test devices only.

## 11. Support, tips and known limits

Support contact: **OpenTraining+ Support, opentrainingplus@gmail.com**.
Settings > Support the developer uses optional consumable Google Play products
`tip_coffee`, `tip_meal` and `tip_generous`; tips unlock no features.
Use Play's localized prices, explicit pending/error/cancel states and purchase
consumption/reconciliation. There is no entitlement server or payment-data
collection by OpenTraining+. Configure products/license testers in Play Console
and validate purchases through a Play-enabled test track.

Physical Garmin/provider compatibility, full four-language UI, native-speaker
fitness/safety review, coach review of programs and remaining device/accessibility
acceptance are not magically completed by source checks or cleanup.
Calories/muscle maps/programs are not medical or individualized coaching advice.
Independent software: preserve asset permissions and third-party notices;
do not imply affiliation with sport organizations.
