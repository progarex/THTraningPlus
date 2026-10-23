package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WorkoutSearchTest {
    private val fran =
        LibraryWorkout(
            "fran",
            "Fran",
            "GIRL",
            blocks = listOf(WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(Prescription("pull_up")))),
            tags = listOf("short"),
        )
    private val murph = fran.copy(id = "murph", name = "Murph", category = "HERO", tags = listOf("long"))
    private val rows = listOf(murph, fran)
    private val index = mapOf("fran" to LibraryRules.searchable("Fran dominada pull up"), "murph" to "murph run carrera")

    @Test fun blankQueryAndCategoryReturnsWholeCategoryImmediately() {
        assertEquals(listOf(fran), WorkoutSearch.find(rows, index, " ", SearchFilters(category = "GIRL")))
        assertEquals(listOf(fran, murph), WorkoutSearch.find(rows, index, "", SearchFilters()))
    }

    @Test fun bilingualAccentSearchCombinesWithCategoryAndSecondaryFilters() {
        assertEquals(
            listOf(fran),
            WorkoutSearch.find(
                rows,
                index,
                "dóminada",
                SearchFilters(category = "GIRL", duration = "short", logged = true, hasPr = true),
                logCounts = mapOf("fran" to 1),
                prWorkouts = setOf("fran"),
            ),
        )
        assertEquals(emptyList<LibraryWorkout>(), WorkoutSearch.find(rows, index, "fran", SearchFilters(category = "HERO")))
        assertEquals(listOf(murph), WorkoutSearch.find(rows, index, "", SearchFilters(category = "HERO")))
    }

    @Test fun sortingUsesCountsAndRecentDatesWithStableNameTies() {
        assertEquals(listOf(murph, fran), WorkoutSearch.find(rows, index, "", SearchFilters(), SearchSort.MOST_LOGGED, mapOf("murph" to 3)))
        assertEquals(
            listOf(murph, fran),
            WorkoutSearch.find(rows, index, "", SearchFilters(), SearchSort.RECENT, lastLogged = mapOf("murph" to 100)),
        )
    }
}
