package dev.trainingplus

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import dev.trainingplus.core.designsystem.BodyMapMuscle
import dev.trainingplus.core.designsystem.MusclesWorkedCard
import dev.trainingplus.core.designsystem.SummaryMetricsGrid
import dev.trainingplus.core.domain.ResultMetrics
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ResultGridUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun strengthSetsUseEqualAlignedColumns() {
        val block = WorkoutBlock(WorkoutFormat.STRENGTH, ScoreType.LOAD_SETS, listOf(Prescription("back_squat")))
        compose.setContent {
            MaterialTheme {
                SummaryMetricsGrid(ResultMetrics.forBlock(block, PerformedScore.LoadSets(listOf(60.0, 80.0, 90.0)), false, false))
            }
        }
        compose.onNodeWithTag("summary-metrics-grid").assertIsDisplayed()
        val first = compose.onNodeWithText("Set 1").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithText("Set 2").fetchSemanticsNode().boundsInRoot
        val third = compose.onNodeWithText("Set 3").fetchSemanticsNode().boundsInRoot
        assertEquals(first.top, second.top, 1f)
        assertEquals(first.left, third.left, 1f)
        assertTrue(second.left > first.right)
        assertTrue(third.top > first.bottom)
        compose.onNodeWithText("80 kg").assertIsDisplayed()
    }

    @Test fun largeAccessibleTextStacksWithoutClipping() {
        compose.setContent {
            MaterialTheme {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                    SummaryMetricsGrid(listOf("Rounds" to "21", "Extra reps" to "15"))
                }
            }
        }
        val first = compose.onNodeWithText("Rounds").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithText("Extra reps").fetchSemanticsNode().boundsInRoot
        assertTrue(second.top > first.bottom)
        assertEquals(first.left, second.left, 1f)
        compose.onNodeWithText("15").assertIsDisplayed()
    }

    @Test fun bodyMapExposesBothViewsAndWorkedGroupsAccessibly() {
        compose.setContent {
            MaterialTheme {
                MusclesWorkedCard(
                    primary = setOf(BodyMapMuscle.CHEST, BodyMapMuscle.SHOULDERS),
                    secondary = setOf(BodyMapMuscle.ABS),
                    primaryLabels = listOf("Chest", "Shoulders"),
                    secondaryLabels = listOf("Abdominals / trunk", "Hip flexors"),
                    initialFemale = true,
                    spanish = false,
                )
            }
        }
        compose
            .onNodeWithTag("body-muscle-map")
            .assertContentDescriptionEquals("Primary: Chest, Shoulders. Secondary: Abdominals / trunk, Hip flexors")
        compose.onNodeWithTag("body-map-front").assertContentDescriptionEquals("Front view. Primary: Shoulders, Chest. Secondary: Abs.")
        compose.onNodeWithTag("body-map-back").assertContentDescriptionEquals("Back view. Primary: Shoulders.")
        compose.onNodeWithText("Front view").assertIsDisplayed()
        compose.onNodeWithText("Back view").assertIsDisplayed()
        compose.onNodeWithText("Muscles worked").assertIsDisplayed()
        compose.onNodeWithText("Hip flexors").assertExists()
        compose.onNodeWithTag("body-map-female").assertIsSelected()
        compose.onNodeWithTag("body-map-male").performClick().assertIsSelected()
        compose.onNodeWithTag("body-map-female").assertIsNotSelected()
    }

    @Test fun bodyMapCardIsHiddenWithoutMuscleData() {
        compose.setContent {
            MaterialTheme {
                MusclesWorkedCard(emptySet(), emptySet(), emptyList(), emptyList(), initialFemale = false, spanish = false)
            }
        }
        compose.onNodeWithTag("body-muscle-map").assertDoesNotExist()
    }
}
