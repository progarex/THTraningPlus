# Share Studio

Role: Graphics & Media Engineer

## Club result attribution

Only an explicitly logged, published club WOD gets `ClubProvenance`; canonical
workout IDs never imply club ownership. Club name, WOD ID/date, source workout
ID, club/WOD versions and logo reference are frozen with the workout, draft and
result. Studio projects the result's frozen provenance into the same renderer
used for preview, PNG and video overlays. Local-only workouts remain unbranded.

Logos are fetched using both build and user authorization, without redirects
or public caching. The response ETag must match the club version. Downloads
are limited to 100 KiB; validation checks WebP container/chunks, rejects
animation and bounds decoded dimensions to 1024x1024 before full decoding.
A club without a logo uses initials. An advertised logo that fails to download
or validate shows an explicit retry state and blocks WOD logging until resolved.
Stored-image corruption causes an explicit display/export failure, not an
unbranded export.

Authorized logo bytes are embedded as bounded base64 in the existing private
journal JSON payload, rather than storing a network URL or external file.
They therefore survive process death, offline use and remote club renames/logo
changes. Local JSON export includes the image snapshot. Deleting its owning
draft/result deletes that copy; deleting all local data deletes all journal
copies. No Room version change, destructive reset or separate image-file
garbage collector is required.

The Clubs tab is offered only after configured `/status` confirms
`status=ok` and `features.clubs=true`, independently of login. Last verified
availability is retained per endpoint/build key/client version through
temporary failures and process restarts; explicit `clubs=false` hides it.
Settings exposes status/retry even before the tab becomes available. The
directory and WOD endpoints still require online authentication; WOD feeds
report membership/access failures rather than claiming an empty feed.
Today's feed uses the favourite approved club; club details also offer a
paginated published feed with an explicit date range of at most 31 days.
Signed-in users request membership from the club detail (`POST /clubs/:id/membership-requests`
with a normalized handle and optional message), see server-confirmed pending, declined,
cooldown (with retry date), ended, approved or manager status from `/me` and
`/me/memberships`, and set/clear the favourite approved club with
`PUT /me/favourite-club` using the `/me` row version as `If-Match`. The WOD feed
is never requested until approval (or club management) is confirmed; any failed
membership reload clears that access instead of reusing stale approval. Club
owners approve or reject requests on the web.

## Entry points and privacy

`ShareResultAction(sessionId, workoutName, spanish = false, pounds = false)` and
`ActivityShareAction(trackId, workoutName, spanish = false, pounds = false)` open
the same Studio. The activity adapter requires a finished recorded track and
never constructs or persists a synthetic training result. Existing result cards
use the shared ScoreFormatter and real ScoreRules PRs. Movement prescriptions
are explicitly distinguished from recorded block scores.

Public blocking functions, to invoke on IO:

- `loadPrivateRoute(context, trackId): List<List<RoutePoint>>`
- `renderPrivateRouteSnapshot(context, trackId, width = 1080, height = 1080): Bitmap`

The snapshot caller owns bitmap recycling. The summary map, the snapshot and
Studio share one Web Mercator fit (`RouteViewport`). When the user opts in to the
OpenStreetMap basemap (`RouteBasemapStore.enabled`, off by default), the summary
calls `capture` on IO. That requests only the planned tiles around the
privacy-trimmed route, with an identifiable User-Agent, header-based caching and
a bounded count. It then freezes those tiles per activity. Renderers and exports
only call `frozen` (file reads) and draw "© OpenStreetMap contributors". They
never perform network requests. Disabling the basemap deletes the cache and all
frozen tiles. `RoutePoint`, `PrivacyZone`, `RoutePrivacy` and `RouteElevation`
are public. Geometry includes 200 m endpoint trimming, saved zones, crossing-zone
protection and segment/gap breaks. Exports reload current facts/privacy, and
refuse publication if privacy geometry changes while encoding.
Ascent and GPS splits use full recorded points; privacy changes map geometry,
not athletic totals. `RouteElevation.recordedGain(points: List<RoutePoint>)`
returns measured full-recorded ascent or null when altitude coverage is inadequate.

## Rendering and media

Six context-applicable layouts share a deterministic Canvas renderer with pure
Compose wrappers. Previews have a maximum edge of 360 px; export dimensions
are 1080x1920, 1080x1350, 1080x1080 and 1920x1080. Transparent overlays retain
ARGB alpha. Footer resources/fonts come from the official design-system assets.

Photo crops support zoom/pan gestures in crop mode and accessible sliders.
The gear opens a compact Size / Background panel: Designed, Photo, Video, and
Transparent for overlay layouts. Photo/video selection has one contextual picker;
More options reveals the matching camera, crop sliders/gestures, contrast and
text colour controls, or the designed backgrounds: the static procedural Contour mesh
(default), Velocity lines, Topographic pulse and Prism grid presets. These use the shared
core:designsystem BackdropRenderer in its expressive SHARE variant on a fixed dark Ink base,
with ring/route/fastest-split accents and PR badges taken from the selected app palette
(`BackdropColors.share(palette)`, carried in `Background.palette`), drawn in logical card
coordinates so preview, PNG and video match. Layer alpha is solved so white card text keeps
4.5:1 and the palette accent/highlight keep 3:1 over the mesh. Retired stored values migrate
explicitly (INK/CHALK->Contour mesh, SIGNAL/SIGNAL_GRADIENT->Velocity lines,
INK_GRADIENT->Contour mesh); unknown values fall back to Contour mesh. `BackgroundKind.INK`
remains only for compatibility and is never offered. The app-only None backdrop is not a card
option. Ratios remain supported and card text
sizes never follow the app text-size setting. Video trim and mute stay directly available when a
clip is selected. GPS privacy zones have their own explicit disclosure; endpoint
trimming and saved zones always apply without opening it. Routine privacy/local
file explanations appear only in secondary options. Main actions remain Create
snapshot (Create video for clips) and Share, without file-format terminology.
Per-channel extrema bound the entire photo, not just a sparse luminance sample.
The scrim solver enforces 4.5:1 for small text (therefore also 3:1 for scores).
Unknown video frames use worst-case black/white bounds. Turning the scrim off
explicitly removes that guarantee.

Picker and delegated camera inputs become private copies (512 MB maximum).
Videos must be 3–60 seconds; trims are 3–15 seconds, default first 10 seconds,
muted by default. No broad storage or camera permission is requested.

Media3 Transformer composites the card bitmap with BitmapOverlay/OverlayEffect.
A transparent 30 fps primary image sequence drives video-compositor timestamps:
Media3 ignores EditedMediaItem.setFrameRate on native video, so simply setting
that property would not correctly convert 24 fps or variable-rate sources.
The second sequence contains the cropped, clipped source. Output targets H.264,
7.5 Mbit/s (4 Mbit/s on retry), and AAC if original audio is retained.
One 720p retry is allowed for codec failures, then an explicit image fallback.
No animated score or Instagram shortcut is advertised.

The source has geometry effects only, not FrameDropEffect. In Media3 1.6.1,
DefaultFrameDroppingShaderProgram has a one-texture pool, while
DefaultVideoCompositor requires input sources to queue at least two textures.
Combining them exhausted the texture pool during the API35 codec test.
The primary image sequence, not source-side frame dropping, determines the
actual 30 fps output. The unchanged real-codec test remains the validation gate.

## Job and file lifecycle

StudioExportService owns exports outside the screen lifecycle, with observable
progress, cancellation and a foreground notification. It uses mediaProcessing
on API35+ and dataSync on earlier supported systems. A completed result remains
available when reopening the same Studio. Process death is not resumable; the
non-sticky service does not silently restart or publish a partial output.

Gallery publication uses an IS_PENDING MediaStore row only after a completed
private export; failure/cancellation removes a pending row. API26–28 use the
share chooser rather than requesting legacy storage permission. FileProvider
grants only read access. Imported/output files expire after 24 hours via
WorkManager and opportunistic cleanup on Studio entry; OS scheduling may defer
background cleanup. Do not delete immediately after launching a chooser because
the receiving application may not have read the URI yet.

Choices merge transactionally into existing settings under separate WOD/GPS
keys, preserving unrelated preferences and privacy zones. Only background kind,
layout and ratio persist; reopening a media kind requires fresh local selection.

## Verification gates

`StudioModelTest` covers applicability/defaults, dimensions, preview budgets,
overflow policy, contrast, clip limits, retry policy, segment privacy and splits.
`StudioRendererTest` checks 6x4x2 rendering, PNG alpha and scrim pixels.
`StudioVideoExportTest` generates a local 24 fps fixture, validates real 30 fps
H.264 output, all ratios, clipping/mute, composited pixel alignment and cancellation.
Its unmuted case generates a deterministic 440 Hz PCM tone, encodes real AAC,
remuxes it with the local video, and validates exported AAC packet cadence,
three-second AV duration and actual non-silent PCM decoding through EOS.
The codec fixture explicitly skips devices without a suitable fixture encoder.

These tests require the parent's serialized Gradle/device runs. No Gradle or
instrumented tests were executed by this workstream. XML parsing, translation
key parity, string-reference resolution and tracked whitespace checks were
performed separately. AAC preservation on an audiovisual source, codec failure
injection, service navigation/notification-denial tests, gallery cancellation,
approved golden comparisons, 60 fps carousel measurement and 15-second export
performance on representative hardware remain device QA gates.
