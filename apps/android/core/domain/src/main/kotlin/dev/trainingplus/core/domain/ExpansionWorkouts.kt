package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat

/**
 * Deterministic, original full sessions (warm-up included) that complement the canonical seed.
 * Every session starts with a "Warm-up" completion block and lasts roughly 15 to 75 minutes.
 */
object ExpansionWorkouts {
    const val WARM_UP = "Warm-up"

    val all: List<LibraryWorkout> by lazy {
        (functional() + stationRace() + bodybuilding() + calisthenics() + running() + cycling() + rowing()).map(::localize)
    }

    private fun localize(workout: LibraryWorkout): LibraryWorkout =
        workout.copy(
            description = workout.description?.let(LocalizedText::canonicalize),
            blocks =
                workout.blocks.map { block ->
                    block.copy(
                        note = block.note?.let(LocalizedText::canonicalize),
                        items = block.items.map { item -> item.copy(note = item.note?.let(LocalizedText::canonicalize)) },
                    )
                },
        )

    fun isWarmUp(block: WorkoutBlock): Boolean = block.label == WARM_UP && block.scoreType == ScoreType.COMPLETION

    /** Planned minutes used for the short / medium / long duration tags. */
    fun plannedMinutes(workout: LibraryWorkout): Int = workout.blocks.sumOf(::blockSeconds) / 60

    private fun blockSeconds(block: WorkoutBlock): Int =
        when (block.format) {
            WorkoutFormat.EMOM, WorkoutFormat.AMRAP -> block.durationSec ?: ((block.rounds ?: 1) * (block.intervalSec ?: 60))
            WorkoutFormat.FOR_TIME -> block.timeCapSec ?: 900
            WorkoutFormat.INTERVALS, WorkoutFormat.TABATA ->
                (block.rounds ?: 1) * ((block.intervalSec ?: 180) + (block.restBetweenRoundsSec ?: 0))
            WorkoutFormat.STRENGTH -> (block.rounds ?: 3) * ((block.restBetweenRoundsSec ?: 90) + 45)
            WorkoutFormat.ENDURANCE -> block.timeCapSec ?: block.durationSec ?: endurance(block)
            else -> 600
        }

    private fun endurance(block: WorkoutBlock): Int =
        block.items.sumOf { item ->
            item.durationSec ?: item.distanceM?.let { metres ->
                val secondsPerKm =
                    when {
                        item.movement in RIDES -> 150.0
                        item.movement.startsWith("row") -> 270.0
                        else -> 360.0
                    }
                (metres / 1000 * secondsPerKm).toInt()
            } ?: 0
        }

    private val RIDES = setOf("bike", "air_bike_distance")

    private val CANONICAL_LOADS =
        mapOf(
            "thruster" to RxLoad(43.0, 30.0),
            "kb_swing" to RxLoad(24.0, 16.0),
            "wall_ball" to RxLoad(9.0, 6.0),
            "power_clean" to RxLoad(61.0, 43.0),
            "hang_power_clean" to RxLoad(61.0, 43.0),
            "deadlift" to RxLoad(102.0, 70.0),
            "push_press" to RxLoad(52.0, 35.0),
            "front_squat" to RxLoad(61.0, 43.0),
            "overhead_squat" to RxLoad(43.0, 30.0),
            "power_snatch" to RxLoad(43.0, 30.0),
            "sdhp" to RxLoad(34.0, 25.0),
            "db_squat_clean" to RxLoad(22.5, 15.0),
            "sandbag_lunge" to RxLoad(20.0, 10.0),
            "farmers_carry" to RxLoad(24.0, 16.0),
            "sled_push" to RxLoad(152.0, 102.0),
            "sled_pull" to RxLoad(103.0, 78.0),
        )

    private val LOADS: Map<String, RxLoad> by lazy {
        CANONICAL_LOADS + ExpansionMovements.all.mapNotNull { move -> move.rxLoadKg?.let { move.movement.key to it } }
    }

    private val BOXES = setOf("box_jump", "burpee_box_jump")

    private fun rx(
        key: String,
        reps: Int? = null,
        metres: Int? = null,
        cal: Int? = null,
        sec: Int? = null,
        note: String? = null,
    ) = Prescription(
        key,
        reps = reps,
        distanceM = metres?.toDouble(),
        calories = cal,
        durationSec = sec,
        rxLoadKg = LOADS[key],
        rxBoxCm = if (key in BOXES) RxLoad(60.0, 50.0) else null,
        note = note,
    )

    private fun bodyweight(
        key: String,
        reps: Int? = null,
        metres: Int? = null,
        sec: Int? = null,
    ) = Prescription(key, reps = reps, distanceM = metres?.toDouble(), durationSec = sec)

    private fun warmUp(
        minutes: Int,
        items: List<Prescription>,
    ) = WorkoutBlock(
        WorkoutFormat.EMOM,
        ScoreType.COMPLETION,
        items,
        rounds = minutes,
        durationSec = minutes * 60,
        intervalSec = 60,
        label = WARM_UP,
        note = "Easy effort: one movement per minute, rotating through the list. / Ritmo suave: un movimiento por minuto, en rotación.",
    )

    private fun strength(
        key: String,
        sets: Int,
        reps: Int,
        restSec: Int,
        note: String,
        label: String? = null,
    ) = WorkoutBlock(
        WorkoutFormat.STRENGTH,
        ScoreType.LOAD_SETS,
        listOf(Prescription(key, reps = reps)),
        rounds = sets,
        restBetweenRoundsSec = restSec,
        label = label,
        note = note,
        recordActualSets = true,
    )

    private fun session(
        id: String,
        name: String,
        category: String,
        blocks: List<WorkoutBlock>,
        tags: List<String>,
        description: String,
    ): LibraryWorkout {
        val draft = LibraryWorkout(id, name, category, blocks = blocks, tags = emptyList(), description = description)
        val minutes = plannedMinutes(draft)
        val length =
            when {
                minutes <= 25 -> "short"
                minutes <= 45 -> "medium"
                else -> "long"
            }
        return draft.copy(
            tags = listOf(length) + tags + "warm-up",
            description =
                LocalizedText.bilingual(
                    "${LocalizedText.pick(description, false)} ~$minutes min incl. warm-up. Scale to your ability.",
                    "${LocalizedText.pick(description, true)} ~$minutes min con calentamiento. Adapta a tu nivel.",
                ),
        )
    }

    private fun <T> List<T>.at(index: Int): T = this[Math.floorMod(index, size)]

    private fun id(
        prefix: String,
        index: Int,
    ) = "xp-$prefix-${(index + 1).toString().padStart(3, '0')}"

    // ---------------------------------------------------------------- Functional fitness

    private val FUNCTIONAL_WARM_UPS =
        listOf(
            listOf(rx("row_cal", cal = 10), bodyweight("inchworm", 5), bodyweight("air_squat", 12), bodyweight("scapular_pull_up", 8)),
            listOf(
                rx("bike_cal", cal = 10),
                bodyweight("lunge_with_rotation", sec = 40),
                bodyweight("hollow_rock", 12),
                bodyweight("band_pull_apart", 15),
            ),
            listOf(rx("ski_cal", cal = 10), bodyweight("cat_cow", sec = 40), bodyweight("glute_bridge", 12), bodyweight("ring_row", 10)),
            listOf(rx("single_under", 80), bodyweight("arm_circle", sec = 30), bodyweight("goblet_squat", 10), bodyweight("bird_dog", 10)),
            listOf(
                rx("run", metres = 200),
                bodyweight("leg_swing_front_back", sec = 40),
                bodyweight("push_up", 10),
                bodyweight("dead_bug", 12),
            ),
            listOf(
                rx("air_bike_cal", cal = 8),
                bodyweight("ninety_ninety_hip_switch", sec = 40),
                bodyweight("shoulder_pass_through", sec = 40),
                bodyweight("squat_jump", 8),
            ),
        )

    private val LIFTS =
        listOf(
            "back_squat", "deadlift", "strict_press", "front_squat", "bench_press", "power_clean", "pause_back_squat",
            "sumo_deadlift", "push_press", "trap_bar_deadlift", "barbell_row", "hang_power_snatch", "barbell_hip_thrust",
            "split_jerk", "pause_front_squat",
        )

    private val SETS = listOf(5 to 5, 5 to 3, 4 to 6, 6 to 2, 3 to 8)

    private val WEIGHTED =
        listOf(
            "thruster", "kb_swing", "wall_ball", "db_snatch", "power_clean", "db_devil_press", "db_thruster", "kb_snatch",
            "hang_power_clean", "db_clean_and_press", "deadlift", "sandbag_clean", "db_push_press", "kb_thruster", "front_squat",
            "db_front_squat", "goblet_squat", "sdhp", "db_reverse_lunge", "med_ball_slam",
        )

    private val GYMNASTIC =
        listOf(
            "pull_up", "push_up", "burpee", "t2b", "box_jump", "hanging_knee_raise", "v_up", "air_squat", "chin_up",
            "parallel_bar_dip", "hand_release_push_up", "burpee_box_jump", "sit_up", "ring_row", "squat_jump", "bar_facing_burpee",
            "lying_leg_raise", "kte",
        )

    private fun mono(index: Int): Prescription =
        listOf(
            rx("row_cal", cal = 15),
            rx("bike_cal", cal = 12),
            rx("run", metres = 400),
            rx("ski_cal", cal = 12),
            rx("air_bike_cal", cal = 12),
            rx("row", metres = 500),
            rx("double_under", 40),
            rx("bike_erg_cal", cal = 15),
            rx("shuttle_run", metres = 200),
        ).at(index)

    private val FUNCTIONAL_NAMES =
        listOf(
            "Granite", "Ember", "Atlas", "Cobalt", "Summit", "Harbor", "Falcon", "Quarry", "Tidal", "Forge", "Nova", "Ridge",
            "Canyon", "Vector", "Pulse",
        )

    private val FUNCTIONAL_STYLES = listOf("Couplet", "Triplet", "Minute Grind", "Chipper", "Ladder", "Repeats")

    private fun functional(): List<LibraryWorkout> =
        (0 until 90).map { index ->
            val style = index % FUNCTIONAL_STYLES.size
            val round = index / FUNCTIONAL_STYLES.size
            val express = index % 5 == 4
            val w1 = WEIGHTED.at(index * 7)
            val w2 = WEIGHTED.at(index * 7 + 9)
            val g1 = GYMNASTIC.at(index * 5 + 3)
            val g2 = GYMNASTIC.at(index * 5 + 11)
            val metcon =
                when (style) {
                    0 ->
                        WorkoutBlock(
                            WorkoutFormat.FOR_TIME,
                            ScoreType.TIME,
                            listOf(rx(w1), rx(g1)),
                            repScheme = listOf(listOf(21, 15, 9), listOf(15, 12, 9), listOf(18, 12, 6)).at(round),
                            timeCapSec = if (express) 600 else 720,
                            label = "Conditioning",
                        )
                    1 ->
                        WorkoutBlock(
                            WorkoutFormat.AMRAP,
                            ScoreType.ROUNDS_REPS,
                            listOf(mono(index), rx(w1, listOf(10, 12, 15).at(round)), rx(g1, listOf(8, 10, 12).at(round + 1))),
                            durationSec = (if (express) 10 else listOf(12, 14, 16, 18, 20).at(round)) * 60,
                            label = "Conditioning",
                        )
                    2 -> {
                        val minutes = if (express) 12 else listOf(16, 20, 24).at(round)
                        WorkoutBlock(
                            WorkoutFormat.EMOM,
                            ScoreType.ROUNDS,
                            listOf(rx(w1, 10), mono(index + 2), rx(g1, 10), bodyweight("plank", sec = 40)),
                            rounds = minutes,
                            durationSec = minutes * 60,
                            intervalSec = 60,
                            label = "Conditioning",
                            note = "Rotate one station per minute. / Rota una estación por minuto.",
                        )
                    }
                    3 ->
                        WorkoutBlock(
                            WorkoutFormat.FOR_TIME,
                            ScoreType.TIME,
                            listOf(
                                mono(index + 4),
                                rx(w1, 30),
                                rx(g1, 40),
                                rx(w2, 30),
                                rx(g2, 40),
                                mono(index + 4),
                            ),
                            timeCapSec = if (express) 900 else 1500,
                            label = "Chipper",
                            note = "Partition the reps however you like. / Divide las repeticiones como quieras.",
                        )
                    4 ->
                        WorkoutBlock(
                            WorkoutFormat.FOR_TIME,
                            ScoreType.TIME,
                            listOf(rx(w2), rx(g2)),
                            repScheme = listOf(listOf(3, 6, 9, 12, 15, 18), listOf(2, 4, 6, 8, 10, 12, 14), listOf(4, 8, 12, 16)).at(round),
                            timeCapSec = if (express) 720 else 900,
                            label = "Ladder",
                        )
                    else ->
                        WorkoutBlock(
                            WorkoutFormat.INTERVALS,
                            ScoreType.EACH_ROUND_TIME,
                            listOf(mono(index + 1), rx(w1, 12), rx(g1, 10)),
                            rounds = if (express) 4 else listOf(5, 6).at(round),
                            intervalSec = 240,
                            restBetweenRoundsSec = 60,
                            label = "Repeats",
                            note = "Log the time of each round. / Registra el tiempo de cada ronda.",
                        )
                }
            val blocks =
                buildList {
                    add(warmUp(if (express) 6 else listOf(8, 10, 12).at(index), FUNCTIONAL_WARM_UPS.at(index)))
                    if (!express && style != 3) {
                        val (sets, reps) = SETS.at(index)
                        add(
                            strength(
                                LIFTS.at(index * 4 + round),
                                sets,
                                reps,
                                if (reps <= 3) 150 else 120,
                                "Build to a heavy, crisp set; keep 1-2 reps in reserve. / " +
                                    "Sube a una serie pesada y limpia; deja 1-2 repeticiones en reserva.",
                                "Strength",
                            ),
                        )
                    }
                    add(metcon)
                    if (!express && index % 3 == 1) {
                        add(
                            WorkoutBlock(
                                WorkoutFormat.EMOM,
                                ScoreType.COMPLETION,
                                listOf(
                                    bodyweight("hollow_hold", sec = 30),
                                    bodyweight("side_plank", sec = 30),
                                    bodyweight("arch_hold", sec = 30),
                                ),
                                rounds = 6,
                                durationSec = 360,
                                intervalSec = 60,
                                label = "Core finisher",
                            ),
                        )
                    }
                }
            session(
                id("fn", index),
                "${FUNCTIONAL_NAMES.at(round)} ${FUNCTIONAL_STYLES[style]}",
                "FUNCTIONAL",
                blocks,
                listOf("functional", FUNCTIONAL_STYLES[style].lowercase()),
                "Functional fitness session / Sesión de entrenamiento funcional.",
            )
        }

    // ---------------------------------------------------------------- Station race (HYROX-style)

    private val STATIONS =
        listOf(
            rx("ski", metres = 1000),
            rx("sled_push", metres = 50),
            rx("sled_pull", metres = 50),
            rx("burpee_broad_jump", metres = 80),
            rx("row", metres = 1000),
            rx("farmers_carry", metres = 200, note = "Per hand / por mano"),
            rx("sandbag_lunge", metres = 100),
            rx("wall_ball", 100),
        )

    private val HALF_STATIONS =
        listOf(
            rx("ski", metres = 500),
            rx("sled_push", metres = 25),
            rx("sled_pull", metres = 25),
            rx("burpee_broad_jump", metres = 40),
            rx("row", metres = 500),
            rx("farmers_carry", metres = 100, note = "Per hand / por mano"),
            rx("sandbag_lunge", metres = 50),
            rx("wall_ball", 50),
        )

    private val STATION_WARM_UP =
        listOf(
            listOf(
                rx("run", metres = 200),
                bodyweight("leg_swing_front_back", sec = 40),
                bodyweight("walking_lunge", 10),
                rx("ski_cal", cal = 8),
            ),
            listOf(rx("row_cal", cal = 10), bodyweight("hip_circle", sec = 40), bodyweight("air_squat", 15), bodyweight("burpee", 5)),
            listOf(rx("easy_jog", metres = 200), bodyweight("carioca", metres = 40), bodyweight("inchworm", 5), rx("wall_ball", 8)),
        )

    private val RACE_NAMES =
        listOf(
            "Iron Mile", "Station Sprint", "Sled City", "Half Race", "Compromised Run",
            "Engine Room", "Roxy Road", "Pacer", "Turnstile", "Relay",
        )

    private fun stationRace(): List<LibraryWorkout> =
        (0 until 40).map { index ->
            val style = index % 4
            val variant = index / 4
            val main =
                when (style) {
                    0 -> {
                        val start = (variant * 2) % 8
                        val picks = (0 until 4).map { HALF_STATIONS.at(start + it * 2 + variant % 2) }
                        WorkoutBlock(
                            WorkoutFormat.FOR_TIME,
                            ScoreType.TIME,
                            picks.flatMap { listOf(rx("run", metres = 1000), it) },
                            timeCapSec = 50 * 60,
                            label = "Race simulation",
                            note = "Run 1 km before every station. / Corre 1 km antes de cada estación.",
                        )
                    }
                    1 ->
                        WorkoutBlock(
                            WorkoutFormat.INTERVALS,
                            ScoreType.EACH_ROUND_TIME,
                            listOf(rx("run", metres = listOf(800, 1000, 600).at(variant)), HALF_STATIONS.at(variant + 3)),
                            rounds = listOf(4, 5, 6).at(variant),
                            intervalSec = 420,
                            restBetweenRoundsSec = 90,
                            label = "Compromised intervals",
                        )
                    2 ->
                        WorkoutBlock(
                            WorkoutFormat.AMRAP,
                            ScoreType.ROUNDS_REPS,
                            listOf(
                                rx("row_cal", cal = 15),
                                rx("burpee_broad_jump", metres = 20),
                                rx("wall_ball", 20),
                                HALF_STATIONS.at(variant).copy(),
                            ),
                            durationSec = listOf(20, 25, 30).at(variant) * 60,
                            label = "Station engine",
                        )
                    else ->
                        WorkoutBlock(
                            WorkoutFormat.FOR_TIME,
                            ScoreType.TIME,
                            STATIONS.drop(variant % 4).take(4).flatMap { listOf(rx("run", metres = 1000), it) },
                            timeCapSec = 60 * 60,
                            label = "Full-distance block",
                            note =
                                "Four of the eight race stations at full distance. / " +
                                    "Cuatro de las ocho estaciones a distancia completa.",
                        )
                }
            val blocks =
                buildList {
                    add(warmUp(listOf(10, 12).at(index), STATION_WARM_UP.at(index)))
                    if (style == 2) {
                        add(
                            WorkoutBlock(
                                WorkoutFormat.EMOM,
                                ScoreType.ROUNDS,
                                listOf(rx("sled_push", metres = 25), rx("sandbag_lunge", metres = 20), rx("ski_cal", cal = 12)),
                                rounds = 12,
                                durationSec = 720,
                                intervalSec = 60,
                                label = "Station skills",
                            ),
                        )
                    }
                    add(main)
                }
            session(
                id("hx", index),
                "${RACE_NAMES.at(variant)} ${listOf("Sim", "Intervals", "Engine", "Long Block")[style]}",
                "HYROX_SIM",
                blocks,
                listOf("hyrox", "station-race"),
                "HYROX-style fitness-race training (unofficial) / Entrenamiento estilo HYROX (no oficial).",
            )
        }

    // ---------------------------------------------------------------- Bodybuilding

    private data class Split(val name: String, val compounds: List<String>, val accessories: List<String>)

    private val SPLITS =
        listOf(
            Split(
                "Push",
                listOf("bench_press", "incline_db_press", "db_shoulder_press", "incline_barbell_press", "seated_db_shoulder_press"),
                listOf(
                    "cable_crossover",
                    "db_lateral_raise",
                    "rope_triceps_pushdown",
                    "db_fly",
                    "overhead_cable_triceps_extension",
                    "cable_lateral_raise",
                ),
            ),
            Split(
                "Pull",
                listOf("barbell_row", "lat_pulldown", "chest_supported_db_row", "t_bar_row", "neutral_grip_pulldown"),
                listOf(
                    "cable_face_pull",
                    "db_biceps_curl",
                    "straight_arm_pulldown",
                    "hammer_curl",
                    "rear_delt_db_fly",
                    "single_arm_cable_row",
                ),
            ),
            Split(
                "Legs",
                listOf("back_squat", "leg_press", "romanian_deadlift", "hack_squat_machine", "front_squat"),
                listOf(
                    "leg_extension",
                    "seated_leg_curl",
                    "standing_calf_raise_machine",
                    "db_reverse_lunge",
                    "lying_leg_curl",
                    "seated_calf_raise",
                ),
            ),
            Split(
                "Upper",
                listOf("bench_press", "barbell_row", "seated_db_shoulder_press", "chin_up", "db_bench_press"),
                listOf(
                    "cable_lateral_raise",
                    "cable_row",
                    "db_biceps_curl",
                    "rope_triceps_pushdown",
                    "reverse_pec_deck",
                    "incline_db_curl",
                ),
            ),
            Split(
                "Lower",
                listOf("trap_bar_deadlift", "belt_squat", "barbell_hip_thrust", "pause_back_squat", "sumo_deadlift"),
                listOf(
                    "rear_foot_elevated_split_squat",
                    "lying_leg_curl",
                    "single_leg_db_calf_raise",
                    "leg_extension",
                    "cable_pull_through",
                    "machine_hip_abduction",
                ),
            ),
            Split(
                "Shoulders & Arms",
                listOf("seated_barbell_press", "close_grip_bench_press", "machine_shoulder_press", "landmine_press", "db_push_press"),
                listOf(
                    "db_lateral_raise",
                    "barbell_curl",
                    "lying_barbell_triceps_extension",
                    "preacher_curl",
                    "db_triceps_kickback",
                    "db_shrug",
                ),
            ),
            Split(
                "Glutes & Hamstrings",
                listOf("barbell_hip_thrust", "romanian_deadlift", "good_morning", "db_romanian_deadlift", "deficit_deadlift"),
                listOf(
                    "cable_glute_kickback",
                    "seated_leg_curl",
                    "single_leg_glute_bridge",
                    "machine_hip_abduction",
                    "nordic_curl",
                    "db_step_up",
                ),
            ),
            Split(
                "Chest & Back",
                listOf("incline_barbell_press", "single_arm_db_row", "db_bench_press", "neutral_grip_pull_up", "decline_bench_press"),
                listOf("pec_deck", "single_arm_lat_pulldown", "low_cable_fly", "db_pullover", "machine_row", "incline_db_fly"),
            ),
            Split(
                "Full Body",
                listOf("front_squat", "db_bench_press", "romanian_deadlift", "lat_pulldown", "landmine_squat"),
                listOf("cable_face_pull", "hammer_curl", "rope_triceps_pushdown", "pallof_press", "db_lateral_raise", "cable_crunch"),
            ),
            Split(
                "Arms & Core",
                listOf("close_grip_bench_press", "chin_up", "parallel_bar_dip", "underhand_barbell_row", "barbell_curl"),
                listOf(
                    "cable_biceps_curl",
                    "overhead_db_triceps_extension",
                    "concentration_curl",
                    "bar_triceps_pushdown",
                    "ab_wheel_rollout",
                    "reverse_crunch",
                ),
            ),
        )

    private val GYM_WARM_UPS =
        listOf(
            listOf(
                rx("bike_cal", cal = 10),
                bodyweight("band_pull_apart", 15),
                bodyweight("thoracic_open_book", sec = 40),
                bodyweight("glute_bridge", 15),
            ),
            listOf(
                rx("row_cal", cal = 10),
                bodyweight("wall_slide", sec = 40),
                bodyweight("goblet_squat", 10),
                bodyweight("band_external_rotation", 12),
            ),
            listOf(
                bodyweight("treadmill_run", metres = 200),
                bodyweight("adductor_rockback", sec = 40),
                bodyweight("scapular_push_up", 10),
                bodyweight("dead_bug", 10),
            ),
        )

    private val VARIANT_NAMES = listOf("Volume", "Strength", "Pump", "Density", "Express")

    private fun bodybuilding(): List<LibraryWorkout> =
        SPLITS.flatMapIndexed { splitIndex, split ->
            VARIANT_NAMES.mapIndexed { variant, variantName ->
                val index = splitIndex * VARIANT_NAMES.size + variant
                val express = variantName == "Express"
                val heavy = variantName == "Strength"
                val compounds = if (express) 1 else 2
                val accessories =
                    if (express) {
                        2
                    } else if (variantName == "Pump") {
                        4
                    } else {
                        3
                    }
                val blocks =
                    buildList {
                        add(warmUp(if (express) 6 else 8, GYM_WARM_UPS.at(index)))
                        repeat(compounds) { n ->
                            add(
                                strength(
                                    split.compounds.at(variant + n * 2),
                                    if (heavy) 5 else 4,
                                    if (heavy) 5 else listOf(8, 6, 10, 8, 8)[variant],
                                    if (heavy) 180 else 120,
                                    "Ramp up over 2-3 sets, then log your top working load. / " +
                                        "Sube en 2-3 series y registra tu carga de trabajo más alta.",
                                ),
                            )
                        }
                        repeat(accessories) { n ->
                            add(
                                strength(
                                    split.accessories.at(variant * 2 + n),
                                    if (variantName == "Density") 4 else 3,
                                    if (variantName == "Pump") 15 else 12,
                                    if (variantName == "Density") 45 else 75,
                                    "Controlled tempo, stop 1-2 reps before failure. / " +
                                        "Tempo controlado, termina a 1-2 repeticiones del fallo.",
                                ),
                            )
                        }
                    }
                session(
                    id("bb", index),
                    "${split.name} $variantName",
                    "BODYBUILDING",
                    blocks,
                    listOf("bodybuilding", "hypertrophy"),
                    "Hypertrophy session / Sesión de hipertrofia: ${split.name}.",
                )
            }
        }

    // ---------------------------------------------------------------- Calisthenics

    private data class Focus(val name: String, val skill: List<Prescription>, val pull: String, val push: String, val legs: String)

    private val FOCUSES =
        listOf(
            Focus(
                "Handstand",
                listOf(bodyweight("wall_handstand_hold", sec = 30), bodyweight("wall_walk", 2)),
                "chin_up",
                "pike_push_up",
                "shrimp_squat",
            ),
            Focus(
                "L-sit",
                listOf(bodyweight("tuck_l_sit_hold", sec = 15), bodyweight("l_sit_hold", sec = 10)),
                "pull_up",
                "parallel_bar_dip",
                "assisted_pistol_squat",
            ),
            Focus(
                "Front Lever",
                listOf(bodyweight("front_lever_tuck", sec = 10), bodyweight("active_hang", sec = 20)),
                "archer_pull_up",
                "diamond_push_up",
                "nordic_curl",
            ),
            Focus(
                "Planche",
                listOf(bodyweight("planche_lean", sec = 20), bodyweight("frog_stand", sec = 20)),
                "feet_elevated_ring_row",
                "pseudo_planche_push_up",
                "shrimp_squat",
            ),
            Focus(
                "Muscle-up",
                listOf(bodyweight("negative_pull_up", 3), bodyweight("straight_bar_dip", 5)),
                "c2b_pull_up",
                "straight_bar_dip",
                "pistol",
            ),
            Focus(
                "Back Lever",
                listOf(bodyweight("back_lever_tuck", sec = 10), bodyweight("skin_the_cat", 3)),
                "wide_grip_pull_up",
                "archer_push_up",
                "reverse_nordic_curl",
            ),
            Focus(
                "Ring Support",
                listOf(bodyweight("ring_support_hold", sec = 20), bodyweight("ring_push_up", 6)),
                "ring_row",
                "ring_dip",
                "assisted_pistol_squat",
            ),
            Focus(
                "Foundations",
                listOf(bodyweight("hollow_hold", sec = 30), bodyweight("arch_hold", sec = 30)),
                "negative_pull_up",
                "incline_push_up",
                "air_squat",
            ),
        )

    private val CALISTHENICS_WARM_UP =
        listOf(
            bodyweight("wrist_rock", sec = 40),
            bodyweight("scapular_pull_up", 8),
            bodyweight("scapular_push_up", 10),
            bodyweight("hollow_rock", 10),
            bodyweight("arch_hold", sec = 20),
            bodyweight("jumping_jack", 30),
        )

    private fun calisthenics(): List<LibraryWorkout> =
        FOCUSES.flatMapIndexed { focusIndex, focus ->
            listOf("Skill", "Strength", "Volume", "Flow", "Express").mapIndexed { variant, variantName ->
                val index = focusIndex * 5 + variant
                val express = variantName == "Express"
                val blocks =
                    buildList {
                        add(warmUp(if (express) 6 else 10, CALISTHENICS_WARM_UP.drop(variant % 3).take(4)))
                        add(
                            WorkoutBlock(
                                WorkoutFormat.EMOM,
                                ScoreType.COMPLETION,
                                focus.skill,
                                rounds = if (express) 6 else 10,
                                durationSec = (if (express) 6 else 10) * 60,
                                intervalSec = 60,
                                label = "Skill practice",
                                note =
                                    "Quality reps only, rest the remainder of each minute. / " +
                                        "Solo repeticiones de calidad; descansa el resto del minuto.",
                            ),
                        )
                        if (!express) {
                            listOf(focus.pull, focus.push).forEach { key ->
                                add(
                                    WorkoutBlock(
                                        WorkoutFormat.INTERVALS,
                                        ScoreType.EACH_ROUND_REPS,
                                        listOf(bodyweight(key, listOf(6, 5, 10, 8, 6)[variant])),
                                        rounds = if (variantName == "Volume") 5 else 4,
                                        intervalSec = 60,
                                        restBetweenRoundsSec = if (variantName == "Strength") 150 else 90,
                                        label = "Strength sets",
                                        note = "Log the reps of each set. / Registra las repeticiones de cada serie.",
                                    ),
                                )
                            }
                        }
                        add(
                            WorkoutBlock(
                                WorkoutFormat.AMRAP,
                                ScoreType.ROUNDS_REPS,
                                listOf(
                                    bodyweight(focus.pull, 5),
                                    bodyweight(focus.push, 8),
                                    bodyweight(focus.legs, 10),
                                    bodyweight("hollow_rock", 12),
                                ),
                                durationSec = (if (express) 8 else listOf(10, 8, 12, 15, 8)[variant]) * 60,
                                label = "Conditioning",
                            ),
                        )
                    }
                session(
                    id("cx", index),
                    "${focus.name} $variantName",
                    "CALISTHENICS",
                    blocks,
                    listOf("calisthenics", "bodyweight"),
                    "Bodyweight skill and strength session / Sesión de habilidad y fuerza con peso corporal.",
                )
            }
        }

    // ---------------------------------------------------------------- Running

    private val RUN_WARM_UP =
        listOf(
            bodyweight("easy_jog", metres = 200),
            bodyweight("leg_swing_front_back", sec = 30),
            bodyweight("a_skip", metres = 30),
            bodyweight("easy_jog", metres = 200),
            bodyweight("b_skip", metres = 30),
            bodyweight("strides", metres = 80),
        )

    private fun gpsRun(
        key: String,
        metres: Int,
        label: String,
        note: String,
    ) = WorkoutBlock(
        WorkoutFormat.ENDURANCE,
        ScoreType.DISTANCE_TIME,
        listOf(bodyweight(key, metres = metres)),
        autoFillFromGps = true,
        label = label,
        note = note,
    )

    private fun running(): List<LibraryWorkout> {
        val easy =
            listOf(3000, 4000, 5000, 6000, 7000, 8000, 10000).map { metres ->
                "Easy ${metres / 1000}K" to
                    gpsRun("easy_jog", metres, "Easy run", "Conversational pace, RPE 3-4. / Ritmo conversacional, RPE 3-4.")
            }
        val tempo =
            listOf(3000, 4000, 5000, 6000, 8000).map { metres ->
                "Tempo ${metres / 1000}K" to
                    gpsRun("tempo_run", metres, "Tempo", "Comfortably hard, RPE 6-7. / Exigente pero controlado, RPE 6-7.")
            }
        val long =
            listOf(10000, 12000, 15000, 18000, 21000).map { metres ->
                "Long Run ${metres / 1000}K" to
                    gpsRun("long_run", metres, "Long run", "Steady and relaxed, RPE 3-4. / Constante y relajado, RPE 3-4.")
            }
        val progression =
            listOf(5000, 6000, 8000).map { metres ->
                "Progression ${metres / 1000}K" to
                    gpsRun(
                        "progression_run", metres, "Progression",
                        "Start easy, finish at tempo effort. / Empieza suave y termina a ritmo tempo.",
                    )
            }
        val fartlek =
            listOf(5000, 6000, 7000).map { metres ->
                "Fartlek ${metres / 1000}K" to
                    gpsRun(
                        "fartlek_run", metres, "Fartlek",
                        "Alternate 1 min hard / 2 min easy by feel. / Alterna 1 min fuerte / 2 min suave.",
                    )
            }
        val track =
            listOf(400 to 8, 800 to 6, 1000 to 5, 1200 to 4, 600 to 6, 400 to 12, 200 to 12, 1600 to 3).map { (metres, rounds) ->
                "Track ${rounds}x$metres" to
                    WorkoutBlock(
                        WorkoutFormat.INTERVALS,
                        ScoreType.EACH_ROUND_TIME,
                        listOf(bodyweight("track_repeat", metres = metres)),
                        rounds = rounds,
                        intervalSec = (metres * 0.24).toInt().coerceAtLeast(45),
                        restBetweenRoundsSec = if (metres >= 800) 120 else 90,
                        label = "Repeats",
                        note = "RPE 8, jog or walk the recoveries. / RPE 8, trota o camina en las recuperaciones.",
                    )
            }
        val hills =
            listOf(60 to 10, 100 to 8, 150 to 6, 200 to 6).map { (metres, rounds) ->
                "Hill Repeats ${rounds}x$metres" to
                    WorkoutBlock(
                        WorkoutFormat.INTERVALS,
                        ScoreType.EACH_ROUND_TIME,
                        listOf(bodyweight("hill_repeat", metres = metres)),
                        rounds = rounds,
                        intervalSec = (metres * 0.3).toInt().coerceAtLeast(30),
                        restBetweenRoundsSec = 90,
                        label = "Hills",
                        note = "Strong uphill, walk or jog back down. / Fuerte en subida, baja caminando o trotando.",
                    )
            }
        val sessions = easy + tempo + long + progression + fartlek + track + hills
        return sessions.mapIndexed { index, (name, main) ->
            session(
                id("rn", index),
                name,
                "RUNNING",
                listOf(
                    warmUp(
                        if (main.format == WorkoutFormat.INTERVALS || main.items.first().movement == "tempo_run") 12 else 8,
                        RUN_WARM_UP,
                    ),
                    main,
                ),
                listOf("running") + if (main.autoFillFromGps) listOf("gps") else emptyList(),
                "Running session; cool down 5-10 min easy. / Sesión de carrera; vuelta a la calma de 5-10 min.",
            )
        }
    }

    // ---------------------------------------------------------------- Cycling

    private val BIKE_WARM_UP =
        listOf(
            bodyweight("cadence_spin", sec = 50),
            bodyweight("bike_recovery_spin", sec = 50),
            bodyweight("single_leg_pedaling_drill", sec = 40),
            bodyweight("cadence_spin", sec = 50),
        )

    private fun cycling(): List<LibraryWorkout> {
        val rides =
            listOf(15000, 20000, 25000, 30000, 35000, 40000, 50000).map { metres ->
                "Ride ${metres / 1000}K" to
                    WorkoutBlock(
                        WorkoutFormat.ENDURANCE,
                        ScoreType.DISTANCE_TIME,
                        listOf(bodyweight("bike", metres = metres)),
                        autoFillFromGps = true,
                        label = "Endurance ride",
                        note = "Steady RPE 3-4, fuel on longer rides. / RPE 3-4 constante; hidrátate en salidas largas.",
                    )
            }

        fun intervals(
            key: String,
            seconds: Int,
            rounds: Int,
            rest: Int,
            label: String,
            note: String,
        ) = WorkoutBlock(
            WorkoutFormat.INTERVALS,
            ScoreType.EACH_ROUND_REPS,
            listOf(bodyweight(key, sec = seconds)),
            rounds = rounds,
            intervalSec = seconds,
            restBetweenRoundsSec = rest,
            label = label,
            note = "$note Log calories or average watts per interval. / Registra calorías o vatios medios por intervalo.",
        )
        val sweetSpot =
            listOf(2 to 900, 3 to 600, 2 to 1200, 3 to 720, 4 to 480).map { (rounds, seconds) ->
                "Sweet Spot ${rounds}x${seconds / 60}" to
                    intervals("bike_sweet_spot_interval", seconds, rounds, 240, "Sweet spot", "RPE 6-7. / RPE 6-7.")
            }
        val vo2 =
            listOf(5 to 180, 4 to 240, 6 to 180, 5 to 240).map { (rounds, seconds) ->
                "VO2 ${rounds}x${seconds / 60}" to intervals("bike_vo2_interval", seconds, rounds, seconds, "VO2", "RPE 8-9. / RPE 8-9.")
            }
        val sprints =
            listOf(8 to 20, 10 to 30, 6 to 30, 12 to 15).map { (rounds, seconds) ->
                "Sprints ${rounds}x$seconds" to
                    intervals(
                        "bike_sprint_interval", seconds, rounds, 120, "Sprints",
                        "All-out, full recovery. / Máximo esfuerzo, recuperación completa.",
                    )
            }
        val climbs =
            listOf(4 to 300, 5 to 240, 3 to 480).map { (rounds, seconds) ->
                "Climb ${rounds}x${seconds / 60}" to
                    intervals(
                        "standing_bike_climb", seconds, rounds, 180, "Climbs",
                        "Low cadence, seated and standing. / Cadencia baja, sentado y de pie.",
                    )
            }
        val airBike =
            listOf(10 to 15, 8 to 20).map { (rounds, calories) ->
                "Air Bike ${rounds}x$calories" to
                    WorkoutBlock(
                        WorkoutFormat.INTERVALS,
                        ScoreType.EACH_ROUND_TIME,
                        listOf(rx("air_bike_cal", cal = calories)),
                        rounds = rounds,
                        intervalSec = 60,
                        restBetweenRoundsSec = 90,
                        label = "Air bike",
                    )
            }
        return (rides + sweetSpot + vo2 + sprints + climbs + airBike).mapIndexed { index, (name, main) ->
            session(
                id("cy", index),
                name,
                "CYCLING",
                listOf(warmUp(if (main.autoFillFromGps) 8 else 12, BIKE_WARM_UP), main),
                listOf("cycling") + if (main.autoFillFromGps) listOf("gps") else listOf("indoor"),
                "Cycling session; spin easy 5-10 min to cool down. / Sesión de ciclismo; 5-10 min suaves al final.",
            )
        }
    }

    // ---------------------------------------------------------------- Rowing

    private val ROW_WARM_UP =
        listOf(
            bodyweight("row_legs_only", metres = 100),
            bodyweight("row_arms_only", metres = 100),
            bodyweight("row_pause_drill", metres = 150),
            bodyweight("row_low_rate", metres = 200),
            bodyweight("child_pose_lat_stretch", sec = 40),
        )

    private fun rowing(): List<LibraryWorkout> {
        val steady =
            listOf(5000, 6000, 8000, 10000).map { metres ->
                "Steady Row ${metres / 1000}K" to
                    WorkoutBlock(
                        WorkoutFormat.ENDURANCE,
                        ScoreType.DISTANCE_TIME,
                        listOf(bodyweight("row", metres = metres)),
                        label = "Steady state",
                        note = "RPE 3-5, rate 18-22. / RPE 3-5, ritmo 18-22.",
                    )
            }
        val tests =
            listOf(500, 1000, 2000, 5000).map { metres ->
                "Row ${if (metres >= 1000) "${metres / 1000}K" else "${metres}m"} Test" to
                    WorkoutBlock(WorkoutFormat.ENDURANCE, ScoreType.TIME, listOf(bodyweight("row", metres = metres)), label = "Time trial")
            }
        val repeats =
            listOf(500 to 6, 500 to 8, 1000 to 4, 250 to 10, 750 to 5, 2000 to 3, 1500 to 3, 300 to 8).map { (metres, rounds) ->
                "Row ${rounds}x$metres" to
                    WorkoutBlock(
                        WorkoutFormat.INTERVALS,
                        ScoreType.EACH_ROUND_TIME,
                        listOf(bodyweight("row_power_interval", metres = metres)),
                        rounds = rounds,
                        intervalSec = (metres * 0.23).toInt(),
                        restBetweenRoundsSec = if (metres >= 1000) 180 else 90,
                        label = "Repeats",
                        note = "RPE 7-8. / RPE 7-8.",
                    )
            }
        val blocks =
            listOf(3 to 480, 4 to 360, 2 to 900, 5 to 300).map { (rounds, seconds) ->
                "Row ${rounds}x${seconds / 60}min" to
                    WorkoutBlock(
                        WorkoutFormat.INTERVALS,
                        ScoreType.EACH_ROUND_REPS,
                        listOf(bodyweight("row_steady_state", sec = seconds)),
                        rounds = rounds,
                        intervalSec = seconds,
                        restBetweenRoundsSec = 120,
                        label = "Pieces",
                        note = "Log metres per piece. / Registra los metros de cada bloque.",
                    )
            }
        val primer =
            WorkoutBlock(
                WorkoutFormat.EMOM,
                ScoreType.COMPLETION,
                listOf(bodyweight("row_steady_state", sec = 40), bodyweight("row_power_interval", metres = 100)),
                rounds = 6,
                durationSec = 360,
                intervalSec = 60,
                label = "Primer",
                note = "Build to test pace; easy between efforts. / Sube al ritmo de test; suave entre esfuerzos.",
            )
        return (steady + tests + repeats + blocks).mapIndexed { index, (name, main) ->
            val primed = if (main.label == "Time trial") listOf(primer, main) else listOf(main)
            session(
                id("rw", index),
                name,
                "ROWING",
                listOf(warmUp(10, ROW_WARM_UP)) + primed,
                listOf("rowing", "indoor"),
                "Indoor rowing session; finish with 5 min easy. / Sesión de remo; termina con 5 min suaves.",
            )
        }
    }
}
