# Offline scanning, competition capture and appearance

## Offline workout scanning

Home > More tools > Scan workout captures with CameraX or imports a system-picker image.
Perspective crop and rotation are local. Tesseract4Android 4.9.0 performs OCR
using English and Spanish tessdata_fast 4.1.0 files bundled in the APK.
Their SHA-256 hashes are checked before recognition; no first-use model download,
generative model, AI service, upload, telemetry client or online fallback is used.
ML Kit was evaluated but not retained because its SDK can send usage metrics.
The separate, existing club/GPS integrations can still use the network.

`WorkoutTextParser` is deterministic Kotlin. It maps local catalogue names and
explicit aliases, suggests but does not select spelling corrections, parses
quantities/units/headers, and retains unresolved source text. Unknown format,
duration, movement or load unit is not invented. Multi-column OCR requires an
explicit reading-order/alternative-prescription acknowledgement. A reviewed
workout uses normal domain validation and result logging.

Mixed-unit AMRAP imports default to completed-round scoring, visibly explained
in review. Distance/time is not converted into partial repetitions. Android,
web and retained backend validators accept this existing ROUNDS score type.
Finite rep ladders still require the existing supported score semantics.

The shared draft editor allows movement/block correction, addition, deletion and
ordering. Manual creation also exposes it through Review / edit all blocks.
Back keeps the scan draft on-device; explicit discard removes its photo and
draft. Successful save deletes temporary scan data. Delete local data also
cleans the named scan files. OCR model copies are not user data.

Limits are explicit: 40 MB input image, sampled decode, 30,000 text characters,
300 lines. Poor handwriting, blur, reflections and unfamiliar abbreviations
require correction. Synthetic OCR tests do not establish field accuracy on
real gym photographs; the proposed 90% benchmark remains a release evaluation
against a separately labelled real-photo dataset, not a claimed result.

## Competition capture

Home > More tools > Competition recording accepts a free-text workout name without
requiring a saved workout. An optional saved-workout selector and the existing
Record competition attempt action in workout details retain complete immutable
workout payloads for result linking. Name-only recordings have no invented
workout prescription and do not offer result linking.
The capture screen snapshots editable athlete/category/title values.
For-time counts up, AMRAP counts down, and fully specified single-block
EMOM/interval/Tabata workouts show work/rest phases. Multi-block or incomplete
timing requires an explicit user selection.

CameraX draws timer and identity through its video effect, not just a Compose
preview overlay. Recording and workout timing start/finish independently.
Setup shows the essential name, athlete, category and clock inputs; camera,
audio and timer placement controls are expandable. Longer explanations are
behind the information icon. Starting video switches to a fullscreen camera
with compact pause/resume, restart, stop/save and workout-clock controls.
System bars return when recording finalizes.

Camera binding waits until the preview is attached to a display, including
when the camera provider is already warm. Start becomes available only after
the first overlay frame and camera permission, microphone permission (unless
silent), valid timer and required identity fields are ready. Runtime permission
approval updates this same screen without requiring navigation away or app
restart. Binding/preview errors remain visible with retry.

Video pause also freezes the workout clock (including its preparation countdown)
and suspends countdown cues. Resume excludes the paused gap. Pause counts are
durably journalled with a zero default for old attempts; the take is explicitly
marked as non-continuous in review and in the encoded overlay after resuming.
The clock therefore must not be presented as continuous competition evidence
after a pause. Restart requires confirmation, saves the prior take as partial,
then opens a new take with the same identity/settings and a reset workout clock.
It never silently deletes an earlier video.

The foreground screen locks orientation and keeps awake. No trimming or
stitching is offered. Finalised local video is reviewed before sharing.
Interrupted captures are labelled; published videos are not silently deleted
when attempt metadata or training results are removed.

Attempts use their own local SQLite metadata store. Optional defaulted
competitionAttemptId fields in local drafts/results preserve old JSON. A result
is saved durably before the cross-store link is attempted; failed linking is
visible/retryable and retried from persisted results on load. Deleting a result
unlinks metadata while retaining the video. Delete local data refuses active
recordings and clears attempt metadata, not published/shared videos.

Organizer rules still apply. These recordings are not certified, tamper-proof
or automatic evidence of rep quality/completion. No upload or automatic judging
is included.

## Appearance

Settings > Appearance controls dark/light/system,
Signal/Cyan/Volt/Ultraviolet/Rose/Mint/Sky Blue/Amber,
compact/standard/large typography and Contour/Velocity/Topographic/Prism/None
screen backgrounds. Reset preserves units, locale and unrelated settings.
Preferences update transactionally and preserve unknown keys.

The offline Archivo/Inter families use a smaller hierarchy; Home additionally
bundles Barlow Semi Condensed Medium/SemiBold under the included SIL license.
System
accessibility scaling and touch targets remain. Static procedural backgrounds
are shared by screen/card rendering; obsolete decorative share presets migrate
explicitly. Photos, videos and transparent exports remain available. App text
size does not resize fixed-resolution exports; palette accents do propagate.

## Home, tracking hub and rolling summaries

Home follows the supplied `assets/README.md` and `assets/HOME_SCREEN_BUILD.md`:
unchanged logo and On device chip, localized date/time-aware first-name
greeting, optional streak, Track live hero, New workout / Find workout /
More tools tiles, Last workout, and Your training. More tools reveals the
workout timer, offline scanning and competition capture as matching bordered
icon tiles, not plain buttons. Timer, scan-frame and video-camera vectors use
the same tinted icon boxes, spacing and rounded corners as the primary tiles.
Equal-width tiles
grow with their text; at combined system/app text scale >= 1.5 they stack
vertically instead of clipping. The stats grid likewise becomes one column.

Light/dark Home defaults to the supplied Ember/neutral tokens and vector family,
Inter UI text, tabular Barlow metrics, flat bordered cards and no decorative
backdrop. Explicit palette choices now override Home action, icon-box and
navigation accents too; neutral surfaces and green/amber comparisons stay
unchanged. This intentionally supersedes the handoff's fixed-Ember rule so the
user's palette preference is respected throughout the app. Soft-container text
is adjusted toward neutral ink until it meets 4.5:1 contrast. Dynamic system
colour does not override the chosen palette. Other screens retain their chosen
background. The vector/font
resources are shared through the existing core design-system resource source
set instead of duplicated into the app module. Compatibility colour aliases
retain existing resources, including the adaptive launcher background.

Logo variants are selected against the actual Compose background rather than
the system's night-mode qualifier. The dark logo uses a fixed dark ink resource,
so light app mode on a dark-system device cannot turn its lettering white.
Both colour variants keep the original brand-orange plus. Share overlays with
dark text use the dark logo; photo overlays use a white backing rather than a
dark plate behind dark lettering.

The latest-result card retains real sharing and GPS route thumbnails, with
History, Repeat and View details wired to existing flows. Empty history offers
Create your first workout. History and detailed-result metric grids remain
unchanged. Bottom navigation uses the new Home/Library/Results/Settings vectors,
including the chart-shaped Results icon; optional Clubs navigation is retained.

Track live contains the local activity search, default new-session activities,
GPS-capable saved workouts and previous completed GPS sessions. These lists no
longer appear on Home. Discover clubs on Home requires a successful current
web status response and a validated network. Cached club availability still
preserves the Clubs navigation tab offline but never enables this banner.

The training summary uses filled 7/30/90-day segments, a seven-day activity strip
or one dot per day for longer periods, then Sessions / Training time / Distance /
PRs in a two-column grid. Comparisons use the immediately preceding equal-length
period. Zero changes are hidden, as specified by the README; absent previous
sessions hide all comparison chips and the caption. Zero distance is an em dash
without a delta. Arrow vectors and green/amber tokens replace text glyphs.
Tap Active days for the calendar or nonzero Distance for activity breakdown.
The period selection survives activity recreation. Streaks are calculated
independently from all recorded active dates, ending today or yesterday, with
no seven-/90-day truncation; streaks below two days are hidden.

## Standalone workout clock

Home > More tools > Workout timer opens a fully offline clock, independent of workout
logging and competition video recording. Five modes are available:

- Count up from zero to a target duration.
- Countdown from a configured duration to zero.
- Tabata, initially 8 rounds of 20 seconds work / 10 seconds rest.
- Custom work/rest intervals, initially 5 rounds of 40 / 20 seconds.
- EMOM, initially 10 one-minute rounds; each interval starts the next round.

All presets are editable. Work/target duration is 1–5999 seconds, rest is
0–5999 seconds, and interval rounds are 1–999. The pre-start countdown defaults
to 10 seconds and accepts 0–120 seconds; zero starts immediately. Changing modes
keeps the chosen preparation duration and sound setting. Input errors are
visible and prevent starting. Work/rest sessions omit rest after the final round.

Running uses a palette-accented dark fullscreen display with a progress ring,
large clock digits, preparation/work/rest labels, round counter and app logo.
System bars and main navigation are hidden; compact pause/resume, stop and
close controls remain available. Stop/close require confirmation. Completion
offers restart or return to setup. Normal system bars and screen-awake behavior
are restored when leaving fullscreen.

The clock uses monotonic elapsed time rather than counting delayed ticks.
Activity recreation preserves an active clock; actually leaving the app pauses
it and releases its audio resources. It does not run as a background service.
Process termination resets an active session rather than resuming a potentially
stale clock. Setup edits survive activity recreation while the screen is open.
Optional sounds mark preparation seconds and work/rest/completion transitions;
audio failures are displayed. Physical audibility depends on device media
volume/output and still needs a physical-device check.

Timer verification covers exact preparation/phase/end boundaries, zero rest,
one round, delayed frames, maximum durations and invalid settings with six JVM
tests. Device acceptance covers setup validation, all presets, countdown,
fullscreen restoration, pause/resume/restart, custom interval completion,
rotation/background behavior and landscape control placement, plus existing
Home navigation regressions.
Latest timer validation passed 167 JVM cases (113 domain, including six new
clock cases, and 54 workouts) and nine API35 device cases (six timer and three
Home regressions), debug app/test APK builds, app Android lint and targeted
Kotlin formatting. The emulator has no physical audio output; speaker/headphone
audibility is not established by these tests.

## Recording and GPS summary polish

Competition capture uses share-inspired typography, a styled timer and the app
logo footer in preview and encoded output. Choose one of four timer placements
before capture. The optional ten-second workout-clock countdown emits second
cues and a distinct start tone; lifecycle interruption cancels pending audio.
Video capture is independent of the workout clock. Explicit pause/resume is
supported with the non-continuous evidence markings described above.

GPS distance displays rounded-up whole metres below 1 km and two-decimal
kilometres from 1 km. Completing a linked result cannot edit measured distance
or replace its track; persistence rechecks the original recorded facts.
Display rounding never changes raw route points or stored GPS distance.

Running active Calories use recorded distance and profile weight at roughly
1 kcal/kg/km, an average running cost, not measured individual effort. Moving
time determines implied average effort and gross energy, not extra active
Calories for taking longer. Missing weight is explicitly labelled as a 70 kg
reference. Existing frozen estimates remain unchanged.

All workout result shapes use aligned metric grids. GPS summaries include
positive elevation gain, speed, distance, Calories, route and 1 km splits.
Detailed calorie assumptions remain in account settings.

## Verification and release boundary

Targeted JVM, Android lint/build and API35 instrumented suites cover parsing,
offline first-use model extraction, saving/review, appearance persistence,
contrast, encoded overlay glyphs/timer/audio tracks, interruption and metadata.
Earlier platform verification:

- Android JVM suites: 254 tests passed (domain 113, design system 17, sharing 34,
  workouts 54, competition 36).
- API35 host acceptance: 25 tests passed, including first-use bundled OCR,
  home/navigation, rolling-period persistence, camera recording through durable
  result linking, workout schemes, calorie grids, immutable GPS distance and the
  full lock-screen/pause/resume/finish GPS lifecycle.
- Offline OCR and the other non-live-GPS acceptance cases also passed with
  airplane mode enabled. The live fused-location lifecycle requires device
  location and normal emulator location-service settings; otherwise Play
  Services returns `8502: SETTINGS_CHANGE_UNAVAILABLE` before GPS warm-up.
- Competition module instrumentation: 12 tests passed, including encoded
  timer/identity overlays, all timer placements, audio tracks, lifecycle
  interruption and metadata.
- Debug app/test APK assembly, app/competition Android lint, competition
  ktlint and targeted integration-file formatting passed.
- Related web validation: 83 tests, type-check and build passed.
  Retained backend contract suite: 31 tests passed.
- APK ZIP alignment supports 16 KB pages. Native ELF load alignment is at least
  16 KB for arm64-v8a/x86_64, including Tesseract and its image libraries.

Latest recording UX and supplied Home-design verification:

- 260 JVM cases passed: domain 115, design system 19, sharing 34, workouts 54,
  competition 38. Added exact greeting-boundary/year-crossing/unbounded-streak
  cases and Home typography/token/WCAG contrast checks.
- All 27 selected API35 host cases verified across the regression run and a
  targeted four-case rerun after correcting stale test expectations. Coverage
  includes Home navigation and empty states, period persistence, light/dark
  layouts, 2.0 system text scaling, recording title/pause/restart/result links,
  all six standalone timer cases, workout schemes, offline OCR and sharing.
  Result-grid assertions remain on history; sharing tests use the current
  localized Designed-background label rather than the retired Solid label.
- All 13 competition-module device cases passed, including real encoded MP4
  pause/resume, timer freezing, duration behavior and pause-count persistence.
- Fullscreen system-bar restoration is verified after restarting and saving
  a recording. Light/dark and large-text screenshots were inspected.
- Debug app/test APK assembly, app/competition Android lint, competition
  ktlint, targeted Kotlin formatting and whitespace checks passed.

Palette/logo/recording-start follow-up verification:

- 151 focused JVM cases passed (design system 21, competition 42, workouts 54,
  sharing 34), including all eight Home palettes in both modes and start gating.
- 15 host acceptance cases passed across targeted runs: Home/appearance 6,
  timer 6, recording integration 2, and fresh runtime permission approval 1.
  The palette test clicks every palette in Settings in both light and dark,
  checks actual rendered hero and logo pixels, and verifies recreation.
  More tools tests verify equal-width/equal-height icon tiles and navigation.
- 13 competition-module cases passed, including a warmed-provider preview
  attachment regression and actual encoded recordings. Four sharing renderer
  cases passed, including dark logo pixels on transparent and white-photo
  backgrounds with a dark-qualified Android resource configuration.
- Debug APK assembly, app/competition Android lint, competition Kotlin lint
  and targeted formatting passed.

`CompetitionPermissionUiTest` is intentionally isolated: stop the debug app,
revoke its CAMERA and RECORD_AUDIO permissions with adb, then run this class.
It approves the real system permission dialogs, starts recording without
reopening the screen and saves the take. If another suite already granted the
permissions, it reports a skipped assumption instead of pretending to test
first approval. The verified isolated run executed the case without skipping.

Appearance selectors wrap rather than nesting horizontal scrolling inside
Settings; device tests verify options remain reachable with larger text.

Physical API26/current-device camera checks, actual microphone audibility,
real-whiteboard benchmarking and 60-minute thermal/storage/timer soak tests
remain release gates. Short emulator recordings do not prove these properties.
No production deployment or signing-key rotation is part of this change.

Sources:
- https://github.com/adaptech-cz/Tesseract4Android/tree/4.9.0
- https://github.com/tesseract-ocr/tessdata_fast/tree/4.1.0
- https://developer.android.com/media/camera/camerax/video-capture
- https://developer.android.com/reference/androidx/camera/effects/OverlayEffect

## Competition timer panel and shared options sheet (2026-10-24)

- Competition setup → **Configure timer** opens the slide-up panel with the
  same modes as the main timer (count up/down, Tabata, intervals, EMOM). Apply
  shows a summary; the minutes field and 10 s checkbox hide while a custom
  timer is active; **Remove** restores the simple path.
- Recording options (quality, silent cues, timer position) moved to the ⋮
  panel. All option panels share the same header and "X" close.
- Scan review defaults to **Quick log**; detailed builder tests select
  **Build full workout** first.
- Device runs on emulator API 35: competition, timer, tracking, dashboard,
  library, activity summary, offline logging, home hub, seed library, schemes,
  result grid and offline scan suites passed (49 tests).
- Still a release gate: audible phase cues and burned-in overlay legibility on
  physical devices during a full Tabata.
## Single-language workout explanations and library categories (2026-10-24)

Generated expansion descriptions and prescription notes store English and Spanish
with an unambiguous separator; workout screens select only the configured locale.
A legacy-text picker keeps previously saved bilingual snapshots readable. The
canonical JSON seed remains unchanged. The additive library now contributes 20
original GIRL-style benchmark tests and 20 original HERO-style long chippers,
with stable IDs and no classic benchmark/person names. Filter order is All,
Strength, Engine, Hyrox, Functional, Classic, Running, Bodybuilding,
Calisthenics, Cycling, Rowing, Girls, Heroes.