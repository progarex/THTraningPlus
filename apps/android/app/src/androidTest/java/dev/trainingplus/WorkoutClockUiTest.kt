package dev.trainingplus

import android.os.SystemClock
import android.os.Build
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class WorkoutClockUiTest {
    @get:Rule(order = 0)
    val fresh =
        object : ExternalResource() {
            override fun before() {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                context.deleteDatabase("journal.db")
                val database = JournalDatabase.open(context)
                try {
                    database.training().saveProfile(LocalProfileRow(payload = """{"name":"Clock athlete"}"""))
                } finally {
                    database.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    private fun openClock() {
        waitFor("home-more")
        compose.onNodeWithTag("home-clock").assertDoesNotExist()
        compose.onNodeWithTag("home-more").performClick()
        compose.onNodeWithTag("home-clock").performScrollTo().performClick()
        waitFor("clock-setup")
        compose.onNodeWithTag("clock-prepare").assertTextContains("10")
        compose.onNodeWithTag("clock-sound").performScrollTo().performClick()
    }

    private fun number(
        tag: String,
        value: String,
    ) {
        compose.onNodeWithTag(tag).performScrollTo().performTextReplacement(value)
    }

    private fun start() {
        compose.onNodeWithTag("clock-start").performScrollTo().performClick()
        waitFor("clock-fullscreen")
    }

    private fun statusBarVisible(): Boolean =
        if (Build.VERSION.SDK_INT >= 30) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.statusBars()) != false
        } else {
            compose.activity.window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_FULLSCREEN == 0
        }

    @Test fun presetsAndInvalidSettingsAreVisibleAndDoNotStart() {
        openClock()
        compose.onNodeWithTag("clock-mode-TABATA").performScrollTo().performClick()
        compose.onNodeWithTag("clock-work").assertTextContains("20")
        compose.onNodeWithTag("clock-rest").assertTextContains("10")
        compose.onNodeWithTag("clock-rounds").assertTextContains("8")
        number("clock-prepare", "121")
        compose.onNodeWithTag("clock-start").performScrollTo().assertIsNotEnabled()
        number("clock-prepare", "0")
        number("clock-work", "")
        compose.onNodeWithTag("clock-start").performScrollTo().assertIsNotEnabled()
        number("clock-work", "30")
        compose.onNodeWithTag("clock-start").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("clock-mode-EMOM").performScrollTo().performClick()
        compose.onNodeWithTag("clock-work").assertTextContains("01:00")
        compose.onNodeWithTag("clock-rounds").assertTextContains("10")
        compose.onNodeWithTag("clock-rest").assertDoesNotExist()
    }

    @Test fun countdownIsFullscreenAndCloseRestoresHomeAndSystemBars() {
        openClock()
        start()
        compose.onNodeWithTag("clock-phase").assertTextEquals("GET READY")
        compose.onNodeWithText("Home").assertDoesNotExist()
        compose.waitUntil(5000) {
            !statusBarVisible()
        }
        compose.onNodeWithTag("clock-close").performClick()
        compose.onNodeWithText("Keep timer").performClick()
        compose.onNodeWithTag("clock-fullscreen").assertIsDisplayed()
        compose.onNodeWithTag("clock-close").performClick()
        compose.onNodeWithTag("clock-confirm-stop").performClick()
        waitFor("home-more")
        compose.waitUntil(5000) {
            statusBarVisible()
        }
        compose.waitUntil(5000) {
            compose.activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON == 0
        }
    }

    @Test fun countUpPausesResumesCompletesAndRestarts() {
        openClock()
        compose.onNodeWithTag("clock-mode-COUNT_UP").performScrollTo().performClick()
        number("clock-work", "3")
        number("clock-prepare", "0")
        start()
        compose.onNodeWithTag("clock-pause").performClick()
        compose.onNodeWithTag("clock-phase").assertTextEquals("PAUSED")
        val paused =
            compose.onNodeWithTag("clock-digits").fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
        SystemClock.sleep(1200)
        compose.onNodeWithTag("clock-digits").assertTextEquals(paused)
        compose.onNodeWithTag("clock-pause").performClick()
        waitFor("clock-restart")
        compose.onNodeWithTag("clock-digits").assertTextEquals("00:03")
        compose.onNodeWithTag("clock-phase").assertTextEquals("COMPLETE")
        compose.onNodeWithTag("clock-restart").performClick()
        compose.onNodeWithTag("clock-phase").assertTextEquals("WORK")
        compose.onNodeWithTag("clock-stop").performClick()
        compose.onNodeWithTag("clock-confirm-stop").performClick()
        waitFor("clock-setup")
    }

    @Test fun customIntervalsTransitionThroughRestAndFinishWithoutFinalRest() {
        openClock()
        compose.onNodeWithTag("clock-mode-INTERVALS").performScrollTo().performClick()
        number("clock-work", "2")
        number("clock-rest", "4")
        number("clock-rounds", "2")
        number("clock-prepare", "1")
        start()
        compose.waitUntil(10_000) {
            compose.onNodeWithTag("clock-phase").fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text == "REST"
        }
        compose.onNodeWithTag("clock-round").assertTextEquals("ROUND 1 / 2")
        waitFor("clock-restart")
        compose.onNodeWithTag("clock-round").assertTextEquals("ROUND 2 / 2")
        compose.onNodeWithTag("clock-digits").assertTextEquals("00:00")
    }

    @Test fun rotationKeepsClockAndBackgroundingPausesIt() {
        openClock()
        number("clock-work", "120")
        number("clock-prepare", "0")
        start()
        compose.activityRule.scenario.recreate()
        waitFor("clock-fullscreen")
        compose.onNodeWithTag("clock-phase").assertTextEquals("WORK")
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        SystemClock.sleep(1000)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        waitFor("clock-fullscreen")
        compose.onNodeWithTag("clock-phase").assertTextEquals("PAUSED")
        compose.onNodeWithTag("clock-pause").performClick()
        compose.onNodeWithTag("clock-phase").assertTextEquals("WORK")
        val database = JournalDatabase.open(InstrumentationRegistry.getInstrumentation().targetContext)
        try {
            assertTrue(database.training().results().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun landscapeKeepsDigitsAndSmallControlsVisible() {
        openClock()
        number("clock-prepare", "0")
        start()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        try {
            device.setOrientationLeft()
            compose.waitUntil(10_000) {
                compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            }
            compose.onNodeWithTag("clock-digits").assertIsDisplayed()
            compose.onNodeWithTag("clock-close").assertIsDisplayed()
            compose.onNodeWithTag("clock-stop").assertIsDisplayed()
            val digits = compose.onNodeWithTag("clock-digits").fetchSemanticsNode().boundsInRoot
            val stop = compose.onNodeWithTag("clock-stop").fetchSemanticsNode().boundsInRoot
            assertTrue("Clock must not overlap its controls", digits.bottom < stop.top)
        } finally {
            device.setOrientationNatural()
        }
    }

    @Test fun ringSupportsExplicitLandscape() = checkLandscapeStyle("RING")

    @Test fun ledStyleAndLandscapeSurviveRecreationWithoutResettingPausedTime() = checkLandscapeStyle("GYM_LED")

    @Test fun minimalStyleSupportsExplicitLandscape() = checkLandscapeStyle("MINIMAL")

    private fun checkLandscapeStyle(style: String) {
        openClock()
        val original = compose.activity.requestedOrientation
        number("clock-work", "120")
        number("clock-prepare", "0")
        compose.onNodeWithTag("clock-style-choice-$style").performScrollTo().performClick()
        compose.onNodeWithTag("clock-orientation-LANDSCAPE").performScrollTo().performClick()
        start()
        compose.waitUntil(10_000) {
            compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
        waitFor("clock-face-$style")
        captureRecordingClockEvidence("timer-${style.lowercase(java.util.Locale.ROOT)}-landscape")
        compose.onNodeWithTag("clock-pause").performClick()
        val paused =
            compose.onNodeWithTag("clock-digits").fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.Text].single().text
        compose.activityRule.scenario.recreate()
        waitFor("clock-face-$style")
        compose.onNodeWithTag("clock-phase").assertTextEquals("PAUSED")
        compose.onNodeWithTag("clock-digits").assertTextEquals(paused)
        val digits = compose.onNodeWithTag("clock-digits").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val stop = compose.onNodeWithTag("clock-stop").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val close = compose.onNodeWithTag("clock-close").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Digits must stay between header and controls", digits.top >= close.bottom && digits.bottom < stop.top)
        compose.onNodeWithTag("clock-stop").performClick()
        compose.onNodeWithTag("clock-confirm-stop").performClick()
        waitFor("clock-setup")
        compose.waitUntil(10_000) { compose.activity.requestedOrientation == original }
        assertEquals(original, compose.activity.requestedOrientation)
        compose.onNodeWithTag("clock-style-choice-$style").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun portraitChoiceOverridesPhysicalLandscapeAndRestoresOrientationOnClose() {
        openClock()
        val original = compose.activity.requestedOrientation
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        try {
            device.setOrientationLeft()
            compose.waitUntil(10_000) {
                compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            }
            number("clock-prepare", "0")
            compose.onNodeWithTag("clock-orientation-PORTRAIT").performScrollTo().performClick()
            start()
            compose.waitUntil(10_000) {
                compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
            }
            compose.onNodeWithTag("clock-digits").assertIsDisplayed()
            captureRecordingClockEvidence("timer-ring-portrait")
            compose.onNodeWithTag("clock-close").performClick()
            compose.onNodeWithTag("clock-confirm-stop").performClick()
            waitFor("home-more")
            compose.waitUntil(10_000) { compose.activity.requestedOrientation == original }
        } finally {
            device.setOrientationNatural()
        }
    }
}
