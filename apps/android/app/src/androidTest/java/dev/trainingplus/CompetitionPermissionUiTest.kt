package dev.trainingplus

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.content.ContextCompat
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

/** Run separately after revoking CAMERA and RECORD_AUDIO from the debug app. */
class CompetitionPermissionUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @get:Rule(order = 0)
    val fresh =
        object : ExternalResource() {
            override fun before() {
                assumeTrue(
                    "Fresh-permission regression: revoke CAMERA and RECORD_AUDIO before this isolated run.",
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_DENIED &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_DENIED,
                )
                assertEquals(PackageManager.PERMISSION_DENIED, ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA))
                assertEquals(PackageManager.PERMISSION_DENIED, ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO))
                context.deleteDatabase("journal.db")
                val db = JournalDatabase.open(context)
                try {
                    db.training().saveProfile(LocalProfileRow(payload = """{"name":"Permission athlete"}"""))
                } finally {
                    db.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(
        tag: String,
        enabled: Boolean = false,
    ) {
        compose.waitUntil(30_000) {
            val matcher = hasTestTag(tag)
            compose.onAllNodes(if (enabled) matcher.and(isEnabled()) else matcher)
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    @Test fun grantingCameraAndMicrophoneOnSetupEnablesAndStartsRecordingWithoutReopening() {
        waitFor("home-more")
        compose.onNodeWithTag("home-more").performClick()
        compose.onNodeWithTag("home-competition").performScrollTo().performClick()
        waitFor("competition-workout-picker")
        compose.onNodeWithTag("competition-picker-query").performTextInput("First permission take")
        compose.onNodeWithTag("competition-name-continue").performClick()
        waitFor("competition-category")
        compose.onNodeWithTag("competition-category").performScrollTo().performTextInput("Open")
        compose.onNodeWithTag("competition-count-up").performScrollTo().performClick()
        compose.onNodeWithTag("competition-start-recording").assertDoesNotExist()
        compose.onNodeWithTag("competition-permissions").performScrollTo().performClick()
        val device = UiDevice.getInstance(instrumentation)
        repeat(2) {
            val allow =
                device.wait(
                    Until.findObject(By.res("com.android.permissioncontroller", "permission_allow_foreground_only_button")),
                    10_000,
                )
            assertNotNull("Expected camera or microphone permission dialog", allow)
            requireNotNull(allow).click()
            device.waitForIdle()
        }
        waitFor("competition-start-recording", enabled = true)
        compose.onNodeWithTag("competition-start-recording").performScrollTo().performClick()
        waitFor("competition-fullscreen-camera")
        waitFor("competition-stop-recording", enabled = true)
        compose.onNodeWithTag("competition-stop-recording").performClick()
        waitFor("competition-start-recording", enabled = true)
    }
}
