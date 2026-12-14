package dev.trainingplus

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.location.Location
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiSelector
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Tasks
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.feature.gps.GpsTrackingService
import dev.trainingplus.feature.gps.TrackingRuntime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import java.util.concurrent.TimeUnit

class HomeTrackingUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val seed by lazy {
        dev.trainingplus.core.domain.LibraryRules.decode(
            context.assets.open("opentraining_workout_library.json").bufferedReader().use { it.readText() },
        )
    }

    @get:Rule(order = 0)
    val fresh =
        object : ExternalResource() {
            override fun before() {
                context.deleteDatabase("journal.db")
                val db = JournalDatabase.open(context)
                try {
                    db.training().saveProfile(LocalProfileRow(payload = """{"name":"Outdoor athlete"}"""))
                } finally {
                    db.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty() }
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command))
            .bufferedReader().use { it.readText() }

    private fun capture(name: String) {
        compose.waitForIdle()
        compose.waitUntil(10_000) {
            shell("dumpsys window").lineSequence().any { it.contains("mCurrentFocus=") && it.contains("${context.packageName}/") }
        }
        val folder = java.io.File(requireNotNull(context.getExternalFilesDir(null)), "simple-live")
        check(folder.isDirectory || folder.mkdirs())
        java.io.File(folder, "$name.png").outputStream().use {
            check(instrumentation.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun gpxRoute(): List<Pair<Double, Double>> =
        instrumentation.context.assets.open("gps-short-route.gpx").use { input ->
            val parser = android.util.Xml.newPullParser().apply { setInput(input, "UTF-8") }
            val route = mutableListOf<Pair<Double, Double>>()
            while (parser.next() != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                if (parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG && parser.name == "trkpt") {
                    route += parser.getAttributeValue(null, "lat").toDouble() to parser.getAttributeValue(null, "lon").toDouble()
                }
            }
            route.also { assertEquals(3, it.size) }
        }

    @Test
    fun instantCategorySearchAndCustomGpsWorkoutPersist() {
        waitFor("Find workout")
        compose.onNodeWithText("Find workout").performClick()
        waitFor("Search names or movements")
        compose.onNodeWithText("Classics").performScrollTo().performClick()
        waitFor("${seed.workouts.count { it.category == "CLASSIC" }} results · Classics")
        compose.onNodeWithText("Search names or movements").performTextInput("amber")
        waitFor("Amber Circuit")
        compose.onNodeWithText("Amber Circuit").assertExists()
        compose.onNodeWithText("Search names or movements").performTextReplacement("   ")
        waitFor("${seed.workouts.count { it.category == "CLASSIC" }} results · Classics")
        compose.onNodeWithText("Home").performClick()
        // New workout is the first tool inside More tools.
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        compose.onNodeWithText("New workout").performScrollTo().performClick()
        compose.onNodeWithText("Workout name").performTextInput("My GPS circuit")
        compose.onNodeWithTag("custom-gps").performScrollTo().performClick()
        compose.onNodeWithText("Search movements").performScrollTo().performTextInput("air squat")
        compose.onNodeWithText("Air squat").performScrollTo().performClick()
        compose.onNodeWithText("Prescribed reps").performScrollTo().performTextInput("10")
        compose.onNodeWithText("Save workout").performScrollTo().performClick()
        waitFor("Time (mm:ss)")
        compose.onNodeWithTag("log-form").performScrollToNode(hasText("Back (keep draft)"))
        compose.onNodeWithText("Back (keep draft)").performClick()
        compose.activityRule.scenario.recreate()
        waitFor("Find workout")
        compose.onNodeWithText("Find workout").performClick()
        compose.onNodeWithText("Search names or movements").performTextInput("My GPS circuit")
        compose.onNodeWithText("All").performClick()
        waitFor("My GPS circuit")
        compose.onNodeWithContentDescription("GPS tracking").assertExists()
        val db = JournalDatabase.open(context)
        try {
            assertTrue(db.tracking().customWorkouts().single().payload.contains("\"gpsTracking\":true"))
            assertEquals(1, db.training().drafts().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun nonGpsWorkoutKeepsManualLoggingWithoutTrackingStop() {
        waitFor("Find workout")
        compose.onNodeWithText("Find workout").performClick()
        waitFor("Search names or movements")
        compose.onNodeWithText("Search names or movements").performTextInput("amber")
        waitFor("Amber Circuit")
        compose.onNodeWithText("Amber Circuit").performScrollTo().performClick()
        compose.onNodeWithText("Log result").performScrollTo().performClick()
        waitFor("Time (mm:ss)")
        compose.onNodeWithTag("tracking-stop").assertDoesNotExist()
        compose.onNodeWithTag("tracking-start").assertDoesNotExist()
        assertFalse(TrackingRuntime.running.value)
        val db = JournalDatabase.open(context)
        try {
            assertEquals(null, db.tracking().active())
            assertTrue(db.training().results().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun gpsContinuesWhileScreenIsLockedAndStopsBeforeLoggingMeasuredResult() {
        waitFor("Find workout")
        val originalActivity = compose.activity
        val originalIntent = Intent(originalActivity.intent)
        val permissions =
            listOfNotNull(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION,
                if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null,
            )
        permissions.forEach { assertEquals("", shell("pm grant ${context.packageName} $it").trim()) }
        assertEquals("", shell("appops set ${context.packageName} android:mock_location allow").trim())
        val client = LocationServices.getFusedLocationProviderClient(context)
        Tasks.await(client.setMockMode(true), 10, TimeUnit.SECONDS)
        val db = JournalDatabase.open(context)
        val route = gpxRoute()

        fun fix(
            latitude: Double,
            longitude: Double = 0.0,
        ) {
            Tasks.await(
                client.setMockLocation(
                    Location("fused").apply {
                        this.latitude = latitude
                        this.longitude = longitude
                        accuracy = 4f
                        time = System.currentTimeMillis()
                        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                    },
                ),
                10,
                TimeUnit.SECONDS,
            )
        }

        fun completeWarmup(latitude: Double) {
            compose.onNodeWithTag("gps-explanation-continue").performClick()
            val settings = UiDevice.getInstance(instrumentation).findObject(UiSelector().resourceId("android:id/button1"))
            try {
                compose.waitUntil(30_000) {
                    if (settings.exists()) {
                        assertTrue("Unexpected native dialog: ${settings.text}", settings.text.matches(Regex("(?i)(turn on|ok)")))
                        settings.click()
                    }
                    compose.onAllNodes(hasText("Waiting for GPS…")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
            } catch (timeout: androidx.compose.ui.test.ComposeTimeoutException) {
                val device = UiDevice.getInstance(instrumentation)
                device.dumpWindowHierarchy(java.io.File(context.cacheDir, "gps-resolution-failure.xml"))
                android.util.Log.e("GpsUiTest", "Warm-up blocked by native package ${device.currentPackageName}", timeout)
                throw AssertionError("GPS warm-up unavailable:\n${compose.onRoot().printToString()}", timeout)
            }
            fix(latitude)
            compose.waitUntil(15_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasTestTag("gps-ready-start")).fetchSemanticsNodes()
                    .singleOrNull()?.config?.contains(SemanticsProperties.Disabled) == false
            }
            compose.onNodeWithTag("gps-ready-start").performClick()
        }
        try {
            compose.onNodeWithTag("home-track-live").performScrollTo().performClick()
            compose.onNodeWithText("Search live activities").performTextInput("free run")
            compose.runOnIdle {
                val window = compose.activity.window.decorView
                compose.activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                    .hideSoftInputFromWindow(window.windowToken, 0)
            }
            compose.waitUntil(5000) {
                val insets = requireNotNull(androidx.core.view.ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
                !insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
            }
            compose.onNodeWithTag("live-tracking").performScrollToNode(hasText("Free run"))
            compose.onNodeWithText("Free run").performClick()
            try {
                compose.waitUntil(10_000) {
                    compose.onAllNodes(androidx.compose.ui.test.hasTestTag("live-tracking")).fetchSemanticsNodes().isNotEmpty()
                }
            } catch (timeout: androidx.compose.ui.test.ComposeTimeoutException) {
                throw AssertionError("Live activity navigation failed:\n${compose.onRoot().printToString()}", timeout)
            }
            compose.onNodeWithTag("gps-toggle").assertDoesNotExist()
            capture("gps-track-live")
            compose.onNodeWithTag("tracking-start").performScrollTo().performClick()
            completeWarmup(0.0)
            android.util.Log.i("GpsUiTest", "Warm-up accepted")
            compose.waitUntil(15_000) { TrackingRuntime.running.value }
            compose.waitUntil(10_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasTestTag("tracking-stop")).fetchSemanticsNodes().isNotEmpty()
            }
            capture("gps-active")
            compose.waitUntil(5000) {
                context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == 410 }
            }
            fix(route[0].first, route[0].second)
            compose.waitUntil(10_000) { db.tracking().active()?.let { db.tracking().pointCount(it.id) > 0 } == true }
            val before = requireNotNull(db.tracking().active())
            shell("input keyevent 223")
            compose.waitUntil(5000) { !context.getSystemService(PowerManager::class.java).isInteractive }
            shell("dumpsys battery unplug")
            shell("dumpsys deviceidle force-idle")
            assertEquals("IDLE", shell("dumpsys deviceidle get deep").trim())
            SystemClock.sleep(3100)
            fix(route[1].first, route[1].second)
            compose.waitUntil(10_000) { requireNotNull(db.tracking().active()).distanceM > before.distanceM + 8 }
            SystemClock.sleep(3100)
            fix(route[2].first, route[2].second)
            compose.waitUntil(10_000) { requireNotNull(db.tracking().active()).distanceM > 18 }
            val during = requireNotNull(db.tracking().active())
            assertEquals(
                TrackingRules.distance(route[0].first, route[0].second, route[2].first, route[2].second),
                during.distanceM,
                0.1,
            )
            android.util.Log.i("GpsUiTest", "Locked route persisted")
            assertTrue(during.elapsedMs > before.elapsedMs)
            assertFalse(context.getSystemService(PowerManager::class.java).isInteractive)
            assertEquals("IDLE", shell("dumpsys deviceidle get deep").trim())
            shell("dumpsys deviceidle unforce")
            shell("dumpsys battery reset")
            shell("input keyevent 224")
            shell("wm dismiss-keyguard")
            compose.onNodeWithTag("tracking-options").performClick()
            compose.onNodeWithText("Lock controls").performClick()
            compose.onNodeWithTag("tracking-pause").assertDoesNotExist()
            compose.onNodeWithTag("tracking-unlock").performTouchInput { longClick() }
            compose.onNodeWithTag("tracking-options").performClick()
            compose.onNodeWithTag("tracking-pause").performClick()
            compose.waitUntil(10_000) { db.tracking().active()?.status == "PAUSED" }
            val manualPause = requireNotNull(db.tracking().active())
            val pausedCount = db.tracking().pointCount(manualPause.id)
            SystemClock.sleep(2100)
            fix(0.0003)
            assertEquals(manualPause.movingMs, requireNotNull(db.tracking().active()).movingMs)
            assertEquals(pausedCount, db.tracking().pointCount(manualPause.id))
            compose.onNodeWithTag("tracking-resume").performClick()
            compose.waitUntil(10_000) { db.tracking().active()?.status == "ACTIVE" }
            assertTrue(requireNotNull(db.tracking().active()).manualPausedMs >= 1800)
            assertTrue(context.stopService(Intent(context, GpsTrackingService::class.java)))
            compose.waitUntil(10_000) { !TrackingRuntime.running.value }
            val interrupted = requireNotNull(db.tracking().active())
            SystemClock.sleep(2100)
            assertEquals(interrupted.elapsedMs, requireNotNull(db.tracking().active()).elapsedMs)
            waitFor("Resume GPS tracking")
            compose.onNodeWithTag("live-tracking").performScrollToNode(hasText("Resume GPS tracking"))
            compose.onNodeWithText("Resume GPS tracking").performClick()
            completeWarmup(5.0)
            android.util.Log.i("GpsUiTest", "Interrupted activity resumed")
            compose.waitUntil(10_000) { TrackingRuntime.running.value }
            val previousCount = db.tracking().pointCount(during.id)
            fix(5.0)
            compose.waitUntil(10_000) { db.tracking().pointCount(during.id) > previousCount }
            assertEquals(interrupted.distanceM, requireNotNull(db.tracking().active()).distanceM, 0.01)
            SystemClock.sleep(3100)
            fix(5.0001)
            compose.waitUntil(10_000) { requireNotNull(db.tracking().active()).distanceM > interrupted.distanceM + 8 }
            val beforeStop = requireNotNull(db.tracking().active())
            val beforeStopPoints = db.tracking().pointCount(during.id)
            val notification = context.getSystemService(NotificationManager::class.java).activeNotifications.first { it.id == 410 }
            notification.notification.actions.last().actionIntent.send()
            android.util.Log.i("GpsUiTest", "Notification requested confirmation")
            compose.waitUntil(10_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasTestTag("tracking-confirm-finish")).fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals("ACTIVE", requireNotNull(db.tracking().track(during.id)).status)
            assertTrue(TrackingRuntime.running.value)
            SystemClock.sleep(3100)
            fix(5.0002)
            compose.waitUntil(10_000) { db.tracking().pointCount(during.id) > beforeStopPoints }
            compose.onNodeWithTag("tracking-cancel-finish").performClick()
            assertEquals("ACTIVE", requireNotNull(db.tracking().track(during.id)).status)
            assertEquals(beforeStop.manualPausedMs, requireNotNull(db.tracking().track(during.id)).manualPausedMs)
            assertTrue(TrackingRuntime.running.value)
            compose.onNodeWithTag("tracking-stop").performScrollTo().performClick()
            waitFor("Are you sure?")
            assertEquals("ACTIVE", requireNotNull(db.tracking().track(during.id)).status)
            capture("gps-stop-confirmation")
            compose.onNodeWithTag("tracking-confirm-finish").performClick()
            compose.waitUntil(10_000) { db.tracking().active() == null && !TrackingRuntime.running.value }
            val finished = requireNotNull(db.tracking().track(during.id))
            assertEquals("FINISHED", finished.status)
            val count = db.tracking().pointCount(finished.id)
            SystemClock.sleep(3100)
            fix(5.0003)
            assertEquals(count, db.tracking().pointCount(finished.id))
            shell("input keyevent 224")
            shell("wm dismiss-keyguard")
            compose.onNodeWithTag("activity-summary").assertDoesNotExist()
            compose.onNodeWithTag("tracking-stop").assertDoesNotExist()
            assertTrue("Stopping must not fabricate a workout result", db.training().results().isEmpty())
            compose.onNodeWithTag("live-tracking").performScrollToNode(hasText("View activity summary"))
            compose.onNodeWithText("View activity summary").performClick()
            waitFor(context.getString(dev.trainingplus.feature.gps.R.string.gps_edit))
            compose.onNodeWithTag("activity-summary").performScrollToNode(hasText("Complete workout result"))
            compose.onNodeWithText("Complete workout result").performClick()
            compose.waitUntil(20_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasTestTag("gps-distance-locked")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Distance (m)").assertDoesNotExist()
            compose.onNodeWithTag("log-form").performScrollToNode(hasText("Save result"))
            compose.onNodeWithText("Save result").performClick()
            waitFor("Result saved on this device")
            assertEquals(
                finished.id,
                db.training().results().single().payload.let {
                    dev.trainingplus.core.model.LibraryJson.decodeFromString<dev.trainingplus.core.model.TrainingResult>(it).trackId
                },
            )
            assertTrue(requireNotNull(db.tracking().track(finished.id)).resultId != null)
            android.util.Log.i("GpsUiTest", "Typed result durably linked")
        } catch (failure: Throwable) {
            android.util.Log.e("GpsUiTest", "GPS scenario failed before ActivityScenario cleanup", failure)
            throw failure
        } finally {
            // ActivityScenario matches lifecycle events against its original intent after a deep link.
            compose.runOnUiThread { originalActivity.intent = originalIntent }
            shell("dumpsys deviceidle unforce")
            shell("dumpsys battery reset")
            shell("input keyevent 224")
            shell("wm dismiss-keyguard")
            if (TrackingRuntime.running.value) {
                GpsTrackingService.finish(context)
                compose.waitUntil(10_000) { !TrackingRuntime.running.value }
            }
            Tasks.await(client.setMockMode(false), 10, TimeUnit.SECONDS)
            shell("appops set ${context.packageName} android:mock_location default")
            db.close()
        }
    }
}
