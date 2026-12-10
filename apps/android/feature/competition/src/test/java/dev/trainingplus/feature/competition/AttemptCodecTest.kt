package dev.trainingplus.feature.competition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class AttemptCodecTest {
    @Test
    fun immutableWorkoutSnapshotAndTimingSurviveSerialization() {
        val attempt =
            sample().copy(
                videoUri = "content://media/external/video/media/1",
                state = AttemptState.INTERRUPTED,
                published = true,
                elapsedMillis = 35000,
                workoutStarted = true,
                workoutFinished = false,
                detail = "APP_BACKGROUNDED",
                resultId = "host-result",
                resultSummary = "User supplied, not inferred",
                recordingDurationMillis = 50000,
                countdownMillis = 10000,
                workoutStartOffsetMillis = 15000,
                timerPosition = CompetitionTimerPosition.BOTTOM_RIGHT,
                videoOrientation = CompetitionVideoOrientation.LANDSCAPE,
                category = "",
                overlayOptions =
                    CompetitionOverlayOptions(
                        timerSize = CompetitionOverlaySize.SMALL,
                        timerBackground = false,
                        identityPosition = CompetitionTimerPosition.BOTTOM_LEFT,
                        identitySize = CompetitionOverlaySize.LARGE,
                        identityBackground = false,
                    ),
            )
        assertEquals(attempt, decode(encode(attempt)))
    }

    @Test
    fun nullableFieldsAndUnknownSourceTimerAreNotInvented() {
        val restored = decode(encode(sample()))
        assertEquals(sample(), restored)
        assertNull(restored.resultId)
        assertNull(restored.resultSummary)
        assertNull(restored.timerDurationMillis)
        assertEquals(CompetitionTimerKind.UNKNOWN, restored.workout.timerKind)
        assertEquals(CompetitionTimerKind.COUNT_UP, restored.timerKind)
    }

    @Test
    fun discardIntentSurvivesProcessRestartWhileLegacyAttemptsAreNotDiscarded() {
        val discarded = sample().copy(state = AttemptState.FINALIZING, discardRequested = true)
        assertEquals(discarded, decode(encode(discarded)))
        val legacy = org.json.JSONObject(encode(sample())).apply { remove("discardRequested") }
        assertFalse(decode(legacy.toString()).discardRequested)
    }

    @Test
    fun everyPersistedStateRoundTrips() {
        AttemptState.entries.forEach { state ->
            val item = sample().copy(state = state)
            assertEquals(item, decode(encode(item)))
        }
        assertTrue(AttemptTransitions.canMove(AttemptState.PREPARING, AttemptState.FINALIZING))
    }

    @Test
    fun opaqueHostWorkoutPayloadSurvivesDisplayEditsAndJournalRoundTrip() {
        val payload = """{"id":"w1","title":"Original","movements":[{"name":"Pull-up","reps":21}],"notes":"Ñ\n\"quoted\""}"""
        val source = sample().workout.copy(payload = payload)
        val displayEdited = source.copy(title = "Edited overlay title", description = "Display-safe movement summary")
        val restored = decode(encode(sample().copy(workout = displayEdited)))
        assertEquals(payload, restored.workout.payload)
        assertEquals(displayEdited.title, restored.workout.title)
        assertEquals(displayEdited.description, restored.workout.description)
        assertEquals(source.payload, displayEdited.payload)
    }

    @Test
    fun legacyJournalWithoutHostPayloadDecodesAsNull() {
        val legacy = org.json.JSONObject(encode(sample())).apply { remove("workoutPayload") }.toString()
        assertNull(decode(legacy).workout.payload)
    }

    @Test
    fun legacyJournalWithoutOverlayCustomizationUsesOriginalDefaults() {
        val legacy =
            org.json.JSONObject(encode(sample())).apply {
                keys().asSequence().filter { it.startsWith("overlay") || it == "videoOrientation" }.toList().forEach(::remove)
            }
        val restored = decode(legacy.toString())
        assertEquals(CompetitionVideoOrientation.PORTRAIT, restored.videoOrientation)
        assertEquals(CompetitionOverlayOptions(), restored.overlayOptions)
        assertEquals(sample().workout, restored.workout)
    }

    @Test
    fun allTimerPlacementsRoundTripAndLegacyOrUnknownPlacementsUseSafeDefault() {
        CompetitionTimerPosition.entries.forEach { position ->
            assertEquals(position, decode(encode(sample().copy(timerPosition = position))).timerPosition)
        }
        val legacy = org.json.JSONObject(encode(sample())).apply { remove("timerPosition") }
        assertEquals(CompetitionTimerPosition.TOP_LEFT, decode(legacy.toString()).timerPosition)
        legacy.put("timerPosition", "FUTURE_POSITION")
        assertEquals(CompetitionTimerPosition.TOP_LEFT, decode(legacy.toString()).timerPosition)
        assertEquals(0L, decode(legacy.toString()).countdownMillis)
    }

    @Test(expected = org.json.JSONException::class)
    fun corruptJournalPayloadIsAnExplicitError() {
        decode("""{"id":"broken"}""")
    }

    private fun sample() =
        CompetitionAttempt(
            id = "uuid",
            athlete = "María \"Atleta\"",
            category = "RX",
            workout = CompetitionWorkoutSnapshot("w1", "Fran", "21-15-9\nThrusters & pull-ups", CompetitionTimerKind.UNKNOWN),
            timerKind = CompetitionTimerKind.COUNT_UP,
            timerDurationMillis = null,
            quality = "1080p",
            audio = true,
            createdAtMillis = 1234,
            state = AttemptState.PREPARING,
        )
}
