package dev.trainingplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import org.junit.rules.ExternalResource
import org.junit.Rule
import org.junit.Test

class WorkoutLibraryUiTest {
    @get:Rule(order = 0)
    val preferences = object : ExternalResource() {
        override fun before() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            context.deleteDatabase("journal.db")
            val database = JournalDatabase.open(context)
            try {
                database.settings().write(AppSettingsRow(payload = """{"unit":"kg","theme":"dark","locale":"en"}"""))
                database.training().saveProfile(LocalProfileRow(payload = """{"name":"Test athlete"}"""))
            } finally {
                database.close()
            }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun offlineLibraryCanSearchAmberCircuitAndShowItsOriginalPrescription() {
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText("Find a workout")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Find a workout").performClick()
        compose.onNodeWithText("Search names or movements").performTextInput("amber")
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Amber Circuit")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Amber Circuit").performScrollTo().performClick()
        compose.onNodeWithText("Library prescription · read-only").assertIsDisplayed()
        compose.onNodeWithText("4 rounds").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Thruster").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("30 kg").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun workoutMusclesUseLocalizedStableMovementMetadataAndOptionalOverview() {
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText("Find a workout")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Find a workout").performClick()
        compose.onNodeWithText("Search names or movements").performTextInput("meadow")
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Meadow Loop")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Meadow Loop").performScrollTo().performClick()
        compose.onNodeWithTag("muscle-groups-push_up").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Primary: Chest, Triceps").assertIsDisplayed()
        compose.onNodeWithTag("workout-muscles-overview").assertDoesNotExist()
        compose.onNodeWithTag("workout-muscles-toggle").performScrollTo().performClick()
        compose.onNodeWithTag("workout-muscles-overview").performScrollTo().assertIsDisplayed()
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[dev.trainingplus.feature.workouts.LibraryViewModel::class.java]
        compose.runOnIdle { model.updatePreference("locale", "es") }
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Principales: Pectorales, Tríceps")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("muscle-groups-push_up").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Principales: Pectorales, Tríceps").assertIsDisplayed()
    }

    @Test
    fun onlyNewLibraryAndSettingsAreExposedAndLanguageSurvivesRecreation() {
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText("Find a workout")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Today").assertDoesNotExist()
        compose.onNodeWithText("History").assertDoesNotExist()
        compose.onNodeWithText("Everyday foundation").assertDoesNotExist()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Language: English").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Idioma: Español")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText("Idioma: Español")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Idioma: Español").assertIsDisplayed().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Language: English")).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
