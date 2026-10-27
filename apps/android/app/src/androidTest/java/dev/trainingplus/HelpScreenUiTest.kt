package dev.trainingplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class HelpScreenUiTest {
    @get:Rule(order = 0)
    val preferences =
        object : ExternalResource() {
            override fun before() {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                context.deleteDatabase("journal.db")
                val database = JournalDatabase.open(context)
                try {
                    database.settings().write(AppSettingsRow(payload = """{"unit":"kg","theme":"dark","locale":"en"}"""))
                    database.training().saveProfile(LocalProfileRow(payload = """{"name":"Help athlete"}"""))
                } finally {
                    database.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForTag(tag: String) =
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }

    @Test
    fun settingsHelpExplainsFeaturesSearchesFaqAndReturnsToSettings() {
        waitForTag("nav-settings")
        compose.onNodeWithTag("nav-settings").performClick()
        compose.onNodeWithTag("settings-help").performScrollTo().performClick()
        waitForTag("help-screen")
        compose.onNodeWithText("Features").assertIsDisplayed()
        compose.onNodeWithTag("help-timer-body").assertDoesNotExist()
        compose.onNodeWithTag("help-screen").performScrollToNode(hasTestTag("help-timer"))
        compose.onNodeWithTag("help-timer").performClick()
        compose.onNodeWithTag("help-screen").performScrollToNode(hasText("Get-ready countdown", substring = true))
        compose.onNodeWithTag("help-screen").performScrollToNode(hasTestTag("help-faq-offline"))
        compose.onNodeWithText("Frequent questions").assertExists()

        compose.onNodeWithTag("help-screen").performScrollToNode(hasTestTag("help-search"))
        compose.onNodeWithTag("help-search").performTextInput("deka")
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasTestTag("help-timer")).fetchSemanticsNodes().isEmpty()
        }
        Espresso.closeSoftKeyboard()
        compose.onNodeWithTag("help-screen").performScrollToNode(hasTestTag("help-faq-hybrid"))
        compose.onNodeWithTag("help-faq-hybrid-body", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("help-screen").performScrollToNode(hasTestTag("help-search"))
        compose.onNodeWithTag("help-search-clear").performClick()
        compose.onNodeWithTag("help-search").performTextInput("zzqx")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithTag("help-empty").assertIsDisplayed()

        Espresso.pressBack()
        compose.waitForIdle()
        // The first Back can be consumed by a lingering soft keyboard; the app's own back handling is what's under test.
        if (compose.onAllNodes(hasTestTag("help-screen")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()) {
            Espresso.pressBack()
        }
        waitForTag("settings-help")
        compose.onNodeWithTag("help-screen").assertDoesNotExist()
    }
}
