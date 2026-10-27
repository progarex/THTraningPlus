package dev.trainingplus.feature.competition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompetitionOverlayTest {
    @Test
    fun placementsRespectSafeAreasAndNeverCollideWithIdentityOrLogoInEitherOrientation() {
        for (height in listOf(405f, 1280f)) {
            for (position in CompetitionTimerPosition.entries) {
                val layout = CompetitionOverlayLayout(height, position)
                for (box in listOf(layout.identity, layout.timer, layout.footer)) {
                    assertTrue(box.left >= 28f)
                    assertTrue(box.right <= 692f)
                    assertTrue(box.top >= 28f)
                    assertTrue(box.bottom <= height - 28f)
                }
                assertTrue(layout.timer.top >= layout.identity.bottom + 16f)
                assertTrue(layout.timer.bottom <= layout.footer.top - 16f)
                assertEquals(
                    position in listOf(CompetitionTimerPosition.TOP_LEFT, CompetitionTimerPosition.BOTTOM_LEFT),
                    layout.timer.left == 28f,
                )
                assertEquals(
                    position in listOf(CompetitionTimerPosition.TOP_LEFT, CompetitionTimerPosition.TOP_RIGHT),
                    layout.timer.top == 148f,
                )
            }
            assertEquals(4, CompetitionTimerPosition.entries.map { CompetitionOverlayLayout(height, it).timer }.distinct().size)
        }
    }

    @Test
    fun tenCountdownBeatsAndOneDistinctStartShareTheFrameClockDeadline() {
        val clock = clock()
        clock.start(100_000_000_000, 10_000)
        val cues = CountdownCueTracker()
        for (second in 0L..9L) {
            val host = (100 + second) * 1_000_000_000
            val reading = clock.current(host)
            assertEquals((10 - second).toString(), overlayTimerText(reading))
            assertEquals(CountdownCue.TICK, cues.sample(reading))
            assertNull(cues.sample(clock.current(host + 999_000_000)))
            assertEquals(reading.phase, clock.onFrame(second * 1_000_000_000, host + 2_000_000_000).phase)
        }
        assertEquals(CountdownCue.START, cues.sample(clock.current(110_000_000_000)))
        assertNull(cues.sample(clock.current(110_020_000_000)))
        assertEquals("00:00:00.0", overlayTimerText(clock.current(110_000_000_000)))
    }

    @Test
    fun countdownRoundsUpWithoutShowingZeroBeforeWorkoutStarts() {
        val clock = clock()
        clock.start(100_000_000_000, 10_000)
        assertEquals("10", overlayTimerText(clock.current(100_999_999_999)))
        assertEquals("9", overlayTimerText(clock.current(101_000_000_000)))
        assertEquals("1", overlayTimerText(clock.current(109_999_999_999)))
        assertEquals(ClockPhase.RUNNING, clock.current(110_000_000_000).phase)
    }

    @Test
    fun delayedAudioCallbacksSkipMissedTicksWithoutAffectingVideoClock() {
        val clock = clock()
        clock.start(100_000_000_000, 10_000)
        val cues = CountdownCueTracker()
        assertEquals(CountdownCue.TICK, cues.sample(clock.current(100_000_000_000)))
        assertEquals(CountdownCue.TICK, cues.sample(clock.current(104_400_000_000)))
        assertNull(cues.sample(clock.current(104_500_000_000)))
        assertEquals(CountdownCue.START, cues.sample(clock.current(110_200_000_000)))
        assertEquals(200L, clock.current(110_200_000_000).elapsedMillis)
        assertNull(cues.sample(clock.current(115_000_000_000)))
    }

    @Test
    fun cancellationAndNoCountdownNeverProduceAStaleStartCue() {
        val clock = clock()
        val cues = CountdownCueTracker()
        assertNull(cues.sample(clock.current(100_000_000_000)))
        clock.start(100_000_000_000, 10_000)
        assertEquals(CountdownCue.TICK, cues.sample(clock.current(100_000_000_000)))
        clock.finish(103_000_000_000)
        assertNull(cues.sample(clock.current(111_000_000_000)))
        assertFalse(clock.current(111_000_000_000).phase == ClockPhase.RUNNING)
        val immediate = clock()
        immediate.start(100_000_000_000, 0)
        assertEquals(CountdownCue.START, CountdownCueTracker().sample(immediate.current(100_000_000_000)))
    }

    private fun clock() =
        FrameClock().apply {
            reset(CompetitionTimerKind.COUNT_UP, null)
            onFrame(0, 100_000_000_000)
        }
}
