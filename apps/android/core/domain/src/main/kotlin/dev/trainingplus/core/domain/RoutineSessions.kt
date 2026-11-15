package dev.trainingplus.core.domain

import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat

internal enum class RoutineZone(val rpe: String) {
    RECOVERY("2-3"),
    EASY("3-4"),
    STEADY("5-6"),
    THRESHOLD("6-7"),
    HARD("7"),
    VERY_HARD("8-9"),
}

internal class CardioPlan(val block: WorkoutBlock, val kind: RoutineKind, val summary: String, val minutes: Int)

internal class Modality(
    val easy: String,
    val threshold: String,
    val vo2: String,
    val sprint: String,
    val surge: String,
    val recovery: String,
    val warm: List<String>,
    val cool: List<String>,
    val outdoor: Boolean,
)

private class Scheme(
    val kind: RoutineKind,
    val effort: RoutineZone,
    val recovery: RoutineZone?,
    val workSeconds: Int,
    val restSeconds: Int,
    val maxRounds: Int,
)

/** Effort-based (RPE and talk test) running, cycling, rowing and conditioning sessions; no pace targets are invented. */
internal object RoutineCardio {
    private val bodyWarm = listOf("march_in_place", "arm_circle", "hip_circle", "leg_swing_front_back")
    private val bodyCool = listOf("arm_circle", "hip_circle")

    fun modality(
        place: RoutinePlace,
        equipment: RoutineEquipment?,
        avoidImpact: Boolean,
    ): Modality =
        when {
            equipment == RoutineEquipment.STATIONARY_BIKE ->
                Modality(
                    "bike", "bike_sweet_spot_interval", "bike_vo2_interval", "bike_sprint_interval", "cadence_spin",
                    "bike_recovery_spin", listOf("bike_recovery_spin", "cadence_spin"), listOf("bike_recovery_spin"), false,
                )
            equipment == RoutineEquipment.BICYCLE ->
                Modality(
                    "bike_endurance_ride", "bike_endurance_ride", "bike_endurance_ride", "bike_endurance_ride",
                    "bike_endurance_ride", "bike_endurance_ride", listOf("bike_endurance_ride"), listOf("bike_endurance_ride"), true,
                )
            equipment == RoutineEquipment.ROWER ->
                Modality(
                    "row_steady_state", "row", "row_power_interval", "row_power_interval", "row", "row_low_rate",
                    listOf("row_low_rate", "row_legs_only"), listOf("row_low_rate"), false,
                )
            equipment == RoutineEquipment.TREADMILL && avoidImpact ->
                Modality(
                    "fast_walk", "fast_walk", "fast_walk", "fast_walk", "fast_walk", "fast_walk",
                    listOf("fast_walk", "leg_swing_front_back", "hip_circle"), listOf("fast_walk", "hip_circle"), false,
                )
            equipment == RoutineEquipment.TREADMILL ->
                Modality(
                    "treadmill_run", "treadmill_run", "treadmill_run", "treadmill_run", "treadmill_run", "fast_walk",
                    listOf("fast_walk", "leg_swing_front_back", "hip_circle"), listOf("fast_walk", "hip_circle"), false,
                )
            place == RoutinePlace.OUTDOOR && avoidImpact ->
                Modality(
                    "fast_walk", "fast_walk", "fast_walk", "fast_walk", "fast_walk", "fast_walk",
                    listOf("fast_walk", "leg_swing_front_back", "hip_circle"), listOf("fast_walk", "hip_circle"), true,
                )
            place == RoutinePlace.OUTDOOR ->
                Modality(
                    "easy_jog", "tempo_run", "track_repeat", "hill_repeat", "fartlek_run", "recovery_jog",
                    listOf("easy_jog", "leg_swing_front_back", "hip_circle"), listOf("recovery_jog", "hip_circle"), true,
                )
            avoidImpact ->
                Modality(
                    "march_in_place", "lateral_shuffle", "lateral_shuffle", "lateral_shuffle", "lateral_shuffle",
                    "march_in_place", bodyWarm, bodyCool, false,
                )
            else ->
                Modality(
                    "march_in_place", "high_knees", "mountain_climber", "jumping_jack", "jumping_jack", "march_in_place",
                    bodyWarm, bodyCool, false,
                )
        }

    private fun scheme(
        intensity: RoutineIntensity,
        variant: Int,
        minutes: Int,
    ): Scheme {
        val first = variant == 0
        return when (intensity) {
            RoutineIntensity.EASY ->
                if (first) {
                    Scheme(RoutineKind.AEROBIC, RoutineZone.EASY, null, 0, 0, 1)
                } else {
                    Scheme(RoutineKind.FARTLEK, RoutineZone.STEADY, RoutineZone.EASY, 60, 120, 99)
                }
            RoutineIntensity.MODERATE ->
                when {
                    !first -> Scheme(RoutineKind.FARTLEK, RoutineZone.HARD, RoutineZone.EASY, 120, 120, 10)
                    minutes <= 15 -> Scheme(RoutineKind.THRESHOLD, RoutineZone.THRESHOLD, null, 0, 0, 1)
                    minutes <= 20 -> Scheme(RoutineKind.THRESHOLD, RoutineZone.THRESHOLD, RoutineZone.RECOVERY, 480, 120, 2)
                    minutes <= 35 -> Scheme(RoutineKind.THRESHOLD, RoutineZone.THRESHOLD, RoutineZone.RECOVERY, 540, 120, 3)
                    else -> Scheme(RoutineKind.THRESHOLD, RoutineZone.THRESHOLD, RoutineZone.RECOVERY, 720, 180, 3)
                }
            RoutineIntensity.CHALLENGING ->
                when {
                    !first ->
                        Scheme(RoutineKind.INTERVALS, RoutineZone.VERY_HARD, RoutineZone.RECOVERY, 60, 60, if (minutes <= 35) 15 else 20)
                    minutes <= 15 -> Scheme(RoutineKind.INTERVALS, RoutineZone.VERY_HARD, RoutineZone.RECOVERY, 120, 60, 5)
                    minutes <= 20 -> Scheme(RoutineKind.INTERVALS, RoutineZone.VERY_HARD, RoutineZone.RECOVERY, 180, 60, 5)
                    minutes <= 35 -> Scheme(RoutineKind.INTERVALS, RoutineZone.VERY_HARD, RoutineZone.RECOVERY, 180, 120, 6)
                    else -> Scheme(RoutineKind.INTERVALS, RoutineZone.VERY_HARD, RoutineZone.RECOVERY, 240, 180, 6)
                }
        }
    }

    fun build(
        m: Modality,
        intensity: RoutineIntensity,
        variant: Int,
        available: Int,
        t: RoutineText,
    ): CardioPlan {
        val s = scheme(intensity, variant, available)
        val effortKey =
            when (s.kind) {
                RoutineKind.AEROBIC -> m.easy
                RoutineKind.FARTLEK -> m.surge
                RoutineKind.THRESHOLD -> m.threshold
                else -> if (variant == 0) m.vo2 else m.sprint
            }
        val recoveryKey = if (s.kind == RoutineKind.FARTLEK) m.easy else m.recovery
        val continuous = s.recovery == null
        val cycleMinutes = (s.workSeconds + s.restSeconds) / 60
        val rounds = if (continuous) 1 else (available / cycleMinutes).coerceIn(1, s.maxRounds)
        val minutes = if (continuous) available else rounds * cycleMinutes
        val workSeconds = if (continuous) available * 60 else s.workSeconds
        val title = t.title(s.kind)
        val summary =
            if (s.recovery == null) {
                "$title · ${t.duration(workSeconds)} · RPE ${s.effort.rpe}"
            } else {
                "$title · $rounds × (${t.duration(workSeconds)} RPE ${s.effort.rpe} + " +
                    "${t.duration(s.restSeconds)} RPE ${s.recovery.rpe})"
            }
        val items =
            buildList {
                add(Prescription(effortKey, durationSec = workSeconds))
                if (s.recovery != null) add(Prescription(recoveryKey, durationSec = s.restSeconds))
            }
        val note =
            listOfNotNull(t.about(s.kind), t.explain(s.effort), s.recovery?.let { t.explain(it) }).joinToString(" ")
        val block =
            WorkoutBlock(
                WorkoutFormat.ENDURANCE,
                if (m.outdoor) ScoreType.DISTANCE_TIME else ScoreType.TIME,
                items,
                rounds = if (continuous) null else rounds,
                durationSec = minutes * 60,
                label = summary,
                note = note,
            )
        return CardioPlan(block, s.kind, summary, minutes)
    }
}

internal object RoutineBlocks {
    val strengthWarm = listOf("march_in_place", "arm_circle", "hip_circle", "leg_swing_front_back")
    val strengthCool = listOf("arm_circle", "hip_circle")

    private fun emom(
        label: String,
        minutes: Int,
        keys: List<String>,
        seconds: Int,
        note: String,
    ) = WorkoutBlock(
        WorkoutFormat.EMOM,
        ScoreType.COMPLETION,
        keys.map { Prescription(it, durationSec = seconds) },
        rounds = minutes,
        durationSec = minutes * 60,
        intervalSec = 60,
        label = label,
        note = note,
    )

    fun warmUp(
        minutes: Int,
        keys: List<String>,
        strength: Boolean,
        t: RoutineText,
    ): WorkoutBlock =
        emom(
            t("Warm-up", "Calentamiento", "Escalfament", "Riscaldamento"),
            minutes,
            keys,
            30,
            if (strength) {
                t(
                    "Mobilise for 30 s each minute and rest the remainder. Then do 2-3 lighter ramp-up sets of your first " +
                        "exercise before the working sets; use any extra time to prepare calmly.",
                    "Movilidad 30 s cada minuto y descansa el resto. Después haz 2-3 series de aproximación más ligeras del " +
                        "primer ejercicio antes de las series efectivas; usa el tiempo extra para prepararte con calma.",
                    "Mobilitat 30 s cada minut i descansa la resta. Després fes 2-3 sèries d'aproximació més lleugeres del " +
                        "primer exercici abans de les sèries efectives; usa el temps extra per preparar-te amb calma.",
                    "Mobilità 30 s ogni minuto e riposa il resto. Poi fai 2-3 serie di avvicinamento più leggere del primo " +
                        "esercizio prima delle serie di lavoro; usa il tempo extra per prepararti con calma.",
                )
            } else {
                t(
                    "Start very easy and rise gradually to RPE 3-4. Rotate the listed movements for 30 s each minute and rest " +
                        "the remainder; extra time here means a calmer warm-up.",
                    "Empieza muy suave y sube poco a poco hasta RPE 3-4. Rota los movimientos de la lista 30 s cada minuto y " +
                        "descansa el resto; el tiempo extra es para un calentamiento más tranquilo.",
                    "Comença molt suau i puja poc a poc fins a RPE 3-4. Rota els moviments de la llista 30 s cada minut i " +
                        "descansa la resta; el temps extra és per a un escalfament més tranquil.",
                    "Parti molto piano e sali gradualmente fino a RPE 3-4. Ruota i movimenti della lista per 30 s ogni minuto e " +
                        "riposa il resto; il tempo extra serve a un riscaldamento più calmo.",
                )
            },
        )

    fun coolDown(
        minutes: Int,
        keys: List<String>,
        t: RoutineText,
    ): WorkoutBlock =
        emom(
            t("Cool-down", "Vuelta a la calma", "Tornada a la calma", "Defaticamento"),
            minutes,
            keys,
            40,
            t(
                "Slow down gradually, breathe comfortably and keep moving gently for 40 s each minute. Do not force range " +
                    "of motion.",
                "Reduce el ritmo poco a poco, respira con calma y sigue moviéndote suave 40 s cada minuto. No fuerces la " +
                    "amplitud.",
                "Redueix el ritme a poc a poc, respira amb calma i continua movent-te suau 40 s cada minut. No forcis " +
                    "l'amplitud.",
                "Rallenta gradualmente, respira con calma e continua a muoverti piano per 40 s ogni minuto. Non forzare " +
                    "l'ampiezza.",
            ),
        )
}

internal class StrengthPlan(
    val blocks: List<WorkoutBlock>,
    val lifts: List<RoutineLift>,
    val sets: Int,
    val minutes: Int,
    val summary: String,
)

/** Sets, reps and rest by % of 1RM for barbell lifts and by RPE for everything else. */
internal object RoutineStrength {
    private val percentLifts = setOf("back_squat", "bench_press", "deadlift", "strict_press")

    private class Tier(val sets: Int, val reps: Int, val percent: Int)

    private class Entry(val key: String, val tier: Tier, val percent: Boolean, val cap: Int, var sets: Int)

    private fun main(
        intensity: RoutineIntensity,
        variant: Int,
    ): Tier =
        when (intensity) {
            RoutineIntensity.EASY -> if (variant == 0) Tier(3, 8, 60) else Tier(3, 6, 65)
            RoutineIntensity.MODERATE -> if (variant == 0) Tier(4, 6, 70) else Tier(5, 5, 75)
            RoutineIntensity.CHALLENGING -> if (variant == 0) Tier(5, 3, 85) else Tier(4, 5, 80)
        }

    private fun secondary(
        intensity: RoutineIntensity,
        variant: Int,
    ): Tier =
        when (intensity) {
            RoutineIntensity.EASY -> if (variant == 0) Tier(3, 10, 50) else Tier(3, 8, 55)
            RoutineIntensity.MODERATE -> if (variant == 0) Tier(3, 8, 65) else Tier(4, 6, 70)
            RoutineIntensity.CHALLENGING -> if (variant == 0) Tier(4, 5, 75) else Tier(3, 6, 70)
        }

    private fun accessory(
        intensity: RoutineIntensity,
        variant: Int,
    ): Tier = Tier(3, listOf(12, 10, 8)[intensity.ordinal] - 2 * variant, 0)

    private fun rest(intensity: RoutineIntensity): Int = listOf(90, 120, 180)[intensity.ordinal]

    private fun rpe(intensity: RoutineIntensity): Int = listOf(6, 7, 8)[intensity.ordinal]

    fun pool(
        equipment: RoutineEquipment?,
        focus: RoutineFocus?,
    ): List<String> {
        val f = focus ?: RoutineFocus.FULL
        return when (equipment) {
            RoutineEquipment.BARBELL ->
                when (f) {
                    RoutineFocus.UPPER -> listOf("bench_press", "barbell_row", "strict_press", "barbell_curl", "push_up")
                    RoutineFocus.LOWER ->
                        listOf("back_squat", "romanian_deadlift", "barbell_reverse_lunge", "barbell_hip_thrust", "glute_bridge")
                    RoutineFocus.FULL ->
                        listOf("back_squat", "bench_press", "deadlift", "barbell_row", "strict_press", "barbell_reverse_lunge")
                }
            RoutineEquipment.DUMBBELLS ->
                when (f) {
                    RoutineFocus.UPPER ->
                        listOf("db_floor_press", "single_arm_db_row", "db_shoulder_press", "db_lateral_raise", "db_biceps_curl", "push_up")
                    RoutineFocus.LOWER ->
                        listOf("db_front_squat", "db_romanian_deadlift", "db_reverse_lunge", "glute_bridge", "db_split_squat")
                    RoutineFocus.FULL ->
                        listOf("db_front_squat", "db_floor_press", "db_romanian_deadlift", "single_arm_db_row", "db_shoulder_press")
                }
            RoutineEquipment.GYM_MACHINES ->
                when (f) {
                    RoutineFocus.UPPER -> listOf("machine_chest_press", "machine_row", "machine_shoulder_press", "lat_pulldown", "push_up")
                    RoutineFocus.LOWER -> listOf("leg_press", "machine_hip_abduction", "leg_extension", "seated_leg_curl", "glute_bridge")
                    RoutineFocus.FULL ->
                        listOf(
                            "leg_press",
                            "machine_chest_press",
                            "machine_row",
                            "machine_shoulder_press",
                            "seated_leg_curl",
                            "lat_pulldown",
                        )
                }
            RoutineEquipment.PULL_UP_BAR ->
                if (f == RoutineFocus.FULL) {
                    listOf("air_squat", "pull_up", "push_up", "walking_lunge", "inverted_row", "glute_bridge")
                } else {
                    listOf("pull_up", "push_up", "inverted_row", "pike_push_up", "scapular_pull_up")
                }
            else ->
                when (f) {
                    RoutineFocus.UPPER -> listOf("push_up", "pike_push_up", "diamond_push_up", "hand_release_push_up", "scapular_push_up")
                    RoutineFocus.LOWER -> listOf("air_squat", "walking_lunge", "glute_bridge", "single_leg_glute_bridge")
                    RoutineFocus.FULL ->
                        listOf("air_squat", "push_up", "walking_lunge", "glute_bridge", "pike_push_up", "single_leg_glute_bridge")
                }
        }
    }

    fun build(
        a: RoutineAnswers,
        variant: Int,
        availableMinutes: Int,
        t: RoutineText,
    ): StrengthPlan {
        val intensity = requireNotNull(a.intensity)
        val restSeconds = rest(intensity)
        val target = rpe(intensity)
        val cost = restSeconds + 45
        var remaining = availableMinutes * 60
        val entries = mutableListOf<Entry>()
        var percentCount = 0
        for (key in pool(a.equipment, a.focus)) {
            val percent = key in percentLifts
            val tier =
                when {
                    !percent -> accessory(intensity, variant)
                    percentCount == 0 -> main(intensity, variant)
                    else -> secondary(intensity, variant)
                }
            val cap = if (key == "deadlift") 3 else tier.sets + 1
            var sets = minOf(tier.sets, cap, remaining / cost)
            if (entries.isEmpty()) sets = maxOf(sets, 2)
            if (sets < 2) break
            if (percent) percentCount++
            entries += Entry(key, tier, percent, cap, sets)
            remaining -= sets * cost
        }
        var grew = true
        while (grew && remaining >= cost) {
            grew = false
            for (entry in entries) {
                if (remaining >= cost && entry.sets < entry.cap) {
                    entry.sets++
                    remaining -= cost
                    grew = true
                }
            }
        }
        val totalSets = entries.sumOf { it.sets }
        val minutes = (totalSets * cost + 59) / 60
        val blocks =
            entries.map { e ->
                val clock = t.clock(restSeconds)
                val label =
                    if (e.percent) "${e.sets} × ${e.tier.reps} @ ${e.tier.percent} % 1RM" else "${e.sets} × ${e.tier.reps} · RPE $target"
                val note =
                    if (e.percent) {
                        t(
                            "Load = ${e.tier.percent} % of your 1RM (best single repetition). Do 2-3 lighter ramp-up sets first. " +
                                "If technique slows or breaks, lower the load. Rest between sets: $clock.",
                            "Carga = ${e.tier.percent} % de tu 1RM (mejor repetición única). Haz antes 2-3 series de aproximación " +
                                "más ligeras. Si la técnica se frena o falla, baja la carga. Descanso entre series: $clock.",
                            "Càrrega = ${e.tier.percent} % del teu 1RM (millor repetició única). Fes abans 2-3 sèries d'aproximació " +
                                "més lleugeres. Si la tècnica es frena o falla, baixa la càrrega. Descans entre sèries: $clock.",
                            "Carico = ${e.tier.percent} % del tuo 1RM (miglior ripetizione singola). Fai prima 2-3 serie di " +
                                "avvicinamento più leggere. Se la tecnica rallenta o cede, riduci il carico. " +
                                "Recupero tra le serie: $clock.",
                        )
                    } else {
                        t(
                            "Choose a load that leaves about ${10 - target} reps in reserve (RPE $target). Move with control. " +
                                "Rest between sets: $clock.",
                            "Elige una carga que deje unas ${10 - target} repeticiones en reserva (RPE $target). Muévete con " +
                                "control. Descanso entre series: $clock.",
                            "Tria una càrrega que deixi unes ${10 - target} repeticions en reserva (RPE $target). Mou-te amb " +
                                "control. Descans entre sèries: $clock.",
                            "Scegli un carico che lasci circa ${10 - target} ripetizioni di riserva (RPE $target). Muoviti con " +
                                "controllo. Recupero tra le serie: $clock.",
                        )
                    }
                WorkoutBlock(
                    WorkoutFormat.STRENGTH,
                    ScoreType.LOAD_SETS,
                    listOf(Prescription(e.key, reps = e.tier.reps)),
                    rounds = e.sets,
                    restBetweenRoundsSec = restSeconds,
                    label = label,
                    note = note,
                    recordActualSets = true,
                )
            }
        val lifts = entries.filter { it.percent }.map { RoutineLift(it.key, it.sets, it.tier.reps, it.tier.percent) }
        val summary =
            if (lifts.isEmpty()) {
                t(
                    "All exercises by RPE $target (about ${10 - target} reps in reserve) · $totalSets sets",
                    "Todos los ejercicios por RPE $target (unas ${10 - target} repeticiones en reserva) · $totalSets series",
                    "Tots els exercicis per RPE $target (unes ${10 - target} repeticions en reserva) · $totalSets sèries",
                    "Tutti gli esercizi per RPE $target (circa ${10 - target} ripetizioni di riserva) · $totalSets serie",
                )
            } else {
                t(
                    "Barbell lifts by % of 1RM, the rest by RPE $target · $totalSets sets",
                    "Básicos con barra por % del 1RM, el resto por RPE $target · $totalSets series",
                    "Bàsics amb barra per % de l'1RM, la resta per RPE $target · $totalSets sèries",
                    "Alzate con bilanciere per % dell'1RM, il resto per RPE $target · $totalSets serie",
                )
            }
        return StrengthPlan(blocks, lifts, totalSets, minutes, summary)
    }
}
