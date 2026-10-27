package dev.trainingplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.width
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class TipJarUiTest {
    @get:Rule(order = 0)
    val preferences =
        object : ExternalResource() {
            override fun before() {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                context.deleteDatabase("journal.db")
                val database = JournalDatabase.open(context)
                try {
                    database.settings().write(AppSettingsRow(payload = """{"unit":"kg","theme":"dark","locale":"en"}"""))
                    database.training().saveProfile(LocalProfileRow(payload = """{"name":"Tip athlete"}"""))
                } finally {
                    database.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun exists(tag: String) =
        compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()

    private fun waitForTag(tag: String) = compose.waitUntil(15_000) { exists(tag) }

    @Test
    fun supportIsTheFirstSettingsOptionAndAllSettingsButtonsShareOneWidth() {
        waitForTag("nav-settings")
        compose.onNodeWithTag("nav-settings").performClick()
        waitForTag("settings-support")
        val support = compose.onNodeWithTag("settings-support").getBoundsInRoot()
        val account = compose.onNodeWithTag("settings-account").getBoundsInRoot()
        assertTrue("Support must come before Local account", support.top < account.top)

        listOf(
            "settings-account",
            "settings-data",
            "settings-help",
            "settings-privacy",
            "settings-unit",
            "settings-language",
            "appearance-reset",
        ).forEach { tag ->
            compose.onNodeWithTag(tag).performScrollTo()
            assertEquals(tag, support.width, compose.onNodeWithTag(tag).getBoundsInRoot().width)
        }
    }

    @Test
    fun privacyPolicyIsReadableOfflineFromSettings() {
        waitForTag("nav-settings")
        compose.onNodeWithTag("nav-settings").performClick()
        compose.onNodeWithTag("settings-privacy").performScrollTo().performClick()
        waitForTag("privacy-screen")
        compose.onNodeWithTag("privacy-summary").assertIsDisplayed()
        compose.onNodeWithTag("privacy-screen").performScrollToNode(hasText("opentrainingplus@gmail.com", substring = true))
        Espresso.pressBack()
        waitForTag("settings-privacy")
        compose.onNodeWithTag("privacy-screen").assertDoesNotExist()
    }

    @Test
    fun supportScreenShowsLiveTiersOrAFriendlyUnavailableStateAndReturnsToSettings() {
        waitForTag("nav-settings")
        compose.onNodeWithTag("nav-settings").performClick()
        compose.onNodeWithTag("settings-support").performScrollTo().performClick()
        waitForTag("support-screen")
        compose.onNodeWithText("Support the developer").assertIsDisplayed()

        // Test devices have no published products: Google Play either returns the tiers (store build) or the screen
        // explains why tips are unavailable. It must never crash or thank anyone.
        compose.waitUntil(30_000) { exists("support-unavailable") || !exists("support-loading") }
        if (exists("support-unavailable")) {
            compose.onNodeWithTag("support-retry").performScrollTo().performClick()
            compose.waitUntil(30_000) { exists("support-unavailable") || !exists("support-loading") }
        }
        compose.onNodeWithTag("support-thanks").assertDoesNotExist()

        Espresso.pressBack()
        waitForTag("settings-support")
        compose.onNodeWithTag("support-screen").assertDoesNotExist()
    }
}
