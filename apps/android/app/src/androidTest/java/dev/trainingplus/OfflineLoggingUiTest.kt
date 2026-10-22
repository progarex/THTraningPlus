package dev.trainingplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class OfflineLoggingUiTest {
    @get:Rule(order = 0)
    val freshInstallation = object : ExternalResource() {
        override fun before() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            context.deleteDatabase("journal.db")
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun createAccount() {
        waitFor("Create your local account")
        compose.onNodeWithText("Workout library").assertDoesNotExist()
        compose.onNodeWithText("Save local account").performScrollTo().performClick()
        compose.onNodeWithText("Enter a name (1-80 characters).").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Your name").performScrollTo().performTextInput("Offline athlete")
        compose.onNodeWithText("Save local account").performScrollTo().performClick()
        waitFor("Find a workout")
    }

    private fun openFran() {
        compose.onNodeWithText("Find a workout").performClick()
        compose.onNodeWithText("Search names or movements").performTextInput("fran")
        compose.onNodeWithText("Fran").performScrollTo().performClick()
        compose.onNodeWithText("Log result").performScrollTo().performClick()
        waitFor("Time (digits)")
    }

    private fun saveResult() {
        compose.onNodeWithTag("log-form").performScrollToNode(hasText("Save result"))
        compose.onNodeWithText("Save result").performClick()
    }

    @Test
    fun accountIsRequiredAndFranDraftResultPrAndProfileSurviveRecreation() {
        createAccount()
        openFran()
        compose.onNodeWithText("Time (digits)").performScrollTo().performTextInput("432")
        compose.onNodeWithTag("log-form").performScrollToNode(hasText("Back (keep draft)"))
        compose.onNodeWithText("Back (keep draft)").performClick()
        compose.activityRule.scenario.recreate()
        waitFor("Resume draft: Fran")
        compose.onNodeWithText("Resume draft: Fran").performScrollTo().performClick()
        compose.onNodeWithText("4:32").performScrollTo().assertIsDisplayed()
        saveResult()
        waitFor("Result saved on this device")
        compose.onNodeWithText("4:32").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("PR · Personal record").performScrollTo().assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        waitFor("Results & personal records")
        compose.onNodeWithText("4:32").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Log again").performScrollTo().performClick()
        compose.onNodeWithText("Last: 4:32").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("PR: 4:32").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Time (digits)").performScrollTo().performTextInput("430")
        saveResult()
        waitFor("4:30")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = JournalDatabase.open(context)
        try {
            assertEquals(2, database.training().results().size)
            assertTrue(database.training().drafts().isEmpty())
            assertTrue(requireNotNull(database.training().profile()).contains("Offline athlete"))
        } finally {
            database.close()
        }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Local account").performScrollTo().performClick()
        compose.onNodeWithText("Offline athlete").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Your name").performTextReplacement("Updated athlete")
        compose.onNodeWithText("Save local account").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            val db = JournalDatabase.open(context)
            try {
                requireNotNull(db.training().profile()).contains("Updated athlete")
            } finally {
                db.close()
            }
        }
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Updated athlete").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun saveRejectsImpossibleTimeWithoutCreatingAResult() {
        createAccount()
        openFran()
        compose.onNodeWithText("Time (digits)").performScrollTo().performTextInput("460")
        saveResult()
        waitFor("Minutes and seconds must be below 60.")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = JournalDatabase.open(context)
        try {
            assertTrue(database.training().results().isEmpty())
            assertEquals(1, database.training().drafts().size)
        } finally {
            database.close()
        }
    }
}
