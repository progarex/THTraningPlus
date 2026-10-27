package dev.trainingplus.feature.competition

internal data class OverlayBox(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

/** Logical coordinates after CameraX crop/rotation; independent of density and app font scale. */
internal class CompetitionOverlayLayout(height: Float, position: CompetitionTimerPosition) {
    val identity = OverlayBox(28f, 28f, 664f, 104f)
    val footer = OverlayBox(28f, height - 68f, 664f, 40f)
    val timer =
        OverlayBox(
            if (position in listOf(CompetitionTimerPosition.TOP_RIGHT, CompetitionTimerPosition.BOTTOM_RIGHT)) 366f else 28f,
            if (position in listOf(CompetitionTimerPosition.BOTTOM_LEFT, CompetitionTimerPosition.BOTTOM_RIGHT)) height - 212f else 148f,
            326f,
            128f,
        )

    init {
        require(height >= 360f) { "Competition overlay crop is too short for safe panels" }
    }
}

internal fun countdownSeconds(reading: ClockReading): Long = (reading.displayMillis + 999) / 1000

internal fun overlayTimerText(reading: ClockReading): String =
    if (reading.phase == ClockPhase.COUNTDOWN) countdownSeconds(reading).toString() else timerText(reading.displayMillis)

internal enum class CountdownCue { TICK, START }

/** Late callbacks skip missed beats, never replay a burst or move the actual workout start. */
internal class CountdownCueTracker {
    private var lastSecond: Long? = null
    private var started = false

    fun sample(reading: ClockReading): CountdownCue? =
        when {
            started -> null
            reading.phase == ClockPhase.COUNTDOWN -> {
                val second = countdownSeconds(reading)
                if (second != lastSecond) {
                    lastSecond = second
                    CountdownCue.TICK
                } else {
                    null
                }
            }
            reading.phase == ClockPhase.RUNNING -> {
                started = true
                CountdownCue.START
            }
            else -> null
        }
}
