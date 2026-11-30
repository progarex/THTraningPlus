package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.PerformedStrengthSet
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreDraft
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.StrengthSetDraft
import dev.trainingplus.core.model.StrengthSetStatus
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.serialization.encodeToString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StrengthSetsTest {
    private val block =
        WorkoutBlock(
            WorkoutFormat.STRENGTH,
            ScoreType.LOAD_SETS,
            listOf(Prescription("back_squat", reps = 8)),
            rounds = 4,
            recordActualSets = true,
        )
    private val draft =
        ScoreDraft(
            sets =
                listOf(
                    StrengthSetDraft("60", "8", "2", status = StrengthSetStatus.COMPLETED),
                    StrengthSetDraft("60", "6", status = StrengthSetStatus.COMPLETED),
                    StrengthSetDraft(status = StrengthSetStatus.SKIPPED),
                    StrengthSetDraft("20", "10", warmUp = true, status = StrengthSetStatus.COMPLETED),
                ),
        )

    @Test fun onlyConfirmedWorkContributesToVolumeAndPreservesOmissions() {
        val sets = StrengthSets.parse(draft.sets, false)
        assertEquals(840.0, StrengthSets.volumeKg(sets), 0.0)
        assertEquals(2, StrengthSets.work(sets).size)
        assertNull(sets[2].reps)
        assertEquals(PerformedScore.LoadSets(listOf(60.0, 60.0, 20.0)), ScoreRules.parse(block, draft, false))
        assertFalse(ScoreRules.isRanked(block))
        val workout = LibraryWorkout("custom-sets", "Sets", "STRENGTH", blocks = listOf(block), tags = emptyList())
        val log = LogDraft(workout, blocks = listOf(draft), date = "2026-01-01")
        val result = TrainingResult("result", workout, LocalProfile("Test"), ScoreRules.blocks(log), log.date, 1L)
        ScoreRules.validate(result)
        assertEquals("2 work sets · 14 reps", ScoreFormatter.session(result))
        assertTrue(ScoreFormatter.blocks(result).single().contains("× 6"))
        assertTrue(ScoreFormatter.blocks(result).single().contains("Skipped"))
        val converter =
            ExchangeConverter(
                listOf(
                    dev.trainingplus.core.model.CatalogMovement(
                        "back_squat",
                        "Back squat",
                        "Sentadilla",
                        dev.trainingplus.core.model.Measure.REPS,
                        "WEIGHTLIFTING",
                    ),
                ),
            )
        val exchange = ExchangeEnvelope(contents = ExchangeContents(workouts = listOf(converter.export(workout)), results = listOf(result)))
        val imported = ExchangeText.parse(exchange.encode())
        assertEquals(2, imported.schemaVersion)
        assertEquals(result, imported.contents.results.single())
        assertEquals(workout, converter.workout(imported.contents.workouts.single(), workout.id, "STRENGTH").workout)
        assertEquals(result, LibraryJson.decodeFromString<TrainingResult>(LibraryJson.encodeToString(result)))
        assertThrows(IllegalArgumentException::class.java) {
            ScoreRules.validate(result.copy(blocks = listOf(result.blocks.single().copy(score = PerformedScore.LoadSets(listOf(500.0))))))
        }
    }

    @Test fun pendingInvalidAndAllSkippedDoNotProduceSuccessfulScores() {
        listOf(
            listOf(StrengthSetDraft("50", "8")),
            listOf(StrengthSetDraft(status = StrengthSetStatus.SKIPPED)),
            listOf(StrengthSetDraft("NaN", "8", status = StrengthSetStatus.COMPLETED)),
            listOf(StrengthSetDraft("50", "0", status = StrengthSetStatus.COMPLETED)),
            listOf(StrengthSetDraft("50", "8", "11", status = StrengthSetStatus.COMPLETED)),
        ).forEach { rows ->
            assertThrows(IllegalArgumentException::class.java) { StrengthSets.parse(rows, false) }
        }
        val bodyweight = StrengthSets.parse(listOf(StrengthSetDraft("0", "8", status = StrengthSetStatus.COMPLETED)), false)
        assertEquals(0.0, StrengthSets.volumeKg(bodyweight), 0.0)
        assertEquals(
            45.359237,
            StrengthSets.parse(listOf(StrengthSetDraft("100", "8", status = StrengthSetStatus.COMPLETED)), true)[0].loadKg!!,
            0.000001,
        )
    }

    @Test fun legacyPayloadsStayLegacyWithoutInventingReps() {
        val legacy =
            LibraryJson.decodeFromString<BlockResult>(
                """{"score":{"type":"dev.trainingplus.core.model.PerformedScore.LoadSets","kg":[40.0,50.0]},"division":"RX"}""",
            )
        assertTrue(legacy.performedSets.isEmpty())
        assertFalse(LibraryJson.encodeToString(legacy).contains("performedSets"))
        ScoreRules.validate(block.copy(recordActualSets = false, rounds = 2), legacy.score)
        assertThrows(IllegalArgumentException::class.java) {
            ScoreRules.validate(block.copy(recordActualSets = false), legacy.score)
        }
    }

    @Test fun notesAndLegacyStatusDefaultsRoundTripWithoutInferringMeasuredValues() {
        val parsed =
            StrengthSets.parse(
                listOf(
                    StrengthSetDraft(
                        "80",
                        "5",
                        "2",
                        warmUp = false,
                        status = StrengthSetStatus.COMPLETED,
                        notes = " Controlled descent ",
                    ),
                ),
                false,
            ).single()
        assertEquals("Controlled descent", parsed.notes)
        assertTrue(
            ScoreFormatter.performedSet(parsed, false, AppLanguage.ENGLISH).contains("Controlled descent"),
        )
        val legacy =
            LibraryJson.decodeFromString<PerformedStrengthSet>(
                """{"loadKg":80.0,"reps":5,"warmUp":false}""",
            )
        assertEquals(StrengthSetStatus.COMPLETED, legacy.status)
        assertEquals("", legacy.notes)
        val missing =
            PerformedStrengthSet(
                loadKg = 100.0,
                reps = null,
                status = StrengthSetStatus.COMPLETED,
            )
        assertNull(StrengthSets.volumeKgOrNull(listOf(missing)))
        assertNull(StrengthSets.topSet(listOf(missing)))
        assertNull(StrengthSets.preview(StrengthSetDraft(load = "100"), false))
        assertNull(StrengthSets.oneRepMax(missing).kilograms)
    }

    @Test fun pureMetricsKeepEstimateStatusAndComparableDeltasExplicit() {
        val sets =
            listOf(
                PerformedStrengthSet(60.0, 5, 2, status = StrengthSetStatus.COMPLETED),
                PerformedStrengthSet(65.0, 3, 1, status = StrengthSetStatus.COMPLETED),
                PerformedStrengthSet(20.0, 10, 4, warmUp = true, status = StrengthSetStatus.COMPLETED),
                PerformedStrengthSet(status = StrengthSetStatus.SKIPPED),
            )
        assertEquals(495.0, StrengthSets.volumeKg(sets), 0.0)
        assertEquals(8, StrengthSets.totalRepsOrNull(sets))
        assertEquals(65.0, StrengthSets.topSet(sets)?.loadKg ?: 0.0, 0.0)
        val estimate = StrengthSets.bestOneRepMax(sets)
        assertEquals(71.5, estimate.kilograms ?: 0.0, 0.000001)
        assertEquals(StrengthOneRepMaxStatus.ESTIMATED, estimate.status)
        assertTrue(estimate.estimated)
        assertEquals(
            81.25,
            StrengthSets.externalLoadPercentBodyweight(requireNotNull(StrengthSets.topSet(sets)).loadKg!!, 80.0)!!,
            0.0,
        )
        assertNull(StrengthSets.externalLoadPercentBodyweight(65.0, null))
        val comparison =
            requireNotNull(
                StrengthSets.compare(
                    PerformedStrengthSet(70.0, 5, status = StrengthSetStatus.COMPLETED),
                    PerformedStrengthSet(60.0, 5, status = StrengthSetStatus.COMPLETED),
                ),
            )
        assertNotNull(StrengthSets.preview(StrengthSetDraft(load = "60", reps = "5"), false))
        assertEquals(10.0, comparison.loadDeltaKg, 0.0)
        assertEquals(0, comparison.repsDelta)
        assertEquals(50.0, comparison.volumeDeltaKg ?: 0.0, 0.0)
        val single = StrengthSets.oneRepMax(PerformedStrengthSet(100.0, 1, status = StrengthSetStatus.COMPLETED))
        assertEquals(StrengthOneRepMaxStatus.SINGLE_REP_SET, single.status)
        assertFalse(single.estimated)
    }

    @Test fun movementHistoryRecordsTrendsAndMigrationPreserveKnownLoadsOnly() {
        val workout =
            LibraryWorkout(
                "strength-history",
                "Strength history",
                "STRENGTH",
                blocks = listOf(block),
                tags = emptyList(),
            )

        fun result(
            id: String,
            date: String,
            savedAt: Long,
            sets: List<PerformedStrengthSet>,
            bodyweightKg: Double? = 80.0,
        ) = TrainingResult(
            id,
            workout,
            LocalProfile("Test", bodyweightKg = bodyweightKg),
            listOf(
                BlockResult(
                    PerformedScore.LoadSets(StrengthSets.loads(sets)),
                    Division.RX,
                    performedSets = sets,
                ),
            ),
            date,
            savedAt,
        )
        val old =
            result(
                "old",
                "2026-01-01",
                1,
                listOf(PerformedStrengthSet(60.0, 5, status = StrengthSetStatus.COMPLETED)),
            )
        val new =
            result(
                "new",
                "2026-01-08",
                2,
                listOf(
                    PerformedStrengthSet(65.0, 5, status = StrengthSetStatus.COMPLETED),
                    PerformedStrengthSet(60.0, 4, status = StrengthSetStatus.COMPLETED),
                ),
                bodyweightKg = 80.0,
            )
        val history = StrengthSets.movementSessions(listOf(new, old), "back_squat")
        assertEquals(listOf("old", "new"), history.map { it.resultId })
        assertEquals(300.0, history.first().volumeKg ?: 0.0, 0.0)
        assertEquals(565.0, history.last().volumeKg ?: 0.0, 0.0)
        assertEquals(565.0, StrengthSets.sessionVolumeKg(new) ?: 0.0, 0.0)
        val trend = StrengthSets.trend(history.last(), history.first())
        assertEquals(265.0, trend.volumeDeltaKg ?: 0.0, 0.0)
        assertEquals(5.0, trend.topLoadDeltaKg ?: 0.0, 0.0)
        val records = StrengthSets.repRecords(listOf(old, new), "back_squat")
        assertEquals(60.0, records.first { it.reps == 4 }.loadKg, 0.0)
        assertEquals(65.0, records.first { it.reps == 5 }.loadKg, 0.0)
        assertTrue(StrengthSets.isPr(old, 0, listOf(old)))
        assertTrue(StrengthSets.isPr(new, 0, listOf(old, new)))

        val legacyBlock =
            WorkoutBlock(
                WorkoutFormat.STRENGTH,
                ScoreType.LOAD,
                listOf(Prescription("back_squat", reps = 5)),
                rounds = 3,
            )
        val legacyWorkout =
            LibraryWorkout("legacy-sets", "Legacy", "STRENGTH", blocks = listOf(legacyBlock), tags = emptyList())
        val legacyDraft =
            LogDraft(
                legacyWorkout,
                blocks = listOf(ScoreDraft(primary = "60")),
                date = "2026-01-01",
            )
        val migrated = StrengthSets.migrateDraft(legacyDraft)
        assertTrue(migrated.workout.blocks.single().recordActualSets)
        assertEquals(ScoreType.LOAD_SETS, migrated.workout.blocks.single().scoreType)
        assertEquals(listOf("60", "", ""), migrated.blocks.single().sets.map { it.load })
        assertTrue(migrated.blocks.single().sets.all { it.reps.isBlank() && it.status == StrengthSetStatus.PENDING })
    }

    @Test fun sameSessionSetsArePartOfLivePersonalRecordBaselines() {
        val stronger =
            PerformedStrengthSet(
                loadKg = 80.0,
                reps = 5,
                status = StrengthSetStatus.COMPLETED,
            )
        val weaker =
            PerformedStrengthSet(
                loadKg = 75.0,
                reps = 5,
                status = StrengthSetStatus.COMPLETED,
            )

        assertTrue(StrengthSets.personalRecords(listOf(weaker), null, emptyList()).isNotEmpty())
        assertTrue(StrengthSets.personalRecords(listOf(weaker), null, emptyList(), listOf(stronger)).isEmpty())
    }

    @Test fun perSetNotesRequireSchemaFourWhileOldBackupsRemainReadable() {
        val set = StrengthSetDraft("60", "5", status = StrengthSetStatus.COMPLETED, notes = "Paused rep")
        val current =
            TrainingResult(
                "noted",
                LibraryWorkout("noted-workout", "Noted", "STRENGTH", blocks = listOf(block), tags = emptyList()),
                LocalProfile("Test"),
                ScoreRules.blocks(
                    LogDraft(
                        LibraryWorkout("noted-workout", "Noted", "STRENGTH", blocks = listOf(block), tags = emptyList()),
                        blocks = listOf(ScoreDraft(sets = listOf(set, StrengthSetDraft(status = StrengthSetStatus.SKIPPED)))),
                        date = "2026-01-01",
                    ),
                ),
                "2026-01-01",
                1,
            )
        val envelope = ExchangeEnvelope(contents = ExchangeContents(results = listOf(current)))
        assertEquals(4, ExchangeText.parse(envelope.encode()).schemaVersion)
        assertEquals(current, ExchangeText.parse(envelope.encode()).contents.results.single())
    }
}
