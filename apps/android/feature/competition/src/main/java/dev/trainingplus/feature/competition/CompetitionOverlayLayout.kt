package dev.trainingplus.feature.competition

internal data class OverlayBox(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height

    fun overlaps(other: OverlayBox): Boolean = left < other.right && right > other.left && top < other.bottom && bottom > other.top
}

internal const val OVERLAY_TEXT_PADDING = 16f
internal const val OVERLAY_BLOCK_GAP = 4f
internal val CompetitionTimerPosition.isRightAligned: Boolean
    get() = this == CompetitionTimerPosition.TOP_RIGHT || this == CompetitionTimerPosition.BOTTOM_RIGHT
private val CompetitionTimerPosition.isBottomAligned: Boolean
    get() = this == CompetitionTimerPosition.BOTTOM_LEFT || this == CompetitionTimerPosition.BOTTOM_RIGHT

/** Logical coordinates after CameraX crop/rotation; independent of density and app font scale. */
internal class CompetitionOverlayLayout(
    private val height: Float,
    position: CompetitionTimerPosition,
    options: CompetitionOverlayOptions = CompetitionOverlayOptions(),
    hasCategory: Boolean = true,
) {
    init {
        require(height >= 360f) { "Competition overlay crop is too short for safe panels" }
    }

    val logo = OverlayBox(544f, height - 50f, 132f, 22f)

    private fun anchor(
        position: CompetitionTimerPosition,
        width: Float,
        boxHeight: Float,
    ): OverlayBox {
        val box =
            OverlayBox(
                if (position.isRightAligned) 692f - width else 28f,
                if (position.isBottomAligned) height - 28f - boxHeight else 28f,
                width,
                boxHeight,
            )
        return if (box.overlaps(logo)) box.copy(top = logo.top - OVERLAY_BLOCK_GAP - boxHeight) else box
    }

    val identity: OverlayBox
    val timer: OverlayBox

    init {
        val identityHeight = (if (hasCategory) 104f else 80f) - if (options.identityBackground) 0f else 12f
        val timerHeight = 128f - if (options.timerBackground) 0f else 12f
        val preferredIdentity = anchor(options.identityPosition, 440f * options.identitySize.scale, identityHeight * options.identitySize.scale)
        val preferredTimer = anchor(position, 326f * options.timerSize.scale, timerHeight * options.timerSize.scale)
        val aboveTimer = preferredIdentity.copy(top = preferredTimer.top - OVERLAY_BLOCK_GAP - preferredIdentity.height)
        if (position.isBottomAligned && options.identityPosition.isBottomAligned &&
            preferredIdentity.overlaps(preferredTimer) && safe(aboveTimer)
        ) {
            identity = aboveTimer
            timer = preferredTimer
        } else {
            identity = preferredIdentity
            timer =
                listOf(
                    preferredTimer,
                    preferredTimer.copy(top = identity.bottom + OVERLAY_BLOCK_GAP),
                    preferredTimer.copy(top = identity.top - OVERLAY_BLOCK_GAP - preferredTimer.height),
                ).first { safe(it) && !it.overlaps(identity) }
        }
    }

    private fun safe(box: OverlayBox): Boolean = box.top >= 28f && box.bottom <= height - 28f && !box.overlaps(logo)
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
