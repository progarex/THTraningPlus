package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.EnergyEstimates
import dev.trainingplus.core.domain.ExpansionLibrary
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.domain.MovementKnowledge
import dev.trainingplus.core.domain.MovementMuscles
import dev.trainingplus.core.domain.QuickJournal
import dev.trainingplus.core.domain.ResultMetrics
import dev.trainingplus.core.domain.ScoreFormatter
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.UserMovements
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.JournalBlock
import dev.trainingplus.core.model.JournalBlockType
import dev.trainingplus.core.model.JournalDay
import dev.trainingplus.core.model.JournalMovementRow
import dev.trainingplus.core.model.JournalSet
import dev.trainingplus.core.model.JournalVolume
import dev.trainingplus.core.model.JournalWodFormat
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.TrainingResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** History rendering and library loading for Quick Journal results and user movements, without Android. */
class QuickJournalHistoryTest {
    private val seed =
        LibraryRules.decode(
            File(
                generateSequence(File("").absoluteFile) { it.parentFile }
                    .first { File(it, "assets/opentraining_workout_library.json").exists() },
                "assets/opentraining_workout_library.json",
            ).readText(),
        )
    private val user = UserMovements.create("Pistola Búlgara", UserMovements.Kind.WEIGHT, seed.movements.map { it.key }.toSet())
    private val movements = (seed.movements + user).associateBy { it.key }
    private val today = LocalDate.of(2026, 12, 14)

    private fun state(language: AppLanguage = AppLanguage.ENGLISH) =
        LibraryState(
            loading = false,
            movements = movements.mapValues { MovementKnowledge.withLocalDetail(it.value) },
            preferences = AppPreferences().update("locale", language.tag),
        )

    private fun journal(): TrainingResult {
        val day =
            JournalDay(
                today.toString(),
                blocks =
                    listOf(
                        JournalBlock("block-1", JournalBlockType.WARM_UP, notes = "Easy row and mobility"),
                        JournalBlock(
                            "block-2",
                            JournalBlockType.SETS,
                            movement = "back_squat",
                            sets = listOf(JournalSet("120", "5", true), JournalSet("120", "5", true)),
                        ),
                        JournalBlock(
                            "block-3",
                            JournalBlockType.SUPERSET,
                            rows =
                                listOf(
                                    JournalMovementRow(user.key, "8", load = "20"),
                                    JournalMovementRow("push_press", "5", load = "60"),
                                ),
                            rounds = "3",
                        ),
                        JournalBlock(
                            "block-4",
                            JournalBlockType.WORKOUT,
                            rows =
                                listOf(
                                    JournalMovementRow("row_cal", "15", JournalVolume.CALORIES),
                                    JournalMovementRow("burpee", "10"),
                                ),
                            format = JournalWodFormat.AMRAP,
                            durationMin = "12",
                            result = "4",
                            resultReps = "7",
                        ),
                    ),
            )
        val build = QuickJournal.build(day, LocalProfile("Athlete"), movements, "Quick Journal · $today", 1L, false, today)
        return requireNotNull(build.result) { "${build.errors} ${build.dayError}" }
    }

    @Test
    fun userMovementsGetLocalDetailAndSurviveTheExpansionCatalogueValidation() {
        val created =
            UserMovements.Kind.entries.flatMap { kind ->
                listOf("Pistola Búlgara", "X", "跑步", "x".repeat(UserMovements.NAME_LIMIT)).mapIndexed { index, name ->
                    UserMovements.create(name, kind, setOf("user-movement")).copy(key = "user-${kind.name.lowercase()}-$index")
                }
            }
        created.forEach { movement ->
            val detailed = MovementKnowledge.withLocalDetail(movement)
            assertTrue(movement.key, detailed.detail?.problems().orEmpty().isEmpty())
            assertEquals(movement.nameEn, detailed.nameEn)
        }
        // The expansion import validates the stored catalogue, which now includes user movements.
        val library = ExpansionLibrary.validated(seed.movements + created)
        assertTrue(created.all { movement -> library.movements.any { it.key == movement.key } })
    }

    @Test
    fun journalBlocksHaveReadableLabelsInEveryLanguage() {
        val result = journal()
        assertEquals(5, result.workout.blocks.size)
        assertEquals(
            listOf("Warm-up", "Back squat", "Superset 1 · Pistola Búlgara", "Superset 1 · Push press", "Row (calories), Burpee"),
            result.blocks.indices.map { historyBlockLabel(state(), result, it) },
        )
        assertEquals("Calentamiento", historyBlockLabel(state(AppLanguage.SPANISH), result, 0))
        assertEquals("Supersèrie 1 · Pistola Búlgara", historyBlockLabel(state(AppLanguage.CATALAN), result, 2))
        assertEquals("Riscaldamento", historyBlockLabel(state(AppLanguage.ITALIAN), result, 0))
        val other = result.copy(workout = result.workout.copy(tags = emptyList()))
        assertEquals("Warm-up", historyBlockLabel(state(), other, 0))
        assertEquals("2", historyBlockLabel(state(), other, 1))
    }

    @Test
    fun journalResultsRenderSummariesWithoutCrashingOnEmptyWarmUps() {
        val result = journal()
        assertTrue(result.workout.blocks.first().items.isEmpty())
        assertTrue(result.workout.blocks.last().freeform)
        result.blocks.forEachIndexed { index, block ->
            val metrics = ResultMetrics.forBlock(result.workout.blocks[index], block.score, pounds = false, spanish = false)
            assertTrue(metrics.isNotEmpty())
            ScoreRules.isPr(result, index, listOf(result))
        }
        AppLanguage.entries.forEach { language ->
            assertTrue(ScoreFormatter.session(result, false, language).isNotBlank())
        }
        assertTrue(ScoreFormatter.session(result, pounds = true, spanish = true).contains("4 rondas + 7 repeticiones"))
        assertTrue(MovementMuscles.forSession(result.workout.blocks).primary.isNotEmpty())
        EnergyEstimates.forResult(result)
        val restored = QuickJournal.fromResult(result)
        assertEquals(4, restored.blocks.size)
    }
}
