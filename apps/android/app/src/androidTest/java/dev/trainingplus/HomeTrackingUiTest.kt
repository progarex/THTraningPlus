package dev.trainingplus

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.feature.gps.GpsTrackingService
import dev.trainingplus.feature.gps.TrackingRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class HomeTrackingUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @get:Rule(order = 0)
    val fresh = object : ExternalResource() {
        override fun before() {
            context.deleteDatabase("journal.db")
            val db = JournalDatabase.open(context)
            try { db.training().saveProfile(LocalProfileRow(payload = """{"name":"Outdoor athlete"}""")) }
            finally { db.close() }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }

    @Test
    fun searchRemainsEmptyUntilQueryAndCustomGpsWorkoutPersists() {
        waitFor("Find a workout")
        compose.onNodeWithText("Fran").assertDoesNotExist()
        compose.onNodeWithText("Find a workout").performClick()
        compose.onNodeWithText("Fran").assertDoesNotExist()
        compose.onNodeWithText("Search names or movements").performTextInput("fran")
        compose.onNodeWithText("Fran").assertExists()
        compose.onNodeWithText("Search names or movements").performTextReplacement("   ")
        compose.onNodeWithText("Fran").assertDoesNotExist()
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Create a new workout").performClick()
        compose.onNodeWithText("Workout name").performTextInput("My GPS circuit")
        compose.onNodeWithTag("custom-gps").performScrollTo().performClick()
        compose.onNodeWithText("Search movements").performScrollTo().performTextInput("air squat")
        compose.onNodeWithText("Air squat").performScrollTo().performClick()
        compose.onNodeWithText("Prescribed reps").performScrollTo().performTextInput("10")
        compose.onNodeWithText("Save workout").performScrollTo().performClick()
        waitFor("Time (digits)")
        compose.onNodeWithTag("log-form").performScrollToNode(hasText("Back (keep draft)"))
        compose.onNodeWithText("Back (keep draft)").performClick()
        compose.activityRule.scenario.recreate()
        waitFor("Find a workout")
        compose.onNodeWithText("Find a workout").performClick()
        compose.onNodeWithText("Search names or movements").performTextInput("My GPS circuit")
        compose.onNodeWithText("GPS available").assertExists()
        val db = JournalDatabase.open(context)
        try {
            assertTrue(db.tracking().customWorkouts().single().payload.contains("\"gpsTracking\":true"))
            assertEquals(1, db.training().drafts().size)
        } finally { db.close() }
    }

    @Suppress("DEPRECATION")
    @Test
    fun gpsContinuesWhileScreenIsLockedAndStopsBeforeLoggingMeasuredResult() {
        waitFor("Find a workout")
        val permissions = listOfNotNull(
            Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION,
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null,
        )
        permissions.forEach { assertEquals("", shell("pm grant ${context.packageName} $it").trim()) }
        assertEquals("", shell("appops set ${context.packageName} android:mock_location allow").trim())
        val manager = context.getSystemService(LocationManager::class.java)
        manager.addTestProvider(LocationManager.GPS_PROVIDER, false, false, false, false, true, true, true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE)
        manager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
        val db = JournalDatabase.open(context)
        fun fix(latitude: Double) {
            manager.setTestProviderLocation(LocationManager.GPS_PROVIDER, Location(LocationManager.GPS_PROVIDER).apply {
                this.latitude = latitude
                longitude = 0.0
                accuracy = 4f
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            })
        }
        try {
            compose.onNodeWithText("Search live activities").performScrollTo().performTextInput("free run")
            compose.onNodeWithText("Free run").performScrollTo().performClick()
            compose.onNodeWithTag("live-tracking").performScrollToNode(hasText("Enable GPS tracking"))
            compose.onNodeWithTag("gps-toggle").performClick()
            compose.onNodeWithTag("live-tracking").performScrollToNode(hasText("Start GPS tracking"))
            compose.onNodeWithText("Start GPS tracking").performClick()
            compose.waitUntil(15_000) { TrackingRuntime.running.value }
            waitFor("Finish tracking")
            assertTrue(context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == 410 })
            fix(0.0)
            compose.waitUntil(10_000) { db.tracking().active()?.let { db.tracking().pointCount(it.id) > 0 } == true }
            val before = requireNotNull(db.tracking().active())
            shell("input keyevent 223")
            compose.waitUntil(5000) { !context.getSystemService(PowerManager::class.java).isInteractive }
            SystemClock.sleep(3100)
            fix(0.0001)
            compose.waitUntil(10_000) { requireNotNull(db.tracking().active()).distanceM > before.distanceM + 8 }
            SystemClock.sleep(3100)
            fix(0.0002)
            compose.waitUntil(10_000) { requireNotNull(db.tracking().active()).distanceM > 18 }
            val during = requireNotNull(db.tracking().active())
            assertTrue(during.elapsedMs > before.elapsedMs)
            assertFalse(context.getSystemService(PowerManager::class.java).isInteractive)
            shell("input keyevent 224")
            shell("wm dismiss-keyguard")
            assertTrue(context.stopService(Intent(context, GpsTrackingService::class.java)))
            compose.waitUntil(10_000) { !TrackingRuntime.running.value }
            val interrupted = requireNotNull(db.tracking().active())
            SystemClock.sleep(2100)
            assertEquals(interrupted.elapsedMs, requireNotNull(db.tracking().active()).elapsedMs)
            waitFor("Resume GPS tracking")
            compose.onNodeWithTag("live-tracking").performScrollToNode(hasText("Resume GPS tracking"))
            compose.onNodeWithText("Resume GPS tracking").performClick()
            compose.waitUntil(10_000) { TrackingRuntime.running.value }
            val previousCount = db.tracking().pointCount(during.id)
            fix(5.0)
            compose.waitUntil(10_000) { db.tracking().pointCount(during.id) > previousCount }
            assertEquals(interrupted.distanceM, requireNotNull(db.tracking().active()).distanceM, 0.01)
            SystemClock.sleep(3100)
            fix(5.0001)
            compose.waitUntil(10_000) { requireNotNull(db.tracking().active()).distanceM > interrupted.distanceM + 8 }
            val notification = context.getSystemService(NotificationManager::class.java).activeNotifications.first { it.id == 410 }
            notification.notification.actions.single().actionIntent.send()
            compose.waitUntil(10_000) { db.tracking().active() == null && !TrackingRuntime.running.value }
            val finished = requireNotNull(db.tracking().track(during.id))
            assertEquals("FINISHED", finished.status)
            val count = db.tracking().pointCount(finished.id)
            SystemClock.sleep(3100)
            fix(5.0002)
            assertEquals(count, db.tracking().pointCount(finished.id))
            shell("input keyevent 224")
            shell("wm dismiss-keyguard")
            compose.onNodeWithTag("live-tracking").performScrollToNode(hasText("Log tracked result"))
            compose.onNodeWithText("Log tracked result").performClick()
            waitFor("Distance (m)")
            compose.onNodeWithTag("log-form").performScrollToNode(hasText("Save result"))
            compose.onNodeWithText("Save result").performClick()
            waitFor("Result saved on this device")
            assertEquals(finished.id, db.training().results().single().payload.let {
                dev.trainingplus.core.model.LibraryJson.decodeFromString<dev.trainingplus.core.model.TrainingResult>(it).trackId
            })
            assertTrue(requireNotNull(db.tracking().track(finished.id)).resultId != null)
        } finally {
            shell("input keyevent 224")
            shell("wm dismiss-keyguard")
            if (TrackingRuntime.running.value) {
                GpsTrackingService.finish(context)
                compose.waitUntil(10_000) { !TrackingRuntime.running.value }
            }
            manager.removeTestProvider(LocationManager.GPS_PROVIDER)
            shell("appops set ${context.packageName} android:mock_location default")
            db.close()
        }
    }
}
