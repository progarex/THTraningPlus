# ADR 0011: Share Studio and recoverable GPS activities

Role: Android Lead / Architect

Status: accepted implementation plan; acceptance remains subject to QA.

## Baseline and delivery

The previous dashboard sprint is present as uncommitted changes, including
schema 7. Preserve it and all athlete data. Use an integration branch for this
working tree; do not manufacture feature PRs or commit the earlier sprint as
part of an unrelated slice. Workstream PR publication/review remains an explicit
release gate until the baseline can be separated.

## A: Share Studio

Keep `ShareResultAction` and the shared 13-type `ScoreFormatter`. Build immutable
card data, applicable-layout selection and four aspect ratios. Use the official
drawable logo and bundled Archivo/Inter fonts, never a recreated wordmark.
Render small previews and full-resolution exports from the same geometry.
Transparent overlays must preserve alpha. Solid/media layouts use brand colors;
Volt is reserved for actual PR badges.

Photo/video selection uses system pickers and delegated camera intents, not
broad storage or background camera permission. Keep URI grants and copy inputs
to private temporary storage when durable access is needed. Export uses Media3
Transformer, cancellation, a single 720p codec retry, explicit image fallback
and an observable service-owned job so leaving a composable cannot cancel or
orphan work. Gallery output is published only after a successful private export.
Remember layout/ratio/background kind transactionally per WOD/GPS kind.
Optional score animation and Instagram integration remain disabled.

Finished GPS activities may be shared independently of a manually scored WOD.
Expose an `ActivityShareAction(trackId, workoutName, spanish, pounds)` adapter to
the same Studio. It must use recorded GPS facts, not invent scores for unlogged
strength/metcon blocks or create fake PRs.

## B: GPS service and persistence

Introduce additive schema 8. Append backward-compatible fields for moving time,
pause/recovery, sport/title/notes and undoable discard. Preserve schema 7.
Use explicit ACTIVE, PAUSED, AUTO_PAUSED, FINISHED and DISCARDED states.
Persist the active ID in preferences DataStore; reconcile it against Room.
Room is authoritative: stale DataStore state must never create a duplicate.

Use Fused Location Provider, high accuracy, sport-aware intervals and a minimum
distance, while retaining monotonic timestamp, accuracy, gap and speed guards.
Persist accepted points immediately (a batch of one is within the ten-point /
fifteen-second limit). Keep moving/elapsed/pause accounting separate and do not
bridge a pause, interruption, reboot or provider gap. Auto-pause is opt-in per
sport, with a documented stationary threshold and its own persisted state.

The foreground service is user-started while the Activity is resumed, after
precise location permission. It is sticky for OS process recovery, not a claim
of survival after user force-stop/reboot or an OEM kill. Restored manual pauses
remain paused. Long pauses get a reminder and finish at the recorded pause
time after 24 hours. Notification actions cannot silently finish an activity.

Public service surface: `start(context,payload)`, `pause(context)`,
`resume(context)`, `finish(context)` (confirmed UI only), `discard(context)`,
`undoDiscard(context)`. `finish` is not exposed as a direct notification action.

## B: permission UI and summary

Order: in-app explanation, fine+coarse together, precise/denied/settings handling,
then a separate notification request. Notification denial is explained but does
not incorrectly deny an already-granted location permission. Resolve disabled
location through SettingsClient. Battery/OEM advice is nonblocking.

Warm-up is foreground-only, released on navigation/background. Permit Start
at <=20 m accuracy, or expose Start anyway after 30 seconds. Manual logging is
always available. Running controls pause first; finishing and discarding require
separate confirmations. Touch lock requires long-press to unlock.

After confirmed finish, show a reactive Activity Summary with separate moving
and elapsed metrics, splits/elevation/pace, metadata editing and Studio sharing.
Geographic basemap (amended): the summary map, the saved snapshot and the Studio
Route card draw the private route over OpenStreetMap standard raster tiles. They
all use one Web Mercator fit (`RouteViewport`), so geography and route pixels
match. The basemap is opt-in and off by default. A local switch shows a short
disclosure: only tiles around the privacy-trimmed route are requested, so
OpenStreetMap sees the viewed map area and the device IP address. The route
itself is never uploaded.

Requests follow the OSM tile usage policy:
- HTTPS with an identifiable `OpenTrainingPlus-Android/<version> (<package>)` User-Agent.
- At most two concurrent downloads and at most 30 tiles per route.
- No prefetch or bulk download.
- Cache-Control/Expires freshness with ETag/Last-Modified revalidation, a 7-day default, and a 40 MB LRU cache. Frozen captures have a separate 40 MB budget; the least recently captured activities are evicted first.

Captured tiles are frozen per activity in app files. Renderers, PNG/video export
and the snapshot read only these frozen files and never make network requests,
so sharing works fully offline. Network and HTTP failures are shown explicitly.
Saved or stale tiles stay visible; otherwise the view falls back to the route
only on a dark canvas with a scale bar. "© OpenStreetMap contributors" is drawn
wherever tile pixels appear. Turning the switch off deletes the cache and every
frozen basemap. MapLibre (whose style had no sources) is no longer used for this
view. Map/snapshot and Studio use the same privacy geometry, including endpoint
trim.

Measured kilometre splits are shared through `GpsSplits` in core/domain. They
interpolate accepted cumulative distance/moving counters, not noisy route
geometry or wall-clock time. Manual pauses do not reset the activity kilometre
index; unobserved boundaries are not interpolated across gaps. Legacy points
without those counters have no measured moving splits. Summary and Studio also
share the conservative full-recorded elevation policy.

Snapshots and Studio use the common `ShareCardRenderer.drawRoute` with the same
frozen tiles, not MapLibre MapSnapshotter. Geometry consistency is pixel-tested
between the snapshot helper and exported PNG. `RouteBasemapRendererTest`
captures tiles through a fake provider and proves the renders read them offline.

On API35, promote the media export service with the framework
`startForeground` overload and the mediaProcessing type. The installed Core
compatibility implementation masks that new type to NONE; real API35 service
testing exposed the resulting InvalidForegroundServiceTypeException.
Older systems retain the compatible dataSync promotion.

## Verification and external gates

QA writes the plan before code. Test state-machine transitions, restart,
distance filtering, migration, layout applicability/alpha/contrast, exports,
permissions and GPS replay. Validate debug and R8 release plus existing static
checks. Device captures are not a substitute for approved golden comparisons.
No claim of field accuracy, 20-minute locked reliability, battery performance,
mid-range video timing, Play Console approval or physical-device sign-off is
made without the corresponding measured run.
