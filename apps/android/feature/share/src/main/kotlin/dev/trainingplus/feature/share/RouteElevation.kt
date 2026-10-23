package dev.trainingplus.feature.share

/** Measured ascent only; never interpolate across missing samples, segment changes or gaps. */
object RouteElevation {
    /** Athletic totals use full recorded facts; privacy trimming changes geometry, not performance. */
    fun recordedGain(points: List<RoutePoint>): Double? = gain(listOf(points))

    fun gain(segments: List<List<RoutePoint>>): Double? {
        var possiblePairs = 0
        var validPairs = 0
        var longestRun = 0
        var ascent = 0.0
        segments.forEach { segment ->
            var consecutive = 0
            segment.zipWithNext().forEach { (previous, point) ->
                possiblePairs++
                val before = previous.altitudeM
                val after = point.altitudeM
                val seconds = (point.elapsedNanos - previous.elapsedNanos) / 1_000_000_000.0
                val valid =
                    before != null && after != null && before.isFinite() && after.isFinite() &&
                        before in -500.0..9000.0 && after in -500.0..9000.0 &&
                        point.segment == previous.segment && point.sequence == previous.sequence + 1 && seconds > 0 && seconds <= 30 &&
                        kotlin.math.abs(after - before) <= 3 * seconds
                if (valid) {
                    validPairs++
                    consecutive++
                    longestRun = maxOf(longestRun, consecutive)
                    ascent += (requireNotNull(after) - requireNotNull(before)).coerceAtLeast(0.0)
                } else {
                    consecutive = 0
                }
            }
        }
        return ascent.takeIf { longestRun >= 3 && validPairs >= 3 && validPairs >= possiblePairs * 0.8 }
    }
}
