package dev.trainingplus

import android.graphics.BitmapFactory
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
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
import androidx.test.uiautomator.UiDevice
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.database.TrackPointRow
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.feature.share.renderPrivateRouteSnapshot
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import java.io.File
import java.text.NumberFormat
import java.util.Locale

class ActivitySummaryUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val id = "summary-fixture"
    private val step = TrackingRules.distance(0.0, 0.0, 0.0, 0.0001)

    @get:Rule(order = 0)
    val fresh =
        object : ExternalResource() {
            override fun before() {
                context.deleteDatabase("journal.db")
                val db = JournalDatabase.open(context)
                try {
                    db.training().saveProfile(LocalProfileRow(payload = """{"name":"Summary athlete"}"""))
                    db.runInTransaction {
                        db.tracking().write(
                            LiveTrackRow(
                                id, LibraryJson.encodeToString(TrackingRules.activities.first()), 1_700_000_000_000,
                                elapsedMs = 2_300_000, distanceM = 399 * step, status = "FINISHED",
                                zoneId = "UTC", endedAt = 1_700_002_300_000, movingMs = 1_995_000,
                                sport = "trail-run", title = "Test trail", notes = "Original notes", manualPausedMs = 300_000,
                            ),
                        )
                        for (n in 0..400) {
                            val observed = n - if (n >= 200) 1 else 0
                            db.tracking().insertPoint(
                                TrackPointRow(
                                    id, n, 0.0, n * 0.0001, 4f,
                                    (n * 5L + if (n >= 200) 300 else 0) * 1_000_000_000,
                                    altitudeM = 100.0 + observed / 10.0,
                                    segment = if (n >= 200) 1 else 0,
                                    distanceM = observed * step, movingMs = observed * 5000L,
                                ),
                            )
                        }
                    }
                } finally {
                    db.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openSummary() {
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
        compose.onNodeWithTag("live-tracking").performScrollToNode(hasText("View activity summary"))
        compose.onNodeWithText("View activity summary").performClick()
        waitFor("Test trail")
    }

    @Test
    fun legacyEstimateExplainsAssumptionsAndOpensOptionalLocalProfile() {
        openSummary()
        compose.onNodeWithTag("activity-summary").performScrollToNode(hasTestTag("energy-information"))
        compose.onNodeWithTag("energy-amount").assertTextContains("kcal", substring = true)
        compose.onNodeWithText("70 kg reference example — not personalized").assertDoesNotExist()
        compose.onNodeWithText("Resting metabolism (separate)", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("energy-information").performClick()
        compose.onNodeWithText("Calorie estimate").assertIsDisplayed()
        compose.onNodeWithTag("energy-short-explanation").assertTextContains("70 kg reference", substring = true)
        compose.onNodeWithText("Active = (MET", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("energy-complete-profile").performClick()
        waitFor("Local account")
        compose.onNodeWithText("Optional metabolic profile").assertExists()
        compose.onNodeWithTag("profile-energy-information").performScrollTo().performClick()
        compose.onNodeWithText("Active kcal = (MET", substring = true).assertExists()
        compose.onNodeWithTag("profile-energy-close").performClick()
        compose.onNodeWithTag("profile-birthdate").performScrollTo().performClick()
        compose.onNodeWithTag("profile-birthdate-picker").assertIsDisplayed()
        compose.onNodeWithTag("profile-birthdate-confirm").performClick()
        compose.onNodeWithTag("profile-age").performScrollTo().assertTextContains("Age: ", substring = true)
        compose.onNodeWithTag("profile-height").performScrollTo()
        compose.onNodeWithTag("profile-height").performTextInput("175")
        compose.onNodeWithTag("profile-metabolic-sex-MALE").performScrollTo().performClick()
        compose.runOnIdle {
            compose.activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
                .hideSoftInputFromWindow(compose.activity.window.decorView.windowToken, 0)
        }
        compose.waitUntil(5000) {
            !requireNotNull(androidx.core.view.ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
                .isVisible(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        compose.onNodeWithText("Save local account").performScrollTo().performClick()
        val db = JournalDatabase.open(context)
        try {
            compose.waitUntil(10_000) {
                db.training().profile()?.let { it.contains("\"heightCm\":175.0") && it.contains("\"birthDate\":") } == true
            }
            assertEquals(401, db.tracking().pointCount(id))
            assertTrue(db.training().results().isEmpty())
        } finally {
            db.close()
        }
        compose.activityRule.scenario.recreate()
        waitFor("Local account")
        compose.onNodeWithTag("profile-age").performScrollTo().assertTextContains("Age: ", substring = true)
        compose.onNodeWithTag("profile-birthdate").assertTextContains(java.time.LocalDate.now().minusYears(30).toString(), substring = true)
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasTestTag("profile-height")).fetchSemanticsNodes().any { node ->
                node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.EditableText) { null }?.text == "175"
            }
        }
        compose.onNodeWithTag("profile-height").performScrollTo().assertTextContains("175")
        compose.onNodeWithText("Back").performScrollTo().performClick()
        waitFor("Test trail")
        compose.onNodeWithTag("activity-summary").performScrollToNode(hasTestTag("energy-information"))
        compose.onNodeWithTag("energy-information").performClick()
        compose.onNodeWithTag("energy-short-explanation").assertTextContains("70 kg reference", substring = true)
    }

    @Test
    fun compactSummaryShowsRouteAndMovingSplitSpeedWithOptionalDetails() {
        openSummary()
        val numbers = NumberFormat.getNumberInstance(Locale.UK).apply { maximumFractionDigits = 2 }
        val expectedKmh = "${numbers.format(step * 3600 / 5000)} km/h"
        val expectedMph = "${numbers.format(step * 3600 / 5000 / 1.609344)} mph"
        compose.onNodeWithText("Average moving speed").assertExists()
        val distance = compose.onNodeWithText("Distance").fetchSemanticsNode().boundsInRoot
        val speed = compose.onNodeWithText("Average moving speed").fetchSemanticsNode().boundsInRoot
        val elevation = compose.onNodeWithText("Elevation gain").fetchSemanticsNode().boundsInRoot
        val moving = compose.onNodeWithText("Moving time").fetchSemanticsNode().boundsInRoot
        assertEquals(distance.top, speed.top, 1f)
        assertEquals(elevation.top, moving.top, 1f)
        assertTrue(speed.left > distance.right)
        assertTrue(moving.left > elevation.right)
        assertTrue(elevation.top > distance.bottom)
        compose.onNodeWithText("Measured elevation profile").assertDoesNotExist()
        compose.onNodeWithTag("activity-summary").performScrollToNode(hasTestTag("activity-private-map"))
        compose.onNodeWithTag("activity-private-map").assertIsDisplayed()
        compose.onNodeWithTag("activity-summary").performScrollToNode(hasTestTag("activity-split-1"))
        compose.onNode(
            hasAnyAncestor(hasTestTag("activity-split-1")) and hasText(expectedKmh, substring = true),
        ).assertExists()
        compose.onNodeWithTag("activity-summary").performScrollToNode(hasTestTag("activity-details-toggle"))
        compose.onNodeWithText("Show details").performClick()
        compose.onNodeWithTag("activity-summary").performScrollToNode(hasText("GPS accuracy"))
        compose.onNodeWithText("GPS accuracy").assertIsDisplayed()
        val elapsed = compose.onNodeWithText("Elapsed time").fetchSemanticsNode().boundsInRoot
        val manual = compose.onNodeWithText("Manual pause time").fetchSemanticsNode().boundsInRoot
        val automatic = compose.onNodeWithText("Auto-pause time").fetchSemanticsNode().boundsInRoot
        assertEquals(elapsed.top, manual.top, 1f)
        assertTrue(automatic.top > manual.bottom)
        assertEquals(elapsed.left, automatic.left, 1f)
        assertTrue(elapsed.right < manual.left)
        compose.onNodeWithTag("activity-summary").performScrollToNode(hasText("Speed units: switch to mph"))
        compose.onNodeWithText("Speed units: switch to mph").performScrollTo().performClick()
        waitFor("Speed units: switch to km/h")
        compose.onNodeWithTag("activity-summary").performScrollToNode(hasTestTag("activity-split-1"))
        compose.onNode(
            hasAnyAncestor(hasTestTag("activity-split-1")) and hasText(expectedMph, substring = true),
        ).assertExists()
        val db = JournalDatabase.open(context)
        try {
            assertEquals(401, db.tracking().pointCount(id))
            assertEquals(399 * step, requireNotNull(db.tracking().track(id)).distanceM, 0.001)
            assertTrue(db.training().results().isEmpty())
        } finally {
            db.close()
        }
        val device = UiDevice.getInstance(instrumentation)
        try {
            device.setOrientationLeft()
            compose.waitUntil(10_000) {
                context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            }
            compose.onNodeWithTag("activity-summary").performScrollToNode(hasText("GPS accuracy"))
            val wideElapsed = compose.onNodeWithText("Elapsed time").fetchSemanticsNode().boundsInRoot
            val widePace = compose.onNodeWithText("Average pace").fetchSemanticsNode().boundsInRoot
            assertEquals(wideElapsed.top, widePace.top, 1f)
            assertTrue(widePace.left > wideElapsed.right)
        } finally {
            device.setOrientationNatural()
        }
    }

    @Test
    fun gpsDistanceIsRoundedReadOnlyAndSavedFromRecordedFacts() {
        openSummary()
        compose.onNodeWithTag("activity-summary").performScrollToNode(hasText("Complete workout result"))
        compose.onNodeWithText("Complete workout result").performClick()
        compose.onNodeWithTag("log-form").performScrollToNode(hasTestTag("gps-distance-locked"))
        val expected = dev.trainingplus.core.domain.DistanceFormat.display(399 * step)
        compose.onNodeWithTag("gps-distance-locked").assertTextContains(expected, substring = true)
        compose.onNodeWithText("Distance (m)").assertDoesNotExist()
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[dev.trainingplus.feature.workouts.LibraryViewModel::class.java]
        compose.runOnIdle {
            val draft = requireNotNull(model.state.value.activeDraft)
            model.updateDraft(draft.copy(blocks = listOf(draft.blocks.single().copy(primary = "999999"))))
        }
        compose.waitUntil(5000) { model.state.value.error == "GPS distance is read-only." }
        compose.runOnIdle {
            assertTrue(model.state.value.activeDraft!!.blocks.single().primary != "999999")
        }
        compose.onNodeWithTag("log-form").performScrollToNode(hasText("Save result"))
        compose.onNodeWithText("Save result").performClick()
        val db = JournalDatabase.open(context)
        try {
            compose.waitUntil(10_000) { db.training().results().isNotEmpty() }
            val result = LibraryJson.decodeFromString<dev.trainingplus.core.model.TrainingResult>(db.training().results().single().payload)
            val score = result.blocks.single().score as dev.trainingplus.core.model.PerformedScore.DistanceTime
            assertEquals(kotlin.math.ceil(399 * step), score.metres, 0.0)
            assertEquals(399 * step, requireNotNull(db.tracking().track(id)).distanceM, 0.0)
            assertNotNull(db.tracking().track(id)?.resultId)
        } finally {
            db.close()
        }
    }

    @Test
    fun finishedActivityEditsPreserveFactsAndSnapshotUsesTheSharedPrivateProjection() {
        openSummary()
        compose.onNodeWithText("Edit activity").performClick()
        compose.onNodeWithText("Activity title").performTextReplacement("Edited trail")
        compose.onNodeWithText("Notes").performTextReplacement("Offline trail notes")
        compose.onNodeWithText(
            TrackingRules.activityName(TrackingRules.activities.first { it.id == "live-trail-run" }, false),
        ).performClick()
        compose.onNodeWithText(TrackingRules.activityName(TrackingRules.activities.first { it.id == "live-bike" }, false)).performClick()
        compose.onNodeWithText("Save changes").performClick()
        waitFor("Edited trail")
        val db = JournalDatabase.open(context)
        try {
            val row = requireNotNull(db.tracking().track(id))
            assertEquals("Offline trail notes", row.notes)
            assertEquals("bike", row.sport)
            assertEquals(399 * step, row.distanceM, 0.001)
            assertEquals(1_995_000L, row.movingMs)
            assertEquals(401, db.tracking().pointCount(id))
            assertTrue("Sharing GPS must not fabricate a scored workout", db.training().results().isEmpty())
        } finally {
            db.close()
        }
        val model = androidx.lifecycle.ViewModelProvider(compose.activity)[dev.trainingplus.feature.workouts.LibraryViewModel::class.java]
        val folder = File(requireNotNull(context.getExternalFilesDir(null)), "qa-screenshots")
        check(folder.isDirectory || folder.mkdirs()) { "Cannot create screenshot output: $folder" }
        for (language in listOf("en", "es")) for (theme in listOf("light", "dark")) {
            compose.runOnIdle {
                model.updatePreference("locale", language)
                model.updatePreference("theme", theme)
            }
            compose.waitUntil(10_000) {
                model.state.value.preferences.locale == language && model.state.value.preferences.theme == theme
            }
            compose.onNodeWithTag("activity-summary").performScrollToNode(hasText("Edited trail"))
            compose.waitForIdle()
            instrumentation.waitForIdleSync()
            compose.waitUntil(10_000) {
                instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString() == context.packageName
            }
            File(folder, "gps-summary-$language-$theme.png").outputStream().use {
                check(instrumentation.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
            }
            for ((tag, suffix) in listOf("activity-private-map" to "route", "activity-split-1" to "splits")) {
                compose.onNodeWithTag("activity-summary").performScrollToNode(hasTestTag(tag))
                compose.onNodeWithTag(tag).assertIsDisplayed()
                compose.waitForIdle()
                instrumentation.waitForIdleSync()
                File(folder, "gps-$suffix-$language-$theme.png").outputStream().use {
                    check(instrumentation.uiAutomation.takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it))
                }
            }
        }
        compose.runOnIdle {
            model.updatePreference("locale", "en")
            model.updatePreference("theme", "light")
        }
        compose.waitUntil(10_000) {
            model.state.value.preferences.locale == "en" && model.state.value.preferences.theme == "light"
        }
        val directory = File(context.cacheDir, "share")
        val before = directory.listFiles().orEmpty().map { it.name }.toSet()
        compose.onNodeWithTag("activity-summary").performScrollToNode(hasText("Save map snapshot for sharing"))
        compose.onNodeWithTag("activity-snapshot").performClick()
        compose.waitUntil(20_000) {
            UiDevice.getInstance(instrumentation).currentPackageName != context.packageName &&
                directory.listFiles().orEmpty().any { it.name !in before && it.name.startsWith("private-map-") && it.length() > 0 }
        }
        val file = directory.listFiles().orEmpty().single { it.name !in before && it.name.startsWith("private-map-") }
        val expected = renderPrivateRouteSnapshot(context, id, 1080, 1080)
        val actual = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
        try {
            assertEquals(1080, actual.width)
            assertEquals(1080, actual.height)
            val a = IntArray(1080 * 1080)
            val b = IntArray(a.size)
            actual.getPixels(a, 0, 1080, 0, 0, 1080, 1080)
            expected.getPixels(b, 0, 1080, 0, 0, 1080, 1080)
            assertArrayEquals(b, a)
        } finally {
            actual.recycle()
            expected.recycle()
            UiDevice.getInstance(instrumentation).pressBack()
            assertTrue(file.delete())
        }
    }
}
