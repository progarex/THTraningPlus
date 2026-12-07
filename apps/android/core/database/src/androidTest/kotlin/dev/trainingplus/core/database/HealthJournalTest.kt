package dev.trainingplus.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class HealthJournalTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "health-journal-${UUID.randomUUID()}.db"
    private val database = JournalDatabase.open(context, name)
    private val start = Instant.parse("2026-10-25T10:00:00Z").toEpochMilli()

    @After
    fun cleanUp() {
        database.close()
        context.deleteDatabase(name)
    }

    @Test
    fun runsAndTrailRunsUseFreeRunAndWalkingUsesWalkWithRealMetrics() {
        profile()
        val run = activity("run")
        val trail = activity("trail").copy(row = row("trail").copy(startMillis = start + 7_200_000, endMillis = start + 9_000_000))
        val walk = activity("walk", HealthWorkoutKind.WALKING)
        save(listOf(run, trail, walk))
        val results = results()
        assertEquals(3, results.size)
        assertEquals(2, results.count { it.workout.id == "live-free-run" })
        assertEquals(1, results.count { it.workout.id == "live-walk" })
        assertEquals(2, database.training().results().sumOf { it.prCount })
        results.forEach {
            assertEquals(PerformedScore.DistanceTime(5000.0, 1800), it.blocks.single().score)
            assertEquals("Source: Garmin", it.workout.description)
            assertFalse(it.workout.description.orEmpty().contains("com.garmin"))
            assertNotNull(it.healthConnect)
        }
    }

    @Test
    fun missingDistanceUsesActivityNameNotFreeRunAndRepeatsReuseOneWorkout() {
        profile()
        val first =
            activity(
                "first",
            ).copy(row = row("first").copy(title = "Evening activity", distanceMeters = null), name = "Evening activity")
        val second = first.copy(row = first.row.copy(id = "second", startMillis = start + 7_200_000, endMillis = start + 9_000_000))
        save(listOf(first, second))
        assertEquals(1, database.tracking().customWorkouts().size)
        assertEquals(1, results().map { it.workout.id }.distinct().size)
        assertEquals(0, database.training().results().sumOf { it.prCount })
        results().forEach {
            assertEquals("Evening activity", it.workout.name)
            assertTrue(it.blocks.single().score is PerformedScore.Time)
            assertFalse(ScoreRules.isPr(it, 0, results()))
        }
        save(listOf(first, second))
        assertEquals(2, results().size)
        assertEquals(1, database.tracking().customWorkouts().size)
    }

    @Test
    fun sourceUpdatesAndSourceChangesUpdateTheSameResultWithoutDuplicates() {
        profile()
        val original = activity("one")
        save(listOf(original))
        val id = results().single().id
        val updated = original.copy(row = original.row.copy(distanceMeters = 5010.0))
        save(listOf(updated))
        assertEquals(id, results().single().id)
        assertEquals(5010.0, (results().single().blocks.single().score as PerformedScore.DistanceTime).metres, 0.0)
        val mirror = updated.copy(row = updated.row.copy(id = "mirror", origin = "other.source"), sourceName = "Other")
        save(listOf(mirror))
        assertEquals(id, results().single().id)
        assertEquals("mirror", results().single().healthConnect?.recordId)
        save(emptyList())
        assertTrue(results().isEmpty())
    }

    @Test
    fun matchingCompatibleUserWorkoutIsRepeatedButUnavailableRepsAreNotInvented() {
        profile()
        val mapped = activity("one", HealthWorkoutKind.OTHER).copy(name = "Yoga")
        val custom =
            dev.trainingplus.core.domain.FreeformWorkouts.build(
                "custom-yoga",
                "Yoga",
                "My workout",
                dev.trainingplus.core.domain.FreeformType.FOR_TIME,
                null,
            )
        database.tracking().insertWorkout(CustomWorkoutRow(custom.id, LibraryJson.encodeToString(custom)))
        save(listOf(mapped))
        assertEquals(custom.id, results().single().workout.id)
        assertEquals(
            "My workout",
            LibraryJson.decodeFromString<dev.trainingplus.core.model.LibraryWorkout>(
                database.tracking().customWorkout(custom.id)!!.payload,
            ).description,
        )
        val incompatible =
            custom.copy(
                id = "custom-reps",
                name = "Circuit",
                blocks =
                    custom.blocks.map {
                        it.copy(
                            format = dev.trainingplus.core.model.WorkoutFormat.AMRAP,
                            scoreType = dev.trainingplus.core.model.ScoreType.ROUNDS_REPS,
                            durationSec = 1800,
                        )
                    },
            )
        database.tracking().insertWorkout(CustomWorkoutRow(incompatible.id, LibraryJson.encodeToString(incompatible)))
        save(listOf(mapped.copy(row = row("two"), name = "Circuit")))
        assertNotEquals(incompatible.id, results().single().workout.id)
        assertEquals(
            incompatible,
            LibraryJson.decodeFromString<dev.trainingplus.core.model.LibraryWorkout>(
                database.tracking().customWorkout(incompatible.id)!!.payload,
            ),
        )
    }

    @Test
    fun editedGeneratedWorkoutSurvivesRefreshAndSourceDeletionWithoutBlockingImports() {
        profile()
        val imported = activity("one", HealthWorkoutKind.OTHER).copy(name = "Yoga")
        save(listOf(imported))
        val original = results().single()
        val edited =
            original.workout.copy(
                blocks =
                    original.workout.blocks.map {
                        it.copy(
                            format = dev.trainingplus.core.model.WorkoutFormat.AMRAP,
                            scoreType = dev.trainingplus.core.model.ScoreType.ROUNDS_REPS,
                            durationSec = 1800,
                        )
                    },
            )
        database.tracking().upsertWorkout(CustomWorkoutRow(edited.id, LibraryJson.encodeToString(edited)))

        save(listOf(imported))
        val replacement = results().single()
        assertEquals(original.id, replacement.id)
        assertNotEquals(edited.id, replacement.workout.id)
        assertTrue(replacement.blocks.single().score is PerformedScore.Time)
        save(listOf(imported))
        assertEquals(replacement.workout.id, results().single().workout.id)
        assertEquals(2, database.tracking().customWorkouts().size)

        save(emptyList())
        assertTrue(results().isEmpty())
        assertEquals(2, database.tracking().customWorkouts().size)
        assertEquals(
            edited,
            LibraryJson.decodeFromString<dev.trainingplus.core.model.LibraryWorkout>(
                database.tracking().customWorkout(edited.id)!!.payload,
            ),
        )
    }

    @Test
    fun importsKeepHeartRateStepsAndEnergyWithoutInventingRunningRecords() {
        profile()
        val yoga = activity("yoga", HealthWorkoutKind.OTHER).copy(name = "Yoga")
        save(listOf(yoga))
        val source = results().single().healthConnect!!
        assertEquals(140L, source.averageHeartRate)
        assertEquals(170L, source.maximumHeartRate)
        assertEquals(300.0, source.activeKilocalories)
        assertEquals(6000L, source.steps)
        assertEquals(140L, database.health().activities().single().averageHeartRate)
        assertEquals(170L, database.health().activities().single().maximumHeartRate)
        assertEquals(6000L, database.health().activities().single().steps)
        assertTrue(dev.trainingplus.core.domain.PersonalBests.compute(results()).isEmpty())
        database.health().clearRevokedMetrics(heartRate = false, energy = false, steps = false, distance = true)
        HealthJournal.reconcile(database, listOf(yoga.copy(row = database.health().activities().single())))
        val revoked = results().single().healthConnect!!
        assertNull(revoked.averageHeartRate)
        assertNull(revoked.maximumHeartRate)
        assertNull(revoked.activeKilocalories)
        assertNull(revoked.steps)
    }

    @Test
    fun splitRecordsPersistAndDisappearWhenDistanceAccessIsRemoved() {
        profile()
        val run =
            activity("run").copy(
                row =
                    row("run").copy(
                        distanceMeters = 12000.0,
                        runningEffortsPayload = """[{"targetId":"1k","seconds":240},{"targetId":"5k","seconds":1200,"estimated":true}]""",
                    ),
            )
        save(listOf(run))
        val bests = dev.trainingplus.core.domain.PersonalBests.compute(results())
        assertEquals(240L, bests.single { it.group == "1k" }.seconds)
        assertTrue(bests.single { it.group == "5k" }.estimated)
        assertEquals(results().single().id, bests.single { it.group == "1k" }.resultId)
        database.health().clearRevokedMetrics(heartRate = true, energy = true, steps = true, distance = false)
        HealthJournal.reconcile(database, listOf(run.copy(row = database.health().activities().single())))
        assertTrue(results().single().healthConnect!!.runningEfforts.isEmpty())
        assertTrue(dev.trainingplus.core.domain.PersonalBests.compute(results()).isEmpty())
    }

    @Test
    fun explicitManualLinkRemovesOnlyAutomaticCopyAndSuppressionPreventsReimport() {
        profile()
        val imported = activity("one")
        save(listOf(imported))
        val automatic = results().single()
        val manual =
            automatic.copy(
                id = "manual",
                healthConnect = null,
                workout = dev.trainingplus.core.domain.TrackingRules.activities.first { it.id == "live-free-run" },
            )
        database.training().insertResult(TrainingResultRow(manual.id, manual.savedAt, LibraryJson.encodeToString(manual)))
        database.health().link(imported.row.id, manual.id)
        HealthJournal.reconcile(database, listOf(imported.copy(row = database.health().activities().single())))
        assertEquals(listOf(manual), results())
        database.health().link(imported.row.id, null)
        HealthJournal.reconcile(database, listOf(imported))
        val restored = results().single { it.healthConnect != null }
        database.runInTransaction {
            HealthJournal.suppressResultImport(database, restored.id)
            database.training().deleteResult(restored.id)
        }
        database.health().applySync(listOf(imported.row), emptySet(), true, HealthSyncRow(enabled = true))
        HealthJournal.reconcile(database, emptyList())
        assertTrue(database.health().activities().isEmpty())
        assertEquals(listOf(manual), results())
    }

    @Test
    fun journalAndCheckpointRollBackTogetherIfLocalProfileIsMissing() {
        val imported = activity("one", HealthWorkoutKind.OTHER)
        assertThrows(HealthProfileRequiredException::class.java) { save(listOf(imported)) }
        assertTrue(database.health().activities().isEmpty())
        assertNull(database.health().sync())
        assertTrue(database.tracking().customWorkouts().isEmpty())
        assertTrue(results().isEmpty())
    }

    @Test
    fun normalBackupExcludesImportedResultsAndGeneratedWorkouts() {
        profile()
        save(listOf(activity("one", HealthWorkoutKind.OTHER)))
        assertEquals(1, results().size)
        assertTrue(database.tracking().customWorkouts().isNotEmpty())
        val backup = ExchangeStore.backup(database)
        assertTrue(backup.results.isEmpty())
        assertTrue(backup.workouts.isEmpty())
        assertFalse(backup.toString().contains("com.garmin"))
        HealthJournal.clear(database)
        assertTrue(results().isEmpty())
        assertTrue(database.tracking().customWorkouts().isEmpty())
    }

    private fun profile() = database.training().saveProfile(LocalProfileRow(payload = LibraryJson.encodeToString(LocalProfile("Test"))))

    private fun results() = database.training().results().map { LibraryJson.decodeFromString<TrainingResult>(it.payload) }

    private fun row(id: String) =
        HealthActivityRow(
            id, "com.garmin.android.apps.connectmobile", null, "Morning run", 56, start, start + 1_800_000,
            5000.0, 140, 170, 300.0, 6000,
        )

    private fun activity(
        id: String,
        kind: HealthWorkoutKind = HealthWorkoutKind.RUNNING,
    ) = HealthJournalActivity(row(id), kind, "Morning run", "Garmin")

    private fun save(activities: List<HealthJournalActivity>) {
        database.runInTransaction {
            database.health().applySync(activities.map { it.row }, emptySet(), true, HealthSyncRow(enabled = true, token = "checkpoint"))
            HealthJournal.reconcile(database, activities)
        }
    }
}
