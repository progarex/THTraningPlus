---
name: biomechanics-mediapipe-kotlin
description: "Build and validate 100% offline Android exercise-video analysis in Kotlin using MediaPipe PoseLandmarker VIDEO and LIVE_STREAM. Use for pose/postura, joint angles/angulos, coordinate smoothing, calibrated linear velocity (m/s), mechanical power (Watts), CameraX ImageAnalysis, MediaMetadataRetriever frame extraction, Coroutines/Flow backpressure, lifecycle and Jetpack Compose Canvas overlays."
metadata:
  origin: "Project-authored; not an official Google, MediaPipe or JetBrains skill"
---

# Offline biomechanics with MediaPipe and Kotlin

## Scope and implementation workflow

1. Inspect the existing Android module, dependency versions, permissions,
   lifecycle owners and tests. Reuse its architecture, error reporting and
   localization. Do not migrate the app, add backend/KMP components or upgrade
   libraries just to follow an upstream example.
2. Separate acquisition/decoding, one serialized landmarker owner, temporal
   processing, metric estimation and UI snapshots. Preserve frame timestamps
   and coordinate-transform metadata across every stage.
3. Implement angles and quality handling first; unlock physical velocity and
   power only after defining calibration, reference frame and force model.
4. Validate with synthetic trajectories, recorded local videos and target
   devices. Report estimates and uncertainty, not medical diagnoses, injury
   predictions or laboratory-grade accuracy.

Use the installed `camerax`, `android-permissions-security` and
`jetpack-compose-performance` skills only for their relevant workflows.
MediaPipe Tasks requires `ImageAnalysis.Analyzer`; **do not apply** the generic
`camerax` preference for `MlKitAnalyzer` here. PoseLandmarker is not an ML Kit
`Detector`. Do not introduce ML Kit, wearables, casting, ads or push services.

## Offline assets and API contract

- Use this repository's pinned, audited `com.trainingplus.mediapipe:tasks-vision`
  SDK built from one upstream revision with the official dummy statistics
  logger. Do not replace it with published Google Maven artifacts that enable
  remote logging, mix Java/JNI revisions, or use dynamic versions. Preserve
  artifact-hash, runtime-closure, model-license and distribution gates.
- Preserve the analysis consumer rules (`apps/android/feature/analysis/consumer-rules.pro`, removed with the video-analysis feature):
  Flogger needs its two caller-lookup stack frames; protobuf lite and JNI need
  the specified field/member names and native callback/exception contracts.
  Test inference and cleanup in the actual optimized APK, not just compilation.
  Do not disable R8, keep the entire SDK, or add test-only keeps to claim success.
- Bundle the chosen `.task` model in the APK's assets. Use
  `BaseOptions.builder().setModelAssetPath("models/pose_landmarker_heavy.task").build()`
  (or the explicitly selected Full/Lite asset). Heavy is the product default for
  new VIDEO and LIVE_STREAM analyses; preserve existing model selections.
  Record its version, checksum,
  license and measured device performance. A missing/corrupt model is an
  explicit startup error, not a runtime download or silent fallback.
- The bundled Heavy weights have model-specific Apache-2.0 provenance and no
  per-inference fee. Keep the license/attributions in the app. Explain its higher
  memory and latency cost without guaranteeing higher accuracy or real-time FPS;
  model choice does not replace bar calibration or change RM mathematics.
- Set `androidResources.noCompress += "task"` in the application module as well
  as the analysis library, and verify the final APK entries are uncompressed.
  A library-only declaration does not guarantee application packaging.
- The analysis path must run without network, login, remote inference or
  telemetry uploads. Development-time documentation/dependency retrieval is
  separate from runtime offline operation. Do not remove unrelated existing
  app features as part of this workflow.
- Configure `PoseLandmarker.PoseLandmarkerOptions.builder()` with base options,
  `setNumPoses(1)` for a single-athlete workflow, and explicit
  `setRunningMode(RunningMode.VIDEO)` or
  `setRunningMode(RunningMode.LIVE_STREAM)`.
- Configure detection, presence and tracking confidence intentionally (the
  documented defaults are 0.5). These task thresholds do not replace per-joint
  quality checks. Disable segmentation masks unless the UI needs them.
- `VIDEO`: call `detectForVideo(mpImage, timestampMs)` synchronously **off Main**,
  in presentation order; every submitted frame is processed.
- `LIVE_STREAM`: register `setResultListener { result, input -> ... }` and
  `setErrorListener { error -> ... }` before creation; call
  `detectAsync(mpImage, timestampMs)`. It returns immediately and can ignore
  frames while busy. Do not assume one callback per submitted frame.
- Read Kotlin/Java outputs through `result.landmarks()`,
  `result.worldLandmarks()` and `result.timestampMs()`, not web SDK property
  names. Match results to capture metadata using timestamps and session IDs.
- Create/use/close each landmarker with a single owner. GPU work must stay on
  its owning thread/context: a dedicated single-thread executor/dispatcher,
  not merely `Dispatchers.Default.limitedParallelism(1)`, which can change
  threads. Serialize stateful filters and callback processing as well.
- Never use concurrent inference calls on one instance or mix running modes.
  Recreate the session on source/mode change or backward seek; clear tracking,
  timestamps, calibration-dependent state and filter history as appropriate.

## Acquisition, timestamps and resource ownership

### Imported video: VIDEO

- Use `PickVisualMedia` with `VideoOnly` or a suitable Storage Access Framework
  contract. No camera or broad library permission is needed for a user-selected
  video. Maintain URI read access for deferred jobs; persist a grant only when
  supported, or explicitly copy to app-private storage with storage checks.
  A picker can expose cloud-backed media: require an accessible local copy for
  offline processing and report unavailable content instead of downloading it.
- Use `MediaMetadataRetriever` off Main for metadata, previews or explicitly
  approximate sampling. `getFrameAtTime(timeUs, OPTION_CLOSEST)` takes
  **microseconds**, not milliseconds; the returned bitmap may be a nearby or
  repeated frame. `OPTION_CLOSEST_SYNC` samples keyframes, not every frame.
  The requested time is not proof of the returned frame's presentation time.
- For exhaustive frame-by-frame analysis or defensible kinematics, use
  `MediaExtractor` + `MediaCodec` to decode sequentially and retain each output
  frame's `BufferInfo.presentationTimeUs`. Do not derive VFR timestamps from
  `frameIndex / nominalFps`, or infer velocity from approximate retriever
  timestamps. Retriever-only output must label timing as approximate and
  withhold timing-sensitive metrics when actual timing is not known.
- Use actual source presentation times, not wall-clock inference completion.
  Rebase to a session origin and convert to milliseconds for MediaPipe.
  Timestamps passed to one landmarker must be strictly increasing. Detect
  duplicates/out-of-order PTS and sub-millisecond conversion collisions;
  report unsupported timing or an explicit sampling policy, never fabricate
  time with `previous + 1`. Retain original high-resolution PTS for derivatives.
- Handle VFR, rotation metadata, aspect ratio, decoder failures, corrupt media,
  memory limits and cancellation. Stream frames through bounded buffers; do
  not load a whole video into a list of bitmaps.

### Camera: LIVE_STREAM

- Request `CAMERA` at the point of use; handle denial/revocation explicitly.
  Do not request `RECORD_AUDIO` for pose analysis. Never infer permanent denial
  solely from a false rationale flag before any permission request.
- Bind preview and analysis to the intended lifecycle owner using
  `bindToLifecycle`. Use `ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST` for live
  low-latency analysis, a background executor, and bounded pending work.
- Derive timestamps from `imageProxy.imageInfo.timestamp` (nanoseconds) with
  one monotonic session origin, converting to milliseconds for Tasks. Retain
  capture nanoseconds for metric timing. Never mix sensor time, uptime and
  wall time, or calculate velocity from callback arrival intervals.
- Convert/copy into a supported owned RGB bitmap/`MPImage`; account for row
  stride, pixel stride and rotation. Do not reinterpret YUV bytes as RGB.
  Apply rotation once, either in conversion or supported processing options.
- Close every `ImageProxy` in `finally` after copying/consuming its pixels;
  do not close the wrapped `Media.Image` independently. Never hand a buffer
  still owned by CameraX to asynchronous work after closing its proxy.
- Define and verify `MPImage`/bitmap ownership against the pinned SDK: release
  the caller's resources when the API no longer needs them, never recycle or
  overwrite pixels in flight. Do not retain one image per expected callback:
  dropped LIVE_STREAM inputs may never produce callbacks. Bound metadata
  bookkeeping and clean up rejected inputs, errors and cancellation.
- On stop, clear/unbind analysis, stop new submissions, invalidate late
  callbacks by session ID, and close landmarker/executor resources on the
  owning thread. Test restart and background/foreground transitions.

## Coroutines, Flow and background execution

- Inject dispatchers/executors. Use I/O dispatching for blocking file access
  and decoding; move CPU geometry/filtering off Main. `suspend` alone does not
  move blocking work to a background thread.
- Use structured concurrency, `viewModelScope`/an explicitly owned job, and
  cooperative cancellation (`ensureActive` between blocking native calls).
  Never use `GlobalScope`, block Main with `runBlocking`, or swallow
  `CancellationException` in generic error handling.
- In VIDEO, preserve ordering and all intended frames through bounded
  channels/Flow buffers with suspending backpressure. Never use `conflate`,
  `collectLatest` or `DROP_OLDEST` on the measurement/persistence pipeline.
- In LIVE_STREAM, bounded latest-frame dropping is intentional. Record source
  and result timestamps, gaps, and observed rates; reset derivative/filter
  history after unacceptable gaps. No unbounded launch-per-frame jobs.
- Adapt callbacks with `callbackFlow` only with explicit `trySend` failure
  handling and `awaitClose` cleanup. Materialize errors as the project's typed
  failure state. An empty detection is `NoPose`, not a successful zero metric.
- Publish immutable UI snapshots through `StateFlow`; it may conflate UI
  updates but must not be the sole archive of measurement samples. Do metric
  calculation/persistence before UI throttling. Collect once at the screen
  boundary with `collectAsStateWithLifecycle()`.
- Work off Main is not guaranteed execution after process death.
  `viewModelScope` survives configuration changes, not process termination.
  For durable imported-video jobs use an appropriate WorkManager
  `CoroutineWorker` with checkpointed progress, durable URI access and no
  network constraint. Reconstruct temporal warm-up when resuming.
  Long-running foreground work may require a local foreground notification
  and OS-specific limits; this is not a push-notification feature. Do not
  promise unlimited background execution or unrestricted background camera.

## Coordinate spaces and measurement validity

- `landmarks()` contains 33 image-normalized landmarks. For a 2D angle use
  `(x * imageWidth, y * imageHeight)` in the same oriented image plane:
  normalized x/y have different scales on non-square images. Normalized z
  is not a measured depth in meters. Never mix pixel and world coordinates.
- `worldLandmarks()` contains **estimated** 3D meters with the midpoint of the
  hips as origin. The origin follows the athlete; these are not a fixed
  laboratory reference frame or a measured trajectory of the pelvis.
  Differentiation gives origin-relative motion, not absolute body/bar speed.
- Joint angles can use differences of world landmarks, with monocular
  uncertainty. To claim ground-referenced m/s require a validated fixed
  metric frame: e.g. a stationary, calibrated camera and a known length in
  the same motion plane, with lens/perspective correction and a planar-motion
  assumption. General 3D absolute motion requires additional validated
  reconstruction/sensing; a single scale factor is insufficient.
- Do not assume camera vertical equals gravity. Calibrate world orientation,
  axis sign and metric scale; invalidate when the camera, zoom, crop, lens,
  resolution or calibration setup changes. Display 2D projected metrics as
  projected, not true 3D measurements.
- PoseLandmarker does not track a barbell or measure forces. A wrist is not a
  bar trajectory; a hip midpoint is not whole-body center of mass. Track the
  actual load separately or use a clearly declared, validated proxy/model.
- Preserve raw and filtered samples plus timestamps, quality, model/filter
  versions and calibration provenance. Never equate unknown with zero.
  Use an explicit unavailable/invalid result with a reason (e.g. `NoPose`,
  `LowConfidence`, `Uncalibrated`, `InvalidTiming`, `MissingMass`).

## Joint angles and posture

For joints A-B-C, the vertex is B. Use one coordinate frame and `Double` math:

```text
u = A - B
v = C - B
thetaRad = atan2(norm(cross(u, v)), dot(u, v))
thetaDeg = thetaRad * 180 / PI
```

Alternatively use `acos(clamp(dot(u,v)/(norm(u)*norm(v)), -1, 1))`.
Reject non-finite coordinates and zero/near-zero segments before evaluation;
the epsilon must match the coordinate units. For 2D, use the absolute scalar
cross product. This is an unsigned interior angle in [0, 180], not a signed
anatomical rotation or full 3D joint orientation.

| Joint | Left A-B-C | Right A-B-C |
| --- | --- | --- |
| Elbow | shoulder 11, elbow 13, wrist 15 | shoulder 12, elbow 14, wrist 16 |
| Knee | hip 23, knee 25, ankle 27 | hip 24, knee 26, ankle 28 |
| Hip | shoulder 11, hip 23, knee 25 | shoulder 12, hip 24, knee 26 |

For a knee/elbow convention where straight is zero flexion, explicitly report
`flexionDeg = 180 - thetaDeg`. The three-point hip angle is a trunk/thigh proxy,
not clinical hip flexion without pelvis axes. Trunk inclination requires a
calibrated vertical. Never turn arbitrary angle thresholds into injury claims.
Check each contributing landmark's visibility/presence; optional or missing
scores are not automatically perfect confidence. Configure and validate quality
thresholds on representative recordings and maintain athlete identity.

## Time-aware coordinate smoothing

Filter positions in their measurement frame **before** differentiation, with
separate history per landmark, coordinate space and athlete. Store raw samples.
A filter reduces jitter but introduces lag and can attenuate peak power.

Start with a causal low-pass filter using actual `dt` in seconds:

```text
tau = 1 / (2 * PI * cutoffHz)
alpha = dt / (tau + dt)
filtered = alpha * raw + (1 - alpha) * previousFiltered
```

Initialize at the first valid sample; require `dt > 0` and `cutoffHz > 0`.
Do not initialize from the zero vector or use a fixed per-frame alpha on VFR.

For adaptive latency, use a documented One Euro filter:

```text
dRaw = (raw - previousRaw) / dt
dFiltered = lowPass(dRaw, derivativeCutoffHz, dt)
cutoffHz = minCutoffHz + beta * norm(dFiltered)
filtered = lowPass(raw, cutoffHz, dt)
```

Use one shared adaptive cutoff per 3D landmark or document per-axis behavior.
Require positive cutoffs and `beta >= 0`; beta depends on coordinate units.
Record parameters and validate noise versus lag rather than asserting universal
fitness defaults. Low-confidence samples do not update valid history.
After loss, identity change, timestamp discontinuity or a gap beyond the chosen
validated limit, reset and warm up; do not bridge a gap with zero coordinates,
repeat stale samples as new measurements or compute derivatives across it.
Offline centered Savitzky-Golay filtering is optional; standard coefficients
assume uniform sampling. Resample valid intervals explicitly or fit using
actual timestamps, handle boundaries and disclose look-ahead/latency.

## Linear velocity, acceleration and power

Compute only in a declared reference frame with calibrated positions `p` in m:

```text
dt = (timestampUs[i] - timestampUs[i-1]) * 1e-6
vInterval = (p[i] - p[i-1]) / dt          # m/s, assigned to interval midpoint
speed = norm(vInterval)                 # non-negative magnitude
vAxis = dot(vInterval, unitAxis)         # signed component
```

Use a causal estimate for live reporting and disclose its delay. For offline
centered derivatives/acceleration prefer local polynomial fits in actual
timestamps; `(p[i+1]-p[i-1])/(t[i+1]-t[i-1])` is not generally the derivative
at `t[i]` for unequal time steps. If differentiating interval velocities, use
their midpoint time difference. Align force and velocity to the **same time**
before multiplying. Never infer speed from FPS alone or smooth only the final
power spike. Do not report acceleration until history and quality are adequate.

Power is not provided by MediaPipe. Define the mechanical system and forces:

```text
P = dot(F, v)                           # N * m/s = Watts
```

For a calibrated point-mass load moving vertically, upward positive, assuming
only athlete-applied force and gravity (no support, friction or elastic force):

```text
g = 9.80665                             # m/s^2
F_applied = massKg * (aVertical + g)
P_applied = massKg * (aVertical + g) * vVertical
P_gravityApprox = massKg * g * vVertical # only when acceleration is negligible
```

For 3D translation under the same assumptions,
`F_applied = massKg * (a - gravityVector)` and `P_applied = dot(F_applied, v)`.
`massKg * dot(a, v)` is **net** translational power (kinetic-energy change),
not athlete-applied power including work against gravity.

- Require known, finite positive mass in kg and valid calibration, timing,
  acceleration/force assumptions and quality. If absent, report unavailable,
  not invented Watts or zero. Convert entered grams to kg explicitly.
- Body mass is not automatically lifted-load mass. A whole-body COM model
  needs segment masses/COM estimates and declared anthropometric assumptions;
  include the load in the chosen system consistently. Pose alone cannot
  measure joint torque/power, internal muscular work or metabolic expenditure.
- Preserve signed power: ascent/lifting is positive, controlled descent can
  be negative. Report positive-only/absolute power only as explicitly named
  alternative statistics. A static supported load has zero mechanical power,
  not zero effort or zero metabolic cost.
- Validate work using `W = integral(P dt)` and, for the model above,
  `W = delta(0.5 * m * speed^2) + m * g * deltaHeight`.
  Average power is work / elapsed time, not an unweighted frame mean for VFR.
  Report windows, sign conventions and filter settings with peak/mean values.

## Compose Canvas overlays

- Draw only precomputed snapshots; never decode, infer, filter or calculate
  physics in a composable body or draw lambda. Collect lifecycle-aware state;
  cache stable drawing resources and read rapidly changing state in Draw.
- Use normalized image landmarks for overlays, not world-meter coordinates.
  Keep the actual analysis-to-preview transform with each result: source
  dimensions, rotation, crop/viewport, scale mode, offsets and mirroring.
  Use CameraX transformation APIs where available for the selected preview.
- For an already oriented uncropped W x H image in a Vw x Vh viewport:
  `s = min(Vw/W, Vh/H)` for Fit or `max(...)` for centered Crop;
  `ox = (Vw-s*W)/2`, `oy = (Vh-s*H)/2`;
  `screen = (ox+s*x*W, oy+s*y*H)`. Account for any source crop/rotation first.
  Mirror once around the displayed image axis when preview is mirrored.
- Never swap anatomical left/right IDs merely because the preview is mirrored.
  Do metric calculation before display transforms. Test rotation, front/rear
  camera, letterboxing, crop and resize with known points.
- Associate overlays with the corresponding video timestamp. For live preview
  expose/cap result age and hide stale poses rather than imply exact sync.
  Show confidence/unavailable states and accessible text labels for metrics,
  with units and estimate/calibration status, not color alone.

## Required acceptance tests

1. Geometry: right angle = 90 degrees, straight = 180, straight knee flexion =
   0; translated/rotated/scaled nondegenerate inputs preserve the angle.
   Coincident joints, NaN and low confidence produce a reasoned invalid state.
2. Smoothing: constant input stays constant; jitter decreases; variable `dt`
   changes alpha; reset/gap handling creates no spurious velocity or power.
3. Kinematics: `p(t) = (2*t, 0, 0)` gives 2 m/s at irregular timestamps;
   constant position gives 0. Validate a quadratic trajectory for acceleration
   at correctly aligned times. Duplicate timestamps are rejected explicitly.
4. Physics: 10 kg rising at 0.5 m/s with zero acceleration gives 49.03325 W
   applied power; descent gives -49.03325 W; 1 m lift from rest to rest gives
   98.0665 J. Net power at constant speed is zero, not applied lifting power.
   Missing mass/scale/force assumptions produce unavailable values.
5. Pipeline: VIDEO accounts for every intended decoded frame in PTS order;
   LIVE_STREAM tolerates drops without leaks, unbounded queues or fictitious
   callbacks. Cancellation, model/decode errors and permission denial surface
   explicitly. UI conflation never removes persisted measurement samples.
6. UI/device: overlay alignment in both orientations/lenses and Fit/Crop,
   lifecycle restart and late callbacks, long-video memory bounds, measured
   latency/dropped frames/thermals. Test cold first launch and a local video
   plus camera in airplane mode with no cached model download.

## Primary references

- [MediaPipe Pose Landmarker: Android modes, outputs and models](https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker)
- [PoseLandmarker Java/Kotlin API](https://developers.google.com/edge/api/mediapipe/java/com/google/mediapipe/tasks/vision/poselandmarker/PoseLandmarker)
- [Official Android sample](https://github.com/google-ai-edge/mediapipe-samples/tree/main/examples/pose_landmarker/android)
- [CameraX ImageAnalysis and backpressure](https://developer.android.com/media/camera/camerax/analyze)
- [MediaMetadataRetriever timing and frame selection](https://developer.android.com/reference/android/media/MediaMetadataRetriever)
- [Android coroutine best practices](https://developer.android.com/kotlin/coroutines/coroutines-best-practices)
- [Kotlin Flow](https://kotlinlang.org/docs/coroutines-flow.html)
- [Compose Canvas and coordinate system](https://developer.android.com/develop/ui/compose/graphics/draw/overview)
- [One Euro filter, original authors](https://gery.casiez.net/1euro/)

The formulas, calibration gates and acceptance criteria above are project
engineering rules. They are not a claim that MediaPipe measures force, absolute
motion, clinical angles or validated biomechanical power.
