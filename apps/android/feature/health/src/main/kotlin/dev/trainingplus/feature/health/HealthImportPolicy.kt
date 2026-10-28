package dev.trainingplus.feature.health

import dev.trainingplus.core.database.HealthActivityRow
import dev.trainingplus.core.database.isMirrorOf

object HealthImportPolicy {
    /** Same workout mirrored by multiple providers is displayed once, never summed. */
    fun preferredActivities(rows: List<HealthActivityRow>): List<HealthActivityRow> {
        val selected = mutableListOf<HealthActivityRow>()
        rows.distinctBy { it.id }
            .sortedWith(compareBy<HealthActivityRow> { it.manualResultId == null }.thenBy { it.origin }.thenBy { it.id })
            .forEach { candidate ->
                if (selected.none { overlaps(it, candidate) }) selected += candidate
            }
        return selected.sortedByDescending { it.startMillis }
    }

    fun overlaps(
        a: HealthActivityRow,
        b: HealthActivityRow,
    ): Boolean = a.isMirrorOf(b)
}
