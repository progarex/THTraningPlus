package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.PerformedStrengthSet
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.StrengthSetDraft
import dev.trainingplus.core.model.StrengthSetStatus
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlin.math.abs

enum class StrengthOneRepMaxStatus { UNAVAILABLE, ESTIMATED, SINGLE_REP_SET }

data class StrengthOneRepMax(
    val kilograms: Double?,
    val status: StrengthOneRepMaxStatus,
) {
    val estimated: Boolean get() = status == StrengthOneRepMaxStatus.ESTIMATED
}

data class StrengthSetComparison(
    val current: PerformedStrengthSet,
    val previous: PerformedStrengthSet,
    val loadDeltaKg: Double,
    val repsDelta: Int,
    val volumeDeltaKg: Double?,
    val oneRepMaxDeltaKg: Double?,
)

data class StrengthRepRecord(
    val reps: Int,
    val loadKg: Double,
    val date: String? = null,
    val resultId: String? = null,
    val setIndex: Int? = null,
)

data class StrengthMovementSession(
    val resultId: String,
    val date: String,
    val savedAt: Long,
    val bodyweightKg: Double?,
    val sets: List<PerformedStrengthSet>,
    val volumeKg: Double?,
    val totalReps: Int?,
    val topSet: PerformedStrengthSet?,
    val oneRepMax: StrengthOneRepMax,
) {
    val topLoadKg: Double? get() = topSet?.loadKg
    val bodyweightPercent: Double? get() = topLoadKg?.let { StrengthSets.externalLoadPercentBodyweight(it, bodyweightKg) }
}

data class StrengthSessionTrend(
    val volumeDeltaKg: Double?,
    val repsDelta: Int?,
    val topLoadDeltaKg: Double?,
    val oneRepMaxDeltaKg: Double?,
)

enum class StrengthRecordKind { LOAD_AT_REPS, REPS_AT_LOAD, ONE_REP_MAX, MOVEMENT_VOLUME }

data class StrengthPersonalRecord(
    val kind: StrengthRecordKind,
    val loadKg: Double? = null,
    val reps: Int? = null,
    val volumeKg: Double? = null,
)

object StrengthSets {
    const val SET_NOTES_LIMIT = 1000

    fun parse(
        rows: List<StrengthSetDraft>,
        pounds: Boolean,
    ): List<PerformedStrengthSet> =
        rows.map { row ->
            require(row.status != StrengthSetStatus.PENDING) { "Confirm or skip every set." }
            require(row.notes.length <= SET_NOTES_LIMIT) { "Set notes must be at most $SET_NOTES_LIMIT characters." }
            if (row.status == StrengthSetStatus.SKIPPED) {
                PerformedStrengthSet(
                    status = StrengthSetStatus.SKIPPED,
                    warmUp = row.warmUp,
                    notes = row.notes.trim(),
                )
            } else {
                PerformedStrengthSet(
                    loadKg = parsedLoad(row.load, pounds),
                    reps = parsedReps(row.reps),
                    rir = parsedRir(row.rir),
                    warmUp = row.warmUp,
                    status = row.status,
                    notes = row.notes.trim(),
                )
            }
        }.also(::validate)

    /** A live, uncommitted preview. Missing or invalid repetitions deliberately produce no preview. */
    fun preview(
        row: StrengthSetDraft,
        pounds: Boolean,
    ): PerformedStrengthSet? {
        if (row.status == StrengthSetStatus.SKIPPED) return null
        val load = runCatching { parsedLoad(row.load, pounds) }.getOrNull() ?: return null
        val reps = runCatching { parsedReps(row.reps) }.getOrNull() ?: return null
        val rirResult = runCatching { parsedRir(row.rir) }
        if (rirResult.isFailure) return null
        val rir = rirResult.getOrNull()
        if (!load.isFinite() || load !in 0.0..2000.0 || reps !in 1..1000 || rir != null && rir !in 0..10) return null
        if (row.notes.length > SET_NOTES_LIMIT) return null
        return PerformedStrengthSet(
            loadKg = load,
            reps = reps,
            rir = rir,
            warmUp = row.warmUp,
            status = StrengthSetStatus.COMPLETED,
            notes = row.notes.trim(),
        )
    }

    private fun parsedLoad(
        raw: String,
        pounds: Boolean,
    ): Double =
        requireNotNull(raw.replace(',', '.').toDoubleOrNull()) {
            "Enter the external load (0 for bodyweight)."
        }.let { it * if (pounds) ScoreRules.POUNDS_TO_KG else 1.0 }

    private fun parsedReps(raw: String): Int = requireNotNull(raw.toIntOrNull()) { "Enter completed repetitions." }

    private fun parsedRir(raw: String): Int? = if (raw.isBlank()) null else requireNotNull(raw.toIntOrNull()) { "RIR must be 0-10." }

    fun validate(rows: List<PerformedStrengthSet>) {
        require(rows.size in 1..20) { "Use 1-20 sets per exercise." }
        require(rows.any { it.status == StrengthSetStatus.COMPLETED }) { "Complete at least one set per exercise." }
        rows.forEach {
            require(it.status != StrengthSetStatus.PENDING) { "Pending sets cannot be saved." }
            require(it.notes.length <= SET_NOTES_LIMIT) { "Set notes must be at most $SET_NOTES_LIMIT characters." }
            if (it.status == StrengthSetStatus.SKIPPED) {
                require(it.loadKg == null && it.reps == null && it.rir == null) { "Skipped sets have no performed measurements." }
            } else {
                val load = it.loadKg
                require(load != null && load.isFinite() && load in 0.0..2000.0) { "External load must be 0-2000 kg." }
                require(it.reps != null && it.reps in 1..1000) { "Repetitions must be 1-1000." }
                require(it.rir == null || it.rir in 0..10) { "RIR must be 0-10." }
            }
        }
    }

    /** A single-movement strength result can capture actual sets; a singular max-load score is one unconfirmed set. */
    fun canRecordActualSets(block: WorkoutBlock): Boolean =
        !block.freeform &&
            block.format == WorkoutFormat.STRENGTH &&
            block.effectiveScoreType in setOf(ScoreType.LOAD, ScoreType.LOAD_SETS) &&
            block.items.size == 1 &&
            ((block.effectiveScoreType == ScoreType.LOAD && block.rounds == null) || block.rounds in 1..20) &&
            block.repScheme == null

    fun withActualSets(workout: LibraryWorkout): LibraryWorkout =
        workout.copy(
            blocks =
                workout.blocks.map { block ->
                    if (!block.recordActualSets && canRecordActualSets(block)) {
                        block.copy(scoreType = ScoreType.LOAD_SETS, rounds = block.rounds ?: 1, recordActualSets = true)
                    } else {
                        block
                    }
                },
        )

    /**
     * Migrates an old load-only draft into explicit, unconfirmed set rows. Only known loads are carried over;
     * repetition counts stay blank until the athlete enters them.
     */
    fun migrateDraft(
        draft: LogDraft,
        workout: LibraryWorkout = withActualSets(draft.workout),
    ): LogDraft {
        require(draft.blocks.size == draft.workout.blocks.size && workout.blocks.size == draft.blocks.size)
        val blocks =
            draft.blocks.mapIndexed { index, raw ->
                val before = draft.workout.blocks[index]
                val after = workout.blocks[index]
                if (!after.recordActualSets || before.recordActualSets) {
                    raw
                } else {
                    val knownLoads =
                        when (before.effectiveScoreType) {
                            ScoreType.LOAD -> listOf(raw.primary)
                            ScoreType.LOAD_SETS -> raw.rows
                            else -> emptyList()
                        }
                    raw.copy(
                        primary = "",
                        rows = emptyList(),
                        sets =
                            List(after.rounds ?: 1) { setIndex ->
                                StrengthSetDraft(load = knownLoads.getOrNull(setIndex).orEmpty())
                            },
                    )
                }
            }
        return draft.copy(workout = workout, blocks = blocks)
    }

    fun work(rows: List<PerformedStrengthSet>): List<PerformedStrengthSet> =
        rows.filter { it.status == StrengthSetStatus.COMPLETED && !it.warmUp }

    /** Null when any completed work set is missing a value; no repetitions are inferred. */
    fun volumeKgOrNull(rows: List<PerformedStrengthSet>): Double? {
        val sets = work(rows)
        if (sets.any { it.loadKg == null || it.reps == null }) return null
        return sets.sumOf { requireNotNull(it.loadKg) * requireNotNull(it.reps) }
    }

    fun volumeKg(rows: List<PerformedStrengthSet>): Double = requireNotNull(volumeKgOrNull(rows)) { "Actual reps are required for volume." }

    fun sessionVolumeKg(result: TrainingResult): Double? {
        val sets = result.blocks.map { it.performedSets }.filter { it.isNotEmpty() }
        if (sets.isEmpty()) return null
        val volumes = sets.map(::volumeKgOrNull)
        if (volumes.any { it == null }) return null
        return volumes.sumOf { it ?: 0.0 }
    }

    fun movementVolumeKg(
        result: TrainingResult,
        movement: String,
    ): Double? {
        val blocks =
            result.workout.blocks.mapIndexedNotNull { index, block ->
                val performed = result.blocks.getOrNull(index)
                if (block.recordActualSets && block.items.singleOrNull()?.movement == movement &&
                    performed?.modifications.isNullOrBlank()
                ) {
                    performed?.performedSets
                } else {
                    null
                }
            }
        if (blocks.isEmpty()) return null
        val volumes = blocks.map(::volumeKgOrNull)
        if (volumes.any { it == null }) return null
        return volumes.sumOf { it ?: 0.0 }
    }

    fun totalRepsOrNull(rows: List<PerformedStrengthSet>): Int? {
        val sets = work(rows)
        if (sets.any { it.reps == null }) return null
        return sets.sumOf { requireNotNull(it.reps) }
    }

    fun loads(rows: List<PerformedStrengthSet>): List<Double> =
        rows.filter { it.status == StrengthSetStatus.COMPLETED }.map { requireNotNull(it.loadKg) }

    fun topSet(rows: List<PerformedStrengthSet>): PerformedStrengthSet? =
        work(rows)
            .filter { it.loadKg != null && it.reps != null }
            .maxWithOrNull(compareBy<PerformedStrengthSet> { it.loadKg }.thenBy { it.reps })

    fun oneRepMax(set: PerformedStrengthSet): StrengthOneRepMax {
        val load = set.loadKg
        val reps = set.reps
        if (set.status != StrengthSetStatus.COMPLETED || load == null || reps == null || load <= 0.0) {
            return StrengthOneRepMax(null, StrengthOneRepMaxStatus.UNAVAILABLE)
        }
        return when {
            reps == 1 -> StrengthOneRepMax(load, StrengthOneRepMaxStatus.SINGLE_REP_SET)
            reps in 2..10 -> StrengthOneRepMax(load * (1.0 + reps / 30.0), StrengthOneRepMaxStatus.ESTIMATED)
            else -> StrengthOneRepMax(null, StrengthOneRepMaxStatus.UNAVAILABLE)
        }
    }

    fun bestOneRepMax(rows: List<PerformedStrengthSet>): StrengthOneRepMax =
        work(rows).map(::oneRepMax).filter { it.kilograms != null }
            .maxWithOrNull(
                compareBy<StrengthOneRepMax> { it.kilograms }
                    .thenBy { if (it.status == StrengthOneRepMaxStatus.SINGLE_REP_SET) 1 else 0 },
            ) ?: StrengthOneRepMax(null, StrengthOneRepMaxStatus.UNAVAILABLE)

    fun externalLoadPercentBodyweight(
        loadKg: Double,
        bodyweightKg: Double?,
    ): Double? {
        val bodyweight = bodyweightKg?.takeIf { it.isFinite() && it > 0.0 } ?: return null
        if (!loadKg.isFinite() || loadKg < 0.0) return null
        return loadKg / bodyweight * 100.0
    }

    fun comparable(
        current: PerformedStrengthSet,
        previous: PerformedStrengthSet,
    ): Boolean =
        current.status == StrengthSetStatus.COMPLETED &&
            previous.status == StrengthSetStatus.COMPLETED &&
            current.warmUp == previous.warmUp &&
            current.loadKg != null &&
            current.reps != null &&
            previous.loadKg != null &&
            previous.reps != null

    fun compare(
        current: PerformedStrengthSet,
        previous: PerformedStrengthSet,
    ): StrengthSetComparison? {
        if (!comparable(current, previous)) return null
        val currentOneRm = oneRepMax(current).kilograms
        val previousOneRm = oneRepMax(previous).kilograms
        return StrengthSetComparison(
            current = current,
            previous = previous,
            loadDeltaKg = requireNotNull(current.loadKg) - requireNotNull(previous.loadKg),
            repsDelta = requireNotNull(current.reps) - requireNotNull(previous.reps),
            volumeDeltaKg =
                volumeKgOrNull(listOf(current))?.let { currentVolume ->
                    volumeKgOrNull(listOf(previous))?.let { currentVolume - it }
                },
            oneRepMaxDeltaKg =
                if (currentOneRm != null && previousOneRm != null) currentOneRm - previousOneRm else null,
        )
    }

    fun movementSessions(
        results: List<TrainingResult>,
        movement: String,
        beforeOrOn: String? = null,
    ): List<StrengthMovementSession> =
        results
            .filter { !it.isHealthConnect && (beforeOrOn == null || it.date <= beforeOrOn) }
            .sortedWith(compareBy<TrainingResult> { it.date }.thenBy { it.savedAt })
            .mapNotNull { result ->
                val sets =
                    result.workout.blocks.flatMapIndexed { index, block ->
                        val performed = result.blocks.getOrNull(index)
                        if (block.recordActualSets && block.items.singleOrNull()?.movement == movement &&
                            performed?.modifications.isNullOrBlank() && performed?.performedSets?.isNotEmpty() == true
                        ) {
                            performed.performedSets
                        } else {
                            emptyList()
                        }
                    }
                if (sets.isEmpty() || work(sets).isEmpty()) {
                    null
                } else {
                    StrengthMovementSession(
                        result.id,
                        result.date,
                        result.savedAt,
                        result.profile.bodyweightKg,
                        sets,
                        volumeKgOrNull(sets),
                        totalRepsOrNull(sets),
                        topSet(sets),
                        bestOneRepMax(sets),
                    )
                }
            }

    fun repRecords(rows: List<PerformedStrengthSet>): List<StrengthRepRecord> =
        work(rows).filter { it.loadKg != null && it.reps != null }
            .withIndex()
            .groupBy { requireNotNull(it.value.reps) }
            .map { (reps, entries) ->
                val best = entries.maxWith(compareBy<IndexedValue<PerformedStrengthSet>> { it.value.loadKg })
                StrengthRepRecord(reps, requireNotNull(best.value.loadKg), setIndex = best.index)
            }.sortedBy { it.reps }

    fun repRecords(
        results: List<TrainingResult>,
        movement: String,
    ): List<StrengthRepRecord> =
        movementSessions(results, movement)
            .flatMap { session ->
                work(session.sets).mapIndexedNotNull { index, set ->
                    if (set.loadKg == null || set.reps == null) {
                        null
                    } else {
                        StrengthRepRecord(
                            requireNotNull(set.reps),
                            requireNotNull(set.loadKg),
                            session.date,
                            session.resultId,
                            index,
                        )
                    }
                }
            }.groupBy { it.reps }.map { (reps, entries) ->
                entries.maxWith(
                    compareBy<StrengthRepRecord> { it.loadKg }
                        .thenBy { it.date ?: "" }
                        .thenBy { it.resultId ?: "" },
                ).copy(reps = reps)
            }.sortedBy { it.reps }

    fun trend(
        current: StrengthMovementSession,
        previous: StrengthMovementSession?,
    ): StrengthSessionTrend {
        val currentTop = current.topLoadKg
        val previousTop = previous?.topLoadKg
        val currentEstimate = current.oneRepMax.kilograms
        val previousEstimate = previous?.oneRepMax?.kilograms
        return StrengthSessionTrend(
            volumeDeltaKg =
                if (current.volumeKg != null && previous?.volumeKg != null) current.volumeKg - previous.volumeKg else null,
            repsDelta =
                if (current.totalReps != null && previous?.totalReps != null) current.totalReps - previous.totalReps else null,
            topLoadDeltaKg = if (currentTop != null && previousTop != null) currentTop - previousTop else null,
            oneRepMaxDeltaKg = if (currentEstimate != null && previousEstimate != null) currentEstimate - previousEstimate else null,
        )
    }

    fun lastSession(
        results: List<TrainingResult>,
        movement: String,
        beforeOrOn: String,
    ): StrengthMovementSession? = movementSessions(results, movement, beforeOrOn).lastOrNull()

    fun last(
        results: List<TrainingResult>,
        movement: String,
        beforeOrOn: String,
    ): List<PerformedStrengthSet> = lastSession(results, movement, beforeOrOn)?.sets.orEmpty()

    fun personalRecords(
        currentSets: List<PerformedStrengthSet>,
        currentVolumeKg: Double?,
        priorSessions: List<StrengthMovementSession>,
        sameSessionSets: List<PerformedStrengthSet> = emptyList(),
    ): List<StrengthPersonalRecord> {
        val current = work(currentSets)
        val sameSession = work(sameSessionSets)
        val previous = priorSessions.flatMap { work(it.sets) } + sameSession
        val records = mutableListOf<StrengthPersonalRecord>()
        current.filter { it.loadKg != null && it.reps != null }.forEach { set ->
            val load = requireNotNull(set.loadKg)
            val reps = requireNotNull(set.reps)
            val previousAtReps = previous.filter { it.reps == reps }.mapNotNull { it.loadKg }.maxOrNull()
            if (previousAtReps == null || load > previousAtReps + 0.000_001) {
                records += StrengthPersonalRecord(StrengthRecordKind.LOAD_AT_REPS, loadKg = load, reps = reps)
            }
            val previousRepsAtLoad =
                previous.filter { it.loadKg?.let { old -> abs(old - load) < 0.000_001 } == true }
                    .mapNotNull { it.reps }.maxOrNull()
            val dominatedInSession =
                sameSession.any {
                    val previousLoad = it.loadKg ?: return@any false
                    val previousReps = it.reps ?: return@any false
                    previousLoad >= load - 0.000_001 && previousReps >= reps
                }
            if (!dominatedInSession && (previousRepsAtLoad == null || reps > previousRepsAtLoad)) {
                records += StrengthPersonalRecord(StrengthRecordKind.REPS_AT_LOAD, loadKg = load, reps = reps)
            }
        }
        val currentOneRm = bestOneRepMax(currentSets).kilograms
        val sameSessionOneRm = bestOneRepMax(sameSessionSets).kilograms
        val previousOneRm = (priorSessions.mapNotNull { it.oneRepMax.kilograms } + listOfNotNull(sameSessionOneRm)).maxOrNull()
        if (currentOneRm != null && (previousOneRm == null || currentOneRm > previousOneRm + 0.000_001)) {
            records += StrengthPersonalRecord(StrengthRecordKind.ONE_REP_MAX, loadKg = currentOneRm)
        }
        val previousVolume = priorSessions.mapNotNull { it.volumeKg }.maxOrNull()
        if (currentVolumeKg != null && (previousVolume == null || currentVolumeKg > previousVolume + 0.000_001)) {
            records += StrengthPersonalRecord(StrengthRecordKind.MOVEMENT_VOLUME, volumeKg = currentVolumeKg)
        }
        return records.distinctBy {
            when (it.kind) {
                StrengthRecordKind.LOAD_AT_REPS -> "${it.kind}|${it.reps}"
                StrengthRecordKind.REPS_AT_LOAD -> "${it.kind}|${it.loadKg}"
                StrengthRecordKind.ONE_REP_MAX, StrengthRecordKind.MOVEMENT_VOLUME -> it.kind.name
            }
        }
    }

    fun isPr(
        result: TrainingResult,
        index: Int,
        all: List<TrainingResult>,
    ): Boolean {
        val block = result.workout.blocks.getOrNull(index)?.takeIf { it.recordActualSets } ?: return false
        val movement = block.items.singleOrNull()?.movement ?: return false
        val performed = result.blocks.getOrNull(index)?.takeIf { it.modifications.isBlank() } ?: return false
        val earlier =
            movementSessions(all, movement).filter {
                it.resultId != result.id && (it.date < result.date || (it.date == result.date && it.savedAt < result.savedAt))
            }
        val current =
            movementSessions(listOf(result), movement).singleOrNull()
                ?: return personalRecords(performed.performedSets, volumeKgOrNull(performed.performedSets), earlier).isNotEmpty()
        return personalRecords(current.sets, current.volumeKg, earlier).isNotEmpty()
    }
}
