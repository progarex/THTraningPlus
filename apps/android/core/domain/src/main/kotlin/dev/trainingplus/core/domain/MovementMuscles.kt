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
    LOWER_BACK("Lower back", "Zona lumbar"),
    GLUTES("Glutes", "Glúteos"),
    QUADRICEPS("Quadriceps", "Cuádriceps"),
    HAMSTRINGS("Hamstrings", "Isquiotibiales"),
    CALVES("Calves", "Pantorrillas"),
    HIP_FLEXORS("Hip flexors", "Flexores de cadera"),
    ;

    fun label(spanish: Boolean): String = if (spanish) this.spanish else english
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
    const val VERSION = 1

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

            fun unknown(
                ids: List<String>,
                note: String,
            ) {
                ids.forEach { id ->
                    require(put(id, MovementMuscleProfile(MuscleMappingStatus.UNKNOWN, reviewNote = note)) == null)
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
            unknown(
                listOf("clean_and_jerk", "power_clean_and_jerk", "snatch", "squat_snatch", "power_snatch"),
                "Multi-phase Olympic lifts: phase-specific primary/secondary review deferred rather than flattening to full body.",
            )
            unknown(
                listOf("squat_clean", "power_clean", "hang_power_clean", "db_squat_clean", "db_split_clean", "sdhp"),
                "Explosive pull/catch mechanics need a variation-specific review; no broad posterior-chain assignment.",
            )
            unknown(
                listOf("jumping_pull_up", "burpee_pull_up", "muscle_up", "rope_climb", "ring_dip"),
                "Assistance, transition, grip or ring technique is not specified sufficiently for this reference set.",
            )
            unknown(
                listOf("run", "run_backwards", "plate_run", "outdoor-hike", "outdoor-walk", "outdoor-trail-run"),
                "Gait/terrain/load vary; the available review does not establish a defensible primary/secondary split.",
            )
            unknown(
                listOf("row", "row_cal", "ski", "ski_cal", "bike_cal"),
                "Ergometer-specific stroke and arm/leg contribution require their own review; calories are a scoring unit.",
            )
            unknown(
                listOf("double_under", "box_jump", "burpee_box_jump", "burpee", "bar_facing_burpee", "burpee_broad_jump"),
                "Jump and/or burpee phases need a variation-specific review; no inference from a display name.",
            )
            unknown(
                listOf("ghd_sit_up", "back_extension", "kte", "t2b"),
                "Range, hip/trunk contribution and possible kipping need a separate review from ordinary sit-ups.",
            )
            unknown(
                listOf("db_burpee_deadlift", "sled_push", "sled_pull", "farmers_carry"),
                "Combined movement or unspecified implement/technique; no reviewed primary/secondary split yet.",
            )
            put(
                "rest",
                MovementMuscleProfile(
                    MuscleMappingStatus.NOT_APPLICABLE,
                    reviewNote = "Recovery interval, not a prescribed exercise.",
                ),
            )
        }

    fun forMovement(stableId: String): MovementMuscleProfile = entries[stableId] ?: customUnknown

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
