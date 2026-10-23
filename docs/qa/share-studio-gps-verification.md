# Share Studio / GPS verification and remaining gates

Role: Test Automation & QA Engineer / Android Lead

Status: implemented local candidate; full sprint acceptance is NOT signed off.
The follow-up snapshot-label / gear-configuration request passes its focused
device tests on API26 and API35.

## Verified build and focused checks

| Check | Evidence / result |
| --- | --- |
| Debug application and instrumentation APKs | Built successfully |
| Optimized release APK | Built successfully; unsigned, not a distribution approval |
| Android lint, root detekt, available ktlint checks | Passed |
| Domain JVM tests | 55 passed |
| GPS analysis JVM tests | 7 passed |
| Share JVM tests | 23 passed |
| Room/schema migration instrumentation | 24 passed on API26 and 24 on API35 |
| Fused replay / interrupted-control instrumentation | 2 passed on each API26 and API35 |
| Share renderer / actual media export instrumentation | 8 passed on each API26 and API35 |
| Ordered deny / approximate-only native permissions | 2 passed on clean API35 data |
| Snapshot-sharing follow-up | 2 passed on each API26 and API35 |

The exact follow-up tests are
`snapshotOptionsStayBehindGearAndKeepTheSelectedFormat` and
`exportUsesReadablePngAndNativeChooserWithTemporaryReadGrant`.
They verify collapsed settings, the gear action, visible photo/video choices,
changed and retained aspect ratio, user-facing snapshot wording, full preview
aspect ratio, an actual service-produced image and a readable content URI with
temporary permission in the native chooser.

The media tests verify real decoded H.264 output across all four ratios,
actual 30 fps cadence, clipping, silence when muted, retained playable AAC,
display rotation/bounded thumbnails, crop transforms and cancellation cleanup.
Rendering checks cover all six layouts/four ratios in EN/ES, both overlay
colours, alpha and contrast. These are not approved screenshot-golden tests.

API26 software GLES2 initially failed Media3 EGL configuration. Re-running on
the disposable host-GPU GLES3 overlay passed all eight tests. This does not
establish compatibility with every physical GPU or export-performance targets.

## GPS integration evidence and limits

The app scenario passed on both emulators with a three-point synthetic GPX,
locked-screen recording, forced deep Doze, exact synthetic-distance assertions,
touch lock, manual pause, interrupted-service recovery without gap bridging,
notification-triggered confirmation and durable typed-result linkage.
The locked/Doze interval is short; it is not the required 20-minute field run.
Interrupted-service recovery is not an actual OS process-kill/OEM test.

The independent summary test passed metadata editing while preserving recorded
facts and producing no synthetic workout result. It compares exported private
snapshot pixels with the shared route renderer. With the opt-in OpenStreetMap
basemap enabled, the same frozen tiles appear in summary, snapshot and Studio.

Moving splits now use one domain implementation over accepted cumulative
distance/moving counters. Ascent uses the same full-recorded policy in Summary
and Studio. Privacy trimming changes geometry, not these totals.

Real Fused replay now uses a visible test Activity and actual elapsed timestamps
with a real 20-second provider gap. Earlier future-dated virtual samples were
not delivered consistently on API35 and are not counted as a passed run.

## Fixed defects discovered during integration

- Media3's redundant one-texture frame dropper exhausted the compositor pool.
- Android15 media-processing foreground promotion was masked to NONE by the
  installed compatibility helper; API35 now uses the framework overload.
- Constrained story previews clipped the title/footer; the shared image/video
  frame now fits the entire ratio inside the bounded viewport.
- GPS notification timing raced the test and deferred visible controls;
  notifications use immediate foreground behaviour and the assertion waits
  for actual notification publication.
- ActivityScenario teardown lost its original intent after a real deep link;
  tests restore that original intent without changing production routing.
- Account tests now wait for the IME to hide before tapping Save, matching the
  synchronization already used by the other input-heavy UI tests.

## Broader regression and screenshot status

A complete 19-test app regression passed on API26 before the follow-up gear UI.
The new sharing/export tests subsequently passed on both APIs. Individual GPS,
summary, permission, account and existing library flows have passing runs.

Do NOT report the entire latest app suite as green: broader runs encountered
multithreaded `SnapshotStateObserver` failures in instrumentation and native-focus
timeouts in the capture sweep. The capture test remains enabled; failures are
not converted into success. Some clean Studio/options and summary captures exist,
but the complete current light/dark / EN/ES set is not approved.

## Open acceptance / release gates

- Investigate the broader Compose instrumentation and capture failures; complete
  approved Roborazzi/Paparazzi goldens for applicable fixtures/layouts/ratios.
- Exercise grant/permanent denial, the exact poor-accuracy 30-second Start anyway
  branch, all four requested GPX fixture families and actual OS process death.
- Complete the full API/device-size/locale matrix, including API29/30/31/33/34
  and the latest supported platform; these runs cover API26 and API35 only.
- Opt-in OpenStreetMap basemap (off by default, with disclosure and
  attribution). Run `RouteBasemapMathTest` (JVM) and `RouteBasemapRendererTest`
  (fake provider: freeze, offline render, explicit failure, deletion on
  disable). Then manually: enable the switch online, check tiles plus
  attribution in the summary, the snapshot and the Studio Route PNG/video.
  Enable airplane mode and confirm the frozen tiles still share, a new activity
  shows an explicit "Map unavailable" with route-only fallback, and disabling
  removes the tiles.
- 2026-10-23, API35 emulator-5572: `RouteBasemapRendererTest` 5/5 passed with
  a fake provider and no network: freeze, fresh cache hit with no request,
  frozen-only Route card render, explicit failure keeping frozen tiles, offline
  first capture error, and disable deletes the cache and frozen tiles.
  `RouteBasemapLiveOsmTest` 1/1 passed against live OpenStreetMap after the
  emulator network was restored. It downloaded the planned tiles (at most 30),
  froze them, rendered the share card from frozen tiles with a throwing
  no-network fetcher, and disable removed both directories. The total was
  6/6 with exit code 0.
  An earlier run with no emulator network failed only on the live test, with
  the explicit "Network unavailable (UnknownHostException)" status. The manual
  summary, snapshot and Studio PNG/video visual checks remain to be done.
- Perform Pixel/Samsung/Xiaomi measured-distance, 20-minute locked gap,
  airplane-mode, pause and 60-minute battery protocols. No outdoor accuracy,
  OEM reliability, battery or mid-range export-time sign-off exists.
- Finish Play Console declarations/demo, Data safety/privacy review, hosted CI,
  reviewed workstream PRs and explicit QA approval.

The earlier dirty dashboard baseline was preserved. No commits, pushes, PRs or
release submissions are implied by this report.

## Follow-up: simplified live GPS and snapshot settings

Role: Android Lead / UI/UX Engineer / Test Automation & QA Engineer

The requested UX follow-up removes the separate GPS enable switch from
GPS-enabled activities: Track live includes its GPS icon. Stop requires an
Are you sure? confirmation, leaves the recorder unchanged on cancel, and
returns to the idle live screen after the confirmed durable finish. Summary
viewing and manual workout logging remain separate optional actions.
Non-GPS workouts retain their manual logging flow without a GPS Stop action.
Secondary GPS actions and detailed snapshot adjustments use progressive
disclosure instead of filling the primary screen.

Focused validation must cover:

- GPS-marked Track live without a preceding enable switch.
- Stop from both the screen and notification; cancel preserves ACTIVE,
  confirm stops the service, persists FINISHED and creates no synthetic result.
- Existing lock, manual pause, interrupted resume, private summary and optional
  result linkage remain available.
- Basic snapshot configuration is compact, advanced controls are hidden by
  default, changed size is retained, and a real snapshot remains shareable.

These follow-up checks do not replace the open physical/release gates above.

Follow-up result:

- Debug and optimized unsigned release builds passed, as did Android app lint,
  root detekt and ktlint for GPS/share/workouts.
- Domain/GPS/share JVM suites remain green (55 / 7 / 23 tests).
- The six targeted app scenarios have passing results on each API26 and API35:
  custom GPS persistence/icon, non-GPS manual logging, locked/Doze GPS with the
  new Stop/Cancel behaviour, private summary facts/snapshot, compact snapshot
  options and real snapshot sharing.
- The two clean-state native denial/approximate-location tests passed on API35.
- The GPS Stop test additionally injected and persisted a location while the
  confirmation dialog was open, verified unchanged manual-pause accounting on
  cancel, and verified no synthetic result or forced summary after Stop.
- The compact settings test verifies Size / Solid / Photo / Video, preserved
  ratio selection, an explicit media picker action and advanced controls hidden
  until requested. Ineffective crop sliders remain hidden until media is loaded.
- The first GPS runs reached the service before Room's observed UI had rendered
  Stop; the test now waits for the actual Stop affordance before interacting.
  The focused rerun passed on both platforms; this was UI-test synchronization,
  not a relaxed recording or persistence assertion.
- Clean GPS entry/live/confirmation captures were collected on both platforms.
  No complete new golden-image matrix or physical-device sign-off is implied.

Live OpenStreetMap check (bounded, opt-in, needs device network): `.\gradlew.bat :feature:share:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=dev.trainingplus.feature.share.RouteBasemapLiveOsmTest -Pandroid.testInstrumentationRunnerArguments.liveOsm=true`. Without `liveOsm=true` the test is skipped.
