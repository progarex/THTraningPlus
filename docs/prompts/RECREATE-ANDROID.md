# Prompt: recreate OpenTraining+ for Android

Use the following specification as an implementation prompt. It describes the
retained local product, not permission to change the current Android tree.
Exact original source remains in Git history at baseline `5d26a7e`; artwork,
training content, private user data and signing keys cannot be recreated from
prose alone. Reuse authorized source assets; never invent their licenses.

---

Build a complete, production-quality native Android training journal named
**OpenTraining+**, application ID `dev.trainingplus.journal`.

## Product constraints

- Kotlin/Jetpack Compose, not a Flutter wrapper or web view.
- Minimum API 26; compile/target API 36; JDK 17.
- Personal journal works locally without a login or backend. No ads, analytics,
  implicit upload, direct Garmin login, embedded AI service or cloud backup.
- Optional map tiles and Play purchases have disclosed third-party behavior.
- An optional dormant club integration exists in the original app but is not
  required to rebuild the local product. Its reconstruction is a separate
  [platform prompt](RECREATE-ONLINE-PLATFORM.md); never auto-enable it.
- Never wipe or destructively migrate an existing journal. No success-shaped
  fake data, invented measurements, automatic imports without review or
  swallowed errors.

## Stack and architecture

Start from the pinned existing stack where available: Kotlin 2.1.20, AGP 8.9.2,
Gradle 8.11.1, Compose BOM 2025.04.01, Room 2.7.1, KSP, coroutines/flows,
kotlinx.serialization, Hilt application bootstrap, CameraX 1.4.2,
Media3 1.6.1, Health Connect 1.1.0 and Play Billing 9.1.0.
Use appropriate current compatible patches only through an explicit upgrade.

Separate model/domain, database, preferences, design system and feature modules.
Keep scoring/import/tracking calculations deterministic and unit-testable.
Use lifecycle-aware state; save durable drafts and immutable completed workout,
profile and estimate snapshots. Match the existing Compose route/state approach
when reproducing this app rather than introducing a framework gratuitously.

Use private Room SQLite, exported schema history and forward migration tests.
Original current schema is 13, with supported 10->11->12->13 upgrades. Keep
corrupt database originals rather than silently deleting them. Session points,
accumulated track facts and imports/checkpoints require atomic transactions.

## UI and content

1. Local profile onboarding: name, Rx sex/prescription, optional weight and
   metabolic demographics, persistent units/language/appearance.
2. Branded Home with header logo, On device status, Health Connect refresh,
   Track live, Create, Find, More tools, drafts, last workout, program Today
   and 7/30/90-day statistics, including distance-by-activity.
3. Local library with text search, categories, movements, equipment, durations,
   score filters and sort. Preserve stable IDs and bundled/custom separation.
4. Multi-block builder with formats `FOR_TIME`, `AMRAP`, `EMOM`, `INTERVALS`,
   `TABATA`, `STRENGTH`, `MAX_REPS`, `DEATH_BY`, `ENDURANCE`; rounds, rest,
   caps, rep schemes, movement prescriptions and GPS eligibility as appropriate.
5. Score types: `TIME`, `TIME_OR_REPS`, `ROUNDS_REPS`, `ROUNDS`, `REPS`,
   `LOAD`, `LOAD_SETS`, `DISTANCE`, `DISTANCE_TIME`, `CALORIES`,
   `EACH_ROUND_REPS`, `EACH_ROUND_TIME`, `COMPLETION`.
6. Log actual scores, divisions/modifications, duration, effort and notes.
   kg/lb conversions belong at boundaries; canonical values use kg/metres/seconds.
   Times use mm:ss or hh:mm:ss. Save/reopen drafts; never rewrite completed facts.
7. Results has only List, Calendar and Personal Bests, with detail/repeat/delete
   and explicit Share actions. Never compare incompatible scores/prescriptions.
8. Programs: bundled/imported definitions, level/discipline, 1-52 weeks,
   1-7 sessions/week, start date, today/upcoming, pause/resume/skip/leave and
   atomic result-to-session completion. Existing content has 27 program files.
   Preserve rest/note-only slots and reviewed/not-reviewed states.
9. Offline scanner using licensed bundled Tesseract models; review photo/text,
   quick log or movement-matched full workout, keeping unrecognized text visible.
10. Standalone count-up/down, Tabata, intervals and EMOM timer, configurable
    work/rest/rounds, 0-120 second preparation and sound.
11. CameraX competition recording on API29+, with burned-in identity, chosen
    timer placement and frame-accurate elapsed/phase overlay. Review playback
    before linking an athlete-entered result. Preserve published videos when
    removing attempt metadata; contextual camera/audio permissions.
12. Local movement-role muscle maps using four body views and accessible
    primary/secondary legends. Unknown is not guessed from a translated name.
13. Optional frozen calorie estimates: supported running uses approximately
    kg*km; supported MET activities use (MET-1)*kg*hours active energy.
    Record methods, warnings, unsupported ages, missing inputs and an explicit
    70 kg reference when necessary. Never add imported calories to an estimate.
14. Light/dark/system, accent palettes, text scales and static procedural
    backgrounds; shared localized option sheets. Reuse original logos/icons,
    licensed fonts and body-map JSON rather than drawing unrelated replacements.

Read [the app guide](../APP-GUIDE.md) for operational details and limitations.
Derive catalog totals from the complete runtime expansion pipeline, not the
primary seed alone.

## GPS specification

User-initiated visible-Activity foreground recording with notification.
No background-location permission. Keep manual and optional sport-specific
auto-pause distinct; monotonic elapsed/moving accounting, stationary/accuracy/
freshness/speed rejection, persisted segment breaks on gaps/recovery and no
bridging across pauses or reboot clock epochs.

Commit each accepted point and accumulated facts together. Checkpoint accounting
approximately every five seconds. Preserve unknown legacy moving time rather
than zero. Pause/discard/undo and confirmed finish must remain available when
permission/service is interrupted without inventing time or coordinates.

Record distance, moving/elapsed time, measured elevation, pace/speed and valid
kilometre splits. Maintain long-pause reminders/finalization through local
WorkManager jobs, acknowledging OS scheduling and force-stop limits.
Route sharing trims at least 200 m at each end plus saved zones and does not
reconnect hidden segments. Optional OpenStreetMap requests fetch bounded tiles
with attribution and caching; exports render frozen local tiles only.

## Health Connect specification

Read-only, optional, foreground exercise-session imports. Request exercise,
distance, heart rate, active calories and steps separately; no exercise routes,
Bluetooth, wearable accounts or server API. Describe source-app cloud caveats.
Use accessible recent history, paginated updates/change tokens, expired-token
recovery, idempotency, cancellation and permission-revocation handling.

- Run/trail with measured distance -> Free run; walking with distance -> Walk.
  Missing-distance runs keep their source activity name and duration.
- Other activities reuse a unique compatible same-name workout or create a
  duration-only template; preserve incompatible user edits, never invent scores.
- Journal/source reconciliation and change checkpoints commit atomically.
  Preserve IDs on updates; don't double-count providers or overwrite manual data.
- Display a short source plus up to four supplementary metrics: mean/maximum
  heart rate, active calories and steps. Missing is absent, real zero is zero.
- Whole-session run/walk pace PRs compare distances within 1% of the shorter.
- Running 1 km/5 km/10 km and other supported standard efforts inside a longer run require
  continuous measured laps/distance intervals. Preserve elapsed pauses, split at
  gaps and reject ambiguous overlaps. Only interpolate within <=1 km intervals,
  label estimates, and never derive short records from a whole-run average.
  Only complete continuous measured lap coverage supplies a missing total.
- Add longest-run records and source/result navigation. No automatic program
  completion. Manual links remove automatic duplicates, not manual results.
- Revocation removes affected cached/journal readings/efforts. Disconnect stops
  reads; local deletion doesn't delete source data. Suppress deliberately removed
  imports; deleting all local data also disables importing.
- Import management lives in Settings > Health Connect; header refresh remains.
- Health data/templates stay out of JSON/CSV/exchange exports and AI prompts.
  Explicitly previewed image AND video share cards are allowed, with source
  attribution and no automatic transmission.

## Image/video sharing

One deterministic Canvas geometry for preview, PNG and video overlay. Applicable
Score Hero, Breakdown, Splits, Route, minimal and stats-overlay layouts.
1080x1920, 1080x1350, 1080x1080 and 1920x1080 exports; preview edge <=360 px.
Designed backgrounds, photos, video and transparent overlays, with accessible
crop/zoom/text controls. Target 4.5:1 text contrast using bounded scrims.

Import picked/delegated-camera media privately, <=512 MB. Videos 3-60 seconds;
trim 3-15 seconds (default 10), muted by default. Use Media3 H264 export with
optional AAC; a transparent 30fps primary clock drives composition. Do not use
a source frame-drop effect incompatible with Media3's texture-pool requirements.
One 720p codec retry, explicit image fallback, progress/cancel/error states,
foreground media export, temporary-copy cleanup after 24 hours and explicit
gallery/chooser actions. Reload privacy geometry before publishing a route.

Imported health summaries show only recorded metrics and source: no invented
Rx/PR/splits/routes or private record IDs/profile/notes. Both PNG and MP4 must work.

## Local exchange and user-supplied AI

Use the canonical bundled draft-2020-12 exchange schema (`format=opentraining`,
schemaVersion=1) and original domain rules. Files/paste/share/deep links are
untrusted. Enforce 5 MB, 200 workouts, 20 programs, 10,000 results, 20 blocks
and 50 items/block limits; 32 KB compressed/base64url links. Extract JSON from
surrounding prose, validate first, preview conflicts, apply atomically, offer
24-hour undo. Unknown movements can remain explicitly freeform.

Keep an on-device Markdown prompt template as a runtime asset. The user chooses
an external AI app and supplies its reply; no AI request/client/key is embedded.
Programs/content retain not-coach-reviewed labels. Any local AppFunctions tool
is optional/default-off and must stage reviewed Inbox proposals, not silent writes.

## Quality and delivery acceptance

- Persistent English/Spanish/Catalan/Italian selection with content translation
  at workout/program level, stable IDs and prescriptions. Report missing UI
  coverage honestly; never let localization lose an Activity/permission owner.
- Accessible controls, minimum touch targets, descriptions, large text and
  clear error/retry/empty/loading states.
- Unit tests for scoring, schedules, imports, localization, GPS and effort
  windows; migration/data-preservation/device tests; real PNG/H264 MP4 exports.
- Provider permission denial/revocation, duplicates/deletions, missing and zero
  readings, manual links and actual Garmin testing are distinct acceptance lanes.
- Privacy text matches public policies in all four app languages.
- Keep original upload signing key outside Git; never generate a replacement or
  claim an unsigned artifact is Play-ready. Signed APK/AAB, binary version,
  signer fingerprint and R8 mapping must be verified for an authorized release.
- Preserve optional Play consumable tips (`tip_coffee`, `tip_meal`,
  `tip_generous`), pending/cancel/failure/consumption recovery and free access.
- Deliver no-server local functionality, source assets/tests, clear guide and
  remaining external gates. A passing emulator test is not physical-device or
  App Store/Play publication approval.
