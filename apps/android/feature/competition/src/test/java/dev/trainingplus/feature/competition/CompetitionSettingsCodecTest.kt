package dev.trainingplus.feature.competition

import org.junit.Assert.assertEquals
import org.junit.Test

class CompetitionSettingsCodecTest {
    @Test
    fun everySettingRoundTrips() {
        val settings =
            CompetitionSettings(
                athlete = "Ana",
                category = "Masters 40+",
                timing = CompetitionTimerKind.COUNT_DOWN,
                durationMinutes = "12",
                clockSetup = "TABATA|20|10|8|10",
                clockSound = false,
                clockForm = "EMOM|60|0|10|5",
                countdown = false,
                silent = true,
                quality = "720p",
                timerPosition = CompetitionTimerPosition.BOTTOM_RIGHT,
                overlay =
                    CompetitionOverlayOptions(
                        timerSize = CompetitionOverlaySize.LARGE,
                        timerBackground = false,
                        identityPosition = CompetitionTimerPosition.TOP_RIGHT,
                        identitySize = CompetitionOverlaySize.SMALL,
                        identityBackground = false,
                    ),
            )
        assertEquals(settings, decodeSettings(encodeSettings(settings)))
        assertEquals(CompetitionSettings(), decodeSettings(encodeSettings(CompetitionSettings())))
    }

    @Test
    fun missingOrCorruptValuesFallBackToDefaults() {
        assertEquals(CompetitionSettings(), decodeSettings(null))
        assertEquals(CompetitionSettings(), decodeSettings("not json"))
        val decoded =
            decodeSettings(
                """{"timing":"UNKNOWN","clockSetup":"FUTURE|1|2|3|4","timerPosition":"MIDDLE","timerSize":"HUGE",
                   "silent":true,"durationMinutes":"1x234"}""",
            )
        assertEquals(null, decoded.timing)
        assertEquals(null, decoded.clockSetup)
        assertEquals(CompetitionTimerPosition.TOP_LEFT, decoded.timerPosition)
        assertEquals(CompetitionOverlaySize.MEDIUM, decoded.overlay.timerSize)
        assertEquals(true, decoded.silent)
        assertEquals("12", decoded.durationMinutes)
    }
}
