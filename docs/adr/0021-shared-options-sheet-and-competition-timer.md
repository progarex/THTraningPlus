# ADR 0021 — Shared slide-up options panel and configurable competition timer

Status: implemented Android slice.

## Decision

Every secondary/advanced options surface uses one designsystem component,
`OpenTrainingSheet`: a Material 3 modal bottom sheet that opens fully expanded,
has a titled header with an "X" close button (tag `<sheet>-close`), scrolls its
content and re-provides the caller's locale context so the in-app language
override survives the sheet window. `LocalizedBottomSheet` in workouts delegates
to it.

Migrated surfaces:

- Competition recording: timer configuration (`competition-timer-sheet`) and
  recording options — quality, silent cues, timer position
  (`competition-options-sheet`).
- Library filters and sort (`library-filters-sheet`); sort is now chips inside
  the filters panel instead of a separate dropdown.
- Results calendar day details (`day-sheet`) and the month picker (`month-sheet`).
- Personal bests "add hybrid event" (`pb-event-sheet`).
- Weekly stats distance-by-activity (`sports-sheet`).
- GPS activity edit (`activity-edit-sheet`) and live-tracking options
  (`tracking-options-sheet`).
- Share studio keeps its existing sheet and inline advanced panel but uses the
  same "X" close icon.

Intentionally not migrated: form pickers (builder dropdowns, birthdate date
picker), destructive confirmation dialogs and info tips, because they are
choices or confirmations, not option panels.

## Competition timer

The main workout timer's form (`WorkoutClockSetupForm`, in
`feature:competition`) is shared by the stand-alone timer and the competition
"Configure timer" panel, so both expose exactly the same modes: count up
(optional cap), count down, Tabata, work/rest intervals and EMOM, with rounds,
rest, prepare countdown (0–120 s) and sound.

`CompetitionClock` maps that configuration onto the frame-accurate
`FrameClock`: count up becomes a capped count-up; every other mode becomes a
count-down of the whole training time (no rest after the final round). The
prepare seconds become the pre-start countdown. In interval modes, the burned-in
overlay shows the current phase's time left and "Round r/n · Work/Rest", and
`WorkoutCountdownAudio` plays a cue at each phase boundary. Turning sound off
disables all cues. The setup is persisted with the attempt as `clockSetup`
(`MODE|work|rest|rounds|prepare`); legacy attempts decode it as null. The
simple count up/down and 10-second checkbox path is unchanged when no custom
timer is applied.

## Verification

- JVM: `CompetitionClockTest` (encoding, mapping, overlay, phase cues, count-up
  cap, 120 s prepare, attempt round-trip) plus existing competition and domain
  suites.
- Device: `CompetitionIntegrationUiTest` configures Tabata through the panel,
  records and verifies the persisted setup; `WorkoutClockUiTest`,
  `HomeTrackingUiTest`, `DashboardSprintUiTest`, `WorkoutLibraryUiTest`,
  `ActivitySummaryUiTest` and `OfflineLoggingUiTest` exercise the migrated panels.
