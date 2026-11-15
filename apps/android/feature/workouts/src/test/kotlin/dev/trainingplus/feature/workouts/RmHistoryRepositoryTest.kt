package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.RmCalculator
import dev.trainingplus.core.domain.RmConfirmedLiftSet
import dev.trainingplus.core.domain.RmExercise
import dev.trainingplus.core.domain.RmExerciseVariant
import dev.trainingplus.core.domain.RmKnownMax
import dev.trainingplus.core.domain.RmMethod
import dev.trainingplus.core.domain.RmUnit
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.UUID

class RmHistoryRepositoryTest {
    private lateinit var root: File
    private lateinit var noBackup: File
    private lateinit var repository: RmHistoryRepository
    private val source =
        RmConfirmedLiftSet(83.123456789, 5, false, RmExerciseVariant(RmExercise.OTHER, "Private exact variant"), LocalDate.of(2026, 1, 2))
    private val estimate = RmCalculator.estimate(source, RmMethod.BRZYCKI)

    @Before
    fun setUp() {
        root = File("build/rm-repository-tests/${UUID.randomUUID()}").absoluteFile
        noBackup = File(root, "no_backup")
        check(noBackup.mkdirs())
        check(File(root, "files").mkdir())
        check(File(root, "cache").mkdir())
        repository = RmHistoryRepository(noBackup)
    }

    @After
    fun tearDown() {
        check(root.deleteRecursively())
    }

    @Test
    fun onlyExplicitSaveCreatesPrivateBoundedHistoryAndPreservesAllProvenance() {
        assertTrue(repository.load().isEmpty())
        assertTrue(noBackup.listFiles().orEmpty().isEmpty())
        val saved = repository.save(estimate, RmUnit.LB).single()
        val restored = RmHistoryRepository(noBackup).load().single()
        assertEquals(saved, restored)
        assertEquals(source, restored.estimate.source)
        assertEquals(estimate.maximumKg, restored.estimate.maximumKg, 0.0)
        assertEquals(RmUnit.LB, restored.unit)
        assertEquals(RmMethod.BRZYCKI, restored.estimate.method)
        assertEquals(1, restored.estimate.formulaVersion)
        assertFalse(restored.estimate.isKnownMax)
        assertTrue(File(root, "files").listFiles().orEmpty().isEmpty())
        assertTrue(File(root, "cache").listFiles().orEmpty().isEmpty())
        assertFalse(File(noBackup, "rm_calculator/estimates.pending").exists())
        assertTrue(File(noBackup, "rm_calculator/estimates.v1").length() < 65_536)
        repeat(25) { repository.save(estimate, RmUnit.KG) }
        assertEquals(20, repository.load().size)
        assertFalse(repository.load().any { it.id == saved.id })
    }

    @Test
    fun knownMaximumAndEstimatedMaximumNeverMerge() {
        val known = RmCalculator.estimate(RmKnownMax(source.loadKg, source.exercise, source.performedOn), RmMethod.EPLEY)
        repository.save(estimate, RmUnit.KG)
        val entries = repository.save(known, RmUnit.KG)
        assertEquals(2, entries.size)
        assertTrue(entries[0].estimate.isKnownMax)
        assertFalse(entries[1].estimate.isKnownMax)
        assertEquals(source.loadKg, entries[0].estimate.maximumKg, 0.0)
    }

    @Test
    fun deleteAndClearRemovePrivateDataWithoutTouchingOtherFiles() {
        val sentinel = File(root, "files/diary.txt").apply { writeText("Existing diary") }
        val entry = repository.save(estimate, RmUnit.KG).single()
        assertTrue(repository.delete(entry.id).isEmpty())
        assertFalse(File(noBackup, "rm_calculator/estimates.v1").exists())
        repository.save(estimate, RmUnit.KG)
        repository.clear()
        assertTrue(repository.load().isEmpty())
        assertTrue(File(noBackup, "rm_calculator").listFiles().orEmpty().isEmpty())
        assertEquals("Existing diary", sentinel.readText())
    }

    @Test
    fun corruptHistoryIsNotSilentlyOverwrittenAndCanBeExplicitlyCleared() {
        repository.save(estimate, RmUnit.KG)
        val history = File(noBackup, "rm_calculator/estimates.v1")
        val damaged = byteArrayOf(0, 1, 2, 3)
        history.writeBytes(damaged)
        assertThrows(IOException::class.java) { repository.load() }
        assertThrows(IOException::class.java) { repository.save(estimate, RmUnit.LB) }
        assertArrayEquals(damaged, history.readBytes())
        repository.clear()
        assertTrue(repository.load().isEmpty())
        assertEquals(1, repository.save(estimate, RmUnit.KG).size)
    }

    @Test
    fun failedAtomicWriteKeepsPreviousHistory() {
        val saved = repository.save(estimate, RmUnit.KG)
        val history = File(noBackup, "rm_calculator/estimates.v1")
        val originalBytes = history.readBytes()
        assertTrue(File(noBackup, "rm_calculator/estimates.pending").mkdir())
        assertThrows(IOException::class.java) { repository.save(estimate, RmUnit.LB) }
        assertArrayEquals(originalBytes, history.readBytes())
        assertEquals(saved, repository.load())
    }

    @Test
    fun globalDeletionInvalidatesPendingWritesFromAlreadyOpenedRepositories() {
        val pendingWriter = RmHistoryRepository(noBackup)
        repository.save(estimate, RmUnit.KG)
        RmHistoryRepository(noBackup).clear()
        assertThrows(IOException::class.java) { pendingWriter.save(estimate, RmUnit.KG) }
        assertFalse(File(noBackup, "rm_calculator/estimates.v1").exists())
        assertTrue(pendingWriter.load().isEmpty())
        assertEquals(1, pendingWriter.save(estimate, RmUnit.KG).size)
    }

    @Test
    fun incompletePendingWriteIsNeverLoadedAsSavedHistory() {
        val saved = repository.save(estimate, RmUnit.KG)
        File(noBackup, "rm_calculator/estimates.pending").writeBytes(byteArrayOf(1, 2, 3))
        assertEquals(saved, RmHistoryRepository(noBackup).load())
        repository.clear()
        assertFalse(File(noBackup, "rm_calculator/estimates.pending").exists())
    }

    @Test
    fun forgedOrRoundedMaximumCannotEnterHistory() {
        assertThrows(IllegalArgumentException::class.java) { repository.save(estimate.copy(maximumKg = 100.0), RmUnit.KG) }
        assertTrue(repository.load().isEmpty())
    }
}
