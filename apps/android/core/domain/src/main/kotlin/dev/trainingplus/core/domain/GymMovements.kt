package dev.trainingplus.core.domain

import dev.trainingplus.core.domain.Discipline.BODYBUILDING
import dev.trainingplus.core.domain.Discipline.CALISTHENICS
import dev.trainingplus.core.domain.Discipline.FUNCTIONAL
import dev.trainingplus.core.domain.Discipline.HYROX
import dev.trainingplus.core.domain.GymEquipment.BARBELL
import dev.trainingplus.core.domain.GymEquipment.CABLE
import dev.trainingplus.core.domain.GymEquipment.DUMBBELL
import dev.trainingplus.core.domain.GymEquipment.KETTLEBELL
import dev.trainingplus.core.domain.GymEquipment.MACHINE
import dev.trainingplus.core.domain.GymEquipment.PULL_UP_BAR
import dev.trainingplus.core.domain.MuscleGroup.ADDUCTORS
import dev.trainingplus.core.domain.MuscleGroup.BICEPS
import dev.trainingplus.core.domain.MuscleGroup.CALVES
import dev.trainingplus.core.domain.MuscleGroup.CHEST
import dev.trainingplus.core.domain.MuscleGroup.CORE
import dev.trainingplus.core.domain.MuscleGroup.FOREARMS
import dev.trainingplus.core.domain.MuscleGroup.GLUTES
import dev.trainingplus.core.domain.MuscleGroup.HAMSTRINGS
import dev.trainingplus.core.domain.MuscleGroup.HIP_FLEXORS
import dev.trainingplus.core.domain.MuscleGroup.LATS
import dev.trainingplus.core.domain.MuscleGroup.LOWER_BACK
import dev.trainingplus.core.domain.MuscleGroup.OBLIQUES
import dev.trainingplus.core.domain.MuscleGroup.QUADRICEPS
import dev.trainingplus.core.domain.MuscleGroup.SHOULDERS
import dev.trainingplus.core.domain.MuscleGroup.TRICEPS
import dev.trainingplus.core.domain.MuscleGroup.UPPER_BACK
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.domain.MovementPattern as P
import dev.trainingplus.core.domain.MuscleReference as R

/** Main implement of a gym movement, used to group the catalogue for search and filters. */
enum class GymEquipment { MACHINE, CABLE, DUMBBELL, KETTLEBELL, BARBELL, PULL_UP_BAR }

/** Gym movement with its implement and movement-specific qualitative muscle roles. */
data class GymMovement(
    val equipment: GymEquipment,
    val expansion: ExpansionMovement,
    val primary: Set<MuscleGroup>,
    val secondary: Set<MuscleGroup>,
    val reference: R,
) {
    val key: String get() = expansion.movement.key
}

private class Roles(
    val primary: Set<MuscleGroup>,
    val secondary: Set<MuscleGroup>,
    val reference: R,
)

private const val WL = "WEIGHTLIFTING"
private const val GYM = "GYMNASTICS"
private const val STRONG = "STRONGMAN"

private val BB = setOf(BODYBUILDING)
private val BF = setOf(BODYBUILDING, FUNCTIONAL)
private val FN = setOf(FUNCTIONAL)
private val FH = setOf(FUNCTIONAL, HYROX)
private val CB = setOf(CALISTHENICS, BODYBUILDING)
private val CF = setOf(CALISTHENICS, FUNCTIONAL)
private val CA = setOf(CALISTHENICS)

private val QUAD_PRESS = Roles(setOf(QUADRICEPS, GLUTES), setOf(ADDUCTORS, HAMSTRINGS), R.SQUAT)
private val FREE_SQUAT = Roles(setOf(QUADRICEPS, GLUTES), setOf(ADDUCTORS, CORE, LOWER_BACK), R.SQUAT)
private val SUMO_SQUAT = Roles(setOf(QUADRICEPS, GLUTES, ADDUCTORS), setOf(HAMSTRINGS, CORE), R.SQUAT)
private val QUAD_ISO = Roles(setOf(QUADRICEPS), emptySet(), R.SQUAT)
private val LEG_CURL = Roles(setOf(HAMSTRINGS), setOf(CALVES), R.DEADLIFT)
private val THRUST = Roles(setOf(GLUTES), setOf(HAMSTRINGS, QUADRICEPS, CORE), R.HIP_THRUST)
private val KICKBACK = Roles(setOf(GLUTES), setOf(HAMSTRINGS, LOWER_BACK), R.HIP_THRUST)
private val ABDUCTION = Roles(setOf(GLUTES), emptySet(), R.HIP_THRUST)
private val ADDUCTION = Roles(setOf(ADDUCTORS), emptySet(), R.LUNGE)
private val CALF = Roles(setOf(CALVES), emptySet(), R.CALF_RAISE)
private val LUNGE_ROLES = Roles(setOf(QUADRICEPS, GLUTES), setOf(HAMSTRINGS, ADDUCTORS, CORE), R.LUNGE)
private val CURTSY = Roles(setOf(GLUTES, QUADRICEPS), setOf(ADDUCTORS, HAMSTRINGS, CORE), R.LUNGE)
private val COSSACK = Roles(setOf(ADDUCTORS, QUADRICEPS, GLUTES), setOf(HAMSTRINGS, CORE), R.LUNGE)
private val STEP = Roles(setOf(QUADRICEPS, GLUTES), setOf(HAMSTRINGS, CALVES, CORE), R.STEP_UP)
private val PULL_FLOOR = Roles(setOf(GLUTES, HAMSTRINGS, LOWER_BACK), setOf(QUADRICEPS, UPPER_BACK, FOREARMS), R.DEADLIFT)
private val WIDE_PULL = Roles(setOf(GLUTES, HAMSTRINGS, UPPER_BACK), setOf(LOWER_BACK, QUADRICEPS, FOREARMS), R.DEADLIFT)
private val SUITCASE = Roles(setOf(GLUTES, HAMSTRINGS, OBLIQUES), setOf(QUADRICEPS, FOREARMS, LOWER_BACK), R.DEADLIFT)
private val RDL = Roles(setOf(HAMSTRINGS, GLUTES), setOf(LOWER_BACK, FOREARMS, CORE), R.DEADLIFT)
private val SINGLE_RDL = Roles(setOf(HAMSTRINGS, GLUTES), setOf(LOWER_BACK, CORE, ADDUCTORS), R.DEADLIFT)
private val BACK_EXT = Roles(setOf(LOWER_BACK, GLUTES, HAMSTRINGS), emptySet(), R.DEADLIFT)
private val HIP_EXT = Roles(setOf(GLUTES, HAMSTRINGS), setOf(LOWER_BACK), R.HIP_THRUST)
private val CHEST_PRESS = Roles(setOf(CHEST), setOf(TRICEPS, SHOULDERS), R.BENCH)
private val INCLINE = Roles(setOf(CHEST, SHOULDERS), setOf(TRICEPS), R.BENCH)
private val CLOSE_PRESS = Roles(setOf(TRICEPS, CHEST), setOf(SHOULDERS), R.BENCH)
private val FLOOR_PRESS = Roles(setOf(CHEST, TRICEPS), setOf(SHOULDERS, CORE), R.BENCH)
private val FLY = Roles(setOf(CHEST), setOf(SHOULDERS), R.BENCH)
private val OVERHEAD = Roles(setOf(SHOULDERS, TRICEPS), setOf(UPPER_BACK, CORE), R.PRESS)
private val SEATED_OVERHEAD = Roles(setOf(SHOULDERS, TRICEPS), setOf(UPPER_BACK), R.PRESS)
private val BOTTOMS_UP = Roles(setOf(SHOULDERS, FOREARMS), setOf(TRICEPS, CORE, UPPER_BACK), R.PRESS)
private val PUSH_PRESS = Roles(setOf(SHOULDERS, TRICEPS), setOf(QUADRICEPS, GLUTES, CORE), R.PRESS)
private val LATERAL = Roles(setOf(SHOULDERS), setOf(UPPER_BACK), R.LATERAL_RAISE)
private val FRONT_RAISE = Roles(setOf(SHOULDERS), setOf(CHEST, CORE), R.LATERAL_RAISE)
private val UPRIGHT = Roles(setOf(SHOULDERS, UPPER_BACK), setOf(BICEPS, FOREARMS), R.LATERAL_RAISE)
private val REAR_DELT = Roles(setOf(SHOULDERS, UPPER_BACK), emptySet(), R.ROW)
private val ROTATOR = Roles(setOf(SHOULDERS), setOf(UPPER_BACK), R.LATERAL_RAISE)
private val PULLDOWN = Roles(setOf(LATS), setOf(BICEPS, UPPER_BACK, FOREARMS), R.PULL_UP)
private val SUPINE_PULLDOWN = Roles(setOf(LATS, BICEPS), setOf(UPPER_BACK, FOREARMS), R.PULL_UP)
private val SUPPORTED_ROW = Roles(setOf(UPPER_BACK, LATS), setOf(BICEPS, SHOULDERS, FOREARMS), R.ROW)
private val BENT_ROW = Roles(setOf(UPPER_BACK, LATS), setOf(BICEPS, LOWER_BACK, HAMSTRINGS, FOREARMS), R.ROW)
private val PLANK_ROW = Roles(setOf(UPPER_BACK, LATS), setOf(BICEPS, CORE, OBLIQUES, FOREARMS), R.ROW)
private val HIGH_PULL = Roles(setOf(UPPER_BACK, SHOULDERS), setOf(GLUTES, HAMSTRINGS, BICEPS), R.ROW)
private val PULLOVER = Roles(setOf(LATS, CHEST), setOf(TRICEPS, CORE), R.PULL_UP)
private val SHRUG = Roles(setOf(UPPER_BACK), setOf(FOREARMS), R.ROW)
private val DIP = Roles(setOf(TRICEPS, CHEST), setOf(SHOULDERS), R.PUSH_UP)
private val TRICEPS_ISO = Roles(setOf(TRICEPS), emptySet(), R.TRICEPS_PUSHDOWN)
private val JM = Roles(setOf(TRICEPS), setOf(CHEST, SHOULDERS), R.BENCH)
private val CURL = Roles(setOf(BICEPS), setOf(FOREARMS), R.CURL)
private val HAMMER = Roles(setOf(BICEPS, FOREARMS), emptySet(), R.CURL)
private val REVERSE_CURL = Roles(setOf(FOREARMS, BICEPS), emptySet(), R.CURL)
private val WRIST = Roles(setOf(FOREARMS), emptySet(), R.CURL)
private val CRUNCH = Roles(setOf(CORE), setOf(OBLIQUES), R.SIT_UP)
private val ROTATION = Roles(setOf(OBLIQUES, CORE), setOf(SHOULDERS, GLUTES), R.SIT_UP)
private val SIDE_BEND = Roles(setOf(OBLIQUES), setOf(CORE, LOWER_BACK), R.SIT_UP)
private val ROLLOUT = Roles(setOf(CORE), setOf(LATS, SHOULDERS, HIP_FLEXORS), R.SIT_UP)
private val SWING = Roles(setOf(GLUTES, HAMSTRINGS), setOf(LOWER_BACK, CORE, FOREARMS, SHOULDERS), R.SWING)
private val KB_CLEAN = Roles(setOf(GLUTES, HAMSTRINGS), setOf(QUADRICEPS, UPPER_BACK, FOREARMS, CORE), R.SWING)
private val SNATCH = Roles(setOf(GLUTES, HAMSTRINGS, SHOULDERS), setOf(UPPER_BACK, QUADRICEPS, CORE, FOREARMS), R.SWING)
private val WINDMILL = Roles(setOf(OBLIQUES, SHOULDERS), setOf(CORE, HAMSTRINGS, GLUTES), R.PRESS)
private val HALO = Roles(setOf(SHOULDERS), setOf(CORE, UPPER_BACK, TRICEPS), R.PRESS)
private val AROUND = Roles(setOf(CORE, OBLIQUES), setOf(SHOULDERS, FOREARMS), R.SIT_UP)
private val CARRY = Roles(setOf(FOREARMS, UPPER_BACK), setOf(CORE, OBLIQUES, SHOULDERS), R.FARMERS_CARRY)
private val GRIP_CARRY = Roles(setOf(FOREARMS, SHOULDERS), setOf(CORE, UPPER_BACK, OBLIQUES), R.FARMERS_CARRY)
private val PULL_UP = Roles(setOf(LATS, UPPER_BACK), setOf(BICEPS, FOREARMS, CORE), R.PULL_UP)
private val CHIN_UP = Roles(setOf(LATS, BICEPS), setOf(UPPER_BACK, FOREARMS, CORE), R.PULL_UP)
private val GRIP_PULL = Roles(setOf(LATS, FOREARMS), setOf(UPPER_BACK, BICEPS, CORE), R.PULL_UP)
private val HANG = Roles(setOf(FOREARMS, LATS), setOf(SHOULDERS, CORE), R.PULL_UP)
private val FLEXED_HANG = Roles(setOf(BICEPS, LATS), setOf(FOREARMS, UPPER_BACK), R.PULL_UP)
private val LEG_RAISE = Roles(setOf(CORE, HIP_FLEXORS), setOf(FOREARMS, OBLIQUES), R.SIT_UP)
private val OBLIQUE_RAISE = Roles(setOf(OBLIQUES, CORE), setOf(HIP_FLEXORS, FOREARMS), R.SIT_UP)
private val LEVER = Roles(setOf(LATS, CORE), setOf(UPPER_BACK, SHOULDERS, FOREARMS), R.PULL_UP)

@Suppress("LongParameterList")
private fun gym(
    equipment: GymEquipment,
    key: String,
    en: String,
    es: String,
    pattern: P,
    disciplines: Set<Discipline>,
    roles: Roles,
    rx: Pair<Double, Double>? = null,
    measure: Measure = Measure.REPS,
    category: String = WL,
): GymMovement =
    GymMovement(
        equipment,
        move(key, en, es, measure, category, pattern, disciplines, rx?.first, rx?.second),
        roles.primary,
        roles.secondary,
        roles.reference,
    )

/**
 * Gym-floor catalogue (machines, cables, free weights and pull-up bar), added in expansion version 4.
 * Paired dumbbell/kettlebell loads are PER HAND; machine and cable loads are omitted as incomparable.
 * Weighted bar loads are the added external load. Muscle roles are qualitative, not measured activation.
 */
object GymMovements {
    val all: List<GymMovement> =
        listOf(
            gym(MACHINE, "horizontal_leg_press", "Seated horizontal leg press", "Prensa horizontal sentado", P.SQUAT, BB, QUAD_PRESS),
            gym(MACHINE, "reverse_hack_squat", "Reverse hack squat", "Sentadilla hack inversa", P.SQUAT, BB, QUAD_PRESS),
            gym(MACHINE, "pendulum_squat", "Pendulum squat", "Sentadilla péndulo", P.SQUAT, BB, QUAD_PRESS),
            gym(MACHINE, "v_squat_machine", "V-squat machine", "Sentadilla en máquina V", P.SQUAT, BB, QUAD_PRESS),
            gym(
                MACHINE,
                "single_leg_extension",
                "Single-leg extension",
                "Extensión de cuádriceps a una pierna",
                P.LEG_ISOLATION,
                BB,
                QUAD_ISO,
            ),
            gym(MACHINE, "hip_thrust_machine", "Machine hip thrust", "Hip thrust en máquina", P.HINGE, BB, THRUST),
            gym(MACHINE, "glute_kickback_machine", "Machine glute kickback", "Patada de glúteo en máquina", P.HINGE, BB, KICKBACK),
            gym(
                MACHINE,
                "seated_calf_raise_machine",
                "Seated calf raise machine",
                "Elevación de talones sentado en máquina",
                P.CALVES,
                BB,
                CALF,
            ),
            gym(MACHINE, "smith_squat", "Smith machine squat", "Sentadilla en máquina Smith", P.SQUAT, BB, QUAD_PRESS),
            gym(
                MACHINE,
                "smith_split_squat",
                "Smith machine split squat",
                "Sentadilla dividida en máquina Smith",
                P.LUNGE,
                BB,
                LUNGE_ROLES,
            ),
            gym(MACHINE, "smith_hip_thrust", "Smith machine hip thrust", "Hip thrust en máquina Smith", P.HINGE, BB, THRUST),
            gym(
                MACHINE,
                "smith_romanian_deadlift",
                "Smith machine Romanian deadlift",
                "Peso muerto rumano en máquina Smith",
                P.HINGE,
                BB,
                RDL,
            ),
            gym(MACHINE, "smith_calf_raise", "Smith machine calf raise", "Elevación de talones en máquina Smith", P.CALVES, BB, CALF),
            gym(
                MACHINE,
                "smith_bench_press",
                "Smith machine bench press",
                "Press de banca en máquina Smith",
                P.HORIZONTAL_PUSH,
                BB,
                CHEST_PRESS,
            ),
            gym(
                MACHINE,
                "smith_incline_press",
                "Smith machine incline press",
                "Press inclinado en máquina Smith",
                P.HORIZONTAL_PUSH,
                BB,
                INCLINE,
            ),
            gym(
                MACHINE,
                "smith_shoulder_press",
                "Smith machine shoulder press",
                "Press de hombros en máquina Smith",
                P.VERTICAL_PUSH,
                BB,
                SEATED_OVERHEAD,
            ),
            gym(MACHINE, "smith_shrug", "Smith machine shrug", "Encogimientos en máquina Smith", P.SHOULDER_ISOLATION, BB, SHRUG),
            gym(
                MACHINE,
                "incline_machine_press",
                "Incline chest press machine",
                "Press inclinado en máquina",
                P.HORIZONTAL_PUSH,
                BB,
                INCLINE,
            ),
            gym(
                MACHINE,
                "decline_machine_press",
                "Decline chest press machine",
                "Press declinado en máquina",
                P.HORIZONTAL_PUSH,
                BB,
                CHEST_PRESS,
            ),
            gym(
                MACHINE,
                "plate_loaded_lat_pulldown",
                "Plate-loaded lat pulldown",
                "Jalón en máquina de discos",
                P.VERTICAL_PULL,
                BB,
                PULLDOWN,
            ),
            gym(
                MACHINE,
                "chest_supported_machine_row",
                "Chest-supported machine row",
                "Remo en máquina con apoyo de pecho",
                P.HORIZONTAL_PULL,
                BB,
                SUPPORTED_ROW,
            ),
            gym(
                MACHINE,
                "chest_supported_t_bar_row",
                "Chest-supported T-bar row",
                "Remo en T con apoyo de pecho",
                P.HORIZONTAL_PULL,
                BB,
                SUPPORTED_ROW,
            ),
            gym(MACHINE, "machine_high_row", "Machine high row", "Remo alto en máquina", P.HORIZONTAL_PULL, BB, PULLDOWN),
            gym(MACHINE, "machine_low_row", "Machine low row", "Remo bajo en máquina", P.HORIZONTAL_PULL, BB, SUPPORTED_ROW),
            gym(MACHINE, "machine_pullover", "Pullover machine", "Pullover en máquina", P.VERTICAL_PULL, BB, PULLOVER),
            gym(
                MACHINE,
                "assisted_pull_up_machine",
                "Assisted pull-up machine",
                "Dominadas asistidas en máquina",
                P.VERTICAL_PULL,
                CB,
                PULL_UP,
            ),
            gym(MACHINE, "assisted_dip_machine", "Assisted dip machine", "Fondos asistidos en máquina", P.TRICEPS, CB, DIP),
            gym(MACHINE, "seated_dip_machine", "Seated dip machine", "Fondos sentado en máquina", P.TRICEPS, BB, DIP),
            gym(
                MACHINE,
                "machine_triceps_extension",
                "Triceps extension machine",
                "Extensión de tríceps en máquina",
                P.TRICEPS,
                BB,
                TRICEPS_ISO,
            ),
            gym(MACHINE, "machine_preacher_curl", "Preacher curl machine", "Curl predicador en máquina", P.BICEPS, BB, CURL),
            gym(MACHINE, "ab_crunch_machine", "Ab crunch machine", "Crunch abdominal en máquina", P.CORE, BB, CRUNCH),
            gym(MACHINE, "rotary_torso_machine", "Rotary torso machine", "Rotación de torso en máquina", P.CORE, BB, ROTATION),
            gym(MACHINE, "back_extension_45", "45-degree back extension", "Extensión lumbar a 45 grados", P.HINGE, BF, BACK_EXT),
            gym(MACHINE, "ghd_hip_extension", "GHD hip extension", "Extensión de cadera en GHD", P.HINGE, BF, HIP_EXT),
            gym(MACHINE, "reverse_hyperextension", "Reverse hyperextension", "Hiperextensión inversa", P.HINGE, BF, HIP_EXT),
            gym(
                CABLE,
                "wide_grip_lat_pulldown",
                "Wide-grip lat pulldown",
                "Jalón al pecho con agarre ancho",
                P.VERTICAL_PULL,
                BB,
                PULLDOWN,
            ),
            gym(
                CABLE,
                "close_grip_lat_pulldown",
                "Close-grip lat pulldown",
                "Jalón al pecho con agarre estrecho",
                P.VERTICAL_PULL,
                BB,
                PULLDOWN,
            ),
            gym(
                CABLE,
                "reverse_grip_lat_pulldown",
                "Reverse-grip lat pulldown",
                "Jalón al pecho con agarre supino",
                P.VERTICAL_PULL,
                BB,
                SUPINE_PULLDOWN,
            ),
            gym(
                CABLE,
                "wide_grip_cable_row",
                "Wide-grip seated cable row",
                "Remo en polea sentado con agarre ancho",
                P.HORIZONTAL_PULL,
                BB,
                SUPPORTED_ROW,
            ),
            gym(
                CABLE,
                "high_to_low_cable_fly",
                "High-to-low cable fly",
                "Aperturas en polea de arriba hacia abajo",
                P.CHEST_ISOLATION,
                BB,
                FLY,
            ),
            gym(CABLE, "single_arm_cable_fly", "Single-arm cable fly", "Apertura en polea a una mano", P.CHEST_ISOLATION, BB, FLY),
            gym(CABLE, "cable_reverse_fly", "Cable reverse fly", "Aperturas inversas en polea", P.SHOULDER_ISOLATION, BB, REAR_DELT),
            gym(
                CABLE,
                "single_arm_cable_pushdown",
                "Single-arm cable pushdown",
                "Extensión de tríceps en polea a una mano",
                P.TRICEPS,
                BB,
                TRICEPS_ISO,
            ),
            gym(
                CABLE,
                "v_bar_triceps_pushdown",
                "V-bar triceps pushdown",
                "Extensión de tríceps en polea con barra V",
                P.TRICEPS,
                BB,
                TRICEPS_ISO,
            ),
            gym(
                CABLE,
                "reverse_grip_pushdown",
                "Reverse-grip triceps pushdown",
                "Extensión de tríceps en polea con agarre supino",
                P.TRICEPS,
                BB,
                TRICEPS_ISO,
            ),
            gym(CABLE, "cable_triceps_kickback", "Cable triceps kickback", "Patada de tríceps en polea", P.TRICEPS, BB, TRICEPS_ISO),
            gym(CABLE, "rope_hammer_curl", "Rope hammer curl", "Curl martillo con cuerda en polea", P.BICEPS, BB, HAMMER),
            gym(CABLE, "high_cable_curl", "High cable curl", "Curl en polea alta", P.BICEPS, BB, CURL),
            gym(CABLE, "bayesian_cable_curl", "Bayesian cable curl", "Curl bayesiano en polea", P.BICEPS, BB, CURL),
            gym(CABLE, "cable_upright_row", "Cable upright row", "Remo al mentón en polea", P.SHOULDER_ISOLATION, BB, UPRIGHT),
            gym(CABLE, "cable_y_raise", "Cable Y-raise", "Elevación en Y en polea", P.SHOULDER_ISOLATION, BB, REAR_DELT),
            gym(CABLE, "cable_front_raise", "Cable front raise", "Elevación frontal en polea", P.SHOULDER_ISOLATION, BB, FRONT_RAISE),
            gym(CABLE, "cable_shrug", "Cable shrug", "Encogimientos en polea", P.SHOULDER_ISOLATION, BB, SHRUG),
            gym(
                CABLE,
                "cable_external_rotation",
                "Cable external rotation",
                "Rotación externa de hombro en polea",
                P.SHOULDER_ISOLATION,
                BF,
                ROTATOR,
            ),
            gym(CABLE, "low_to_high_cable_chop", "Low-to-high cable chop", "Leñador en polea de abajo hacia arriba", P.CORE, BF, ROTATION),
            gym(
                CABLE,
                "cable_hip_abduction",
                "Standing cable hip abduction",
                "Abducción de cadera de pie en polea",
                P.LEG_ISOLATION,
                BB,
                ABDUCTION,
            ),
            gym(
                CABLE,
                "cable_hip_adduction",
                "Standing cable hip adduction",
                "Aducción de cadera de pie en polea",
                P.LEG_ISOLATION,
                BB,
                ADDUCTION,
            ),
            gym(CABLE, "cable_romanian_deadlift", "Cable Romanian deadlift", "Peso muerto rumano en polea", P.HINGE, BB, RDL),
            gym(
                DUMBBELL,
                "decline_db_press",
                "Decline dumbbell press",
                "Press declinado con mancuernas",
                P.HORIZONTAL_PUSH,
                BB,
                CHEST_PRESS,
                22.5 to 15.0,
            ),
            gym(
                DUMBBELL,
                "neutral_grip_db_press",
                "Neutral-grip dumbbell press",
                "Press con mancuernas con agarre neutro",
                P.HORIZONTAL_PUSH,
                BB,
                CHEST_PRESS,
                22.5 to 15.0,
            ),
            gym(
                DUMBBELL,
                "db_squeeze_press",
                "Dumbbell squeeze press",
                "Press con mancuernas juntas",
                P.HORIZONTAL_PUSH,
                BB,
                CLOSE_PRESS,
                17.5 to 12.5,
            ),
            gym(
                DUMBBELL,
                "decline_db_fly",
                "Decline dumbbell fly",
                "Aperturas declinadas con mancuernas",
                P.CHEST_ISOLATION,
                BB,
                FLY,
                12.5 to 7.5,
            ),
            gym(DUMBBELL, "arnold_press", "Arnold press", "Press Arnold", P.VERTICAL_PUSH, BB, OVERHEAD, 17.5 to 10.0),
            gym(
                DUMBBELL,
                "db_upright_row",
                "Dumbbell upright row",
                "Remo al mentón con mancuernas",
                P.SHOULDER_ISOLATION,
                BB,
                UPRIGHT,
                12.5 to 7.5,
            ),
            gym(
                DUMBBELL,
                "incline_db_y_raise",
                "Incline dumbbell Y-raise",
                "Elevación en Y con mancuernas en banco inclinado",
                P.SHOULDER_ISOLATION,
                BB,
                REAR_DELT,
                5.0 to 3.0,
            ),
            gym(
                DUMBBELL,
                "lean_away_db_lateral_raise",
                "Lean-away dumbbell lateral raise",
                "Elevación lateral inclinada con mancuerna",
                P.SHOULDER_ISOLATION,
                BB,
                LATERAL,
                10.0 to 5.0,
            ),
            gym(DUMBBELL, "db_kroc_row", "Dumbbell kroc row", "Remo Kroc con mancuerna", P.HORIZONTAL_PULL, BB, BENT_ROW, 40.0 to 25.0),
            gym(
                DUMBBELL,
                "db_bent_over_row",
                "Two-arm dumbbell bent-over row",
                "Remo inclinado con dos mancuernas",
                P.HORIZONTAL_PULL,
                BF,
                BENT_ROW,
                25.0 to 15.0,
            ),
            gym(DUMBBELL, "db_high_pull", "Dumbbell high pull", "Tirón alto con mancuernas", P.OLYMPIC, FN, HIGH_PULL, 20.0 to 12.5),
            gym(
                DUMBBELL,
                "db_stiff_leg_deadlift",
                "Dumbbell stiff-leg deadlift",
                "Peso muerto con piernas rígidas con mancuernas",
                P.HINGE,
                BB,
                RDL,
                25.0 to 15.0,
            ),
            gym(DUMBBELL, "db_sumo_squat", "Dumbbell sumo squat", "Sentadilla sumo con mancuerna", P.SQUAT, BF, SUMO_SQUAT, 32.0 to 20.0),
            gym(DUMBBELL, "db_curtsy_lunge", "Dumbbell curtsy lunge", "Zancada cruzada con mancuernas", P.LUNGE, BB, CURTSY, 15.0 to 10.0),
            gym(
                DUMBBELL,
                "db_deficit_reverse_lunge",
                "Dumbbell deficit reverse lunge",
                "Zancada inversa con déficit con mancuernas",
                P.LUNGE,
                BB,
                LUNGE_ROLES,
                17.5 to 12.5,
            ),
            gym(
                DUMBBELL,
                "db_lateral_step_up",
                "Dumbbell lateral step-up",
                "Subida lateral al cajón con mancuernas",
                P.LUNGE,
                BF,
                STEP,
                15.0 to 10.0,
            ),
            gym(DUMBBELL, "zottman_curl", "Zottman curl", "Curl Zottman", P.BICEPS, BB, REVERSE_CURL, 12.5 to 7.5),
            gym(DUMBBELL, "db_spider_curl", "Dumbbell spider curl", "Curl araña con mancuernas", P.BICEPS, BB, CURL, 10.0 to 6.0),
            gym(DUMBBELL, "cross_body_hammer_curl", "Cross-body hammer curl", "Curl martillo cruzado", P.BICEPS, BB, HAMMER, 15.0 to 8.0),
            gym(DUMBBELL, "db_preacher_curl", "Dumbbell preacher curl", "Curl predicador con mancuerna", P.BICEPS, BB, CURL, 12.5 to 7.5),
            gym(
                DUMBBELL,
                "db_skull_crusher",
                "Dumbbell skull crusher",
                "Rompecráneos con mancuernas",
                P.TRICEPS,
                BB,
                TRICEPS_ISO,
                12.5 to 7.5,
            ),
            gym(DUMBBELL, "db_tate_press", "Dumbbell Tate press", "Press Tate con mancuernas", P.TRICEPS, BB, TRICEPS_ISO, 12.5 to 7.5),
            gym(DUMBBELL, "db_wrist_curl", "Dumbbell wrist curl", "Curl de muñeca con mancuerna", P.BICEPS, BB, WRIST, 12.5 to 7.5),
            gym(
                DUMBBELL,
                "db_reverse_wrist_curl",
                "Dumbbell reverse wrist curl",
                "Curl de muñeca invertido con mancuerna",
                P.BICEPS,
                BB,
                WRIST,
                7.5 to 5.0,
            ),
            gym(
                DUMBBELL,
                "db_hang_power_clean",
                "Dumbbell hang power clean",
                "Cargada colgante de potencia con mancuernas",
                P.OLYMPIC,
                FH,
                KB_CLEAN,
                22.5 to 15.0,
            ),
            gym(
                DUMBBELL,
                "db_power_clean",
                "Dumbbell power clean",
                "Cargada de potencia con mancuernas",
                P.OLYMPIC,
                FH,
                KB_CLEAN,
                22.5 to 15.0,
            ),
            gym(
                DUMBBELL,
                "db_hang_snatch",
                "Single-arm dumbbell hang snatch",
                "Arrancada colgante con mancuerna a una mano",
                P.OLYMPIC,
                FN,
                SNATCH,
                22.5 to 15.0,
            ),
            gym(
                DUMBBELL,
                "db_suitcase_deadlift",
                "Dumbbell suitcase deadlift",
                "Peso muerto unilateral con mancuerna",
                P.HINGE,
                BF,
                SUITCASE,
                32.0 to 22.5,
            ),
            gym(
                DUMBBELL,
                "db_farmers_carry",
                "Dumbbell farmer's carry",
                "Paseo del granjero con mancuernas",
                P.CARRY,
                FH,
                CARRY,
                32.0 to 22.5,
                Measure.DISTANCE,
                STRONG,
            ),
            gym(
                DUMBBELL,
                "seated_db_calf_raise",
                "Seated dumbbell calf raise",
                "Elevación de talones sentado con mancuernas",
                P.CALVES,
                BB,
                CALF,
                22.5 to 15.0,
            ),
            gym(DUMBBELL, "db_side_bend", "Dumbbell side bend", "Flexión lateral con mancuerna", P.CORE, BB, SIDE_BEND, 25.0 to 15.0),
            gym(KETTLEBELL, "russian_kb_swing", "Russian kettlebell swing", "Swing ruso con pesa rusa", P.HINGE, FH, SWING, 24.0 to 16.0),
            gym(KETTLEBELL, "double_kb_swing", "Double kettlebell swing", "Swing con dos pesas rusas", P.HINGE, FN, SWING, 24.0 to 16.0),
            gym(
                KETTLEBELL,
                "kb_clean",
                "Single-arm kettlebell clean",
                "Cargada con pesa rusa a una mano",
                P.OLYMPIC,
                FN,
                KB_CLEAN,
                24.0 to 16.0,
            ),
            gym(
                KETTLEBELL,
                "double_kb_clean",
                "Double kettlebell clean",
                "Cargada con dos pesas rusas",
                P.OLYMPIC,
                FN,
                KB_CLEAN,
                24.0 to 16.0,
            ),
            gym(
                KETTLEBELL,
                "kb_push_press",
                "Single-arm kettlebell push press",
                "Push press con pesa rusa a una mano",
                P.VERTICAL_PUSH,
                FN,
                PUSH_PRESS,
                24.0 to 16.0,
            ),
            gym(
                KETTLEBELL,
                "double_kb_press",
                "Double kettlebell strict press",
                "Press estricto con dos pesas rusas",
                P.VERTICAL_PUSH,
                BF,
                OVERHEAD,
                20.0 to 12.0,
            ),
            gym(
                KETTLEBELL,
                "kb_bottoms_up_press",
                "Bottoms-up kettlebell press",
                "Press con pesa rusa invertida",
                P.VERTICAL_PUSH,
                BF,
                BOTTOMS_UP,
                16.0 to 8.0,
            ),
            gym(KETTLEBELL, "kb_windmill", "Kettlebell windmill", "Molino con pesa rusa", P.CORE, FN, WINDMILL, 16.0 to 12.0),
            gym(
                KETTLEBELL,
                "kb_halo",
                "Kettlebell halo",
                "Halo con pesa rusa",
                P.SHOULDER_ISOLATION,
                setOf(FUNCTIONAL, Discipline.WARMUP),
                HALO,
                12.0 to 8.0,
            ),
            gym(
                KETTLEBELL,
                "kb_around_the_world",
                "Kettlebell around-the-world",
                "Vuelta al cuerpo con pesa rusa",
                P.CORE,
                FN,
                AROUND,
                16.0 to 12.0,
            ),
            gym(
                KETTLEBELL,
                "kb_figure_eight",
                "Kettlebell figure-eight",
                "Ocho con pesa rusa entre las piernas",
                P.CORE,
                FN,
                AROUND,
                16.0 to 12.0,
            ),
            gym(
                KETTLEBELL,
                "kb_single_leg_rdl",
                "Kettlebell single-leg Romanian deadlift",
                "Peso muerto rumano a una pierna con pesa rusa",
                P.HINGE,
                BF,
                SINGLE_RDL,
                24.0 to 16.0,
            ),
            gym(
                KETTLEBELL,
                "kb_row",
                "Single-arm kettlebell row",
                "Remo con pesa rusa a una mano",
                P.HORIZONTAL_PULL,
                BF,
                BENT_ROW,
                24.0 to 16.0,
            ),
            gym(
                KETTLEBELL,
                "kb_gorilla_row",
                "Kettlebell gorilla row",
                "Remo gorila con pesas rusas",
                P.HORIZONTAL_PULL,
                FN,
                PLANK_ROW,
                24.0 to 16.0,
            ),
            gym(KETTLEBELL, "kb_high_pull", "Kettlebell high pull", "Tirón alto con pesa rusa", P.OLYMPIC, FN, HIGH_PULL, 24.0 to 16.0),
            gym(
                KETTLEBELL,
                "kb_sumo_deadlift_high_pull",
                "Kettlebell sumo deadlift high pull",
                "Peso muerto sumo con tirón alto con pesa rusa",
                P.OLYMPIC,
                FH,
                HIGH_PULL,
                24.0 to 16.0,
            ),
            gym(
                KETTLEBELL,
                "kb_floor_press",
                "Kettlebell floor press",
                "Press en el suelo con pesa rusa",
                P.HORIZONTAL_PUSH,
                BF,
                FLOOR_PRESS,
                24.0 to 16.0,
            ),
            gym(
                KETTLEBELL,
                "kb_bottoms_up_carry",
                "Bottoms-up kettlebell carry",
                "Transporte con pesa rusa invertida",
                P.CARRY,
                FN,
                GRIP_CARRY,
                16.0 to 8.0,
                Measure.DISTANCE,
                STRONG,
            ),
            gym(
                KETTLEBELL,
                "kb_suitcase_deadlift",
                "Kettlebell suitcase deadlift",
                "Peso muerto unilateral con pesa rusa",
                P.HINGE,
                FN,
                SUITCASE,
                32.0 to 24.0,
            ),
            gym(
                KETTLEBELL,
                "kb_front_rack_reverse_lunge",
                "Kettlebell front-rack reverse lunge",
                "Zancada inversa con pesas rusas en posición frontal",
                P.LUNGE,
                FN,
                LUNGE_ROLES,
                20.0 to 12.0,
            ),
            gym(
                KETTLEBELL,
                "kb_cossack_squat",
                "Kettlebell cossack squat",
                "Sentadilla cosaca con pesa rusa",
                P.LUNGE,
                BF,
                COSSACK,
                16.0 to 12.0,
            ),
            gym(
                KETTLEBELL,
                "double_kb_snatch",
                "Double kettlebell snatch",
                "Arrancada con dos pesas rusas",
                P.OLYMPIC,
                FN,
                SNATCH,
                20.0 to 12.0,
            ),
            gym(BARBELL, "pendlay_row", "Pendlay row", "Remo Pendlay", P.HORIZONTAL_PULL, BF, BENT_ROW, 70.0 to 45.0),
            gym(BARBELL, "barbell_seal_row", "Barbell seal row", "Remo foca con barra", P.HORIZONTAL_PULL, BB, SUPPORTED_ROW, 50.0 to 30.0),
            gym(BARBELL, "meadows_row", "Meadows row", "Remo Meadows", P.HORIZONTAL_PULL, BB, BENT_ROW, 25.0 to 15.0),
            gym(BARBELL, "landmine_rotation", "Landmine rotation", "Rotación con landmine", P.CORE, FN, ROTATION, 10.0 to 5.0),
            gym(
                BARBELL,
                "landmine_reverse_lunge",
                "Landmine reverse lunge",
                "Zancada inversa con landmine",
                P.LUNGE,
                BF,
                LUNGE_ROLES,
                20.0 to 10.0,
            ),
            gym(BARBELL, "jm_press", "JM press", "Press JM", P.TRICEPS, BB, JM, 50.0 to 30.0),
            gym(BARBELL, "z_press", "Barbell Z press", "Press Z con barra", P.VERTICAL_PUSH, BF, OVERHEAD, 40.0 to 25.0),
            gym(
                BARBELL,
                "behind_neck_push_press",
                "Behind-the-neck push press",
                "Push press tras nuca",
                P.VERTICAL_PUSH,
                FN,
                PUSH_PRESS,
                60.0 to 40.0,
            ),
            gym(BARBELL, "pin_squat", "Pin squat", "Sentadilla desde pines", P.SQUAT, BF, FREE_SQUAT, 100.0 to 60.0),
            gym(
                BARBELL,
                "barbell_walking_lunge",
                "Barbell walking lunge",
                "Zancada caminando con barra",
                P.LUNGE,
                BF,
                LUNGE_ROLES,
                60.0 to 40.0,
            ),
            gym(
                BARBELL,
                "barbell_split_squat",
                "Barbell split squat",
                "Sentadilla dividida con barra",
                P.LUNGE,
                BF,
                LUNGE_ROLES,
                60.0 to 40.0,
            ),
            gym(
                BARBELL,
                "snatch_grip_deadlift",
                "Snatch-grip deadlift",
                "Peso muerto con agarre de arrancada",
                P.HINGE,
                BF,
                WIDE_PULL,
                120.0 to 80.0,
            ),
            gym(BARBELL, "stiff_leg_deadlift", "Stiff-leg deadlift", "Peso muerto con piernas rígidas", P.HINGE, BF, RDL, 90.0 to 60.0),
            gym(BARBELL, "paused_deadlift", "Paused deadlift", "Peso muerto con pausa", P.HINGE, BF, PULL_FLOOR, 120.0 to 80.0),
            gym(
                BARBELL,
                "paused_bench_press",
                "Paused bench press",
                "Press de banca con pausa",
                P.HORIZONTAL_PUSH,
                BF,
                CHEST_PRESS,
                80.0 to 45.0,
            ),
            gym(BARBELL, "spoto_press", "Spoto press", "Press Spoto", P.HORIZONTAL_PUSH, BB, CHEST_PRESS, 75.0 to 42.5),
            gym(
                BARBELL,
                "barbell_upright_row",
                "Barbell upright row",
                "Remo al mentón con barra",
                P.SHOULDER_ISOLATION,
                BB,
                UPRIGHT,
                35.0 to 20.0,
            ),
            gym(BARBELL, "barbell_drag_curl", "Barbell drag curl", "Curl arrastre con barra", P.BICEPS, BB, CURL, 30.0 to 17.5),
            gym(BARBELL, "ez_bar_curl", "EZ-bar curl", "Curl con barra Z", P.BICEPS, BB, CURL, 30.0 to 17.5),
            gym(BARBELL, "barbell_wrist_curl", "Barbell wrist curl", "Curl de muñeca con barra", P.BICEPS, BB, WRIST, 30.0 to 20.0),
            gym(
                BARBELL,
                "behind_back_barbell_shrug",
                "Behind-the-back barbell shrug",
                "Encogimientos con barra por detrás",
                P.SHOULDER_ISOLATION,
                BB,
                SHRUG,
                80.0 to 50.0,
            ),
            gym(
                BARBELL,
                "barbell_calf_raise",
                "Standing barbell calf raise",
                "Elevación de talones de pie con barra",
                P.CALVES,
                BB,
                CALF,
                80.0 to 50.0,
            ),
            gym(BARBELL, "barbell_rollout", "Barbell rollout", "Rueda abdominal con barra", P.CORE, BF, ROLLOUT, 20.0 to 20.0),
            gym(
                PULL_UP_BAR,
                "weighted_pull_up",
                "Weighted pull-up",
                "Dominada lastrada",
                P.VERTICAL_PULL,
                CB,
                PULL_UP,
                20.0 to 10.0,
            ),
            gym(
                PULL_UP_BAR,
                "weighted_chin_up",
                "Weighted chin-up",
                "Dominada supina lastrada",
                P.VERTICAL_PULL,
                CB,
                CHIN_UP,
                20.0 to 10.0,
            ),
            gym(
                PULL_UP_BAR,
                "weighted_dead_hang",
                "Weighted dead hang",
                "Suspensión pasiva lastrada",
                P.VERTICAL_PULL,
                CB,
                HANG,
                20.0 to 10.0,
                Measure.TIME,
            ),
            gym(
                PULL_UP_BAR,
                "close_grip_pull_up",
                "Close-grip pull-up",
                "Dominada con agarre estrecho",
                P.VERTICAL_PULL,
                CB,
                PULL_UP,
                category = GYM,
            ),
            gym(
                PULL_UP_BAR,
                "mixed_grip_pull_up",
                "Mixed-grip pull-up",
                "Dominada con agarre mixto",
                P.VERTICAL_PULL,
                CB,
                PULL_UP,
                category = GYM,
            ),
            gym(PULL_UP_BAR, "commando_pull_up", "Commando pull-up", "Dominada comando", P.VERTICAL_PULL, CA, CHIN_UP, category = GYM),
            gym(
                PULL_UP_BAR,
                "typewriter_pull_up",
                "Typewriter pull-up",
                "Dominada máquina de escribir",
                P.VERTICAL_PULL,
                CA,
                PULL_UP,
                category = GYM,
            ),
            gym(PULL_UP_BAR, "explosive_pull_up", "Explosive pull-up", "Dominada explosiva", P.VERTICAL_PULL, CF, PULL_UP, category = GYM),
            gym(PULL_UP_BAR, "towel_pull_up", "Towel-grip pull-up", "Dominada con toalla", P.VERTICAL_PULL, CF, GRIP_PULL, category = GYM),
            gym(
                PULL_UP_BAR,
                "assisted_one_arm_pull_up",
                "Assisted one-arm pull-up",
                "Dominada a una mano asistida",
                P.VERTICAL_PULL,
                CA,
                PULL_UP,
                category = GYM,
            ),
            gym(
                PULL_UP_BAR,
                "negative_chin_up",
                "Negative chin-up",
                "Dominada supina negativa",
                P.VERTICAL_PULL,
                CB,
                CHIN_UP,
                category = GYM,
            ),
            gym(
                PULL_UP_BAR,
                "one_arm_dead_hang",
                "One-arm dead hang",
                "Suspensión pasiva a una mano",
                P.VERTICAL_PULL,
                CA,
                HANG,
                measure = Measure.TIME,
                category = GYM,
            ),
            gym(
                PULL_UP_BAR,
                "flexed_arm_hang",
                "Flexed-arm hang",
                "Suspensión con brazos flexionados",
                P.VERTICAL_PULL,
                CF,
                FLEXED_HANG,
                measure = Measure.TIME,
                category = GYM,
            ),
            gym(
                PULL_UP_BAR,
                "hanging_leg_raise",
                "Hanging leg raise",
                "Elevación de piernas en suspensión",
                P.CORE,
                CB,
                LEG_RAISE,
                category = GYM,
            ),
            gym(PULL_UP_BAR, "strict_toes_to_bar", "Strict toes-to-bar", "Pies a la barra estricto", P.CORE, CF, LEG_RAISE, category = GYM),
            gym(
                PULL_UP_BAR,
                "hanging_l_sit",
                "Hanging L-sit hold",
                "Escuadra en suspensión",
                P.CORE,
                CA,
                LEG_RAISE,
                measure = Measure.TIME,
                category = GYM,
            ),
            gym(
                PULL_UP_BAR,
                "hanging_windshield_wiper",
                "Hanging windshield wiper",
                "Limpiaparabrisas en suspensión",
                P.CORE,
                CA,
                OBLIQUE_RAISE,
                category = GYM,
            ),
            gym(
                PULL_UP_BAR,
                "hanging_oblique_knee_raise",
                "Hanging oblique knee raise",
                "Elevación oblicua de rodillas en suspensión",
                P.CORE,
                CB,
                OBLIQUE_RAISE,
                category = GYM,
            ),
            gym(
                PULL_UP_BAR,
                "advanced_tuck_front_lever",
                "Advanced tuck front lever",
                "Palanca frontal agrupada avanzada",
                P.VERTICAL_PULL,
                CA,
                LEVER,
                measure = Measure.TIME,
                category = GYM,
            ),
            gym(
                PULL_UP_BAR,
                "tuck_front_lever_raise",
                "Tuck front lever raise",
                "Elevación a palanca frontal agrupada",
                P.VERTICAL_PULL,
                CA,
                LEVER,
                category = GYM,
            ),
        )
}
