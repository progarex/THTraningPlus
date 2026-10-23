package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout

data class SearchFilters(
    val category: String? = null,
    val score: String? = null,
    val duration: String? = null,
    val equipment: String? = null,
    val logged: Boolean = false,
    val hasPr: Boolean = false,
) {
    val count: Int get() = listOf(score, duration, equipment).count { it != null } + (if (logged) 1 else 0) + (if (hasPr) 1 else 0)
}

enum class SearchSort { NAME, RECENT, MOST_LOGGED }

object WorkoutSearch {
    fun find(
        workouts: List<LibraryWorkout>,
        index: Map<String, String>,
        query: String,
        filters: SearchFilters,
        sort: SearchSort = SearchSort.NAME,
        logCounts: Map<String, Int> = emptyMap(),
        lastLogged: Map<String, Long> = emptyMap(),
        prWorkouts: Set<String> = emptySet(),
    ): List<LibraryWorkout> {
        val words = LibraryRules.searchable(query.trim()).split(Regex("\\s+")).filter(String::isNotBlank)
        val rows =
            workouts.filter { workout ->
                (filters.category == null || filters.category == workout.category) &&
                    (filters.score == null || workout.blocks.any { it.effectiveScoreType.name == filters.score }) &&
                    (filters.duration == null || filters.duration in workout.tags) &&
                    (filters.equipment == null || filters.equipment == "UNKNOWN") &&
                    (!filters.logged || logCounts.getOrDefault(workout.id, 0) > 0) &&
                    (!filters.hasPr || workout.id in prWorkouts) &&
                    words.all { it in index.getValue(workout.id) }
            }
        val name = compareBy<LibraryWorkout> { LibraryRules.searchable(it.name) }.thenBy { it.id }
        return rows.sortedWith(
            when (sort) {
                SearchSort.NAME -> name
                SearchSort.RECENT -> compareByDescending<LibraryWorkout> { lastLogged[it.id] ?: Long.MIN_VALUE }.then(name)
                SearchSort.MOST_LOGGED -> compareByDescending<LibraryWorkout> { logCounts[it.id] ?: 0 }.then(name)
            },
        )
    }
}
