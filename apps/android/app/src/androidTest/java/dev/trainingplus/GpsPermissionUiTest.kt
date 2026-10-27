package dev.trainingplus

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiSelector
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.feature.gps.TrackingRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runners.MethodSorters

@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class GpsPermissionUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val device = UiDevice.getInstance(instrumentation)

    @get:Rule(order = 0)
    val fresh =
        object : ExternalResource() {
            override fun before() {
                assertFalse("Run this class on a clean permission state", granted(Manifest.permission.ACCESS_FINE_LOCATION))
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

    private fun granted(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) {
            // The system permission activity can briefly cover ours; keep waiting instead of failing.
            runCatching { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false)
        }
    }

    // Android 16 drops taps on a permission dialog that is still animating in, so retry until it reacts.
    private fun clickUntilGone(target: androidx.test.uiautomator.UiObject) {
        repeat(5) {
            if (!target.exists()) return
            runCatching { target.click() }
            if (target.waitUntilGone(2_000)) return
        }
        assertFalse("System permission control did not respond", target.exists())
    }

    private fun openExplanation() {
        waitFor("Find workout")
        compose.onNodeWithTag("home-track-live").performScrollTo().performClick()
        compose.onNodeWithText("Search live activities").performTextInput("free run")
        compose.runOnIdle {
            compose.activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(compose.activity.window.decorView.windowToken, 0)
        }
        compose.waitUntil(5000) {
            !requireNotNull(androidx.core.view.ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
                .isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        compose.onNodeWithTag("live-tracking").performScrollToNode(hasText("Free run"))
        compose.onNodeWithText("Free run").performClick()
        compose.onNodeWithTag("gps-toggle").assertDoesNotExist()
        compose.onNodeWithTag("tracking-start").performScrollTo().performClick()
        waitFor("Record your route privately")
        assertEquals(context.packageName, device.currentPackageName)
        assertFalse(TrackingRuntime.running.value)
    }

    @Test
    fun aExplanationPrecedesNativePermissionAndDenialKeepsManualAvailable() {
        openExplanation()
        compose.onNodeWithTag("gps-explanation-continue").performClick()
        val deny = device.findObject(UiSelector().resourceIdMatches(".*:id/permission_deny_button"))
        assertTrue("Native location permission was not displayed", deny.waitForExists(10_000))
        clickUntilGone(deny)
        waitFor("Location was not granted. You can retry, change App permissions, or log without GPS.")
        assertFalse(granted(Manifest.permission.ACCESS_FINE_LOCATION))
        assertEquals(context.packageName, device.currentPackageName)
        compose.onNodeWithText("Log without GPS").performClick()
        waitFor("Distance (m)")
        assertFalse(TrackingRuntime.running.value)
        val db = JournalDatabase.open(context)
        try {
            assertNull(db.tracking().active())
        } finally {
            db.close()
        }
    }

    @Test
    fun bApproximateLocationDoesNotStartTrackingOrRequestNotifications() {
        assumeTrue(Build.VERSION.SDK_INT >= 31)
        openExplanation()
        compose.onNodeWithTag("gps-explanation-continue").performClick()
        val approximate = device.findObject(UiSelector().text("Approximate"))
        assertTrue("Native precision selection was not displayed", approximate.waitForExists(10_000))
        // Selecting precision is not observable from UiAutomator, so let the dialog finish animating before tapping.
        device.waitForIdle()
        android.os.SystemClock.sleep(1_500)
        approximate.click()
        val allow = device.findObject(UiSelector().resourceIdMatches(".*:id/permission_allow_foreground_only_button"))
        assertTrue(allow.waitForExists(10_000))
        clickUntilGone(allow)
        waitFor("Approximate location cannot record a reliable route. Choose Precise location, or log without GPS.")
        assertTrue(granted(Manifest.permission.ACCESS_COARSE_LOCATION))
        assertFalse(granted(Manifest.permission.ACCESS_FINE_LOCATION))
        assertFalse(TrackingRuntime.running.value)
        assertEquals(context.packageName, device.currentPackageName)
        compose.onNodeWithText("Log without GPS").assertExists()
    }
}
