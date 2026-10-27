# 0022 — Session muscle map and body diagram

## Decision

Movement metadata in `core:domain` assigns qualitative primary and secondary groups to the stable movement IDs in the bundled 66-movement seed, local tracking activities, and expansion catalogue. Rest is `NOT_APPLICABLE`; unknown/custom IDs remain `UNKNOWN` rather than being inferred from translated display names. All known catalogue movement IDs are required to be reviewed by the domain test. Expansion variations inherit conservative roles from their movement-mechanics pattern, while compound benchmark variants have explicit mappings. These are broad movement-role descriptions, not EMG/activation rankings or personalized physiology.

A pure `MovementMuscles.forSession` combines every prescription item in every block, excludes rest, deduplicates groups, and removes any secondary group also marked primary elsewhere in the session. Result summaries (logged results and GPS activities) show the "Muscles worked" card specified in `assets/BODY_MAP.md`.

## Body map rendering

- Geometry comes from the design pack `assets/body_map/body_map.json` (200×400 viewBox, male/female × front/back). `core:designsystem` holds a generated copy in `BodyMapPaths.kt`; regenerate it from the JSON rather than editing paths by hand. Paths are parsed once per view and drawn without outlines: neutral body parts first, then the 15 muscle groups.
- Each domain `MuscleGroup` declares its `bodyMapId` once. Hip flexors have no drawn region, so they appear only in the chip lists.
- Colours follow the spec. Primary uses the active palette's `primary`, and secondary is primary blended toward the card surface. Idle and neutral body use the fixed light/dark spec values. Highlights fade in over 450 ms.
- Card layout: a header and a Male/Female toggle, front and back figures, a legend, then Primary and Secondary chips. The toggle only changes the drawing; its default comes from the profile sex.
- Each figure has its own TalkBack description listing the worked muscles visible on that side. The card is hidden when a session has no muscle data.
- The muscle detail is kept out of workout descriptions and builder rows.

## Source basis

Mappings use standard exercise mechanics and exercise-library descriptions, with representative references recorded alongside each profile: ExRx exercise and aerobic libraries (squat, presses, pull, hinge, rowing/cycling, curls, extensions), NASM exercise library (push-up, pull-up and jumping jack), and ACE's kettlebell swing analysis. Useful references include:

- https://exrx.net/WeightExercises/Quadriceps/BBSquat
- https://exrx.net/WeightExercises/PectoralSternal/BBBenchPress
- https://exrx.net/WeightExercises/BackGeneral/BBBentOverRow
- https://exrx.net/Aerobic/Exercises/Running
- https://www.nasm.org/resource-center/exercise-library/push-up
- https://www.acefitness.org/continuing-education/certified/january-2025/8788/the-ace-do-it-better-series-the-two-handed-kettlebell-swing/

## Limits

Primary/secondary indicate the qualitative role of muscle groups in the conventional movement mechanics; exercise variation, range, load, technique, and individual anatomy alter contribution. The illustration is an educational visualization, not a medical or biomechanical measurement. Female/male figures are the stylised design-pack variants selected from the profile sex setting, not representations of individual body shape.