package dev.trainingplus.feature.competition

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

class CompetitionPersistenceTest {
    private lateinit var context: Context
    private lateinit var store: CompetitionAttemptStore
    private val media = mutableListOf<android.net.Uri>()

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("competition-attempts.db")
        store = CompetitionAttemptStore(context)
    }

    @After
    fun cleanup() {
        media.forEach { uri ->
            val exists =
                context.contentResolver.query(uri, arrayOf(MediaStore.Video.Media._ID), null, null, null)?.use {
                    it.moveToFirst()
                } ?: false
            if (exists) context.contentResolver.delete(uri, null, null)
        }
        store.close()
        context.deleteDatabase("competition-attempts.db")
    }

    @Test
    fun jsonAndSqliteRoundTripPreserveSnapshotTimingAndResultLink() {
        val attempt =
            sample().copy(
                state = AttemptState.SAVED,
                published = true,
                videoUri = "content://media/external/video/media/42",
                elapsedMillis = 123456,
                workoutStarted = true,
                workoutFinished = true,
                recordingDurationMillis = 200000,
                countdownMillis = 10000,
                workoutStartOffsetMillis = 15000,
                timerPosition = CompetitionTimerPosition.BOTTOM_RIGHT,
                pauseCount = 2,
                workout =
                    sample().workout.copy(
                        title = "Edited overlay title",
                        description = "Display-safe movement summary",
                        payload = """{"id":"w1","title":"Immutable original","movements":[{"reps":21}],"notes":"Ñ\n\"quoted\""}""",
                    ),
            )
        store.save(attempt)
        store.close()
        store = CompetitionAttemptStore(context)
        assertEquals(attempt, store.get(attempt.id))
        store.linkResult(attempt.id, "host-result-id", "Athlete-entered result")
        assertEquals("host-result-id", store.get(attempt.id)!!.resultId)
        assertEquals(attempt.workout, store.list().single().workout)
        assertEquals(attempt.workout.payload, store.get(attempt.id)!!.workout.payload)
        assertEquals(attempt.timerPosition, store.get(attempt.id)!!.timerPosition)
    }

    @Test(expected = IllegalArgumentException::class)
    fun journalRejectsChangingPlacementAfterAttemptCreation() {
        val attempt = sample()
        store.save(attempt)
        store.save(attempt.copy(timerPosition = CompetitionTimerPosition.BOTTOM_RIGHT))
    }

    @Test
    fun journalRejectsChangingOrientationOrOverlayAfterAttemptCreation() {
        val attempt = sample().copy(category = "", videoOrientation = CompetitionVideoOrientation.LANDSCAPE)
        store.save(attempt)
        assertTrue(runCatching { store.save(attempt.copy(videoOrientation = CompetitionVideoOrientation.PORTRAIT)) }.isFailure)
        assertTrue(
            runCatching { store.save(attempt.copy(overlayOptions = CompetitionOverlayOptions(timerBackground = false))) }.isFailure,
        )
        store.close()
        store = CompetitionAttemptStore(context)
        assertEquals(attempt, store.get(attempt.id))
    }

    @Test
    fun pendingVideoRemainsPrivateAndRecoveryDeletesIt() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val attempt = sample()
        store.save(attempt)
        val uri = store.createPending(attempt.id).also(media::add)
        store.save(attempt.copy(videoUri = uri.toString(), state = AttemptState.RECORDING))
        context.contentResolver.query(uri, arrayOf(MediaStore.Video.Media.IS_PENDING), null, null, null)!!.use {
            assertTrue(it.moveToFirst())
            assertEquals(1, it.getInt(0))
        }
        val recovered = store.recoverInterrupted().single()
        assertEquals(AttemptState.INTERRUPTED, recovered.state)
        assertNull(recovered.videoUri)
        assertFalse(recovered.published)
        context.contentResolver.query(uri, arrayOf(MediaStore.Video.Media._ID), null, null, null)?.use {
            assertFalse(it.moveToFirst())
        }
        assertEquals(listOf(recovered), store.recoverInterrupted())
    }

    @Test
    fun discardRecoveryRemovesOnlyTheRequestedPendingTakeAndItsMetadata() {
        val retained = sample().copy(state = AttemptState.SAVED, published = true, videoUri = "content://media/external/video/media/42")
        store.save(retained)
        val item = sample()
        val uri = store.createPending(item.id).also(media::add)
        store.save(item.copy(state = AttemptState.FINALIZING, videoUri = uri.toString(), discardRequested = true))
        RecorderLease.acquire(item.id)
        try {
            assertEquals(2, store.recoverInterrupted().size)
            assertTrue(store.get(item.id) != null)
        } finally {
            RecorderLease.release(item.id)
        }
        store.close()
        store = CompetitionAttemptStore(context)
        assertEquals(listOf(retained), store.recoverInterrupted())
        assertNull(store.get(item.id))
        context.contentResolver.query(uri, arrayOf(MediaStore.Video.Media._ID), null, null, null)?.use {
            assertFalse(it.moveToFirst())
        }
    }

    @Test
    fun discardRecoveryCanFinishAfterVideoWasDeletedButJournalDeletionWasInterrupted() {
        val item = sample()
        val uri = store.createPending(item.id).also(media::add)
        store.save(item.copy(state = AttemptState.ERROR, videoUri = uri.toString(), discardRequested = true))
        store.deleteVideo(uri)
        store.close()
        store = CompetitionAttemptStore(context)
        assertTrue(store.recoverInterrupted().isEmpty())
        assertTrue(store.recoverInterrupted().isEmpty())
    }

    @Test
    fun discardIntentCannotBeRevokedOrAppliedToPreviouslyPublishedMetadata() {
        val item = sample().copy(state = AttemptState.FINALIZING, discardRequested = true)
        store.save(item)
        assertTrue(runCatching { store.save(item.copy(discardRequested = false)) }.isFailure)
        val published = sample().copy(state = AttemptState.SAVED, published = true)
        store.save(published)
        assertTrue(runCatching { store.save(published.copy(published = false, discardRequested = true)) }.isFailure)
        assertEquals(published, store.get(published.id))
    }

    @Test
    fun recoveryFindsPendingRowWhenProcessDiedBeforeUriJournalWrite() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val attempt = sample()
        store.save(attempt)
        val uri = store.createPending(attempt.id).also(media::add)
        store.recoverInterrupted()
        assertEquals(AttemptState.INTERRUPTED, store.get(attempt.id)!!.state)
        context.contentResolver.query(uri, arrayOf(MediaStore.Video.Media._ID), null, null, null)?.use {
            assertFalse(it.moveToFirst())
        }
    }

    @Test
    fun recoveryRetainsAlreadyPublishedFileButLabelsItInterrupted() {
        assumeTrue(Build.VERSION.SDK_INT >= 29)
        val attempt = sample()
        store.save(attempt)
        val uri = store.createPending(attempt.id).also(media::add)
        store.save(attempt.copy(videoUri = uri.toString(), state = AttemptState.RECORDING))
        store.save(store.get(attempt.id)!!.copy(state = AttemptState.FINALIZING))
        writeVideoFixture(context, uri)
        store.publish(uri)
        val recovered = store.recoverInterrupted().single()
        assertTrue(recovered.published)
        assertEquals(uri.toString(), recovered.videoUri)
        assertEquals(AttemptState.INTERRUPTED, recovered.state)
    }

    @Test
    fun unlinkingDeletedResultClearsOnlyMatchingLinksAndRetainsVideoMetadata() =
        runBlocking {
            val saved =
                List(3) { index ->
                    sample().copy(
                        state = AttemptState.SAVED,
                        published = true,
                        videoUri = "content://media/external/video/media/{100 + index}",
                    )
                }
            saved.forEach(store::save)
            store.linkSavedResult(saved[0].id, "deleted-result", "Summary A")
            store.linkSavedResult(saved[1].id, "deleted-result", "Summary B")
            store.linkSavedResult(saved[2].id, "kept-result", "Summary C")

            assertEquals(2, store.unlinkSavedResult("deleted-result"))
            store.close()
            store = CompetitionAttemptStore(context)

            saved.take(2).forEach { original ->
                val unlinked = store.get(original.id)!!
                assertNull(unlinked.resultId)
                assertNull(unlinked.resultSummary)
                assertEquals(original.videoUri, unlinked.videoUri)
                assertTrue(unlinked.published)
                assertEquals(AttemptState.SAVED, unlinked.state)
            }
            assertEquals("kept-result", store.get(saved[2].id)!!.resultId)
            assertEquals("Summary C", store.get(saved[2].id)!!.resultSummary)
            assertEquals(0, store.unlinkSavedResult("deleted-result"))
        }

    @Test(expected = IllegalArgumentException::class)
    fun cannotOverwriteTerminalStateAsRecording() {
        val attempt = sample().copy(state = AttemptState.ERROR)
        store.save(attempt)
        store.save(attempt.copy(state = AttemptState.RECORDING))
    }

    @Test(expected = IllegalStateException::class)
    fun cannotLinkUnsavedAttempt() {
        val attempt = sample()
        store.save(attempt)
        store.linkResult(attempt.id, "result", null)
    }

    @Test
    fun clearingMetadataRetainsPublishedMedia() =
        runBlocking {
            assumeTrue(Build.VERSION.SDK_INT >= 29)
            val attempt = sample()
            store.save(attempt)
            val uri = store.createPending(attempt.id).also(media::add)
            store.save(attempt.copy(videoUri = uri.toString(), state = AttemptState.RECORDING))
            store.save(store.get(attempt.id)!!.copy(state = AttemptState.FINALIZING))
            writeVideoFixture(context, uri)
            store.publish(uri)
            store.save(store.get(attempt.id)!!.copy(state = AttemptState.SAVED, published = true))
            assertEquals(1, store.clearLocalMetadata())
            assertTrue(store.list().isEmpty())
            context.contentResolver.query(uri, arrayOf(MediaStore.Video.Media.IS_PENDING), null, null, null)!!.use {
                assertTrue(it.moveToFirst())
                assertEquals(0, it.getInt(0))
            }
        }

    @Test
    fun deletingMetadataIsRejectedDuringActiveRecording() =
        runBlocking {
            val attempt = sample()
            store.save(attempt)
            RecorderLease.acquire(attempt.id)
            try {
                assertTrue(isCompetitionRecordingActive())
                var rejected = false
                try {
                    store.deleteAttemptMetadata(attempt.id)
                } catch (_: IllegalStateException) {
                    rejected = true
                }
                assertTrue(rejected)
                assertEquals(attempt, store.get(attempt.id))
            } finally {
                RecorderLease.release(attempt.id)
            }
            assertTrue(store.deleteAttemptMetadata(attempt.id))
            assertFalse(isCompetitionRecordingActive())
        }

    private fun sample() =
        CompetitionAttempt(
            id = UUID.randomUUID().toString(),
            athlete = "Atleta Ñ",
            category = "RX",
            workout = CompetitionWorkoutSnapshot("w1", "Workout", "Frozen \"snapshot\"\nwith movements", CompetitionTimerKind.UNKNOWN),
            timerKind = CompetitionTimerKind.COUNT_UP,
            timerDurationMillis = null,
            quality = "1080p",
            audio = true,
            createdAtMillis = 1234,
            state = AttemptState.PREPARING,
        )
}
