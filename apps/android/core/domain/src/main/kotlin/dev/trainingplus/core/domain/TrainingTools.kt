package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Weekly goal in force from [week]. New goals use [days] x [minutesPerDay]; legacy goals keep a stored weekly [minutes] total.
 * A goal without any value removes the goal from that week onwards.
 */
@Serializable
data class WeeklyGoal(
    val week: String,
    val days: Int? = null,
    val minutes: Int? = null,
    val minutesPerDay: Int? = null,
) {
    val weeklyMinutes: Int? get() = if (days != null && minutesPerDay != null) days * minutesPerDay else minutes
    val isRemoval: Boolean get() = days == null && minutes == null && minutesPerDay == null
}

@Serializable
enum class LongTermKind { LOAD, DISTANCE }

/** [target] is kilograms for [LongTermKind.LOAD] (with a movement key) and metres for [LongTermKind.DISTANCE] (longest run). */
@Serializable
data class LongTermGoal(
    val id: String,
    val kind: LongTermKind,
    val target: Double,
    val createdOn: String,
    val movement: String? = null,
)

/** Manually entered one-repetition maximum used only to turn a prescribed percentage into a load. */
@Serializable
data class OneRmReference(val movement: String, val kg: Double, val date: String)

@Serializable
data class BodyEntry(val date: String, val weightKg: Double? = null, val waistCm: Double? = null)

@Serializable
data class MaterialProfile(
    val id: String,
    val name: String,
    val place: RoutinePlace,
    val equipment: Set<TrainingEquipment> = emptySet(),
    val machineMovements: Set<String> = emptySet(),
)

/** Version 2 adds [WeeklyGoal.minutesPerDay], [longTerm] goals and [maxes]; version 1 files remain readable. */
@Serializable
data class TrainingToolsData(
    val version: Int = 2,
    val goals: List<WeeklyGoal> = emptyList(),
    val body: List<BodyEntry> = emptyList(),
    val profiles: List<MaterialProfile> = emptyList(),
    val activeProfile: String? = null,
    val longTerm: List<LongTermGoal> = emptyList(),
    val maxes: List<OneRmReference> = emptyList(),
)

data class GoalActivity(val id: String, val date: LocalDate, val durationSec: Long?)

data class GoalProgress(val days: Int, val seconds: Long, val unknownDurations: Int, val trainedToday: Boolean = false)

enum class GoalStatus { ACHIEVED, ON_TRACK, BEHIND }

/** Weekly goal pace: [needDays] sessions are still required and [daysLeft] calendar days remain (today only if not trained yet). */
data class GoalPace(
    val status: GoalStatus,
    val doneDays: Int,
    val doneMinutes: Int,
    val targetDays: Int?,
    val targetMinutes: Int?,
    val daysLeft: Int,
    val needDays: Int,
    val unreachable: Boolean,
    val minutesIncomplete: Boolean,
)

object TrainingTools {
    fun week(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** The goal in force during [week]: the latest entry starting on or before it, unless that entry removes the goal. */
    fun goalFor(
        goals: List<WeeklyGoal>,
        week: LocalDate,
    ): WeeklyGoal? = goals.filter { LocalDate.parse(it.week) <= week }.maxByOrNull { it.week }?.takeUnless { it.isRemoval }

    fun pace(
        goal: WeeklyGoal,
        progress: GoalProgress,
        week: LocalDate,
        today: LocalDate,
    ): GoalPace {
        val elapsed = ChronoUnit.DAYS.between(week, today).toInt().coerceIn(0, 7)
        val daysLeft = (7 - elapsed - if (progress.trainedToday && elapsed < 7) 1 else 0).coerceAtLeast(0)
        val doneMinutes = (progress.seconds / 60).toInt()
        val targetDays = goal.days
        val targetMinutes = goal.weeklyMinutes
        val needDays = targetDays?.let { (it - progress.days).coerceAtLeast(0) } ?: 0
        val unreachable = needDays > daysLeft
        val achieved = (targetDays == null || progress.days >= targetDays) && (targetMinutes == null || doneMinutes >= targetMinutes)
        val expectedDays = targetDays?.let { it * elapsed / 7 } ?: 0
        val expectedMinutes =
            when {
                targetMinutes == null -> 0
                goal.minutesPerDay != null && targetDays != null -> goal.minutesPerDay * expectedDays
                else -> targetMinutes * elapsed / 7
            }
        val behind =
            unreachable || progress.days < expectedDays ||
                (progress.unknownDurations == 0 && doneMinutes < expectedMinutes)
        val status =
            when {
                achieved -> GoalStatus.ACHIEVED
                behind -> GoalStatus.BEHIND
                else -> GoalStatus.ON_TRACK
            }
        return GoalPace(
            status, progress.days, doneMinutes, targetDays, targetMinutes, daysLeft, needDays, unreachable && !achieved,
            progress.unknownDurations > 0,
        )
    }

    fun validate(
        data: TrainingToolsData,
        today: LocalDate = LocalDate.now(),
    ) {
        require(data.version in 1..2) { "Unsupported tools data version." }
        require(data.goals.size <= 520 && data.body.size <= 10000 && data.profiles.size <= 20) { "Tools storage limit reached." }
        require(data.longTerm.size <= 50 && data.maxes.size <= 100) { "Tools storage limit reached." }
        require(data.goals.map { it.week }.distinct().size == data.goals.size)
        require(data.body.map { it.date }.distinct().size == data.body.size)
        require(data.profiles.map { it.id }.distinct().size == data.profiles.size)
        data.goals.forEach {
            val date = LocalDate.parse(it.week)
            require(date == week(date) && date <= week(today)) { "Use a current or past week." }
            require(it.days == null || it.days in 1..7) { "Days must be 1-7." }
            require(it.minutes == null || it.minutes in 1..10080) { "Minutes must be 1-10080." }
            require(it.minutesPerDay == null || it.minutesPerDay in 1..600 && it.days != null) { "Minutes per day must be 1-600." }
        }
        LongTermGoals.validate(data, today)
        data.body.forEach {
            require(LocalDate.parse(it.date) <= today) { "Date cannot be in the future." }
            require(it.weightKg != null || it.waistCm != null) { "Enter weight or waist." }
            require(it.weightKg == null || it.weightKg.isFinite() && it.weightKg in 1.0..500.0) { "Weight must be 1-500 kg." }
            require(it.waistCm == null || it.waistCm.isFinite() && it.waistCm in 20.0..300.0) { "Waist must be 20-300 cm." }
        }
        data.profiles.forEach {
            require(it.id.isNotBlank() && it.name.trim().length in 1..50) { "Enter a profile name (1-50 characters)." }
            require(
                it.machineMovements.all { key ->
                    val facts = MovementEquipment.forMovement(key)
                    facts.complete && facts.required.any { kit -> kit == TrainingEquipment.MACHINE || kit == TrainingEquipment.CABLE }
                },
            ) { "Unknown machine movement." }
        }
        require(data.activeProfile == null || data.profiles.any { it.id == data.activeProfile }) { "Active material profile is missing." }
    }

    fun progress(
        activities: List<GoalActivity>,
        week: LocalDate,
        today: LocalDate,
    ): GoalProgress {
        require(week == week(week))
        val completed = activities.distinctBy { it.id }.filter { it.date >= week && it.date < week.plusDays(7) && it.date <= today }
        return GoalProgress(
            completed.map { it.date }.distinct().size,
            completed.sumOf { it.durationSec?.takeIf { seconds -> seconds > 0 } ?: 0L },
            completed.count { it.durationSec == null || it.durationSec <= 0 },
            completed.any { it.date == today },
        )
    }

    fun duration(result: TrainingResult): Long? {
        result.performedDurationSec?.takeIf { it > 0 }?.let { return it }
        val times =
            result.blocks.map {
                when (val score = it.score) {
                    is PerformedScore.Time -> score.seconds
                    is PerformedScore.DistanceTime -> score.seconds
                    is PerformedScore.Capped -> score.seconds.takeIf { score.finished }
                    is PerformedScore.RoundTimes -> score.seconds.sum()
                    else -> null
                }
            }
        return if (times.isNotEmpty() && times.all { it != null && it > 0 }) times.sumOf { requireNotNull(it) } else null
    }
}

object MaterialRules {
    fun fits(
        movement: String,
        profile: MaterialProfile,
    ): Boolean {
        val facts = MovementEquipment.forMovement(movement)
        return facts.complete && profile.equipment.containsAll(facts.required) &&
            (
                facts.required.none { it == TrainingEquipment.MACHINE || it == TrainingEquipment.CABLE } ||
                    movement in profile.machineMovements
            )
    }

    fun fits(
        workout: LibraryWorkout,
        profile: MaterialProfile,
    ): Boolean =
        MovementEquipment.forWorkout(workout).complete &&
            workout.blocks.flatMap { it.items }.all { fits(it.movement, profile) }

    // Small, explicit pattern groups: alternatives require a fresh load and human technique review.
    val families =
        listOf(
            listOf("back_squat", "front_squat", "goblet_squat", "db_front_squat", "air_squat"),
            listOf("deadlift", "kb_deadlift", "trap_bar_deadlift"),
            listOf("romanian_deadlift", "db_romanian_deadlift"),
            listOf("bench_press", "db_bench_press", "db_floor_press", "push_up", "incline_push_up"),
            listOf("strict_press", "db_shoulder_press", "single_arm_kb_press"),
            listOf("barbell_row", "single_arm_db_row", "cable_row", "ring_row", "inverted_row"),
            listOf("strict_pull_up", "chin_up", "lat_pulldown", "band_assisted_pull_up"),
            listOf("barbell_reverse_lunge", "db_reverse_lunge", "walking_lunge"),
            listOf("barbell_hip_thrust", "db_hip_thrust", "glute_bridge"),
        )

    fun alternatives(
        movement: String,
        profile: MaterialProfile,
    ): List<String> = families.firstOrNull { movement in it }.orEmpty().filter { it != movement && fits(it, profile) }

    fun substitute(
        workout: LibraryWorkout,
        block: Int,
        item: Int,
        replacement: String,
        profile: MaterialProfile,
        newId: String,
        name: String,
    ): LibraryWorkout {
        require(newId.startsWith("custom-") && newId != workout.id)
        val original = workout.blocks[block].items[item]
        require(replacement in alternatives(original.movement, profile)) { "No supported substitution." }
        require(
            original.distanceM == null && original.calories == null,
        ) { "Distance/calorie prescriptions cannot use strength substitutions." }
        return workout.copy(
            id = newId,
            name = name.take(100),
            benchmarkKey = null,
            clubProvenance = null,
            tags = listOf("material-adapted"),
            optionalVestKg = null,
            blocks =
                workout.blocks.mapIndexed { index, part ->
                    if (index != block) {
                        part
                    } else {
                        part.copy(
                            items =
                                part.items.mapIndexed { row, value ->
                                    if (row != item) {
                                        value
                                    } else {
                                        value.copy(
                                            movement = replacement,
                                            rxLoadKg = null,
                                            relativeLoad = null,
                                            rxBoxCm = null,
                                            note = null,
                                        )
                                    }
                                },
                        )
                    }
                },
        )
    }
}
