# Home, custom workouts and optional GPS

## User-facing behavior

- Home opens after the required local account gate. Find a workout opens the
  library; neither an empty query nor filters alone reveals workouts. Home
  provides Create a new workout, resume-draft cards and live activity shortcuts.
- Free run, Hike, Bike, Walk and Trail run can be searched in Live tracking.
  Entering a query also searches GPS-capable library/custom definitions.
- The new custom builder saves separate local definitions without changing the
  original seed. Choose format, compatible score type, movements and prescribed
  reps/loads; add multiple blocks and optionally mark the workout GPS-capable.
  GPS availability is displayed with a location icon, not automatically enabled.
- For-time creation accepts an optional ordered rep scheme such as `21-15-9`
  or an increasing ladder `3-6-9-12` (hyphens or commas). Every rep-based
  movement follows those round counts; distance, calorie and timed rows keep
  their own quantities. Leave the scheme blank for a chipper/one ordered pass,
  or use rounds for a fixed repeated circuit. If rounds are also entered they
  must equal the scheme length (Android, web and backend reject mismatches).
- AMRAP blocks scored as rounds + reps also accept a finite ladder (for example
  `3-6-9-12-15-18`): list every round that could be reached. The score is
  completed ladder rounds plus reps into the next round; reps beyond the last
  listed round are rejected. Other AMRAP score types keep fixed reps.
- Movements can occur repeatedly in the same block with independent quantities
  and loads. Move up/down and remove operate on the individual occurrence, not
  its catalog movement ID. Logging shows numbered prescription rows and the
  scheme, then records finish time or completed reps at the time cap as before.
  Definitions, drafts and result snapshots reuse the existing ordered JSON
  lists and optional `repScheme`; no Room version change or result rewrite is
  needed. Seed definitions remain unchanged.
- Live activity entry defaults to GPS off and offers manual logging. Enabling
  GPS and starting requests precise location and, on Android 13+, notification
  permission. Device GPS must be enabled. No background-location permission,
  online map, Google service or network access is required.
- A location foreground service and bounded, renewed partial wake lock keep an
  explicitly started recording running with the screen locked. Its notification
  reopens the app and provides Finish workout. Time/distance and accepted route
  points are persisted locally; no route data is uploaded.
- Bad, stale, inaccurate, nonmonotonic and implausibly fast fixes are rejected.
  Small displacements below three metres are ignored; GPS gaps longer than
  30 seconds do not create straight-line distance across the missing segment.
- Force-stop, reboot and manufacturer battery restrictions can interrupt GPS.
  An interrupted recording stays available with explicit Resume or Finish;
  the interruption does not add elapsed time or connect distance segments.
  Android does not allow a guarantee of recording after force-stop.
- Finished recordings can open the regular score form. A single eligible
  time/distance block is prefilled; multiple blocks never receive invented
  splits. Zero measured distance remains blank and must be reviewed. Other
  score types remain manual. The GPS route remains attached to the result.
- Result insertion, draft removal and one-time track linking are atomic.
  Deleting a linked result also deletes its route and tracking session. An
  existing manual draft must be finished/discarded before using another track
  for that workout; it is never silently overwritten.

## Persistence

Room schema 6 adds `custom_workouts`, `live_tracks` and `track_points` through
the explicit additive 5-to-6 migration. Profiles, settings, seeded library,
new-model results and drafts remain intact. New nullable track IDs and optional
GPS flags decode older serialized records with defaults.
Room multi-instance invalidation keeps the UI's live-session flow up to date
with writes from the independently owned foreground-service database.

Outdoor hiking/cycling/walking/trail movements are local additions; the supplied
135-workout/66-movement JSON remains untouched. GPS data is private application
data, not encrypted storage or an export/backup feature. Clearing app data or
uninstalling removes the journal.

## Scope

This is GPS time/distance recording and route persistence, not navigation,
live maps, interval timers, pause detection, cloud sync or guaranteed recovery
of fixes lost before the next persisted update. Physical-device/OEM background
behavior requires device-specific testing in addition to emulator checks.

## Verification

- Debug and R8/resource-shrunk release APKs build successfully. Android lint
  reports zero errors (66 dependency/tooling warnings); app detekt and affected
  model/domain/database/GPS/workout ktlint checks pass.
- All 25 JVM tests pass: 12 score/PR, four library, four tracking/custom-workout
  rules and five settings tests.
- All 13 app and 12 database instrumentation tests pass on both API 26 and
  API 35, with emulator networking disabled.
- The GPS device test injects precise fixes, verifies the foreground
  notification, locks the screen, checks that distance and elapsed time
  continue increasing while the device is noninteractive, and finishes from
  the notification. Further fixes do not add route points after finishing.
- The same test interrupts the service, verifies elapsed time remains frozen,
  resumes explicitly, and verifies that a distant new fix does not bridge the
  interrupted segment. The finished track prefills and links to a saved result.
- UI coverage includes no library rows for empty/whitespace queries, custom
  GPS-capable creation, draft persistence/recreation, GPS capability labels and
  the original offline logging/PR/account flows.
- Room tests validate the additive migration, existing-data retention,
  custom/route reopen persistence and transaction rollback for duplicate
  result/track linking. The final Home layout was checked visually on API 26.
- The supplied library remains unchanged at SHA-256
  `F2A3DA48FFF14272C9BB7B0A1D1A7EBC71317E014718D0366FB0C5E7D6C431EC`.
