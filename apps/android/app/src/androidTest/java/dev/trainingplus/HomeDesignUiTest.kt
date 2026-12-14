package dev.trainingplus

import android.graphics.Bitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.database.SessionIndex
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.designsystem.HomeDesignColors
import dev.trainingplus.core.designsystem.OpenTrainingPalette
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import dev.trainingplus.feature.workouts.LibraryViewModel
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import java.io.File
import java.time.LocalDate

class HomeDesignUiTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val workout =
        LibraryWorkout(
            "home-design",
            "Morning Chipper",
            "CUSTOM",
            blocks = listOf(WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(Prescription("air_squat", reps = 21)))),
            tags = emptyList(),
        )

    @get:Rule(order = 0)
    val fixture =
        object : ExternalResource() {
            override fun before() {
                context.deleteDatabase("journal.db")
                val db = JournalDatabase.open(context)
                try {
                    db.training().saveProfile(LocalProfileRow(payload = """{"name":"Design Athlete"}"""))
                    listOf(0L, 1L, 8L, 11L).forEachIndexed { index, ago ->
                        val result =
                            TrainingResult(
                                "design-$index",
                                workout,
                                LocalProfile("Design Athlete"),
                                listOf(BlockResult(PerformedScore.Time(300L + index * 20), Division.RX)),
                                LocalDate.now().minusDays(ago).toString(),
                                System.currentTimeMillis() - ago * 86_400_000,
                            )
                        db.training().insertResult(TrainingResultRow(result.id, result.savedAt, LibraryJson.encodeToString(result)))
                    }
                    SessionIndex.rebuild(db)
                } finally {
                    db.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForHome() {
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag("home-feed")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    private fun scroll(tag: String) {
        if (compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag(tag))
        }
        compose.onNodeWithTag(tag).performScrollTo()
    }

    private fun screenshot(name: String) {
        compose.waitForIdle()
        val bitmap = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun lightAndDarkDesignKeepResultsSharingRepeatAndHistoryConnected() {
        waitForHome()
        val model = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
        for (theme in listOf("light", "dark")) {
            compose.runOnIdle { model.updatePreference("theme", theme) }
            compose.waitUntil(10_000) { model.state.value.preferences.theme == theme }
            scroll("home-greeting")
            screenshot("home-$theme")
            scroll("home-metrics-grid")
            val sessions = compose.onNodeWithText("Sessions", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val time = compose.onNodeWithText("Training time", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertEquals(sessions.top, time.top, 1f)
            compose.onNodeWithText("Compared with the previous 7 days").assertExists()
            screenshot("home-$theme-stats")
        }
        scroll("home-last-details")
        compose.onNodeWithTag("home-last-details").performClick()
        compose.onNodeWithText("Session detail").assertExists()
        compose.onNodeWithText("Back").performClick()
        compose.onNodeWithTag("nav-home").performClick()
        waitForHome()
        scroll("home-repeat")
        compose.onNodeWithTag("home-repeat").performClick()
        compose.onNodeWithTag("log-form").assertExists()
    }

    @Test fun paletteSelectionChangesRenderedHomeAndSurvivesRecreation() {
        waitForHome()
        val model = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
        for (theme in listOf("light", "dark")) {
            compose.runOnIdle { model.updatePreference("theme", theme) }
            compose.waitUntil(10_000) { model.state.value.preferences.theme == theme }
            for (palette in OpenTrainingPalette.entries) {
                compose.onNodeWithTag("nav-settings").performClick()
                compose.onNodeWithTag("appearance-palette-${palette.key}").performScrollTo().performClick()
                compose.waitUntil(10_000) { model.state.value.preferences.palette == palette.key }
                compose.onNodeWithTag("nav-home").performClick()
                waitForHome()
                scroll("home-track-live")
                val pixels = compose.onNodeWithTag("home-track-live").captureToImage().toPixelMap()
                val expected =
                    (if (theme == "dark") HomeDesignColors.Dark else HomeDesignColors.Light)
                        .withPalette(palette, theme == "dark")
                assertEquals(expected.ember.toArgb(), pixels[pixels.width / 2, 4].toArgb())
                val logo = compose.onNodeWithContentDescription("OpenTraining+").captureToImage().toPixelMap()
                var inkPixels = 0
                for (y in 0 until logo.height) for (x in 0 until logo.width) {
                    val pixel = logo[x, y]
                    if (theme == "light" && pixel.red < .15f && pixel.green < .15f && pixel.blue < .15f) inkPixels++
                    if (theme == "dark" && pixel.red > .9f && pixel.green > .9f && pixel.blue > .9f) inkPixels++
                }
                assertTrue("Logo must contrast on $theme with $palette", inkPixels > 100)
            }
        }
        compose.activityRule.scenario.recreate()
        waitForHome()
        scroll("home-track-live")
        val pixels = compose.onNodeWithTag("home-track-live").captureToImage().toPixelMap()
        assertEquals(
            HomeDesignColors.Dark.withPalette(OpenTrainingPalette.AMBER, true).ember.toArgb(),
            pixels[pixels.width / 2, 4].toArgb(),
        )
    }

    @Test fun maximumSystemTextStacksTilesAndMetricsWithoutDroppingActions() {
        val device = UiDevice.getInstance(instrumentation)
        val original = device.executeShellCommand("settings get system font_scale").trim().takeIf { it.toFloatOrNull() != null } ?: "1.0"
        try {
            device.executeShellCommand("settings put system font_scale 2.0")
            // Wait for the recreated activity before querying Compose; querying mid-recreation can block idling forever.
            compose.waitUntil(15_000) {
                runCatching { compose.activity.resources.configuration.fontScale >= 2f }.getOrDefault(false)
            }
            compose.waitForIdle()
            waitForHome()
            scroll("home-journal")
            val journal = compose.onNodeWithTag("home-journal").fetchSemanticsNode().boundsInRoot
            scroll("home-find")
            val find = compose.onNodeWithTag("home-find").fetchSemanticsNode().boundsInRoot
            assertEquals(journal.width, find.width, 1f)
            screenshot("home-large-text")
            scroll("home-metrics-grid")
            val sessions = compose.onNodeWithText("Sessions", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val time = compose.onNodeWithText("Training time", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue(time.top > sessions.bottom)
            assertEquals(sessions.left, time.left, 1f)
            screenshot("home-large-text-stats")
            scroll("dashboard-period-90")
            compose.onNodeWithTag("dashboard-period-90").performClick()
            scroll("home-metrics-grid")
            compose.onNodeWithTag("home-metrics-grid").assertExists()
        } finally {
            device.executeShellCommand("settings put system font_scale $original")
        }
    }
}
