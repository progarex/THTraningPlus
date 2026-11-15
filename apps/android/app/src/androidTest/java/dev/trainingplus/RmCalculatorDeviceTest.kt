package dev.trainingplus

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.feature.workouts.LibraryViewModel
import dev.trainingplus.feature.workouts.clearRmData
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import java.io.File
import dev.trainingplus.feature.workouts.R as WorkoutsR

@RunWith(AndroidJUnit4::class)
class RmCalculatorDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val fresh =
        object : ExternalResource() {
            override fun before() {
                runBlocking { clearRmData(context) }
                context.deleteDatabase("journal.db")
                val db = JournalDatabase.open(context)
                try {
                    db.training().saveProfile(LocalProfileRow(payload = """{"name":"RM test athlete"}"""))
                } finally {
                    db.close()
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

    private fun open() {
        waitFor("home-feed")
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("home-rm"))
        compose.onNodeWithTag("home-rm").performClick()
        waitFor("rm-calculator")
    }

    private fun click(tag: String) {
        compose.onNodeWithTag("rm-calculator").performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun type(tag: String, text: String) {
        compose.onNodeWithTag("rm-calculator").performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo().performTextReplacement(text)
    }

    private fun assertMaximum(text: String) {
        compose.onNodeWithTag("rm-calculator").performScrollToNode(hasTestTag("rm-maximum"))
        compose.onNodeWithTag("rm-maximum").performScrollTo().assertTextEquals(text)
    }

    @Test fun knownMaximumSavesPrivatelyWithoutChangingExportsAndGlobalDeleteErasesIt() {
        waitFor("home-feed")
        lateinit var library: LibraryViewModel
        compose.runOnIdle { library = ViewModelProvider(compose.activity)[LibraryViewModel::class.java] }
        val before = runBlocking { library.exportLocalData() }
        val retiredVideo = File(context.noBackupFilesDir, "video-analysis/retired-test.mp4")
        check(retiredVideo.parentFile!!.mkdirs() || retiredVideo.parentFile!!.isDirectory)
        retiredVideo.writeBytes(byteArrayOf(1, 2, 3))
        open()
        type("rm-load", "100")
        click("rm-calculate")
        assertMaximum("100 kg")
        click("rm-save")
        val history = File(context.noBackupFilesDir, "rm_calculator/estimates.v1")
        compose.waitUntil(10_000) { history.isFile && history.length() > 0 }
        assertEquals(before, runBlocking { library.exportLocalData() })
        compose.activityRule.scenario.recreate()
        waitFor("rm-calculator")
        assertMaximum("100 kg")
        compose.runOnIdle { library = ViewModelProvider(compose.activity)[LibraryViewModel::class.java] }
        assertTrue(retiredVideo.exists())
        runBlocking { library.deleteLocalData() }
        assertFalse(history.exists())
        assertFalse(retiredVideo.parentFile!!.exists())
        val db = JournalDatabase.open(context)
        try {
            assertTrue(db.training().results().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test fun minimalFiveRepSetProducesBothTablesAndRejectsInvalidRepetitions() {
        open()
        click("rm-mode")
        compose.onNodeWithText(context.getString(WorkoutsR.string.rm_simple_set)).performClick()
        type("rm-load", "100")
        type("rm-reps", "5")
        click("rm-calculate")
        assertMaximum("116.7 kg")
        compose.onNodeWithTag("rm-calculator").performScrollToNode(hasTestTag("rm-repetition-10"))
        compose.onNodeWithTag("rm-repetition-10").assertTextEquals("10RM", "87.5 kg")
        compose.onNodeWithTag("rm-repetition-5").assertTextEquals("5RM", "100 kg")
        compose.onNodeWithTag("rm-calculator").performScrollToNode(hasTestTag("rm-percent-50"))
        compose.onNodeWithTag("rm-percent-50").assertTextEquals("50 %", "58.3 kg")
        compose.onNodeWithTag("rm-percent-55").assertTextEquals("55 %", "64.2 kg")
        compose.onNodeWithTag("rm-percent-100").assertTextEquals("100 %", "116.7 kg")
        type("rm-reps", "0")
        click("rm-calculate")
        compose.onNodeWithTag("rm-maximum").assertDoesNotExist()
        compose.onNodeWithTag("rm-calculator").performScrollToNode(hasTestTag("rm-reps"))
        compose.onNodeWithTag("rm-reps").performScrollTo()
        compose.onNodeWithText(context.getString(WorkoutsR.string.rm_error_reps)).assertExists()
    }
}
