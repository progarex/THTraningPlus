# Competition recording (offline)

Standalone Compose library; CameraX **1.4.2** throughout. Requires Android 10+
at runtime; Android 8/9 show an unsupported message without opening the camera.
No HTTP clients, upload, OCR, editing, pause, trimming, stitching or generated score.

## Host integration

Add `implementation(project(":feature:competition"))` to the caller module.
The module is already registered in `settings.gradle.kts`.

```kotlin
CompetitionScreen(
    workout = CompetitionWorkoutSnapshot(
        id = workoutId,
        title = workoutTitle,
        description = frozenWorkoutDescription,
        timerKind = CompetitionTimerKind.UNKNOWN,
        payload = LibraryJson.encodeToString(workout),
    ),
    athleteName = athleteName,
    category = category,
    onAttemptSaved = { attempt -> /* notification; remain on screen for review */ },
    onLinkResult = { reviewedAttempt -> /* open host result entry/link flow */ },
    onClose = { /* navigate back */ },
)
```

`onAttemptSaved` includes an immutable workout snapshot, the opaque attempt ID,
published MediaStore URI, chosen quality/audio, elapsed timing, workout-started/
finished flags, recording duration, countdown and workout start offset from the
recording-start callback. **It is not a score or review confirmation.** Result
IDs remain host-owned; never derive reps, rounds, distance or a score from timing.
`onLinkResult` is offered only after saved-file playback preparation and explicit
athlete review acknowledgment. Host can subsequently persist linkage with:

```kotlin
CompetitionAttemptStore(context).use { store ->
    store.linkResult(attemptId, hostResultId, athleteEnteredSummary)
}
```

`CompetitionWorkoutSnapshot.payload: String? = null` is the final constructor
field: an opaque, immutable host-owned full workout serialization. This module
stores it byte-for-byte as a JSON string, never parses/rebuilds it from editable
display fields, and preserves it through data-class `copy(title = …)` calls.
`description` must instead be a display-safe joined movement summary.
The host should parse `reviewedAttempt.workout.payload` using its own LibraryJson
codec to restore the actual workout for result entry. Old attempts without a
payload decode as null; do not invent a complete workout from their display text.
After the host saves the entered result, persist its durable ID through
`linkSavedResult`; an optional host `competitionAttemptId` field can provide the
reverse association. Those host model/log changes are outside this module.

Suspend equivalent: `store.linkSavedResult(attemptId, hostResultId, summary)`
returns the updated `CompetitionAttempt`. `store.get(id)` and `store.list()`
expose existing local snapshots. When the user deletes a host result, call
suspend `store.unlinkSavedResult(resultId): Int`; it clears `resultId` and
`resultSummary` on every matching attempt, returns the number unlinked, and keeps
the attempt metadata, state, and published video untouched.

### Host local-data deletion

Use `isCompetitionRecordingActive()` to disable local-data deletion during
capture preparation, recording **and finalization**. The suspend APIs enforce
this again atomically; an active recorder throws `IllegalStateException`.

* `CompetitionAttemptStore(context).clearLocalMetadata(): Int` deletes all
  attempt/result-link metadata, returning the number of journal entries deleted.
* `store.deleteAttemptMetadata(attemptId): Boolean` deletes one journal entry.
* Both run on `Dispatchers.IO`, recover abandoned unpublished pending rows first,
  and **never delete published MediaStore videos**. Shared copies and original
  published MP4s remain in the device gallery (`Movies/TrainingPlus/Competition`).
  Explain this retention to the user before clearing app data; they must delete
  these videos separately with their gallery/file manager if desired.
* Once metadata is cleared, retained videos are not automatically rediscovered
  or relinked by this module. No hidden file deletion/upload is performed.

Map simple count-up/down workouts to the corresponding enum. All other formats
(intervals, EMOM, unknown formats, etc.) must map to `UNKNOWN`: the screen blocks
recording until a user chooses count-up or count-down timing. Countdown requires
an explicit duration (or the source snapshot duration), maximum 60 minutes.
Source countdown durations can be sub-minute; manual duration entry is 1–60
whole minutes. Athlete/category must have 1–80 characters and workout titles
1–160 characters to fit the burned overlay; invalid inputs fail explicitly.
Do not mutate the supplied workout while this screen is recording.

Validated fixed single-block intervals may additionally supply snapshot fields
`intervalMillis: Long? = null` (WORK duration, not whole cycle),
`restMillis: Long? = null` (explicit zero is valid), and `rounds: Int? = null`.
All three must be supplied together; work must be positive, rest nonnegative,
rounds 1–10000, and the complete work+rest timeline at most 60 minutes. The
last round includes its supplied rest. Use COUNT_UP for a continuous elapsed
clock and burned `Round N/total - Work/Rest/Complete` indication. For EMOM use
60000 ms work, zero rest; Tabata commonly uses 20000 ms work/10000 ms rest.
The host must only supply validated single-block data; multi-block/ambiguous
workouts remain UNKNOWN and must not receive guessed phases. Interval metadata
round-trips with the opaque payload. Phase transitions use the same elapsed
frame timeline; they do not restart/pause recording or infer a score.

### Dependencies and permissions

No host manifest change or FileProvider is needed. The library manifest merges
`CAMERA` and `RECORD_AUDIO`, declaring hardware features optional. Runtime
permission requests are owned by the screen. No media-read, broad storage,
location, foreground-service or network permission is requested by this module.
An explicit checkbox permits silent recording; microphone denial is **not**
silently downgraded. System-silenced/failed audio stops and labels the attempt.

Direct pinned dependencies: `camera-camera2`, `camera-lifecycle`, `camera-video`,
`camera-view`, `camera-effects`, all `androidx.camera` **1.4.2**. Existing project
Compose, activity-compose, lifecycle-runtime-compose and coroutines are reused.
Local JVM tests additionally use the existing `libs.json` and `libs.junit4`.

## Camera, timer and persistence guarantees

### Remembered setup

`CompetitionSettingsStore` (SharedPreferences `competition-settings`, one JSON
value) keeps the athlete's last setup and restores it as the default on the next
opening: athlete name (only when it differs from the profile name), category,
timer type/duration/custom main timer and its sounds, the last "Configure timer"
values, 10-second countdown, silent mode, video quality (used when the camera
supports it), and the timer and identity overlay position, size and background.
Every change is saved immediately. The workout name is never stored. A workout
that defines its own timer (For Time, AMRAP) opens with that timer, and the saved
timer is only overwritten when the athlete changes the timer on that screen.
Corrupt or unknown stored values fall back to defaults one by one. "Delete local
data" clears the store.

### Sharing-style recording overlay and audible countdown

The overlay reuses `:core:designsystem` bundled Archivo ExtraBold / Inter Regular,
the white horizontal app logo, and the sharing-image ink/signal visual language.
No remote fonts, assets, audio files or new external dependencies are used.
Dark rounded panels keep white text readable over arbitrary camera footage.
Identity is at the top, a tabular-digit hero timer is separate, and the logo is
centered at the bottom. Text is bounded/ellipsized (full identity/workout remain
in metadata). Geometry uses logical 720-wide crop-relative coordinates with
28-unit edge clearance, including landscape, rather than screen density or
user font scaling. Preview and encoder use the identical renderer and transform.

Choose upper/lower left/right before **continuous recording** starts. Controls
are disabled until finalization completes; the recorder rejects changing position
while busy. `CompetitionAttempt.timerPosition` is appended with a `TOP_LEFT`
default for source/serialized compatibility. It is frozen at attempt creation,
preserved through finalization/recovery/linking, and the journal rejects edits.
Older/unknown serialized positions safely decode as `TOP_LEFT`.

The ten-second countdown remains enabled by default and starts only when
**Start workout timer** is pressed, not when capture begins. Digits show
10…1, then elapsed/remaining workout time. Android `ToneGenerator` plays one
short beat per second and a distinct longer start tone using `STREAM_MUSIC`.
Audio samples the same `FrameClock` monotonic deadline as burned frames; it
never decrements a separate UI counter or delays the workout waiting for a cue.
Late callbacks skip missed beats rather than replaying them in a burst.
Disabling countdown starts immediately with the start tone.
Finish/stop/background/disposal/finalization remove callbacks and release tones.

Cues respect media volume/routing and system settings; no volume, DND or audio
focus override is attempted. The preflight explanation covers muted devices,
Bluetooth/headphones and silent-video implications. Speaker cues still play
when silent capture was explicitly selected, but that file has no audio track.
With microphone capture, speaker tones may be picked up acoustically; **no
synthetic track is mixed into the MP4**. Failed tone initialization/playback is
reported without compromising the continuous video or its clock.
Playback failure cancels pending cue callbacks rather than repeatedly retrying.
Tone stop/release failures are contained during cleanup so they cannot prevent
recorder stop/finalization, and release is still attempted if stopping fails.

### Existing capture guarantees

* Back camera only. Exact supported FHD (1080p) or HD (720p) selected before start;
  HD is prominently disclosed, and quality can be selected only while idle.
  Unsupported configurations fail, with no automatic resolution fallback.
* `OverlayEffect(CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE, 0, …)`
  belongs to the bound `UseCaseGroup`, not a Compose overlay. Athlete, category,
  workout title and timer are drawn into the actual pipeline for **both preview
  and encoded video**. Crop/rotation are inverted for upright text. The preview
  uses FIT_CENTER and both use cases share a 16:9 (portrait 9:16) CameraX ViewPort.
  This common crop prevents a video encoder crop from clipping text that was
  visible in the preview; no misleading UI-only text is used.
* Queue depth zero renders each frame immediately. The first camera frame maps
  its arbitrary monotonic timestamp to `elapsedRealtimeNanos`. Subsequent
  **frame timestamp deltas** drive rendered time; wall-clock changes and delayed
  UI/status callbacks cannot accelerate it. Start/countdown/finish commands are
  sampled on this same mapped timebase. Initial calibration includes that first
  frame's delivery latency: this is **not a certified clock** or a claim of
  zero-latency synchronization. UI status is approximate and refreshed at 500 ms.
* Record start, optional 10-second workout countdown/start, workout finish and
  record stop are separate actions. Finishing the workout freezes the timer but
  keeps the original continuous recording running. No restart/pause in an attempt.
* Orientation is requested locked and the Activity kept awake from capture
  preparation through finalization; prior orientation/awake settings are restored.
  Android multi-window/large-screen orientation policies may override a request.
* Output has a hard CameraX 60-minute duration limit. A 512 MiB reserve is checked
  before recording and every 500 ms; CameraX also handles storage exhaustion.
  The reserve is **not** a guarantee that an entire hour fits. Error/limit stops
  are marked interrupted; only validated playable files are published.
* Durable SQLite journal writes PREPARING **before** creating an app-owned MP4
  MediaStore row with `IS_PENDING=1`. CameraX writes a file descriptor to that row.
  After Finalize, media metadata is validated (including an audio track when
  requested), then `IS_PENDING=0` is published, then the terminal journal is saved.
  Timer/video progress is checkpointed every five seconds (crash progress is
  approximate, never an inferred final score). No backup/export of the journal
  is implemented; MediaStore videos remain user-visible after publication.
* `ON_STOP`, screen disposal/back, camera errors and microphone interruptions
  stop capture. Valid partial finalized clips are retained as INTERRUPTED.
  Invalid/unfinalized output is deleted with an explicit ERROR record. Returning
  never resumes or stitches a capture.
* On re-entry, recovery removes pending unfinalized files (including the
  insert-before-URI-journal crash window), marking attempts INTERRUPTED. A file
  already published just before a crash is retained with an interruption warning.
  A process-local lease prevents recovery from deleting in-flight output and
  rejects competing recorder starts. Recovery failures block recording visibly.
* Saved files are played from the **published URI** with native playback controls.
  Share uses ACTION_SEND, a temporary read URI grant and ClipData only after an
  explicit review checkbox. Missing/deleted media and playback/share errors are
  surfaced; metadata is not silently discarded. The athlete must actually verify
  framing, overlay, complete duration and original audio before submission.

API contract checked against the AndroidX `OverlayEffect` and `Frame` references:
https://developer.android.com/reference/androidx/camera/effects/OverlayEffect
https://developer.android.com/reference/androidx/camera/effects/Frame
The pinned 1.4.2 artifact is also compiled by this module; VIDEO_CAPTURE targets
are used explicitly (not the preview-only OverlayEffect configuration).

## Verification

From repository root, PowerShell:

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-17.0.20.101-hotspot'
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
.\apps\android\gradlew.bat -p apps\android :feature:competition:assembleDebug :feature:competition:testDebugUnitTest :feature:competition:compileDebugAndroidTestKotlin :feature:competition:lintDebug :feature:competition:ktlintCheck --console=plain --quiet
```

Historical result before the overlay/audio update: this command passed, including **20 JVM tests**,
instrumentation-test compilation, Android lint and ktlint. Lint reports
non-blocking newer-dependency/KTX suggestions; CameraX intentionally stays at the
coordinator-selected 1.4.2. No extra direct Guava dependency was necessary for this
module's resolved camera-view graph.

JVM tests cover camera/host timebase alignment, delayed/out-of-order frame delivery,
countdown/finish, an hour of **simulated** frame deltas, duration bounds, timer
formatting, all crop/rotation transforms, state transitions, recorder lease,
and JSON snapshot/timing/result serialization.
New JVM cases additionally cover all four placements in portrait/landscape,
safe-area/identity/logo separation, serialized position defaults, countdown
rounding, ten beats plus one start cue, delayed callbacks and cancellation.
The new persistence case rejects rewriting frozen placement.
**The overlay/audio update has not run Gradle or emulator validation in its
implementation session; the coordinator owns these commands.** Editor diagnostics
and static XML/whitespace checks do not replace compilation/device verification.

Device persistence tests are under `src/androidTest`; with a connected
Android 10+ device run `:feature:competition:connectedDebugAndroidTest`. They
exercise real SQLite reopening/result linking, pending privacy/deletion,
crash-window recovery, publish-before-journal recovery, metadata-only deletion
retaining valid media, and rejection of deletion during recording.

**Historical emulator result before the overlay/audio update (2026-10-23):
all 10 instrumentation tests passed on
emulator-5556 / Android 15 API 35**, including two real short CameraX recordings
using its emulated rear camera. The updated encoded-video tests now decode a
countdown frame at 1.5s and running frames at 11.5/13.5s for the default 10-second
countdown / bottom-right placement; the lifecycle clip uses immediate start and
1.5/3.5s running frames / top-left placement. They compare Archivo/Inter identity,
category/workout, the footer logo and advancing timer against independent masks,
and assert placement locking and saved position/countdown metadata, counting both
matching and unexpected white pixels. They also assert exact selected 1080p/
720p encoded dimensions, the video/audio tracks, and saved/interrupted callback
metadata. The lifecycle test actually moves the Activity to CREATED, asserting
automatic stop and `APP_BACKGROUNDED` interruption. These tests caught/fixed the
common-viewport crop and MediaStore pending-collection query issues. Valid tiny
H.264 persistence fixtures avoid MediaStore deleting empty fake published files.

The debug-only `CompetitionCameraTestActivity` is declared only in the module's
debug manifest; no test host is present in release builds.

Executed from repository root with JDK17, ANDROID_HOME and
`$env:ANDROID_SERIAL='emulator-5556'`:

```powershell
.\apps\android\gradlew.bat -p apps\android :feature:competition:connectedDebugAndroidTest '-Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true' --console=plain --quiet
```

The leave-installed flag retains test evidence under the test APK's external
files directory, `competition-test-evidence`: early/later decoded-frame PNGs,
independent expected-mask PNGs, and verification summaries. The test deletes
published test recordings and their journal records after verification. Audio
track presence proves muxing, **not** real microphone audibility on physical
hardware. No physical camera/device test has been done.

Before production acceptance, a physical rear-camera device test is required:
1080p/720p files and actual encoded resolution; all rotations/cropped framing;
burned text in shared MP4 (not only preview); audio present/audible including
privacy toggles and calls; countdown/finish/stop separation;
Back during countdown (no residual beeps), muted media volume, speaker/headphone/
Bluetooth routing, ten audible ticks and a distinct start cue, silent-video
capture without an audio track, all four preflight placements and lock state;
screen off, Home,
Back and process death; full/storage-pressure behavior; recovery windows;
playback/share permissions; English/Spanish UI and a real uninterrupted 60-minute
capture for A/V sync, clock latency/drift, heat, battery and encoder stability.
**No physical 60-minute recording, optical timer accuracy, thermal stability or
competition-organizer acceptance has been verified.**
