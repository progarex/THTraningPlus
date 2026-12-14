# OpenTraining+ complete application guide

## 1. Product and current status

OpenTraining+ is a native Android, offline-first personal training journal.
Package ID: `dev.trainingplus.journal`; activity: `dev.trainingplus.MainActivity`.
The last prepared signed release is **1.3.0, version code 5**.
Minimum Android is 8.0/API 26; target and compile SDK are 36. Health Connect
requires Android 9/API 28 or later and an available provider; competition
recording requires Android 10/API 29 or later.

The earlier repository cleanup removed the external club SPA/API/backend
projects without publishing an Android release. Native club/account code,
build flags and historical club metadata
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
Home's tools start with **Quick Journal**, then Find workout and More tools;
**New workout** is the first tile inside More tools. Home also shows Track live,
recent results, drafts, today's program session and statistics for 7/30/90 days.

Home's header shows the on-device indicator and Health Connect refresh/status
action. Permission or refresh failure must not block ordinary local training.
Settings includes the local profile, appearance, language dropdown, Health
Connect, data/sharing, Help, privacy and optional developer support.

### Library and custom workouts

The bundled catalog and expansion pipeline provide training across strength,
functional conditioning, running, cycling, gymnastics and hybrid disciplines.
Search, category/equipment/duration/score filters and sorting operate locally.
Custom workouts do not overwrite immutable bundled content.

Every runtime movement has original offline technique guidance in native
localized Compose text. The "More details" sheet includes the description,
equipment, target muscles, setup, steps, cues, common mistakes, breathing,
prerequisites and aliases. It requires no bundled movement media or network
connection, keeping accessibility and translations in the app's text system.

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

### Quick Journal

Quick Journal logs what was trained today without building a workout first: no
routines, templates or repeat. A day is a list of blocks: **Warm-up** (free
rows or notes), **Sets** (one movement, kg/lb × reps per set; adding a set
copies the previous one, unconfirmed), **Superset** (several movements for N
rounds) and **Workout** (For Time with cap, AMRAP, EMOM, Tabata/other). Adding a
block or a movement row opens the movement picker straight away; the picker
searches the catalogue and can create a movement on the fly (`user-…` keys,
kept on the device and carried in backups and shared files that use them).

Number fields use the decimal/number keyboard and select their contents on
focus. A strength set heavier than every earlier result for the movement (max
load or estimated 1RM) shows a **PR** badge; journal WOD blocks never count as
PRs because each day is a one-off workout. Saving writes one history result per
date (`journal-<date>`); saving again updates it. Unconfirmed sets are offered
to be marked done first. The unsaved canvas survives restarts, future dates are
not selectable, deleting a block offers Undo, and a saved day reopens in the
user's kg/lb unit. History opens journal results in Quick Journal instead of
offering Log again.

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
gymnastics and hybrid/endurance goals, with levels, weeks, optional structured
targets and scheduled sessions. Programs may use fixed calendar dates, flexible
weeks or a rolling sequence. Start with a date, follow Today's workout, and
reschedule, move, swap, repeat a week, add a recovery week, skip, mark missed or
modified, pause, resume or leave. Pause time shifts the remaining schedule;
enrollment-local changes preserve the shared definition and can be safely
undone while no dependent completion would disappear. Saving an explicitly
started program session completes the corresponding session transactionally.
A Health Connect import never completes a program session automatically.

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
The last setup (athlete name and category, timer type and custom timer, countdown,
silent mode, quality, and the position, size and background of the timer and name
overlays) is saved on the device and restored on the next opening, so only what
changes needs adjusting. A workout with its own timer (For Time, AMRAP) still opens
with that timer. Deleting local data also deletes this saved setup.

### More tools: local training tools

Home's **More tools** panel includes routine suggestions, RM, strength sets,
weekly goals, weight/measurements and equipment profiles alongside the timer,
scanner and competition recording. They open separate local screens and return to Home.
The new screens and help have English, Spanish, Catalan and Italian resources.
These source changes do not constitute a newly published release.

**Routine suggestion**

Answer one question at a time: Cardio, Strength or Mixed; upper/lower/full body
for strength or mixed; indoors/outdoors; available equipment; 15–60 minutes
including preparation/rests; then effort. Bicycles remain available outdoors.
Outdoor strength uses calisthenics, optionally a pull-up bar; indoor strength
offers bodyweight, dumbbells or the explicitly listed gym machines.
Avoiding jumps/running is enabled initially; this is not an injury adaptation.

The local engine offers two generated options and adds the fully described
catalog sessions that match your answers. Cardio is no longer a generic
"keep moving" block. By effort it builds:

- **Easy:** steady aerobic running (or the chosen machine) and **fartlek**
  with short, free surges.
- **Moderate:** **threshold** blocks of several minutes at "comfortably hard"
  and a fartlek with longer surges.
- **Challenging:** **intervals** with defined work and recovery times, rounds
  scaled to the duration, always with warm-up and cool-down.

Cardio is guided by RPE (1–10) and the talk test, not by invented paces or heart
rates. Strength lifts for barbell work (back squat, bench press, deadlift, strict
press) are prescribed as **sets × reps @ % of your 1RM** (for example 5 × 5 @ 75 %);
everything else uses **RPE** with the rest time shown. Enter your 1RM once in
the results screen (or reuse the RM calculator) and the screen shows the weight
for each percentage, rounded to 2.5 kg steps. Without a 1RM nothing is converted
to kilos. Strength results keep the actual-sets logger, so you record what you
really lifted.

There is no remote AI, login, GPS permission or use of health/analysis/RM data.
Back and rotation preserve the transient answers. A detail explains the exact
minute-by-minute work/rest budget; doing more preparation or resting longer
extends the planned duration. No maximal loads are prescribed.

**Save to my library** stores only the selected generated routine and prevents
duplicate saves. Existing catalog sessions are already saved. **Log a result**
opens the existing form; canceling returns to the suggestion and does not
create a completed workout.

The additive catalog includes **36 original routines (`rs2-`) and six four-week plans**
with three sessions per week and intervening rest days: running intervals,
fartlek, threshold and steady sessions for cardio, and %1RM or RPE strength.
The earlier generic `rs-` routines stay in the database but are hidden.
Plans remain explicitly
not professionally reviewed; they are general practice examples, not personalized
programming or a guarantee of meeting weekly activity recommendations.

Exercise equipment metadata uses stable IDs and includes ancillary supports,
not only weights: benches, racks, bars, rings, platforms, walls and other
requirements. **521 of 522 bundled movements** have complete declared
requirements; assisted one-arm pull-ups remain explicitly partial because the
assistance method is unspecified. Unknown/custom/freeform requirements never
mean “no equipment.” Library filters distinguish these cases and the workout
detail shows the aggregate requirements of every block, warm-up included.
Material filters mean “requires this material,” not “requires only this material.”
Movement names, instructions and new plans have EN/ES/CA/IT display text.

See the [researched design and acceptance evidence](PLAN-SUGERENCIA-RUTINA.md).

**Strength sets**

Choose up to eight movements, then confirm external load and actual repetitions
for each set. Load includes the bar or both dumbbells; zero means no external
load, not zero body mass. RIR 0–10 and warm-up classification are optional.
Copying previous values never confirms them. Edited sets become pending again;
confirm or skip every set before saving, with at least one completed set per
exercise. Add/remove sets within the 1–20 range. The rest countdown uses the
existing timer engine in this process; it is not a guaranteed background alarm.

Results and drafts use the existing journal. The tool shows recent per-movement
sets/reps and external load × reps, excluding warm-ups. This is not mechanical
work, muscle stimulus or a fatigue score. No automatic progression is prescribed.
These variable-repetition blocks do not use legacy maximum-load PR ranking.
Older load-only records never acquire inferred performed reps.

Native JSON includes the confirmed sets; CSV and sharing display their actual
repetitions. Exchange files containing actual-set workouts/results use schema 2,
so older schema-1 apps reject them rather than silently discarding this information.
Ordinary exchange exports remain schema 1; the updated reader accepts both.

**Weekly goals**

Pick the **training days per week (1–7)** and the **active minutes per training
day (5–300)**; the screen shows the weekly total (days × minutes). The goal
applies to the current Monday–Sunday week. The last four weeks, each with its own
stored target, are folded at the bottom of the screen, after the long-term goals,
behind **View previous weeks** (**Hide previous weeks** collapses them again). Only saved results and
finished GPS activities count; a linked result/track counts once and multiple
sessions on the same date count as one active day. Unknown durations remain
explicitly incomplete; drafts, suggested routines and future dates do not count.
Goals saved earlier with a plain weekly total of minutes keep working.

While a goal exists, **Home shows a notice under the greeting** with the days
and minutes done, whether you are on track, behind or have already met it, and
how many days are left. Tapping it opens the goal. The notice is only visible
inside the app. Rest days do not trigger punitive daily-streak messages. No new
notification permission, scheduled reminders or online challenges are introduced.

**Long-term goals**

On the same screen, pick one lift (back squat, bench press, deadlift, strict
press…) with a target weight, such as 150 kg, or a running distance, such as
20 km. Progress is the heaviest load you confirmed in a saved result or the
longest finished GPS run, shown as a bar with the percentage; reaching the target
marks it achieved. Reps and time targets are not included. Units follow the kg/lb
and km/mi preference. Goals can be removed at any time.

**Weight and measurements**

Date plus weight and/or waist; save replaces the entry for that date. Entries can
be edited or deleted. Weight follows kg/lb preference; waist is explicitly cm.
A dated point chart and weekly averages use recorded samples only, with sample
counts; missing days are not interpolated. No automatic body-fat or health
judgement, calorie adjustment, profile changes or rewriting historical snapshots.

**My equipment**

Save home/gym/outdoor inventories and activate one. Benches, racks and supports
are requirements too. Machine/cable inventories require marking the specific
available movements, not assuming every machine exists. Routine suggestions
reuse the profile, skip place/equipment questions and verify the whole routine,
including warm-ups. No complete match produces an explicit explanation.

Select a workout to inspect incompatible movements. A small explicit set of
strength-pattern groups offers equipment-compatible alternatives; it is not an
injury, mobility or difficulty assessment. Confirming creates a new custom
workout without the original benchmark identity or replacement's prescribed
load. Review other incompatibilities and adjust reps/load/technique with a coach.
The original and its records stay unchanged. Unsupported substitutions remain
unavailable rather than being guessed from names or muscles.

Goals, body entries and equipment profiles use a versioned private atomic file
under Android's no-backup directory. Their explicit JSON export asks for consent
and does not include them in workout images, AI or Health Connect. The export
is not currently an in-app restore format. Global local-data deletion removes
this file too and invalidates pending stale writes. Corrupt data is reported,
not silently replaced with an empty diary.

See the [six-pillar audit, revised plan and test evidence](PLAN-NUEVAS-HERRAMIENTAS.md).
This is a personal journal/complement to coaching, not a multi-client management
platform or a clinically validated prescription engine.

**RM calculator**

1. Choose the movement and either a known 1RM or maximum completed repetitions
   with a load. Enter total load, including the bar; enter 2–10 repetitions only
   for a completed set. Planned repetitions are not performed repetitions.
2. Tap **Calculate**. No dates, checkboxes, formula, plate or target settings
   are needed. New calculations use Epley and kg. Known 1RM remains exact.
3. Read both two-column tables: **10RM down to 1RM**, then **50% through 100%**
   in 5% steps. These are estimated loads, not a plate-loading plan or a
   recommendation to attempt a maximum. Olympic rep estimates remain unvalidated.
4. Help and private history expand on request. Saved entries retain their
   formula, unit and source; reusing one requires pressing Calculate again.

**Retired video analysis**

Biomechanics and bar velocity/power video analysis were removed on
15 November 2026. Their screens, navigation, engines, model assets and
MediaPipe/OpenCV dependencies are no longer shipped. Competition recording,
workout scanning, sharing, GPS and other existing camera/media features remain.

Pending jobs from older installations are canceled when the app loads.
Old private analysis files are not automatically erased on upgrade;
the explicit global local-data deletion action removes that retired private
directory without touching the original gallery videos. RM's private history
also remains excluded from diary exports, sharing and AI tools.
The [former feature plan](PLAN-BIOMECANICA-VELOCIDAD-RM.md) is historical only.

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
Files that contain or reference user-created movements (`user-…` keys) carry
them in `movements` and use schema 5; importing adds missing ones and keeps
existing keys unchanged.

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
| Persistence | Room 2.7.1, private SQLite journal schema 16 (Quick Journal days in `journal_days`), forward migrations, serialized immutable snapshots |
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

The prepared 1.3.0 files are under the existing Android build outputs:
`bundle/release/OpenTrainingPlus-1.3.0-5-signed.aab` and
`apk/release/OpenTrainingPlus-1.3.0-5-signed.apk`; the 1.1.0 and 1.2.0 bundles
remain beside the new AAB. Their checksums are in
[release-notes-1.3.0.md](releases/release-notes-1.3.0.md).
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
