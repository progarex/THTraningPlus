package dev.trainingplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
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
    fun offlineLibraryCanSearchFranAndShowItsOriginalPrescription() {
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText("Find a workout")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Find a workout").performClick()
        compose.onNodeWithText("Fran").assertDoesNotExist()
        compose.onNodeWithText("Search names or movements").performTextInput("fran")
        compose.onNodeWithText("Fran").performScrollTo().performClick()
        compose.onNodeWithText("Library prescription · read-only").assertIsDisplayed()
        compose.onNodeWithText("Rep scheme: 21-15-9").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Thruster").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("43 kg").performScrollTo().assertIsDisplayed()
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
