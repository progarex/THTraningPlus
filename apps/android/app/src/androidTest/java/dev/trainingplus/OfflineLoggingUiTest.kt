package dev.trainingplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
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
    val freshInstallation =
        object : ExternalResource() {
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
        compose.runOnIdle {
            compose.activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(compose.activity.window.decorView.windowToken, 0)
        }
        compose.waitUntil(5000) {
            !requireNotNull(androidx.core.view.ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
                .isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        compose.onNodeWithText("Save local account").performScrollTo().performClick()
        waitFor("Find workout")
    }

    private fun openAmberCircuit() {
        compose.onNodeWithText("Find workout").performClick()
        compose.onNodeWithText("Search names or movements").performTextInput("amber")
        waitFor("Amber Circuit")
        compose.onNodeWithText("Amber Circuit").performScrollTo().performClick()
        compose.onNodeWithText("Log result").performScrollTo().performClick()
        waitFor("Time (mm:ss)")
    }

    /** An open keyboard can cover the next button and swallow the click. */
    private fun hideKeyboard() {
        compose.runOnUiThread {
            val window = compose.activity.window
            androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        compose.waitForIdle()
    }

    private fun saveResult() {
        hideKeyboard()
        compose.onNodeWithTag("log-form").performScrollToNode(hasText("Save result"))
        compose.onNodeWithText("Save result").performClick()
    }

    @Test
    fun accountIsRequiredAndAmberCircuitDraftResultPrAndProfileSurviveRecreation() {
        createAccount()
        openAmberCircuit()
        compose.onNodeWithText("Time (mm:ss)").performScrollTo().performTextInput("432")
        compose.onNodeWithTag("log-form").performScrollToNode(hasText("Back (keep draft)"))
        compose.onNodeWithText("Back (keep draft)").performClick()
        compose.activityRule.scenario.recreate()
        waitFor("Find workout")
        compose.onNodeWithTag("home-feed").performScrollToNode(hasText("Resume draft: Amber Circuit"))
        compose.onNodeWithText("Resume draft: Amber Circuit").performClick()
        compose.onNodeWithText("04:32").performScrollTo().assertIsDisplayed()
        saveResult()
        waitFor("Result saved on this device")
        val savedDatabase = JournalDatabase.open(InstrumentationRegistry.getInstrumentation().targetContext)
        val savedId =
            try {
                savedDatabase.training().results().single().id
            } finally {
                savedDatabase.close()
            }
        compose.onNodeWithContentDescription("Share result, Amber Circuit").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("share-result-sheet")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("share-session-$savedId").assertExists()
        compose.onNodeWithTag("share-close").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("share-result-sheet")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("04:32").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("PR · Personal record").performScrollTo().assertIsDisplayed()
        compose.activityRule.scenario.recreate()
        // Scroll position is restored, so the list header may be off-screen and uncomposed.
        waitFor("04:32")
        compose.onNodeWithText("04:32").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Log again").performScrollTo().performClick()
        compose.onNodeWithText("Last: 04:32").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("PR: 04:32").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Time (mm:ss)").performScrollTo().performTextInput("430")
        saveResult()
        waitFor("04:30")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // "04:30" is also the formatted input value, so wait for the save itself.
        compose.waitUntil(20_000) {
            val db = JournalDatabase.open(context)
            try {
                db.training().results().size == 2
            } finally {
                db.close()
            }
        }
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
        hideKeyboard()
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
        openAmberCircuit()
        compose.onNodeWithText("Time (mm:ss)").performScrollTo().performTextInput("460")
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
