package dev.trainingplus.feature.competition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class CompetitionOverlayTest {
    @Test
    fun placementsRespectSafeAreasAndNeverCollideWithIdentityOrLogoInEitherOrientation() {
        for (height in listOf(404f, 405f, 1280f)) {
            for (position in CompetitionTimerPosition.entries) {
                for (identity in CompetitionTimerPosition.entries) {
                    for (timerSize in CompetitionOverlaySize.entries) {
                        for (identitySize in CompetitionOverlaySize.entries) {
                            for (hasCategory in listOf(false, true)) {
                                val options =
                                    CompetitionOverlayOptions(
                                        timerSize = timerSize,
                                        identityPosition = identity,
                                        identitySize = identitySize,
                                    )
                                val layout = CompetitionOverlayLayout(height, position, options, hasCategory)
                                for (box in listOf(layout.identity, layout.timer, layout.logo)) {
                                    assertTrue(box.left >= 28f)
                                    assertTrue(box.right <= 692f)
                                    assertTrue(box.top >= 28f)
                                    assertTrue(box.bottom <= height - 28f)
                                }
                                assertFalse(layout.timer.overlaps(layout.identity))
                                assertFalse(layout.timer.overlaps(layout.logo))
                                assertFalse(layout.identity.overlaps(layout.logo))
                                assertEquals(676f, layout.logo.right)
                                assertEquals(height - 28f, layout.logo.bottom)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun sameCornerBlocksUseCompactGapsAndBottomRightLogoSharesTheTextEdge() {
        for (height in listOf(404f, 1280f)) {
            for (size in CompetitionOverlaySize.entries) {
                for (background in listOf(false, true)) {
                    for (position in CompetitionTimerPosition.entries) {
                        val options = CompetitionOverlayOptions(size, background, position, size, background)
                        val layout = CompetitionOverlayLayout(height, position, options)
                        assertEquals(layout.identity.bottom + 4f, layout.timer.top, .001f)
                        if (position == CompetitionTimerPosition.BOTTOM_RIGHT) {
                            assertEquals(layout.timer.bottom + 4f, layout.logo.top, .001f)
                            assertEquals(layout.timer.right - 16f, layout.logo.right, .001f)
                        }
                    }
                }
            }
        }
    }

    @Test
    fun transparentBottomStacksRemoveUnusedPanelPaddingWithoutOverlap() {
        val opaque =
            CompetitionOverlayLayout(
                405f, CompetitionTimerPosition.BOTTOM_RIGHT,
                CompetitionOverlayOptions(identityPosition = CompetitionTimerPosition.BOTTOM_RIGHT),
            )
        val transparent =
            CompetitionOverlayLayout(
                405f, CompetitionTimerPosition.BOTTOM_RIGHT,
                CompetitionOverlayOptions(timerBackground = false, identityPosition = CompetitionTimerPosition.BOTTOM_RIGHT, identityBackground = false),
            )
        assertTrue(transparent.identity.top > opaque.identity.top + 20f)
        assertFalse(transparent.identity.overlaps(transparent.timer))
        assertFalse(transparent.timer.overlaps(transparent.logo))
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
