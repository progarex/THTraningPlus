package dev.trainingplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class GuidedHelpUiTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val fresh = object : ExternalResource() {
        override fun before() {
            context.deleteDatabase("journal.db")
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) {
        compose.waitUntil(25_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    private fun waitUntilGone(tag: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()
        }
    }

    private fun createProfile() {
        waitFor("app-guide")
        compose.onNodeWithTag("guide-skip").performClick()
        waitUntilGone("app-guide")
        compose.onNodeWithTag("profile-name").performScrollTo().performTextInput("Guide athlete")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithTag("profile-save").performScrollTo().performClick()
        waitFor("home-feed")
    }

    @Test
    fun firstLaunchTourRestoresItsStepAndDoesNotRepeatAfterCompletion() {
        waitFor("app-guide")
        compose.onNodeWithTag("guide-progress").assertTextContains("Step 1 of 6")
        compose.onNodeWithTag("guide-step-body").assertTextContains("Bodyweight", substring = true)
        compose.onNodeWithTag("guide-next").performClick()
        compose.activityRule.scenario.recreate()
        waitFor("app-guide")
        compose.onNodeWithTag("guide-progress").assertTextContains("Step 2 of 6")
        compose.onNodeWithTag("guide-previous").performClick()
        repeat(6) { compose.onNodeWithTag("guide-next").performClick() }
        waitUntilGone("app-guide")
        compose.activityRule.scenario.recreate()
        waitFor("profile-name")
        compose.onNodeWithTag("app-guide").assertDoesNotExist()
        val database = JournalDatabase.open(context)
        try {
            assertTrue(database.settings().read().orEmpty().contains("\"appGuide\":\"seen\""))
            assertTrue(database.training().results().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun workoutGuideFollowsFieldsPreservesInputAndCanBeReplayedFromHelp() {
        createProfile()
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        compose.onNodeWithTag("home-create").performScrollTo().performClick()
        waitFor("workout-guide")
        compose.onNodeWithTag("builder-name").performScrollTo().performTextInput("My guided workout")
        Espresso.closeSoftKeyboard()
        compose.onNodeWithTag("guide-next").performScrollTo().performClick()
        compose.onNodeWithTag("guide-progress").assertTextContains("Step 2 of 5")
        compose.activityRule.scenario.recreate()
        waitFor("workout-guide")
        compose.onNodeWithTag("guide-progress").assertTextContains("Step 2 of 5")
        compose.onNodeWithTag("builder-name").performScrollTo().assertTextContains("My guided workout")
        repeat(4) { compose.onNodeWithTag("guide-next").performScrollTo().performClick() }
        waitUntilGone("workout-guide")
        compose.onNodeWithTag("builder-name").performScrollTo().assertTextContains("My guided workout")
        val database = JournalDatabase.open(context)
        try {
            assertTrue(database.settings().read().orEmpty().contains("\"workoutGuide\":\"seen\""))
            assertTrue(database.tracking().customWorkouts().isEmpty())
            assertTrue(database.training().results().isEmpty())
        } finally {
            database.close()
        }
        Espresso.pressBack()
        waitFor("home-feed")
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        compose.onNodeWithTag("home-create").performScrollTo().performClick()
        waitFor("workout-builder")
        compose.onNodeWithTag("workout-guide").assertDoesNotExist()
        Espresso.pressBack()
        compose.onNodeWithTag("nav-settings").performClick()
        compose.onNodeWithTag("settings-rate").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("settings-help").performScrollTo().performClick()
        waitFor("help-screen")
        compose.onNodeWithTag("help-app-guide").performClick()
        waitFor("app-guide")
        compose.onNodeWithTag("guide-skip").performClick()
        waitUntilGone("app-guide")
        compose.onNodeWithTag("help-workout-guide").performClick()
        waitFor("workout-guide")
        compose.onNodeWithTag("guide-progress").assertTextContains("Step 1 of 5")
        compose.onNodeWithTag("guide-skip").performScrollTo().performClick()
        waitUntilGone("workout-guide")
        compose.onNodeWithTag("builder-guide-replay").performScrollTo().performClick()
        waitFor("workout-guide")
        compose.onNodeWithText("Your first workout").assertIsDisplayed()
    }
}
