package dev.trainingplus.core.domain

import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.JournalBlock
import dev.trainingplus.core.model.JournalBlockType
import dev.trainingplus.core.model.JournalDay
import dev.trainingplus.core.model.JournalMovementRow
import dev.trainingplus.core.model.JournalSet
import dev.trainingplus.core.model.JournalVolume
import dev.trainingplus.core.model.JournalWodFormat
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.PerformedStrengthSet
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.StrengthSetStatus
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import kotlin.math.roundToLong

/** [result] is non-null only when [errors] is empty and [dayError] is null. [errors] is keyed by [JournalBlock.id]. */
data class JournalBuild(
    val result: TrainingResult?,
    val errors: Map<String, JournalError>,
    val dayError: JournalError?,
)

enum class JournalError {
    NO_BLOCKS,
    TOO_MANY_BLOCKS,
    FUTURE_DATE,
    MOVEMENT_MISSING,
    SET_INCOMPLETE,
    NO_COMPLETED_SET,
    ROUNDS_INVALID,
    ROWS_MISSING,
    ROW_INCOMPLETE,
    RESULT_MISSING,
    RESULT_INVALID,
    DURATION_MISSING,
    TIME_OVER_CAP,
}

enum class JournalPrKind { MAX_LOAD, EST_ONE_REP_MAX }

data class MovementPersonalRecord(
    val movement: String,
    val maxLoadKg: Double?,
    val maxLoadDate: String?,
    val bestOneRepMaxKg: Double?,
    val bestOneRepMaxDate: String?,
)

/**
 * Quick Journal: a log-first day canvas ([JournalDay]) that saves as one ordinary [TrainingResult] (one per date), so
 * history, personal bests, streaks, statistics and backups need no parallel code. See docs/PLAN-QUICK-JOURNAL.md.
 */
object QuickJournal {
    const val TAG = "quick-journal"
    const val SUPERSET_LABEL = "Superset"
    const val MAX_BLOCKS = 20
    const val NOTES_LIMIT = 4000
    const val MAX_SETS = 20

    /** Same category as builder-made custom workouts. */
    const val CATEGORY = "CUSTOM"
    const val DEFAULT_TABATA_ROUNDS = 8
    private const val MAX_LOAD_KG = 2000.0
    private const val MAX_SET_REPS = 1000
    private const val MAX_AMOUNT = 100_000
    private const val MAX_COUNT = 1_000_000
    private const val MAX_SECONDS = 359_999
    private const val MAX_ROUNDS = 1000
    private const val EPSILON = 0.000_001
    private val supersetLabel = Regex("^${Regex.escape(SUPERSET_LABEL)} \\d+$")

    fun resultId(date: String): String = "journal-$date"

    fun isJournal(workout: LibraryWorkout): Boolean = TAG in workout.tags

    fun isJournal(result: TrainingResult): Boolean = isJournal(result.workout)

    fun newBlock(
        type: JournalBlockType,
        id: String,
    ): JournalBlock =
        when (type) {
            JournalBlockType.WARM_UP -> JournalBlock(id, type)
            JournalBlockType.SETS -> JournalBlock(id, type, sets = listOf(JournalSet()))
            JournalBlockType.SUPERSET -> JournalBlock(id, type, rows = listOf(JournalMovementRow(), JournalMovementRow()))
            JournalBlockType.WORKOUT -> JournalBlock(id, type, rows = listOf(JournalMovementRow()))
        }

    /** Appends a copy of the last set's load and reps. The copy is never confirmed. */
    fun addSet(block: JournalBlock): JournalBlock {
        val last = block.sets.lastOrNull()
        return block.copy(sets = block.sets + JournalSet(load = last?.load.orEmpty(), reps = last?.reps.orEmpty(), done = false))
    }

    /** A set has data once its reps are entered. */
    fun hasData(set: JournalSet): Boolean = set.reps.isNotBlank()

    /** Sets with data that are not confirmed yet; saving offers to mark them done. */
    fun pendingSets(day: JournalDay): Int =
        day.blocks.filter { it.type == JournalBlockType.SETS }.sumOf { block -> block.sets.count { !it.done && hasData(it) } }

    /** Parses a typed load (comma or dot decimals) into kg; blank or unreadable input is null. */
    fun loadKg(
        raw: String,
        pounds: Boolean,
    ): Double? {
        val value = raw.trim().takeIf { it.isNotEmpty() }?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it.isFinite() }
        return value?.let { it * if (pounds) ScoreRules.POUNDS_TO_KG else 1.0 }
    }

    /** True when the block holds nothing at all; such blocks are skipped when saving. */
    fun isEmpty(block: JournalBlock): Boolean =
        block.movement.isNullOrBlank() &&
            block.sets.all { it.load.isBlank() && it.reps.isBlank() && !it.done } &&
            block.rows.all(::isBlankRow) &&
            listOf(
                block.rounds,
                block.timeCapMin,
                block.durationMin,
                block.everyMin,
                block.totalMin,
                block.result,
                block.resultReps,
                block.notes,
            ).all(String::isBlank)

    private fun isBlankRow(row: JournalMovementRow): Boolean = row.movement.isNullOrBlank() && row.amount.isBlank() && row.load.isBlank()

    fun build(
        day: JournalDay,
        profile: LocalProfile,
        movements: Map<String, CatalogMovement>,
        workoutName: String,
        savedAt: Long,
        markPendingDone: Boolean,
        today: LocalDate = LocalDate.now(),
    ): JournalBuild {
        val errors = linkedMapOf<String, JournalError>()
        val mapped = mutableListOf<Pair<WorkoutBlock, BlockResult>>()
        val context = Context(day.pounds, movements, markPendingDone)
        var blocks = 0
        var supersets = 0
        day.blocks.filterNot(::isEmpty).forEach { block ->
            blocks++
            if (block.type == JournalBlockType.SUPERSET) supersets++
            try {
                mapped +=
                    context.map(block, "$SUPERSET_LABEL $supersets").onEach {
                            (prescription, performed) ->
                        check(prescription, performed)
                    }
            } catch (failure: Failure) {
                errors[block.id] = failure.error
            }
        }
        val date = runCatching { LocalDate.parse(day.date) }.getOrNull()
        val notes = day.notes.trim()
        val dayError =
            when {
                date == null -> JournalError.RESULT_INVALID
                date.isAfter(today) -> JournalError.FUTURE_DATE
                blocks == 0 -> JournalError.NO_BLOCKS
                mapped.size > MAX_BLOCKS -> JournalError.TOO_MANY_BLOCKS
                notes.length > NOTES_LIMIT -> JournalError.RESULT_INVALID
                else -> null
            }
        if (dayError != null || errors.isNotEmpty()) return JournalBuild(null, errors, dayError)
        val id = resultId(day.date)
        return try {
            val result =
                TrainingResult(
                    id = id,
                    workout =
                        LibraryWorkout(
                            id = id,
                            name = workoutName.trim().take(100).ifEmpty { "Quick Journal" },
                            category = CATEGORY,
                            blocks = mapped.map { it.first },
                            tags = listOf(TAG),
                        ),
                    profile = profile,
                    blocks = mapped.map { it.second },
                    date = day.date,
                    savedAt = savedAt,
                    notes = notes,
                )
            // The date was checked against [today] above; validation here covers everything else.
            ScoreRules.validate(result, checkFutureDate = false)
            JournalBuild(result, emptyMap(), null)
        } catch (_: IllegalArgumentException) {
            JournalBuild(null, emptyMap(), JournalError.RESULT_INVALID)
        }
    }

    private fun check(
        block: WorkoutBlock,
        performed: BlockResult,
    ) {
        try {
            WorkoutSchemes.validate(block)
            ScoreRules.validate(block, performed.score)
            if (block.recordActualSets) StrengthSets.validate(performed.performedSets)
        } catch (_: IllegalArgumentException) {
            fail(JournalError.RESULT_INVALID)
        }
    }

    private class Failure(val error: JournalError) : RuntimeException(error.name)

    private fun fail(error: JournalError): Nothing = throw Failure(error)

    private class Context(
        val pounds: Boolean,
        val movements: Map<String, CatalogMovement>,
        val markPendingDone: Boolean,
    ) {
        fun map(
            block: JournalBlock,
            supersetLabel: String,
        ): List<Pair<WorkoutBlock, BlockResult>> {
            val note = block.notes.trim().ifEmpty { null }
            return when (block.type) {
                JournalBlockType.WARM_UP ->
                    listOf(
                        WorkoutBlock(
                            WorkoutFormat.EMOM,
                            ScoreType.COMPLETION,
                            prescriptions(block.rows, requireAmount = false),
                            label = ExpansionWorkouts.WARM_UP,
                            note = note,
                        ) to done(),
                    )
                JournalBlockType.SETS -> listOf(sets(block, note))
                JournalBlockType.SUPERSET -> superset(block, supersetLabel, note)
                JournalBlockType.WORKOUT -> listOf(workout(block, note))
            }
        }

        private fun done() = BlockResult(PerformedScore.Completion(true), Division.RX)

        private fun movement(key: String?): String =
            key?.trim()?.takeIf {
                it.isNotEmpty() && it in movements
            } ?: fail(JournalError.MOVEMENT_MISSING)

        private fun sets(
            block: JournalBlock,
            note: String?,
        ): Pair<WorkoutBlock, BlockResult> {
            val movement = movement(block.movement)
            val chosen = block.sets.filter { it.done || (markPendingDone && hasData(it)) }
            if (chosen.isEmpty()) fail(JournalError.NO_COMPLETED_SET)
            val performed = chosen.map { set(it.load, it.reps) ?: fail(JournalError.SET_INCOMPLETE) }
            if (performed.size > MAX_SETS) fail(JournalError.ROUNDS_INVALID)
            return strength(movement, performed, label = null, note = note)
        }

        private fun superset(
            block: JournalBlock,
            label: String,
            note: String?,
        ): List<Pair<WorkoutBlock, BlockResult>> {
            val rows =
                block.rows.filterNot(::isBlankRow).map { row ->
                    val movement = movement(row.movement)
                    movement to (set(row.load, row.amount) ?: fail(JournalError.ROW_INCOMPLETE))
                }
            if (rows.size < 2) fail(JournalError.ROWS_MISSING)
            val rounds = block.rounds.trim().toIntOrNull()?.takeIf { it in 1..MAX_SETS } ?: fail(JournalError.ROUNDS_INVALID)
            return rows.mapIndexed { index, (movement, set) ->
                strength(movement, List(rounds) { set }, label, note.takeIf { index == 0 })
            }
        }

        private fun strength(
            movement: String,
            performed: List<PerformedStrengthSet>,
            label: String?,
            note: String?,
        ): Pair<WorkoutBlock, BlockResult> =
            WorkoutBlock(
                WorkoutFormat.STRENGTH,
                ScoreType.LOAD_SETS,
                listOf(Prescription(movement, reps = performed.first().reps)),
                rounds = performed.size,
                label = label,
                note = note,
                recordActualSets = true,
            ) to BlockResult(PerformedScore.LoadSets(StrengthSets.loads(performed)), Division.RX, performedSets = performed)

        /** A completed set; blank load means no external load. Null when reps or load are missing or out of range. */
        private fun set(
            load: String,
            reps: String,
        ): PerformedStrengthSet? {
            val count = reps.trim().toIntOrNull()?.takeIf { it in 1..MAX_SET_REPS } ?: return null
            val kg = (if (load.isBlank()) 0.0 else loadKg(load, pounds))?.takeIf { it in 0.0..MAX_LOAD_KG } ?: return null
            return PerformedStrengthSet(loadKg = kg, reps = count, status = StrengthSetStatus.COMPLETED)
        }

        private fun prescriptions(
            rows: List<JournalMovementRow>,
            requireAmount: Boolean,
        ): List<Prescription> =
            rows.filterNot(::isBlankRow).map { row ->
                val movement = movement(row.movement)
                val load =
                    if (row.load.isBlank()) {
                        null
                    } else {
                        loadKg(row.load, pounds)?.takeIf { it in 0.0..MAX_LOAD_KG } ?: fail(JournalError.ROW_INCOMPLETE)
                    }
                val base = Prescription(movement, rxLoadKg = load?.takeIf { it > 0.0 }?.let { RxLoad(it, it) })
                val amount = row.amount.trim()
                when {
                    amount.isEmpty() -> if (requireAmount) fail(JournalError.ROW_INCOMPLETE) else base
                    row.volume == JournalVolume.REPS -> base.copy(reps = whole(amount))
                    row.volume == JournalVolume.CALORIES -> base.copy(calories = whole(amount))
                    row.volume == JournalVolume.METRES ->
                        base.copy(
                            distanceM =
                                amount.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 && it <= MAX_COUNT }
                                    ?: fail(JournalError.ROW_INCOMPLETE),
                        )
                    else ->
                        base.copy(
                            durationSec = runCatching { ScoreRules.time(amount).toInt() }.getOrNull() ?: fail(JournalError.ROW_INCOMPLETE),
                        )
                }
            }

        private fun whole(amount: String): Int = amount.toIntOrNull()?.takeIf { it in 1..MAX_AMOUNT } ?: fail(JournalError.ROW_INCOMPLETE)

        private fun workout(
            block: JournalBlock,
            note: String?,
        ): Pair<WorkoutBlock, BlockResult> {
            val items = prescriptions(block.rows, requireAmount = true)
            if (items.isEmpty()) fail(JournalError.ROWS_MISSING)
            return when (block.format) {
                JournalWodFormat.FOR_TIME -> forTime(block, items, note)
                JournalWodFormat.AMRAP -> {
                    val duration = seconds(block.durationMin) ?: fail(JournalError.DURATION_MISSING)
                    val rounds = count(block.result) ?: fail(JournalError.RESULT_MISSING)
                    val extra = count(block.resultReps) ?: 0
                    WorkoutBlock(
                        WorkoutFormat.AMRAP,
                        ScoreType.ROUNDS_REPS,
                        items,
                        durationSec = duration,
                        note = note,
                        // Calories, metres or time rows have no reps per round: keep the score but never rank it.
                        freeform = items.any { it.reps == null },
                    ) to BlockResult(PerformedScore.RoundsReps(rounds, extra), Division.RX)
                }
                JournalWodFormat.EMOM -> {
                    val every = seconds(block.everyMin) ?: fail(JournalError.DURATION_MISSING)
                    val total = seconds(block.totalMin) ?: fail(JournalError.DURATION_MISSING)
                    if (total % every != 0 || total / every < 1) fail(JournalError.ROUNDS_INVALID)
                    WorkoutBlock(
                        WorkoutFormat.EMOM,
                        ScoreType.COMPLETION,
                        items,
                        rounds = total / every,
                        durationSec = total,
                        intervalSec = every,
                        note = note,
                    ) to done()
                }
                JournalWodFormat.TABATA_OTHER -> {
                    val rounds =
                        if (block.rounds.isBlank()) {
                            DEFAULT_TABATA_ROUNDS
                        } else {
                            block.rounds.trim().toIntOrNull()?.takeIf { it in 1..MAX_ROUNDS } ?: fail(JournalError.ROUNDS_INVALID)
                        }
                    val total = count(block.result)
                    WorkoutBlock(
                        WorkoutFormat.TABATA,
                        if (total == null) ScoreType.COMPLETION else ScoreType.REPS,
                        items,
                        rounds = rounds,
                        note = note,
                    ) to if (total == null) done() else BlockResult(PerformedScore.Count(total), Division.RX)
                }
            }
        }

        private fun forTime(
            block: JournalBlock,
            items: List<Prescription>,
            note: String?,
        ): Pair<WorkoutBlock, BlockResult> {
            val cap = seconds(block.timeCapMin)
            val score =
                if (cap != null && !block.finished) {
                    PerformedScore.Capped(false, reps = count(block.result) ?: fail(JournalError.RESULT_MISSING))
                } else {
                    if (block.result.isBlank()) fail(JournalError.RESULT_MISSING)
                    val time = runCatching { ScoreRules.time(block.result.trim()) }.getOrNull() ?: fail(JournalError.RESULT_INVALID)
                    when {
                        cap == null -> PerformedScore.Time(time)
                        time > cap -> fail(JournalError.TIME_OVER_CAP)
                        else -> PerformedScore.Capped(true, seconds = time)
                    }
                }
            return WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, items, timeCapSec = cap, note = note) to
                BlockResult(score, Division.RX)
        }

        /** Whole, non-negative number; null when blank. */
        private fun count(raw: String): Int? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            return trimmed.toIntOrNull()?.takeIf { it in 0..MAX_COUNT } ?: fail(JournalError.RESULT_INVALID)
        }

        /** Minutes (comma or dot decimals) to whole seconds; null when blank. */
        private fun seconds(minutes: String): Int? {
            val trimmed = minutes.trim()
            if (trimmed.isEmpty()) return null
            val value =
                trimmed.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: fail(JournalError.DURATION_MISSING)
            return (value * 60).roundToLong().takeIf { it in 1..MAX_SECONDS }?.toInt() ?: fail(JournalError.DURATION_MISSING)
        }
    }

    /** Rebuilds the editable day from a saved result, the inverse of [build]; loads come back in lb when [pounds] is set. */
    fun fromResult(
        result: TrainingResult,
        pounds: Boolean = false,
    ): JournalDay {
        val workoutBlocks = result.workout.blocks
        val blocks = mutableListOf<JournalBlock>()
        var index = 0
        while (index < workoutBlocks.size) {
            val block = workoutBlocks[index]
            val id = "block-${blocks.size + 1}"
            val label = block.label
            if (block.recordActualSets && label != null && supersetLabel.matches(label)) {
                var end = index
                while (end + 1 < workoutBlocks.size && workoutBlocks[end + 1].let { it.recordActualSets && it.label == label }) end++
                blocks +=
                    JournalBlock(
                        id,
                        JournalBlockType.SUPERSET,
                        rows = (index..end).map { supersetRow(workoutBlocks[it], result.blocks.getOrNull(it)) },
                        rounds = block.rounds?.toString().orEmpty(),
                        notes = block.note.orEmpty(),
                    )
                index = end + 1
            } else {
                blocks += journalBlock(id, block, result.blocks.getOrNull(index))
                index++
            }
        }
        val day = JournalDay(date = result.date, blocks = blocks, notes = result.notes, pounds = false, resultId = result.id)
        return if (pounds) inPounds(day) else day
    }

    /** Results store kg; converts every load of a day rebuilt in kg to lb. */
    private fun inPounds(day: JournalDay): JournalDay {
        // Saved kg carry 3 decimals; 2 decimals of lb undo that rounding (225 lb -> 102.058 kg -> 225 lb).
        fun lb(load: String): String =
            load.toDoubleOrNull()?.let {
                BigDecimal.valueOf(it / ScoreRules.POUNDS_TO_KG).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            } ?: load

        fun row(row: JournalMovementRow) = row.copy(load = lb(row.load))
        return day.copy(
            pounds = true,
            blocks =
                day.blocks.map { block ->
                    block.copy(rows = block.rows.map(::row), sets = block.sets.map { it.copy(load = lb(it.load)) })
                },
        )
    }

    private fun supersetRow(
        block: WorkoutBlock,
        performed: BlockResult?,
    ): JournalMovementRow {
        val set = performed?.performedSets?.firstOrNull { it.status == StrengthSetStatus.COMPLETED }
        val item = block.items.firstOrNull()
        return JournalMovementRow(
            movement = item?.movement,
            amount = (set?.reps ?: item?.reps)?.toString().orEmpty(),
            volume = JournalVolume.REPS,
            load = load(set?.loadKg),
        )
    }

    private fun journalBlock(
        id: String,
        block: WorkoutBlock,
        performed: BlockResult?,
    ): JournalBlock {
        val rows = block.items.map(::row)
        val notes = block.note.orEmpty()
        val score = performed?.score
        return when {
            ExpansionWorkouts.isWarmUp(block) -> JournalBlock(id, JournalBlockType.WARM_UP, rows = rows, notes = notes)
            block.recordActualSets ->
                JournalBlock(
                    id,
                    JournalBlockType.SETS,
                    movement = block.items.firstOrNull()?.movement,
                    sets =
                        performed?.performedSets.orEmpty().filter { it.status == StrengthSetStatus.COMPLETED }.map {
                            JournalSet(load = load(it.loadKg), reps = it.reps?.toString().orEmpty(), done = true)
                        },
                    notes = notes,
                )
            block.format == WorkoutFormat.FOR_TIME ->
                JournalBlock(
                    id,
                    JournalBlockType.WORKOUT,
                    rows = rows,
                    format = JournalWodFormat.FOR_TIME,
                    timeCapMin = block.timeCapSec?.let(::minutes).orEmpty(),
                    result =
                        when (score) {
                            is PerformedScore.Time -> ScoreRules.timeDigits(score.seconds)
                            is PerformedScore.Capped ->
                                if (score.finished) ScoreRules.timeDigits(score.seconds ?: 0L) else score.reps?.toString().orEmpty()
                            else -> ""
                        },
                    finished = (score as? PerformedScore.Capped)?.finished ?: true,
                    notes = notes,
                )
            block.format == WorkoutFormat.AMRAP ->
                JournalBlock(
                    id,
                    JournalBlockType.WORKOUT,
                    rows = rows,
                    format = JournalWodFormat.AMRAP,
                    durationMin = block.durationSec?.let(::minutes).orEmpty(),
                    result = (score as? PerformedScore.RoundsReps)?.rounds?.toString().orEmpty(),
                    resultReps = (score as? PerformedScore.RoundsReps)?.extraReps?.toString().orEmpty(),
                    notes = notes,
                )
            block.format == WorkoutFormat.EMOM ->
                JournalBlock(
                    id,
                    JournalBlockType.WORKOUT,
                    rows = rows,
                    format = JournalWodFormat.EMOM,
                    everyMin = block.intervalSec?.let(::minutes).orEmpty(),
                    totalMin = block.durationSec?.let(::minutes).orEmpty(),
                    notes = notes,
                )
            else ->
                JournalBlock(
                    id,
                    JournalBlockType.WORKOUT,
                    rows = rows,
                    format = JournalWodFormat.TABATA_OTHER,
                    rounds = block.rounds?.toString().orEmpty(),
                    result = (score as? PerformedScore.Count)?.value?.toString().orEmpty(),
                    notes = notes,
                )
        }
    }

    private fun row(item: Prescription): JournalMovementRow {
        val (volume, amount) =
            when {
                item.reps != null -> JournalVolume.REPS to item.reps.toString()
                item.calories != null -> JournalVolume.CALORIES to item.calories.toString()
                item.distanceM != null -> JournalVolume.METRES to number(requireNotNull(item.distanceM))
                item.durationSec != null -> JournalVolume.TIME to ScoreRules.timeDigits(requireNotNull(item.durationSec).toLong())
                else -> JournalVolume.REPS to ""
            }
        return JournalMovementRow(item.movement, amount, volume, load(item.rxLoadKg?.male))
    }

    private fun load(kg: Double?): String = kg?.takeIf { it > 0.0 }?.let(::number).orEmpty()

    private fun minutes(seconds: Int): String = number(seconds / 60.0)

    private fun number(value: Double): String =
        BigDecimal.valueOf(
            value,
        ).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

    /**
     * Best known load and estimated 1RM per movement key. Sources: completed, non-warm-up actual sets with load > 0 from
     * any result, [PerformedScore.Load] of single-movement blocks, and loaded rows of Quick Journal results (max load only).
     * Health Connect results, warm-up blocks, blocks with modifications, [excludeResultId] and results after [onOrBefore]
     * are ignored. Ties keep the earliest date.
     */
    fun records(
        results: List<TrainingResult>,
        excludeResultId: String?,
        onOrBefore: String?,
    ): Map<String, MovementPersonalRecord> {
        val loads = linkedMapOf<String, Pair<Double, String>>()
        val oneRepMaxes = linkedMapOf<String, Pair<Double, String>>()

        fun offer(
            target: MutableMap<String, Pair<Double, String>>,
            movement: String,
            kg: Double?,
            date: String,
        ) {
            if (kg == null || !kg.isFinite() || kg <= 0.0) return
            val current = target[movement]
            if (current == null || kg > current.first + EPSILON) target[movement] = kg to date
        }
        results
            .filter { !it.isHealthConnect && it.id != excludeResultId && (onOrBefore == null || it.date <= onOrBefore) }
            .sortedWith(compareBy<TrainingResult> { it.date }.thenBy { it.savedAt })
            .forEach { result ->
                val journal = isJournal(result.workout)
                result.workout.blocks.forEachIndexed { index, block ->
                    val performed = result.blocks.getOrNull(index) ?: return@forEachIndexed
                    if (ExpansionWorkouts.isWarmUp(block) || performed.modifications.isNotBlank()) return@forEachIndexed
                    val score = performed.score
                    when {
                        block.recordActualSets -> {
                            val movement = block.items.singleOrNull()?.movement ?: return@forEachIndexed
                            performed.performedSets
                                .filter { it.status == StrengthSetStatus.COMPLETED && !it.warmUp && (it.loadKg ?: 0.0) > 0.0 }
                                .forEach { set ->
                                    offer(loads, movement, set.loadKg, result.date)
                                    offer(oneRepMaxes, movement, StrengthSets.oneRepMax(set).kilograms, result.date)
                                }
                        }
                        score is PerformedScore.Load && block.items.size == 1 -> {
                            val item = block.items.single()
                            offer(loads, item.movement, score.kg, result.date)
                            item.reps?.let { reps ->
                                offer(
                                    oneRepMaxes,
                                    item.movement,
                                    StrengthSets.oneRepMax(PerformedStrengthSet(score.kg, reps)).kilograms,
                                    result.date,
                                )
                            }
                        }
                        journal -> block.items.forEach { offer(loads, it.movement, it.rxLoadKg?.male, result.date) }
                    }
                }
            }
        return (loads.keys + oneRepMaxes.keys).associateWith { movement ->
            MovementPersonalRecord(
                movement = movement,
                maxLoadKg = loads[movement]?.first,
                maxLoadDate = loads[movement]?.second,
                bestOneRepMaxKg = oneRepMaxes[movement]?.first,
                bestOneRepMaxDate = oneRepMaxes[movement]?.second,
            )
        }
    }

    /** PR badges for a typed set; never a badge without a previous record. */
    fun evaluate(
        loadKg: Double?,
        reps: Int?,
        record: MovementPersonalRecord?,
    ): Set<JournalPrKind> {
        if (record == null || loadKg == null || !loadKg.isFinite() || loadKg <= 0.0) return emptySet()
        return buildSet {
            val maxLoad = record.maxLoadKg
            if (maxLoad != null && loadKg > maxLoad + EPSILON) add(JournalPrKind.MAX_LOAD)
            val best = record.bestOneRepMaxKg
            val estimate = reps?.let { StrengthSets.oneRepMax(PerformedStrengthSet(loadKg, it)).kilograms }
            if (best != null && estimate != null && estimate > best + EPSILON) add(JournalPrKind.EST_ONE_REP_MAX)
        }
    }
}
