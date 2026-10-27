package dev.trainingplus.feature.competition

internal enum class ClockPhase { READY, COUNTDOWN, RUNNING, FINISHED }

internal data class ClockReading(val phase: ClockPhase, val elapsedMillis: Long, val displayMillis: Long)

/**
 * Maps the camera's arbitrary monotonic timebase onto elapsedRealtimeNanos once, at the
 * first preview frame. Frame deltas, not callback/UI scheduling, drive every rendered timer.
 * Absolute start alignment is subject to that first frame's delivery latency.
 */
internal class FrameClock {
    private var offset: Long? = null
    private var lastHostFrame = Long.MIN_VALUE
    private var start: Long? = null
    private var requested: Long? = null
    private var finish: Long? = null
    private var duration: Long? = null
    private var kind = CompetitionTimerKind.COUNT_UP
    private var pausedAt: Long? = null

    @Synchronized
    fun reset(
        kind: CompetitionTimerKind,
        durationMillis: Long?,
    ) {
        require(kind != CompetitionTimerKind.UNKNOWN)
        require(kind != CompetitionTimerKind.COUNT_DOWN || durationMillis in 1..MAX_RECORDING_MILLIS)
        require(durationMillis == null || durationMillis in 1..MAX_RECORDING_MILLIS)
        this.kind = kind
        // Count-up may carry an optional target (e.g. "count up to 20:00"); the clock then stops there.
        duration = durationMillis?.times(1_000_000)
        start = null
        requested = null
        finish = null
        pausedAt = null
    }

    @Synchronized
    fun start(
        hostNanos: Long,
        countdownMillis: Long,
    ) {
        check(offset != null) { "No camera frame has arrived" }
        check(start == null) { "Workout already started" }
        require(countdownMillis in 0..MAX_COUNTDOWN_MILLIS)
        requested = hostNanos
        start = hostNanos + countdownMillis * 1_000_000
    }

    @Synchronized
    fun finish(hostNanos: Long) {
        if (start != null && finish == null) finish = pausedAt ?: hostNanos
    }

    @Synchronized
    fun pause(hostNanos: Long) {
        if (pausedAt == null) pausedAt = hostNanos
    }

    @Synchronized
    fun resume(hostNanos: Long) {
        val since = pausedAt ?: return
        val shift = (hostNanos - since).coerceAtLeast(0)
        start = start?.plus(shift)
        requested = requested?.plus(shift)
        finish = finish?.plus(shift)
        pausedAt = null
    }

    @Synchronized
    fun onFrame(
        cameraNanos: Long,
        hostArrivalNanos: Long,
    ): ClockReading {
        if (offset == null) offset = hostArrivalNanos - cameraNanos
        val host = maxOf(cameraNanos + offset!!, lastHostFrame)
        lastHostFrame = host
        return at(host)
    }

    @Synchronized
    fun current(hostNanos: Long): ClockReading = at(hostNanos)

    @Synchronized
    fun hasFrame(): Boolean = offset != null

    private fun at(timestamp: Long): ClockReading {
        val host = pausedAt?.let { minOf(timestamp, it) } ?: timestamp
        val s = start ?: return ClockReading(ClockPhase.READY, 0, 0)
        if (host < requested!!) return ClockReading(ClockPhase.READY, 0, 0)
        val end = finish?.let { minOf(it, host) } ?: host
        val elapsed = (end - s).coerceAtLeast(0).let { if (duration != null) minOf(it, duration!!) else it }
        val phase =
            when {
                finish != null && host >= finish!! -> ClockPhase.FINISHED
                host < s -> ClockPhase.COUNTDOWN
                duration != null && elapsed >= duration!! -> ClockPhase.FINISHED
                else -> ClockPhase.RUNNING
            }
        val display =
            when {
                phase == ClockPhase.COUNTDOWN -> (s - host + 999_999) / 1_000_000
                kind == CompetitionTimerKind.COUNT_DOWN -> (duration!! - elapsed) / 1_000_000
                else -> elapsed / 1_000_000
            }
        return ClockReading(phase, elapsed / 1_000_000, display)
    }
}

/** Inverse of CameraX's crop -> clockwise rotation. Rear camera only, no mirroring. */
internal data class OverlayTransform(val a: Float, val b: Float, val c: Float, val d: Float, val tx: Float, val ty: Float) {
    fun point(
        x: Float,
        y: Float,
    ): Pair<Float, Float> = Pair(a * x + c * y + tx, b * x + d * y + ty)

    companion object {
        fun forCrop(
            left: Float,
            top: Float,
            width: Float,
            height: Float,
            rotation: Int,
        ): OverlayTransform =
            when (rotation) {
                0 -> OverlayTransform(1f, 0f, 0f, 1f, left, top)
                90 -> OverlayTransform(0f, -1f, 1f, 0f, left, top + height)
                180 -> OverlayTransform(-1f, 0f, 0f, -1f, left + width, top + height)
                270 -> OverlayTransform(0f, 1f, -1f, 0f, left + width, top)
                else -> error("Unsupported rotation: $rotation")
            }
    }
}

internal fun timerText(millis: Long): String {
    val seconds = millis / 1000
    return "%02d:%02d:%02d.%01d".format(java.util.Locale.ROOT, seconds / 3600, seconds / 60 % 60, seconds % 60, millis / 100 % 10)
}
