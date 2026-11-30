package dev.trainingplus.core.domain

import dev.trainingplus.core.model.HealthConnectSource
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat

enum class PbSection { RUNNING, OLYMPIC, CLASSIC_LIFTS, OTHER_LIFTS, HYBRID }

data class RunTarget(val id: String, val metres: Double, val en: String, val es: String)

data class LiftGroup(val id: String, val section: PbSection, val en: String, val es: String, val movements: List<String>)

/** Cumulative moving distance/time of one GPS point. */
data class RunPoint(val distanceM: Double, val movingMs: Long)

/** A finished GPS run; [points] allow best efforts inside longer runs. */
data class RunTrack(
    val id: String,
    val date: String,
    val distanceM: Double,
    val movingMs: Long,
    val points: List<RunPoint>,
    val sport: String? = null,
)

/**
 * One record. [group] is a running target id, lift group id, "other" or a hybrid event id; [key] is the movement key,
 * running target id or event/workout id. Exactly one of seconds / kg / metres is the record value.
 */
data class PersonalBest(
    val section: PbSection,
    val group: String,
    val key: String,
    val label: String? = null,
    val seconds: Long? = null,
    val kg: Double? = null,
    val reps: Int? = null,
    val metres: Double? = null,
    val date: String,
    val resultId: String? = null,
    val gps: Boolean = false,
    val attempts: Int = 1,
    val sourceName: String? = null,
    val estimated: Boolean = false,
)

data class HybridEvent(val id: String, val name: String)

object PersonalBests {
    const val HYBRID_TAG = "hybrid-event"
    const val HYROX_EVENT_ID = "custom-hybrid-hyrox"
    const val LONGEST = "longest"
    const val OTHER = "other"
    val eventSuggestions = listOf("HYROX", "DEKA FIT", "DEKA MILE", "DEKA STRONG", "ATHX")

    val runTargets =
        listOf(
            RunTarget("1k", 1000.0, "1 km", "1 km"),
            RunTarget("mile", 1609.344, "1 mile", "1 milla"),
            RunTarget("5k", 5000.0, "5K", "5K"),
            RunTarget("10k", 10000.0, "10K", "10K"),
            RunTarget("half", 21097.5, "Half marathon · 21.1K", "Media maratón · 21,1K"),
            RunTarget("marathon", 42195.0, "Marathon · 42.2K", "Maratón · 42,2K"),
            RunTarget("50k", 50000.0, "50K ultra", "Ultra 50K"),
            RunTarget("100k", 100000.0, "100K ultra", "Ultra 100K"),
        )

    val liftGroups =
        listOf(
            LiftGroup(
                "snatch",
                PbSection.OLYMPIC,
                "Snatch",
                "Arrancada",
                listOf("snatch", "squat_snatch", "power_snatch", "hang_squat_snatch", "hang_power_snatch", "muscle_snatch"),
            ),
            LiftGroup(
                "clean",
                PbSection.OLYMPIC,
                "Clean",
                "Cargada",
                listOf("squat_clean", "power_clean", "hang_squat_clean", "hang_power_clean", "high_hang_power_clean", "muscle_clean"),
            ),
            LiftGroup("clean_and_jerk", PbSection.OLYMPIC, "Clean & jerk", "Dos tiempos", listOf("clean_and_jerk", "power_clean_and_jerk")),
            LiftGroup("jerk", PbSection.OLYMPIC, "Jerk", "Envión", listOf("split_jerk", "push_jerk", "push_press")),
            LiftGroup("squat", PbSection.CLASSIC_LIFTS, "Squat", "Sentadilla", listOf("back_squat", "front_squat", "overhead_squat")),
            LiftGroup(
                "deadlift",
                PbSection.CLASSIC_LIFTS,
                "Deadlift",
                "Peso muerto",
                listOf("deadlift", "sumo_deadlift", "trap_bar_deadlift", "romanian_deadlift"),
            ),
            LiftGroup("press", PbSection.CLASSIC_LIFTS, "Press", "Press", listOf("bench_press", "strict_press")),
        )

    private val liftGroupByMovement = liftGroups.flatMap { group -> group.movements.map { it to group } }.toMap()

    // A running result may arrive slightly long (GPS rounding, course length); never shorter than the target.
    private const val DISTANCE_TOLERANCE = 1.03

    fun hybridEvent(
        id: String,
        name: String,
    ): LibraryWorkout {
        val trimmed = name.trim()
        require(trimmed.length in 1..100) { "Enter an event name (1-100 characters)." }
        return LibraryWorkout(
            id = id,
            name = trimmed,
            category = "HYBRID",
            blocks = listOf(WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, emptyList(), freeform = true, label = trimmed)),
            tags = listOf("custom", HYBRID_TAG),
            description = "Hybrid event · log race or full-simulation finish times.",
        ).also(FreeformWorkouts::validate)
    }

    fun isHybridEvent(workout: LibraryWorkout): Boolean = HYBRID_TAG in workout.tags && FreeformWorkouts.isFreeform(workout)

    /** HYROX is always listed; user-added events follow in name order. */
    fun hybridEvents(workouts: Collection<LibraryWorkout>): List<HybridEvent> {
        val saved = workouts.filter(::isHybridEvent).map { HybridEvent(it.id, it.name) }
        val hyrox = saved.find { it.id == HYROX_EVENT_ID } ?: HybridEvent(HYROX_EVENT_ID, "HYROX")
        return listOf(hyrox) + saved.filter { it.id != HYROX_EVENT_ID }.sortedBy { it.name.lowercase() }
    }

    fun isRunning(workout: LibraryWorkout): Boolean {
        val main = workout.blocks.filterNot(ExpansionWorkouts::isWarmUp)
        return main.isNotEmpty() &&
            main.all { block ->
                block.items.isNotEmpty() && block.items.all { it.movement in EnergyEstimates.RUNNING_MOVEMENTS }
            }
    }

    private val runningSports = setOf("free-run", "trail-run", "run", "running")

    fun compute(
        results: List<TrainingResult>,
        tracks: List<RunTrack> = emptyList(),
        workouts: Collection<LibraryWorkout> = emptyList(),
    ): List<PersonalBest> {
        val linked = results.filter { it.trackId != null }.associateBy { it.trackId }
        val runs = tracks.filter { track -> track.sport in runningSports || linked[track.id]?.workout?.let(::isRunning) == true }
        return running(results, runs) + lifts(results) + hybrid(results, workouts)
    }

    /** Fastest moving time covering [target] metres inside one run, interpolating the start inside a segment. */
    fun bestEffortSeconds(
        points: List<RunPoint>,
        target: Double,
    ): Long? = RunningEfforts.best(points, target)?.seconds

    private data class RunEntry(
        val metres: Double,
        val seconds: Long?,
        val date: String,
        val resultId: String?,
        val source: HealthConnectSource? = null,
    )

    private fun runEntries(result: TrainingResult): List<RunEntry> =
        result.workout.blocks.mapIndexedNotNull { index, block ->
            if (block.freeform || ExpansionWorkouts.isWarmUp(block)) return@mapIndexedNotNull null
            val runs = block.items.isNotEmpty() && block.items.all { it.movement in EnergyEstimates.RUNNING_MOVEMENTS }
            if (!runs) return@mapIndexedNotNull null
            when (val score = result.blocks.getOrNull(index)?.score) {
                is PerformedScore.DistanceTime -> RunEntry(score.metres, score.seconds, result.date, result.id)
                is PerformedScore.Distance -> RunEntry(score.metres, null, result.date, result.id)
                is PerformedScore.Time -> singleDistance(block)?.let { RunEntry(it, score.seconds, result.date, result.id) }
                is PerformedScore.Capped ->
                    singleDistance(block)?.takeIf { score.finished }?.let { RunEntry(it, score.seconds, result.date, result.id) }
                else -> null
            }
        }.map { it.copy(source = result.healthConnect) }

    /** A timed single-effort run (e.g. "5 km for time"); intervals and repeats are not race distances. */
    private fun singleDistance(block: WorkoutBlock): Double? =
        block.items.singleOrNull()?.distanceM?.takeIf { (block.rounds ?: 1) == 1 && block.repScheme == null }

    private fun better(
        candidate: PersonalBest,
        current: PersonalBest?,
    ): Boolean =
        when {
            current == null -> true
            // Longest distance carries a time too, so distance must win the comparison first.
            candidate.metres != null && current.metres != null ->
                candidate.metres > current.metres || (candidate.metres == current.metres && candidate.date < current.date)
            candidate.kg != null && current.kg != null ->
                candidate.kg > current.kg ||
                    (
                        candidate.kg == current.kg &&
                            (
                                (!candidate.estimated && current.estimated) ||
                                    (candidate.estimated == current.estimated && candidate.date < current.date)
                            )
                    )
            candidate.seconds != null && current.seconds != null ->
                candidate.seconds < current.seconds ||
                    (
                        candidate.seconds == current.seconds &&
                            (
                                (!candidate.estimated && current.estimated) ||
                                    (candidate.estimated == current.estimated && candidate.date < current.date)
                            )
                    )
            else -> false
        }

    private fun MutableMap<String, PersonalBest>.offer(best: PersonalBest) {
        val key = "${best.group}|${best.key}"
        val current = this[key]
        val attempts = (current?.attempts ?: 0) + 1
        this[key] = (if (better(best, current)) best else requireNotNull(current)).copy(attempts = attempts)
    }

    private fun running(
        results: List<TrainingResult>,
        tracks: List<RunTrack>,
    ): List<PersonalBest> {
        val bests = linkedMapOf<String, PersonalBest>()
        val trackIds = tracks.map { it.id }.toSet()
        results.filter { it.trackId == null || it.trackId !in trackIds }.flatMap(::runEntries).forEach { entry ->
            runTargets.forEach { target ->
                val whole =
                    if (entry.seconds != null && entry.metres >= target.metres && entry.metres <= target.metres * DISTANCE_TOLERANCE) {
                        PersonalBest(
                            PbSection.RUNNING,
                            target.id,
                            target.id,
                            seconds = entry.seconds,
                            date = entry.date,
                            resultId = entry.resultId,
                            sourceName = entry.source?.name,
                        )
                    } else {
                        null
                    }
                val effort =
                    entry.source?.runningEfforts?.find {
                        it.targetId == target.id && target.metres <= entry.metres && it.seconds > 0 &&
                            (entry.seconds == null || it.seconds <= entry.seconds)
                    }?.let {
                        PersonalBest(
                            PbSection.RUNNING,
                            target.id,
                            target.id,
                            seconds = it.seconds,
                            date = entry.date,
                            resultId = entry.resultId,
                            sourceName = entry.source.name,
                            estimated = it.estimated,
                        )
                    }
                listOfNotNull(whole, effort).minWithOrNull(
                    compareBy<PersonalBest> { it.seconds }.thenBy { it.estimated },
                )?.let { bests.offer(it) }
            }
            bests.offer(
                PersonalBest(
                    PbSection.RUNNING,
                    LONGEST,
                    LONGEST,
                    metres = entry.metres,
                    seconds = entry.seconds,
                    date = entry.date,
                    resultId = entry.resultId,
                    sourceName = entry.source?.name,
                ),
            )
        }
        tracks.filter { it.distanceM > 0 }.forEach { track ->
            runTargets.forEach { target ->
                bestEffortSeconds(track.points, target.metres)?.let {
                    bests.offer(PersonalBest(PbSection.RUNNING, target.id, target.id, seconds = it, date = track.date, gps = true))
                }
            }
            bests.offer(
                PersonalBest(
                    PbSection.RUNNING,
                    LONGEST,
                    LONGEST,
                    metres = track.distanceM,
                    seconds = track.movingMs / 1000,
                    date = track.date,
                    gps = true,
                ),
            )
        }
        val order = runTargets.map { it.id } + LONGEST
        return bests.values.sortedBy { order.indexOf(it.group) }
    }

    private fun lifts(results: List<TrainingResult>): List<PersonalBest> {
        val bests = linkedMapOf<String, PersonalBest>()
        results.forEach { result ->
            result.workout.blocks.forEachIndexed { index, block ->
                if (block.freeform) return@forEachIndexed
                val item = block.items.singleOrNull() ?: return@forEachIndexed
                val performed = result.blocks.getOrNull(index) ?: return@forEachIndexed
                if (performed.modifications.isNotBlank()) return@forEachIndexed
                val (kg, reps, estimated) =
                    if (block.recordActualSets) {
                        val estimate = StrengthSets.bestOneRepMax(performed.performedSets)
                        Triple(estimate.kilograms, 1, estimate.estimated)
                    } else {
                        when (val score = performed.score) {
                            is PerformedScore.Load -> Triple(score.kg, item.reps, false)
                            is PerformedScore.LoadSets -> Triple(score.kg.maxOrNull(), item.reps, false)
                            else -> Triple(null, item.reps, false)
                        }
                    }
                if (kg == null) return@forEachIndexed
                val group = liftGroupByMovement[item.movement]
                bests.offer(
                    PersonalBest(
                        group?.section ?: PbSection.OTHER_LIFTS,
                        group?.id ?: OTHER,
                        item.movement,
                        kg = kg,
                        reps = reps,
                        date = result.date,
                        resultId = result.id,
                        estimated = estimated,
                    ),
                )
            }
        }
        val groupOrder = liftGroups.map { it.id } + OTHER
        return bests.values.sortedWith(
            compareBy<PersonalBest>({ groupOrder.indexOf(it.group) }, {
                liftGroupByMovement[it.key]?.movements?.indexOf(it.key) ?: Int.MAX_VALUE
            }, { it.key }),
        )
    }

    private fun hybrid(
        results: List<TrainingResult>,
        workouts: Collection<LibraryWorkout>,
    ): List<PersonalBest> {
        val bests = linkedMapOf<String, PersonalBest>()
        val events = hybridEvents(workouts + results.map { it.workout }.filter(::isHybridEvent))
        val eventIds = events.map { it.id }.toSet()
        results.forEach { result ->
            if (result.workout.id in eventIds) {
                val score = result.blocks.firstOrNull()?.score as? PerformedScore.Time ?: return@forEach
                bests.offer(
                    PersonalBest(
                        PbSection.HYBRID,
                        result.workout.id,
                        result.workout.id,
                        result.workout.name,
                        seconds = score.seconds,
                        date = result.date,
                        resultId = result.id,
                    ),
                )
            } else if (result.workout.category == "HYROX_SIM" && ClassicBenchmarks.DEKA_TAG !in result.workout.tags) {
                // Simulations are training sessions: rank the timed main blocks only, per workout.
                val seconds =
                    result.workout.blocks.withIndex().filterNot { ExpansionWorkouts.isWarmUp(it.value) }.mapNotNull {
                        when (val score = result.blocks.getOrNull(it.index)?.score) {
                            is PerformedScore.Time -> score.seconds
                            is PerformedScore.Capped -> score.seconds.takeIf { score.finished }
                            else -> null
                        }
                    }
                if (seconds.isNotEmpty()) {
                    bests.offer(
                        PersonalBest(
                            PbSection.HYBRID,
                            HYROX_EVENT_ID,
                            result.workout.benchmarkKey ?: result.workout.id,
                            result.workout.name,
                            seconds = seconds.sum(),
                            date = result.date,
                            resultId = result.id,
                        ),
                    )
                }
            }
        }
        val order = events.map { it.id }
        return bests.values.sortedWith(compareBy<PersonalBest>({ order.indexOf(it.group) }, { it.key != it.group }, { it.label }))
    }
}
