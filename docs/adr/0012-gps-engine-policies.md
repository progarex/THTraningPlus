# ADR 0012: GPS engine timing, filtering and maintenance

Role: Location Engineer

Status: implemented; Android compilation, instrumentation and physical-device acceptance are separate gates.

This supplements ADR 0011 without changing its ownership or acceptance criteria.

## Durable facts and timing

Schema 7 is immutable. Additive migration 7→8 explicitly defaults legacy moving
time to SQL NULL (unknown), never zero. New activities start moving time at zero.
`elapsedMs` is observed recording time, including manual and automatic pauses.
An ACTIVE process restart excludes the unobserved downtime; a persisted pause
recovers its wall-clock duration. While alive, elapsed/pause accounting uses the
monotonic clock, so wall-clock adjustments cannot create negative time.
`accountedAt` is the last wall-clock checkpoint used only for pause recovery and
the long-pause deadline. Moving time is accepted contiguous movement, not a
timer and not elapsed minus pauses.

Every accepted route point and its accumulated facts commit in one Room
transaction immediately. Independent accounting checkpoints occur every five
seconds, including while paused; this is not a moving-time/location timer.
Manual pause stops provider updates but retains the foreground service and
renewable partial wake lock. A crash can lose at most one in-flight point and
five seconds of observed accounting, not a queued route batch.

`TrackPointRow.segment` changes on pause/resume, recovery and a provider gap
longer than 15 seconds. The previous spatial/monotonic anchor is always dropped
on recovery, including reboot, so an old `elapsedNanos` clock cannot bridge.
`timestampMs`, cumulative nullable point `distanceM` and cumulative point `movingMs` allow summary code to
compute splits without comparing different monotonic epochs. Consumers must
break polylines, elevation and split interpolation at segment changes.

## Fused provider and thresholds

Use high accuracy at 1 second for running/walking/hiking and 2 seconds for
cycling. Normal provider minimum displacement is 2 m (3 m cycling).
Callbacks accept finite coordinates, monotonic strictly increasing timestamps,
freshness ≤10 seconds, accuracy ≤20 m, and plausible sport speed: 15 m/s run,
8 m/s walk/hike, 35 m/s cycle. Start-anyway is an explicit persisted user choice
from the UI's 30-second warm-up; it raises accuracy only to 50 m, not an
unbounded bypass. Freshness, speed and gap checks still apply.

When the sensor reports credible movement above the stationary threshold,
displacements below 0.5 m are ignored. Without credible speed, the threshold is
the larger of sport minimum displacement and one quarter of fix accuracy.
Stationary drift does not accumulate distance or moving time.

Automatic pause is opt-in from `app_settings.gpsAutoPauseBySport` and copied to
the activity at start. Keys: `free-run`, `hike`, `bike`, `walk`, `trail-run`.
Low-speed dwell is 10 seconds; stationary/resume speeds (m/s) are 0.5/1.2 for
running, 0.35/0.8 for walk/hike, 1.0/1.8 for cycling. Manual pause can never
automatically resume. Opt-in auto-pause requests zero provider displacement so
stationary fixes can establish dwell; software distance thresholds still apply.
Automatic pauses use 5-second high-accuracy probes, recording no route/moving
time, solely to detect recovery. Stopping all callbacks would make automatic
resume impossible; this is deliberately different from manual pause.

## Lifecycle, discard and deadlines

Public user starts require a resumed Activity context; Application contexts and
background starts are rejected with a localized recoverable error. A sticky OS
restart is permitted to reconcile an existing Room activity without that guard.
Android permission/FGS exceptions stop the service without a retry loop or
claim of background-location capability. No background-location permission is
added. Notification denial does not deny GPS access.

Room is authoritative. DataStore stores only the active track ID and stale
references are reconciled. A discarded row is a durable ten-second tombstone,
excluded from `active()`, with the original status retained for undo. Its
deadline is enforced both by the live service and persistent WorkManager work.
Deletion is transactional and scoped to that track and its points. Undo after
process death reads the tombstone; it cannot overwrite another active track.

Pause reminder and finalization are persistent one-time WorkManager jobs,
scheduled before the pause commit and validated against the same row/anchor.
They run no earlier than 2 h/24 h; Android may defer delivery in Doze.
Finalization stores the original pause time as `endedAt`, subtracting the final
idle tail from elapsed/pause totals. A live service checks the same deadline.
Work is not an exact alarm and force-stop can suppress it until Android allows
work again. No claim of force-stop/OEM/reboot survival is made.

Notification Pause/Resume commands target the service. Finish is an Activity
pending intent with `opentraining://tracking?confirmFinish=true&trackId=…`;
only confirmed UI calls `finish(context)`. Service destruction is interruption,
never a finish. The legacy `STOP = "finish"` constant/signature remains for
source compatibility, but no notification publishes that service action.

### Permission-independent interrupted controls

From a resumed Activity, Pause/confirmed Finish/Discard/Undo use a Room-only
command dispatcher when the service is absent or precise permission is missing.
If a service instance still exists after revocation, it first detaches its
in-memory writer under the service mutex and stops, preventing a stale write
over the Room-only change. No replacement foreground service is started.
These commands preserve elapsed, moving, distance and both pause counters
exactly as recorded; they do not infer missing time or add route points.
Offline undo always restores manual PAUSED, with a new segment/anchor, even if
the tombstone originally recorded ACTIVE or AUTO_PAUSED. Location resume still
requires precise permission and the UI's normal warm-up path. Repeated offline
Pause preserves the existing accounting anchor and long-pause deadline.

## Verification scope

Pure tests enumerate all state/event pairs, accuracy/freshness/speed/drift,
reboot anchors, sport opt-in/dwell/hysteresis and pause deadlines.
Instrumentation tests preserve all schema-7 metadata and exercise paused
lookup, ordered points, tombstones and scoped deletion. Parent owns UI,
permissions, maps, summary analysis and application instrumentation.
Physical accuracy, locked/Doze reliability, battery and exact OEM behavior
remain unverified release gates. No Gradle invocation is made by this workstream.
