package dev.trainingplus.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyMapPathsTest {
    @Test fun allFourViewsFromTheDesignPackArePresent() {
        assertEquals(setOf("male_front", "male_back", "female_front", "female_back"), BodyMapPaths.views.keys)
    }

    @Test fun everyMapMuscleIsDrawnOnAtLeastOneViewForBothBodyTypes() {
        listOf("male", "female").forEach { type ->
            val drawn = listOf("front", "back").flatMap { side -> BodyMapPaths.views.getValue("${type}_$side").muscles.keys }.toSet()
            assertEquals(BodyMapMuscle.entries.map { it.id }.toSet(), drawn)
        }
    }

    @Test fun sharedGroupsAppearOnBothSidesAndPathsAreNotEmpty() {
        BodyMapPaths.views.values.forEach { view ->
            assertTrue(view.neutral.isNotEmpty())
            view.muscles.values.flatten().forEach { assertTrue(it.startsWith("M")) }
        }
        val front = BodyMapPaths.views.getValue("male_front").muscles.keys
        val back = BodyMapPaths.views.getValue("male_back").muscles.keys
        assertTrue(front.containsAll(listOf("traps", "shoulders", "forearms", "calves")))
        assertTrue(back.containsAll(listOf("traps", "shoulders", "forearms", "calves")))
    }
}
