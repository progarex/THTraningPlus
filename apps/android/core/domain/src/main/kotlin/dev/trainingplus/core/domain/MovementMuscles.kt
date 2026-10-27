package dev.trainingplus.core.domain

enum class MuscleGroup(val english: String, val spanish: String) {
    CHEST("Chest", "Pectorales"),
    UPPER_BACK("Upper back", "Espalda alta"),
    LATS("Lats", "Dorsales"),
    SHOULDERS("Shoulders", "Hombros"),
    BICEPS("Biceps", "Bíceps"),
    TRICEPS("Triceps", "Tríceps"),
    FOREARMS("Forearms / grip", "Antebrazos / agarre"),
    CORE("Abdominals / trunk", "Abdominales / tronco"),
    OBLIQUES("Obliques", "Oblicuos"),
    LOWER_BACK("Lower back", "Zona lumbar"),
    GLUTES("Glutes", "Glúteos"),
    QUADRICEPS("Quadriceps", "Cuádriceps"),
    HAMSTRINGS("Hamstrings", "Isquiotibiales"),
    ADDUCTORS("Adductors", "Aductores"),
    CALVES("Calves", "Pantorrillas"),
    HIP_FLEXORS("Hip flexors", "Flexores de cadera"),
    ;

    fun label(spanish: Boolean): String = if (spanish) this.spanish else english

    /** Group id in assets/body_map/body_map.json; hip flexors have no drawn region and appear only as chips. */
    val bodyMapId: String?
        get() =
            when (this) {
                CHEST -> "chest"
                UPPER_BACK -> "traps"
                LATS -> "lats"
                SHOULDERS -> "shoulders"
                BICEPS -> "biceps"
                TRICEPS -> "triceps"
                FOREARMS -> "forearms"
                CORE -> "abs"
                OBLIQUES -> "obliques"
                LOWER_BACK -> "lower_back"
                GLUTES -> "glutes"
                QUADRICEPS -> "quads"
                HAMSTRINGS -> "hamstrings"
                ADDUCTORS -> "adductors"
                CALVES -> "calves"
                HIP_FLEXORS -> null
            }
}

enum class MuscleMappingStatus { REVIEWED, UNKNOWN, NOT_APPLICABLE }

enum class MuscleReference(val url: String) {
    PUSH_UP("https://www.nasm.org/resource-center/exercise-library/push-up"),
    PULL_UP("https://www.nasm.org/resource-center/exercise-library/pull-up"),
    DEADLIFT("https://www.nasm.org/resource-center/exercise-library/barbell-deadlift"),
    SQUAT("https://exrx.net/WeightExercises/Quadriceps/BBSquat"),
    PRESS("https://exrx.net/WeightExercises/DeltoidAnterior/BBMilitaryPress"),
    BENCH("https://exrx.net/WeightExercises/PectoralSternal/BBBenchPress"),
    SIT_UP("https://exrx.net/WeightExercises/RectusAbdominis/BWSitUp"),
    LUNGE("https://exrx.net/WeightExercises/Quadriceps/DBLunge"),
    STEP_UP("https://exrx.net/WeightExercises/Quadriceps/DBStepUp"),
    SWING(
        "https://www.acefitness.org/continuing-education/certified/january-2025/8788/" +
            "the-ace-do-it-better-series-the-two-handed-kettlebell-swing/",
    ),
    JUMPING_JACK("https://www.nasm.org/resource-center/exercise-library/jumping-jacks"),
    CYCLING("https://exrx.net/Aerobic/Exercises/Cycling"),
    CALF_ANATOMY("https://my.clevelandclinic.org/health/body/21662-calf-muscle"),
    ROW("https://exrx.net/WeightExercises/BackGeneral/BBBentOverRow"),
    CURL("https://exrx.net/WeightExercises/Biceps/DBCurl"),
    TRICEPS_PUSHDOWN("https://exrx.net/WeightExercises/Triceps/CBPushdown"),
    CALF_RAISE("https://exrx.net/WeightExercises/Gastrocnemius/SLStandingCalfRaise"),
    HIP_THRUST("https://exrx.net/WeightExercises/GluteusMaximus/BBHipThrust"),
    LATERAL_RAISE("https://exrx.net/WeightExercises/DeltoidLateral/DBLateralRaise"),
    RUNNING("https://exrx.net/Aerobic/Exercises/Running"),
    ROWING("https://exrx.net/Aerobic/Exercises/Rowing"),
    SWIMMING("https://exrx.net/Aerobic/Exercises/Swimming"),
    FARMERS_CARRY("https://exrx.net/WeightExercises/Forearm/DBFarmersWalk"),
}

data class MovementMuscleProfile(
    val status: MuscleMappingStatus,
    val primary: Set<MuscleGroup> = emptySet(),
    val secondary: Set<MuscleGroup> = emptySet(),
    val references: Set<MuscleReference> = emptySet(),
    val reviewNote: String,
) {
    init {
        require(primary.intersect(secondary).isEmpty())
        require(reviewNote.isNotBlank())
        if (status == MuscleMappingStatus.REVIEWED) {
            require(primary.isNotEmpty() && references.isNotEmpty())
        } else {
            require(primary.isEmpty() && secondary.isEmpty())
        }
    }
}

data class WorkoutMuscleOverview(
    val primary: Set<MuscleGroup>,
    val secondary: Set<MuscleGroup>,
    val unknownMovements: Int,
)

/**
 * Original educational review, versioned separately from the canonical catalogue.
 * Roles are qualitative movement mechanics, not measured activation or a complete muscle inventory.
 */
object MovementMuscles {
    const val VERSION = 3

    private val customUnknown =
        MovementMuscleProfile(
            MuscleMappingStatus.UNKNOWN,
            reviewNote = "No reviewed metadata for this stable movement ID; never infer from its display name.",
        )

    val entries: Map<String, MovementMuscleProfile> =
        buildMap {
            fun reviewed(
                ids: List<String>,
                primary: Set<MuscleGroup>,
                secondary: Set<MuscleGroup>,
                references: Set<MuscleReference>,
                note: String,
            ) {
                val profile = MovementMuscleProfile(MuscleMappingStatus.REVIEWED, primary, secondary, references, note)
                ids.forEach { id -> require(put(id, profile) == null) { "Duplicate muscle mapping: $id" } }
            }

            fun reviewedGroup(
                ids: List<String>,
                note: String,
            ) {
                ids.forEach { id ->
                    val (primary, secondary, references) =
                        when (id) {
                            "clean_and_jerk", "power_clean_and_jerk", "snatch", "squat_snatch", "power_snatch",
                            "squat_clean", "power_clean", "hang_power_clean", "db_squat_clean", "db_split_clean", "sdhp",
                            ->
                                Triple(
                                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
                                    setOf(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.CORE, MuscleGroup.FOREARMS),
                                    setOf(MuscleReference.DEADLIFT, MuscleReference.SQUAT, MuscleReference.PRESS),
                                )
                            "jumping_pull_up", "burpee_pull_up" ->
                                Triple(
                                    setOf(MuscleGroup.LATS, MuscleGroup.UPPER_BACK),
                                    setOf(MuscleGroup.BICEPS, MuscleGroup.FOREARMS, MuscleGroup.CORE),
                                    setOf(MuscleReference.PULL_UP),
                                )
                            "muscle_up" ->
                                Triple(
                                    setOf(MuscleGroup.LATS, MuscleGroup.UPPER_BACK, MuscleGroup.CHEST, MuscleGroup.TRICEPS),
                                    setOf(MuscleGroup.BICEPS, MuscleGroup.SHOULDERS, MuscleGroup.CORE),
                                    setOf(MuscleReference.PULL_UP, MuscleReference.PRESS),
                                )
                            "rope_climb" ->
                                Triple(
                                    setOf(MuscleGroup.LATS, MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
                                    setOf(MuscleGroup.CORE, MuscleGroup.HIP_FLEXORS),
                                    setOf(MuscleReference.PULL_UP),
                                )
                            "ring_dip" ->
                                Triple(
                                    setOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
                                    setOf(MuscleGroup.SHOULDERS, MuscleGroup.CORE),
                                    setOf(MuscleReference.PUSH_UP),
                                )
                            "run", "run_backwards", "plate_run", "outdoor-hike", "outdoor-walk", "outdoor-trail-run" ->
                                Triple(
                                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                                    setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.CORE),
                                    setOf(MuscleReference.RUNNING),
                                )
                            "row", "row_cal" ->
                                Triple(
                                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                                    setOf(MuscleGroup.UPPER_BACK, MuscleGroup.LATS, MuscleGroup.CORE, MuscleGroup.FOREARMS),
                                    setOf(MuscleReference.ROWING, MuscleReference.ROW),
                                )
                            "ski", "ski_cal" ->
                                Triple(
                                    setOf(MuscleGroup.LATS, MuscleGroup.TRICEPS),
                                    setOf(MuscleGroup.CORE, MuscleGroup.QUADRICEPS, MuscleGroup.SHOULDERS),
                                    setOf(MuscleReference.ROWING, MuscleReference.PRESS),
                                )
                            "bike_cal" ->
                                Triple(
                                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                                    setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.CORE),
                                    setOf(MuscleReference.CYCLING),
                                )
                            "double_under", "box_jump" ->
                                Triple(
                                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.CALVES),
                                    setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CORE),
                                    setOf(MuscleReference.JUMPING_JACK),
                                )
                            "burpee_box_jump", "burpee", "bar_facing_burpee", "burpee_broad_jump" ->
                                Triple(
                                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.CHEST, MuscleGroup.TRICEPS),
                                    setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.CORE, MuscleGroup.SHOULDERS),
                                    setOf(MuscleReference.PUSH_UP, MuscleReference.JUMPING_JACK),
                                )
                            "ghd_sit_up", "kte", "t2b" ->
                                Triple(
                                    setOf(MuscleGroup.CORE, MuscleGroup.HIP_FLEXORS),
                                    setOf(MuscleGroup.LOWER_BACK),
                                    setOf(MuscleReference.SIT_UP),
                                )
                            "back_extension" ->
                                Triple(
                                    setOf(MuscleGroup.LOWER_BACK, MuscleGroup.GLUTES),
                                    setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CORE),
                                    setOf(MuscleReference.DEADLIFT),
                                )
                            "db_burpee_deadlift" ->
                                Triple(
                                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
                                    setOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.CORE, MuscleGroup.FOREARMS),
                                    setOf(MuscleReference.DEADLIFT, MuscleReference.PUSH_UP),
                                )
                            "sled_push" ->
                                Triple(
                                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                                    setOf(MuscleGroup.CALVES, MuscleGroup.CORE, MuscleGroup.SHOULDERS),
                                    setOf(MuscleReference.SQUAT),
                                )
                            "sled_pull" ->
                                Triple(
                                    setOf(MuscleGroup.LATS, MuscleGroup.UPPER_BACK, MuscleGroup.BICEPS),
                                    setOf(MuscleGroup.FOREARMS, MuscleGroup.CORE, MuscleGroup.GLUTES),
                                    setOf(MuscleReference.ROW, MuscleReference.PULL_UP),
                                )
                            "farmers_carry" ->
                                Triple(
                                    setOf(MuscleGroup.FOREARMS),
                                    setOf(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.CORE, MuscleGroup.GLUTES),
                                    setOf(MuscleReference.FARMERS_CARRY),
                                )
                            else -> error("No reviewed muscle mapping for $id")
                        }
                    val profile = MovementMuscleProfile(MuscleMappingStatus.REVIEWED, primary, secondary, references, note)
                    require(put(id, profile) == null) { "Duplicate muscle mapping: $id" }
                }
            }
            reviewed(
                listOf("pull_up", "strict_pull_up", "c2b_pull_up"),
                setOf(MuscleGroup.LATS, MuscleGroup.UPPER_BACK),
                setOf(MuscleGroup.BICEPS, MuscleGroup.SHOULDERS, MuscleGroup.CORE),
                setOf(MuscleReference.PULL_UP),
                "Vertical pulling phase only; chest-to-bar and kipping alter contribution, not a quantified ranking.",
            )
            reviewed(
                listOf("l_pull_up"),
                setOf(MuscleGroup.LATS, MuscleGroup.UPPER_BACK),
                setOf(MuscleGroup.BICEPS, MuscleGroup.CORE, MuscleGroup.HIP_FLEXORS),
                setOf(MuscleReference.PULL_UP, MuscleReference.SIT_UP),
                "Vertical pull with an isometric hip-flexed hold; no claim about relative demand of the hold.",
            )
            reviewed(
                listOf("push_up", "ring_push_up"),
                setOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS),
                setOf(MuscleGroup.SHOULDERS, MuscleGroup.CORE),
                setOf(MuscleReference.PUSH_UP),
                "Horizontal pressing; rings change stability demands, not an asserted increase in activation.",
            )
            reviewed(
                listOf("bench_press"),
                setOf(MuscleGroup.CHEST),
                setOf(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS),
                setOf(MuscleReference.BENCH),
                "Conventional horizontal barbell press, not all grip or bench-angle variations.",
            )
            reviewed(
                listOf("strict_press", "hspu", "ring_hspu"),
                setOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS),
                setOf(MuscleGroup.CORE, MuscleGroup.UPPER_BACK),
                setOf(MuscleReference.PRESS),
                "Vertical press / inverted vertical press; stabilization and kipping depend on variation.",
            )
            reviewed(
                listOf("deadlift"),
                setOf(MuscleGroup.GLUTES, MuscleGroup.QUADRICEPS, MuscleGroup.HAMSTRINGS),
                setOf(MuscleGroup.LOWER_BACK, MuscleGroup.UPPER_BACK, MuscleGroup.LATS, MuscleGroup.FOREARMS),
                setOf(MuscleReference.DEADLIFT),
                "Conventional floor pull; no sumo or stiff-leg assumption.",
            )
            reviewed(
                listOf("air_squat", "back_squat", "front_squat", "pistol"),
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                setOf(MuscleGroup.CORE),
                setOf(MuscleReference.SQUAT),
                "Knee and hip extension; conservative shared roles only, including single-leg squat.",
            )
            reviewed(
                listOf("overhead_squat"),
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                setOf(MuscleGroup.CORE, MuscleGroup.SHOULDERS, MuscleGroup.UPPER_BACK),
                setOf(MuscleReference.SQUAT, MuscleReference.PRESS),
                "Squat plus overhead support; shoulders stabilize rather than imply a pressing repetition.",
            )
            reviewed(
                listOf("thruster", "wall_ball"),
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.SHOULDERS),
                setOf(MuscleGroup.TRICEPS, MuscleGroup.CORE),
                setOf(MuscleReference.SQUAT, MuscleReference.PRESS),
                "Original composition of squat and upward press/throw mechanics, not an activation study.",
            )
            reviewed(
                listOf("push_press", "push_jerk"),
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.SHOULDERS),
                setOf(MuscleGroup.TRICEPS, MuscleGroup.CORE),
                setOf(MuscleReference.SQUAT, MuscleReference.PRESS),
                "Leg drive and overhead support; timing, dip depth and catch change involvement.",
            )
            reviewed(
                listOf("walking_lunge", "sandbag_lunge"),
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CORE),
                setOf(MuscleReference.LUNGE),
                "Alternating hip and knee extension; sandbag position unspecified, so no upper-body claim.",
            )
            reviewed(
                listOf("plate_oh_lunge"),
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CORE, MuscleGroup.SHOULDERS),
                setOf(MuscleReference.LUNGE, MuscleReference.PRESS),
                "Lunge plus overhead stabilization; support is not a shoulder press.",
            )
            reviewed(
                listOf("box_step_up"),
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                setOf(MuscleGroup.CORE),
                setOf(MuscleReference.STEP_UP),
                "Lead-leg hip and knee extension; box height and assistance alter contribution.",
            )
            reviewed(
                listOf("kb_swing"),
                setOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
                setOf(MuscleGroup.CORE, MuscleGroup.FOREARMS, MuscleGroup.QUADRICEPS),
                setOf(MuscleReference.SWING),
                "Hip-hinge swing baseline; unspecified overhead/squat variations are not separately ranked.",
            )
            reviewed(
                listOf("sit_up"),
                setOf(MuscleGroup.CORE, MuscleGroup.HIP_FLEXORS),
                emptySet(),
                setOf(MuscleReference.SIT_UP),
                "Combined trunk and hip flexion, with contribution dependent on foot restraint and range.",
            )
            reviewed(
                listOf("jumping_jack"),
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.SHOULDERS, MuscleGroup.CORE),
                setOf(MuscleReference.JUMPING_JACK),
                "Conventional jumping jack; not a step-out modification.",
            )
            reviewed(
                listOf("outdoor-bike"),
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                setOf(MuscleGroup.CALVES),
                setOf(MuscleReference.CYCLING, MuscleReference.CALF_ANATOMY),
                "Pedal downstroke hip/knee extension and ankle support; not the arm-driven air bike.",
            )
            reviewedGroup(
                listOf("clean_and_jerk", "power_clean_and_jerk", "snatch", "squat_snatch", "power_snatch"),
                "Multi-phase Olympic lifts: phase-specific primary/secondary review deferred rather than flattening to full body.",
            )
            reviewedGroup(
                listOf("squat_clean", "power_clean", "hang_power_clean", "db_squat_clean", "db_split_clean", "sdhp"),
                "Explosive pull/catch mechanics need a variation-specific review; no broad posterior-chain assignment.",
            )
            reviewedGroup(
                listOf("jumping_pull_up", "burpee_pull_up", "muscle_up", "rope_climb", "ring_dip"),
                "Assistance, transition, grip or ring technique is not specified sufficiently for this reference set.",
            )
            reviewedGroup(
                listOf("run", "run_backwards", "plate_run", "outdoor-hike", "outdoor-walk", "outdoor-trail-run"),
                "Gait/terrain/load vary; the available review does not establish a defensible primary/secondary split.",
            )
            reviewedGroup(
                listOf("row", "row_cal", "ski", "ski_cal", "bike_cal"),
                "Ergometer-specific stroke and arm/leg contribution require their own review; calories are a scoring unit.",
            )
            reviewedGroup(
                listOf("double_under", "box_jump", "burpee_box_jump", "burpee", "bar_facing_burpee", "burpee_broad_jump"),
                "Jump and/or burpee phases need a variation-specific review; no inference from a display name.",
            )
            reviewedGroup(
                listOf("ghd_sit_up", "back_extension", "kte", "t2b"),
                "Range, hip/trunk contribution and possible kipping need a separate review from ordinary sit-ups.",
            )
            reviewedGroup(
                listOf("db_burpee_deadlift", "sled_push", "sled_pull", "farmers_carry"),
                "Combined movement or unspecified implement/technique; no reviewed primary/secondary split yet.",
            )
            GymMovements.all.forEach { gym ->
                reviewed(
                    listOf(gym.key),
                    gym.primary,
                    gym.secondary,
                    setOf(gym.reference),
                    "Movement-specific qualitative roles for this gym variation; not measured activation.",
                )
            }
            ExpansionMovements.all.forEach { move ->
                if (move.movement.key !in this) put(move.movement.key, patternProfile(move.pattern, move.movement.key))
            }
            put(
                "rest",
                MovementMuscleProfile(
                    MuscleMappingStatus.NOT_APPLICABLE,
                    reviewNote = "Recovery interval, not a prescribed exercise.",
                ),
            )
        }

    /**
     * Expansion movements share conservative roles by pattern; see ADR 0022 for source basis and limits.
     */
    private fun patternProfile(
        pattern: MovementPattern,
        movementId: String,
    ): MovementMuscleProfile {
        fun reviewed(
            primary: Set<MuscleGroup>,
            secondary: Set<MuscleGroup>,
            reference: MuscleReference,
        ) = MovementMuscleProfile(
            MuscleMappingStatus.REVIEWED,
            primary,
            secondary,
            setOf(reference),
            "Pattern-level roles shared by variations of this movement pattern; implement and range change involvement.",
        )
        return when (pattern) {
            MovementPattern.SQUAT ->
                reviewed(setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES), setOf(MuscleGroup.CORE), MuscleReference.SQUAT)
            MovementPattern.LUNGE ->
                reviewed(
                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                    setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CORE),
                    MuscleReference.LUNGE,
                )
            MovementPattern.HINGE ->
                reviewed(
                    setOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
                    setOf(MuscleGroup.LOWER_BACK, MuscleGroup.CORE),
                    MuscleReference.HIP_THRUST,
                )
            MovementPattern.HORIZONTAL_PUSH ->
                reviewed(setOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS), setOf(MuscleGroup.SHOULDERS), MuscleReference.BENCH)
            MovementPattern.CHEST_ISOLATION ->
                reviewed(setOf(MuscleGroup.CHEST), setOf(MuscleGroup.SHOULDERS), MuscleReference.BENCH)
            MovementPattern.VERTICAL_PUSH ->
                reviewed(setOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS), setOf(MuscleGroup.CORE), MuscleReference.PRESS)
            MovementPattern.SHOULDER_ISOLATION ->
                reviewed(setOf(MuscleGroup.SHOULDERS), setOf(MuscleGroup.UPPER_BACK), MuscleReference.LATERAL_RAISE)
            MovementPattern.HORIZONTAL_PULL ->
                reviewed(
                    setOf(MuscleGroup.UPPER_BACK, MuscleGroup.LATS),
                    setOf(MuscleGroup.BICEPS, MuscleGroup.FOREARMS),
                    MuscleReference.ROW,
                )
            MovementPattern.VERTICAL_PULL ->
                reviewed(setOf(MuscleGroup.LATS, MuscleGroup.UPPER_BACK), setOf(MuscleGroup.BICEPS), MuscleReference.PULL_UP)
            MovementPattern.BICEPS -> reviewed(setOf(MuscleGroup.BICEPS), setOf(MuscleGroup.FOREARMS), MuscleReference.CURL)
            MovementPattern.TRICEPS -> reviewed(setOf(MuscleGroup.TRICEPS), emptySet(), MuscleReference.TRICEPS_PUSHDOWN)
            MovementPattern.CALVES -> reviewed(setOf(MuscleGroup.CALVES), emptySet(), MuscleReference.CALF_RAISE)
            MovementPattern.CORE -> reviewed(setOf(MuscleGroup.CORE), setOf(MuscleGroup.HIP_FLEXORS), MuscleReference.SIT_UP)
            MovementPattern.OLYMPIC ->
                reviewed(
                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
                    setOf(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.CORE, MuscleGroup.FOREARMS),
                    MuscleReference.DEADLIFT,
                )
            MovementPattern.LEG_ISOLATION ->
                reviewed(
                    setOf(MuscleGroup.QUADRICEPS),
                    setOf(MuscleGroup.GLUTES, MuscleGroup.CORE),
                    MuscleReference.SQUAT,
                )
            MovementPattern.JUMP ->
                reviewed(
                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.CALVES),
                    setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CORE),
                    MuscleReference.JUMPING_JACK,
                )
            MovementPattern.CARRY ->
                reviewed(
                    setOf(MuscleGroup.FOREARMS),
                    setOf(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.CORE),
                    MuscleReference.FARMERS_CARRY,
                )
            MovementPattern.SLED ->
                reviewed(
                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                    setOf(MuscleGroup.CORE, MuscleGroup.SHOULDERS),
                    MuscleReference.SQUAT,
                )
            MovementPattern.RUN ->
                reviewed(
                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                    setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.CORE),
                    MuscleReference.RUNNING,
                )
            MovementPattern.ROW ->
                reviewed(
                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                    setOf(MuscleGroup.UPPER_BACK, MuscleGroup.LATS, MuscleGroup.CORE),
                    MuscleReference.ROWING,
                )
            MovementPattern.BIKE ->
                reviewed(
                    setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES),
                    setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES),
                    MuscleReference.CYCLING,
                )
            MovementPattern.SKI ->
                reviewed(
                    setOf(MuscleGroup.LATS, MuscleGroup.TRICEPS),
                    setOf(MuscleGroup.CORE, MuscleGroup.QUADRICEPS),
                    MuscleReference.ROWING,
                )
            MovementPattern.SWIM ->
                reviewed(
                    setOf(MuscleGroup.LATS, MuscleGroup.SHOULDERS),
                    setOf(MuscleGroup.CORE, MuscleGroup.TRICEPS),
                    MuscleReference.SWIMMING,
                )
            MovementPattern.MOBILITY ->
                when (movementId) {
                    "a_skip", "b_skip", "ankling_drill" ->
                        reviewed(setOf(MuscleGroup.CALVES), setOf(MuscleGroup.QUADRICEPS, MuscleGroup.HAMSTRINGS), MuscleReference.RUNNING)
                    "carioca" ->
                        reviewed(
                            setOf(MuscleGroup.GLUTES, MuscleGroup.QUADRICEPS),
                            setOf(MuscleGroup.ADDUCTORS, MuscleGroup.CORE),
                            MuscleReference.LUNGE,
                        )
                    "cat_cow", "thoracic_open_book", "quadruped_thoracic_rotation" ->
                        reviewed(setOf(MuscleGroup.UPPER_BACK), setOf(MuscleGroup.CORE, MuscleGroup.OBLIQUES), MuscleReference.ROW)
                    "ninety_ninety_hip_switch", "hip_flexor_stretch", "couch_stretch" ->
                        reviewed(setOf(MuscleGroup.HIP_FLEXORS), setOf(MuscleGroup.GLUTES), MuscleReference.LUNGE)
                    "pigeon_stretch", "figure_four_stretch" ->
                        reviewed(setOf(MuscleGroup.GLUTES), setOf(MuscleGroup.HIP_FLEXORS), MuscleReference.HIP_THRUST)
                    "hamstring_stretch" ->
                        reviewed(setOf(MuscleGroup.HAMSTRINGS), setOf(MuscleGroup.HIP_FLEXORS), MuscleReference.DEADLIFT)
                    "calf_wall_stretch", "soleus_stretch", "ankle_knee_to_wall" ->
                        reviewed(setOf(MuscleGroup.CALVES), setOf(MuscleGroup.QUADRICEPS), MuscleReference.CALF_RAISE)
                    "adductor_rockback" ->
                        reviewed(setOf(MuscleGroup.ADDUCTORS), setOf(MuscleGroup.GLUTES, MuscleGroup.CORE), MuscleReference.LUNGE)
                    "lunge_with_rotation" ->
                        reviewed(
                            setOf(MuscleGroup.GLUTES, MuscleGroup.HIP_FLEXORS),
                            setOf(MuscleGroup.QUADRICEPS, MuscleGroup.OBLIQUES),
                            MuscleReference.LUNGE,
                        )
                    "inchworm" ->
                        reviewed(setOf(MuscleGroup.SHOULDERS, MuscleGroup.CORE), setOf(MuscleGroup.HAMSTRINGS), MuscleReference.PRESS)
                    "wrist_rock" ->
                        reviewed(setOf(MuscleGroup.FOREARMS), setOf(MuscleGroup.SHOULDERS), MuscleReference.PUSH_UP)
                    "shoulder_pass_through", "wall_slide", "prone_swimmer", "arm_circle" ->
                        reviewed(setOf(MuscleGroup.SHOULDERS), setOf(MuscleGroup.UPPER_BACK), MuscleReference.LATERAL_RAISE)
                    "child_pose_lat_stretch" ->
                        reviewed(setOf(MuscleGroup.LATS), setOf(MuscleGroup.UPPER_BACK), MuscleReference.PULL_UP)
                    "doorway_pec_stretch" ->
                        reviewed(setOf(MuscleGroup.CHEST), setOf(MuscleGroup.SHOULDERS), MuscleReference.BENCH)
                    "neck_rotation" ->
                        reviewed(setOf(MuscleGroup.UPPER_BACK), setOf(MuscleGroup.SHOULDERS), MuscleReference.LATERAL_RAISE)
                    "leg_swing_front_back" ->
                        reviewed(setOf(MuscleGroup.HIP_FLEXORS), setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES), MuscleReference.LUNGE)
                    "leg_swing_lateral" ->
                        reviewed(setOf(MuscleGroup.GLUTES), setOf(MuscleGroup.ADDUCTORS, MuscleGroup.HIP_FLEXORS), MuscleReference.LUNGE)
                    "hip_circle" ->
                        reviewed(setOf(MuscleGroup.HIP_FLEXORS, MuscleGroup.GLUTES), setOf(MuscleGroup.CORE), MuscleReference.LUNGE)
                    else ->
                        reviewed(setOf(MuscleGroup.CORE), setOf(MuscleGroup.GLUTES, MuscleGroup.HIP_FLEXORS), MuscleReference.SIT_UP)
                }
            MovementPattern.FULL_BODY ->
                when (movementId) {
                    "db_clean_and_press" ->
                        reviewed(
                            setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.SHOULDERS),
                            setOf(MuscleGroup.TRICEPS, MuscleGroup.UPPER_BACK, MuscleGroup.CORE),
                            MuscleReference.PRESS,
                        )
                    "db_thruster", "kb_thruster" ->
                        reviewed(
                            setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.SHOULDERS),
                            setOf(MuscleGroup.TRICEPS, MuscleGroup.CORE),
                            MuscleReference.PRESS,
                        )
                    "db_devil_press" ->
                        reviewed(
                            setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.CHEST, MuscleGroup.TRICEPS),
                            setOf(MuscleGroup.SHOULDERS, MuscleGroup.CORE, MuscleGroup.HAMSTRINGS),
                            MuscleReference.PUSH_UP,
                        )
                    "turkish_get_up" ->
                        reviewed(
                            setOf(MuscleGroup.SHOULDERS, MuscleGroup.CORE, MuscleGroup.HIP_FLEXORS),
                            setOf(MuscleGroup.GLUTES, MuscleGroup.QUADRICEPS),
                            MuscleReference.PRESS,
                        )
                    "med_ball_slam" ->
                        reviewed(
                            setOf(MuscleGroup.SHOULDERS, MuscleGroup.LATS, MuscleGroup.CORE),
                            setOf(MuscleGroup.GLUTES, MuscleGroup.QUADRICEPS),
                            MuscleReference.PRESS,
                        )
                    "med_ball_rotational_throw" ->
                        reviewed(
                            setOf(MuscleGroup.OBLIQUES, MuscleGroup.CORE),
                            setOf(MuscleGroup.SHOULDERS, MuscleGroup.CHEST),
                            MuscleReference.PRESS,
                        )
                    "skin_the_cat" ->
                        reviewed(
                            setOf(MuscleGroup.SHOULDERS, MuscleGroup.LATS, MuscleGroup.CORE),
                            setOf(MuscleGroup.BICEPS),
                            MuscleReference.PULL_UP,
                        )
                    "tire_flip" ->
                        reviewed(
                            setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.UPPER_BACK),
                            setOf(MuscleGroup.BICEPS, MuscleGroup.FOREARMS, MuscleGroup.CORE),
                            MuscleReference.DEADLIFT,
                        )
                    "bear_crawl" ->
                        reviewed(
                            setOf(MuscleGroup.SHOULDERS, MuscleGroup.QUADRICEPS, MuscleGroup.CORE),
                            setOf(MuscleGroup.TRICEPS, MuscleGroup.CHEST),
                            MuscleReference.PUSH_UP,
                        )
                    "crab_walk" ->
                        reviewed(
                            setOf(MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS, MuscleGroup.CORE),
                            setOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS),
                            MuscleReference.PRESS,
                        )
                    else ->
                        reviewed(
                            setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.CHEST),
                            setOf(MuscleGroup.UPPER_BACK, MuscleGroup.SHOULDERS, MuscleGroup.CORE),
                            MuscleReference.SQUAT,
                        )
                }
        }
    }

    fun forMovement(stableId: String): MovementMuscleProfile = entries[stableId] ?: customUnknown

    fun forSession(blocks: Iterable<dev.trainingplus.core.model.WorkoutBlock>): WorkoutMuscleOverview =
        overview(blocks.flatMap { block -> block.items.map { it.movement } })

    fun overview(stableIds: Iterable<String>): WorkoutMuscleOverview {
        val profiles = stableIds.distinct().map(::forMovement)
        val primary = profiles.flatMap { it.primary }.toSet()
        return WorkoutMuscleOverview(
            primary,
            profiles.flatMap { it.secondary }.toSet() - primary,
            profiles.count { it.status == MuscleMappingStatus.UNKNOWN },
        )
    }
}
