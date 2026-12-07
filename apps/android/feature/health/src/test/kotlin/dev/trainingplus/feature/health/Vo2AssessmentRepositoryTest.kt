package dev.trainingplus.feature.health

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID

class Vo2AssessmentRepositoryTest {
    private lateinit var directory: File
    private lateinit var repository: Vo2AssessmentRepository
    private val result = Vo2AssessmentResult("hc-test", "watch", 1_000_000, 1_720_000, 2400.0, 2_000_000)

    @Before
    fun setUp() {
        directory = File("build", "vo2-assessment-tests-${UUID.randomUUID()}").absoluteFile
        check(directory.mkdirs())
        repository = Vo2AssessmentRepository(directory)
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun persistsTypedSourceAndMethodRejectsDuplicateAndDeletes() {
        assertTrue(repository.read().isEmpty())
        repository.save(result)
        val reopened = Vo2AssessmentRepository(directory)
        assertEquals(listOf(result), reopened.read())
        assertEquals(result.method, reopened.read().single().method)
        assertStorageFailure { reopened.save(result) }
        assertEquals(listOf(result), reopened.read())
        assertFalse(reopened.delete("missing"))
        assertTrue(reopened.delete(result.sourceId))
        assertTrue(repository.read().isEmpty())
    }

    @Test
    fun corruptHistoryNeverBecomesEmptyOrGetsSilentlyOverwrittenAndCanBeCleared() {
        repository.save(result)
        val file = File(File(directory, "vo2-assessments"), "history.v1")
        val corrupt = byteArrayOf(1, 2, 3, 4)
        file.writeBytes(corrupt)
        assertStorageFailure { repository.read() }
        assertStorageFailure { repository.save(result.copy(sourceId = "new")) }
        assertTrue(corrupt.contentEquals(file.readBytes()))
        repository.clear()
        assertTrue(repository.read().isEmpty())
    }

    @Test
    fun failedWriteIsExplicitAndPreservesPreviousHistory() {
        repository.save(result)
        val pending = File(File(directory, "vo2-assessments"), "history.pending")
        check(pending.mkdir())
        File(pending, "blocker").writeText("block")
        assertStorageFailure { repository.save(result.copy(sourceId = "second")) }
        assertEquals(listOf(result), repository.read())
    }

    @Test
    fun failedClearIsExplicitAndStaleStoreCannotResurrectDeletedHistory() {
        repository.save(result)
        val stale = Vo2AssessmentRepository(directory)
        assertEquals(listOf(result), stale.read())
        repository.clear()
        assertStorageFailure { stale.save(result) }
        assertTrue(stale.read().isEmpty())
        stale.save(result)
        val pending = File(File(directory, "vo2-assessments"), "history.pending")
        check(pending.mkdir())
        File(pending, "blocker").writeText("block")
        assertStorageFailure { repository.clear() }
        assertEquals(listOf(result), repository.read())
    }

    private fun assertStorageFailure(action: () -> Unit) {
        try {
            action()
            throw AssertionError("Expected explicit storage error")
        } catch (_: Vo2AssessmentStorageException) {
            // The caller must expose a visible error instead of an empty/success result.
        }
    }
}
