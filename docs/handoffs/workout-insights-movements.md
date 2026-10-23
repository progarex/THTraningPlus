# Movement muscle metadata and workout UI

**Producer:** muscle metadata/UI implementation agent.  
**Scope:** attachment section 4; local Android educational sidecar, version **1**.  
**Validation status:** source coverage independently checked: exactly 70 unique keys,
matching the 66 canonical movements plus four `TrackingRules.movements` IDs.
Eight new pure Kotlin tests are ready for the parent's serialized Gradle run; this
document does not claim that unexecuted tests or emulator checks passed.

## Implementation and compatibility

- `core/domain/.../MovementMuscles.kt` is keyed only by `CatalogMovement.key` /
  `Prescription.movement`. No matching on English/Spanish names, exercise category,
  workout title, calories or equipment. This is not a canonical seed edit.
- Every known movement has an explicit `REVIEWED`, `UNKNOWN` or `NOT_APPLICABLE`
  status. Unknown/custom IDs return empty groups, not inferred full-body coverage.
  Review notes and source references accompany entries; review here means an
  engineering anatomy/mechanics review, not professional clinical certification
  or an activation study.
- The small EN/ES taxonomy covers chest, upper back, lats, shoulders, biceps,
  triceps, forearms/grip, abdominals/trunk, lower back, glutes, quadriceps,
  hamstrings, calves and hip flexors. Groups deliberately omit some muscles;
  absence does not imply inactivity.
- Primary means a potential main movement role; secondary includes assistance or
  stabilization. These are qualitative, not percentages, equal loading, a muscle
  balance score, injury guidance or medical advice. Technique, load and variation
  can change involvement.
- Existing library exercise details are prescription rows, not a separate exercise
  destination. They now show compact muscle lines below existing quantities.
  Builder selected movements and already-added block movements show the same
  reusable `MuscleGroups` composable. Unknown IDs retain their ID as a display
  fallback rather than crashing on a missing catalogue entry.
- Both detail and builder screens have the educational disclaimer and an optional,
  initially collapsed workout overview. The overview deduplicates stable IDs and
  groups, removes groups already listed as primary from the secondary union,
  counts unknown distinct movements and excludes rest. It explicitly does **not**
  imply equal activation or workout balance.
- No model, API, JSON contract, database, seed, scoring rule, dependency or search
  behavior is changed. Metadata is computed at display time, not serialized into
  workouts or historical results. A future sidecar revision increments `VERSION`
  and deliberately updates coverage/reference tests.

## Explicit coverage decisions

Reviewed mappings use conventional movement mechanics with conservative variant
extensions, not copied source classifications:

| Family / IDs | Scope of review |
| --- | --- |
| `pull_up`, `strict_pull_up`, `c2b_pull_up`, `l_pull_up` | Vertical pulling. L-hold adds trunk/hip-flexor support; kipping/hold effort is not quantified. |
| `push_up`, `ring_push_up`, `bench_press` | Horizontal pressing; ring instability is not treated as higher activation. |
| `strict_press`, `hspu`, `ring_hspu` | Vertical/inverted pressing, not a claim about kipping contribution. |
| `deadlift` | Conventional floor pull, not all deadlift variants. |
| `air_squat`, `back_squat`, `front_squat`, `pistol`, `overhead_squat` | Knee/hip extension; overhead support is secondary, not pressing reps. |
| `thruster`, `wall_ball`, `push_press`, `push_jerk` | Original composition of leg drive and overhead mechanics; no source claims about exact combined activation. |
| `walking_lunge`, `sandbag_lunge`, `plate_oh_lunge`, `box_step_up` | Hip/knee extension and support; no upper-body claim for unspecified sandbag position. |
| `kb_swing`, `sit_up`, `jumping_jack` | Hip-hinge swing baseline; ordinary trunk/hip-flexion sit-up; conventional jumping jack. |
| `outdoor-bike` | Cycling downstroke hip/knee extension and ankle support, **not** the arm-driven air bike. |

Explicit unknowns (no groups displayed):

- Olympic/multiphase lifts: `clean_and_jerk`, `power_clean_and_jerk`, `snatch`,
  `squat_snatch`, `power_snatch`, `squat_clean`, `power_clean`, `hang_power_clean`,
  `db_squat_clean`, `db_split_clean`, `sdhp`.
- Assistance/transition/technique-dependent gymnastics: `jumping_pull_up`,
  `burpee_pull_up`, `muscle_up`, `rope_climb`, `ring_dip`.
- Gait/terrain/load splits not established by this review: `run`, `run_backwards`,
  `plate_run`, `outdoor-hike`, `outdoor-walk`, `outdoor-trail-run`.
- Ergometer-specific roles: `row`, `row_cal`, `ski`, `ski_cal`, `bike_cal`.
  Calorie scoring is never interpreted as muscle metadata.
- Jump/burpee phases: `double_under`, `box_jump`, `burpee_box_jump`, `burpee`,
  `bar_facing_burpee`, `burpee_broad_jump`.
- Trunk range/kipping variants: `ghd_sit_up`, `back_extension`, `kte`, `t2b`.
- Other combined/implement-dependent movements: `db_burpee_deadlift`, `sled_push`,
  `sled_pull`, `farmers_carry`.

`rest` is explicitly not applicable. All five local outdoor activities are
covered through their actual prescriptions: `live-free-run` uses canonical
`run`; the others use the four `outdoor-*` movement keys. Activity/workout IDs
are not incorrectly used as sidecar keys. Coverage does not mean all activities
have a justified primary/secondary split.

## Reference verification and licensing

The following public pages were fetched successfully during this implementation
on **2026-10-23**. They support basic anatomy/mechanics. Variant composition and
the coarse taxonomy/role choices are original engineering interpretations,
described in each entry's `reviewNote`; the sources do not certify this sidecar.
No private code or catalogue was sent to a search service: searches were generic
exercise/anatomy queries.

| Code in `MuscleReference` | Verified public reference |
| --- | --- |
| `PUSH_UP` | [NASM — Push-Up](https://www.nasm.org/resource-center/exercise-library/push-up) |
| `PULL_UP` | [NASM — Pull-Up](https://www.nasm.org/resource-center/exercise-library/pull-up) |
| `DEADLIFT` | [NASM — Barbell Deadlift](https://www.nasm.org/resource-center/exercise-library/barbell-deadlift) |
| `SQUAT` | [ExRx — Barbell Squat](https://exrx.net/WeightExercises/Quadriceps/BBSquat) |
| `PRESS` | [ExRx — Barbell Military Press](https://exrx.net/WeightExercises/DeltoidAnterior/BBMilitaryPress) |
| `BENCH` | [ExRx — Barbell Bench Press](https://exrx.net/WeightExercises/PectoralSternal/BBBenchPress) |
| `SIT_UP` | [ExRx — Sit-up](https://exrx.net/WeightExercises/RectusAbdominis/BWSitUp) |
| `LUNGE` | [ExRx — Dumbbell Lunge](https://exrx.net/WeightExercises/Quadriceps/DBLunge) |
| `STEP_UP` | [ExRx — Dumbbell Step-up](https://exrx.net/WeightExercises/Quadriceps/DBStepUp) |
| `SWING` | [ACE — The Two-handed Kettlebell Swing](https://www.acefitness.org/continuing-education/certified/january-2025/8788/the-ace-do-it-better-series-the-two-handed-kettlebell-swing/) |
| `JUMPING_JACK` | [NASM — Jumping Jacks](https://www.nasm.org/resource-center/exercise-library/jumping-jacks) |
| `CYCLING` | [ExRx — Cycling](https://exrx.net/Aerobic/Exercises/Cycling) |
| `CALF_ANATOMY` | [Cleveland Clinic — Calf Muscle](https://my.clevelandclinic.org/health/body/21662-calf-muscle) |

**Rights:** linked source articles, descriptions, tables, photos and videos
remain their publishers' copyrighted material. No redistribution/open-data
license is asserted or relied upon. No source prose, artwork, videos or exercise
dataset was copied into this repository. Only original qualitative mappings,
original labels/notes and bibliographic links were added. New source reuse would
need a separate permissions review.

## Tests and UI selectors

`MovementMusclesTest` adds eight tests for exact canonical/local key equality
(both missing entries and typos fail), all prescribed IDs, explicit statuses and
evidence invariants, representative conservative mappings, unknown/custom/name
fallback, deduplicated overview, bilingual taxonomy and invalid profile rejection.
The canonical seed stays at 135 workouts / 66 movements and is SHA-256 pinned:

`f2a3da48fff14272c9bb7b0a1d1a7ebc71317e014718d0366fb0c5e7d6c431ec`

Parent owns Gradle serialization; suggested focused selector:
`:core:domain:test --tests dev.trainingplus.core.domain.MovementMusclesTest`.
No new test dependency or external service is needed. IDE Problems reports no
errors for the five new/modified Kotlin source/test files at handoff.

Useful UI test selectors / exact labels:

- `muscle-groups-push_up`, `muscle-groups-thruster`, etc.: stable-ID detail
  containers, reused in prescription rows and builder movement details.
- Push-up EN: `Primary: Chest, Triceps`;
  `Secondary / support: Shoulders, Abdominals / trunk`.
- Push-up ES: `Principales: Pectorales, Tríceps`;
  `Secundarios / apoyo: Hombros, Abdominales / tronco`.
- Unknown EN: `Muscle groups: not yet reviewed`.
- Unknown ES: `Grupos musculares: sin revisión disponible`.
- Rest EN: `Muscle groups: not applicable (rest)`.
- Rest ES: `Grupos musculares: no corresponde (descanso)`.
- `workout-muscles-toggle`: `Show muscle overview` / `Ver resumen muscular`,
  changing to `Hide muscle overview` / `Ocultar resumen muscular`.
- `workout-muscles-overview`: only present while expanded.
