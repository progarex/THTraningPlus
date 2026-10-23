# Share Studio and GPS hardening test plan

Role: Test Automation & QA Engineer

Written before implementation. A successful build does not sign off this sprint.

## Automated matrix

| Area | Assertions |
| --- | --- |
| Studio selection | Six layouts, skip nonapplicable routes/splits, WOD/GPS defaults, remembered choices |
| Renderer | All 13 scores, multiblock total, four dimensions, landscape geometry, overflow order, official logo/fonts |
| Transparency/contrast | ARGB corner alpha zero for overlays; white/Ink toggle; 4.5:1 small-text and 3:1 score contrast |
| Media | Picker/camera cancellation, URI persistence, zoom/pan, <=60 s source, 3-15 s trim, mute default |
| Video | Playable H.264/AAC MP4, dimensions/duration/frame rate, cancel cleanup, one 720p retry and image fallback, background progress |
| Gallery/share | Content URI read grant, pending MediaStore row cleanup, no storage permission on API29+, expiry cleanup |
| State machine | Running -> paused -> resume; confirmed finish only; discard/10 s undo; manual vs automatic pause; 2 h/24 h boundaries |
| GPS persistence | Schema7->8 and earlier paths, atomic point/fact writes, separate elapsed/moving time, no pause/interruption bridge |
| Recovery | Active ID reconciliation, sticky restart ACTIVE/PAUSED, no duplicate/orphan session, bounded point loss |
| Permission UI | Explanation first, precise/coarse together, deny/approximate/permanent denial, notification request separately, location-settings resolution |
| Lifecycle | No background FGS start, locked/Doze replay, permission revocation, warm-up cancellation |
| Summary | Never blank offline, private route/markers/snapshots, splits and charts, edit title/notes/sport, Studio Route default |

## Fixtures

Reuse the existing 13-score/multiblock/2,000-result QA dataset. Add deterministic
GPX track, urban drift, elevation trail and cycle fixtures. Replay through Fused
mock mode; distinguish replay correctness from outdoor GNSS accuracy.
Cover manual pause, auto-pause, process replacement and rejected fixes.

## Visual and device gates

Applicable layout x four ratios x EN/ES x light/dark requires approved screenshot
comparisons, not just files on disk. Verify native foreground window ownership
before device capture so an emulator ANR cannot be mistaken for a valid screen.
Target API26/29/31/33/34/latest for service starts and API26/30/34/latest for the
full UI matrix, small/large phones, en-GB/es-ES and enlarged fonts.

Measure preview carousel frame rate and 15 s video export on representative
mid-range hardware; do not infer thresholds from emulator build results.

## Outdoor protocol and severity

Pixel/Samsung/Xiaomi: measured 400 m track (four laps), known 5 km route,
20-minute locked run with no >10 s gaps, 30-minute activity with 5-minute pause,
60-minute battery comparison and whole-run airplane mode. Record raw distance,
relative error, gap distribution, elapsed/moving/pause time and battery drain.

P0: data loss/corruption, tracking crash, unconfirmed finish.
P1: locked gaps, incorrect distance/share data, video failure without fallback.
P2: layout/localization. P3: polish. No release sign-off with open P0/P1.
Physical field tests, Play Console submissions and hosted PR review require
external execution and must remain unexecuted until evidence exists.
