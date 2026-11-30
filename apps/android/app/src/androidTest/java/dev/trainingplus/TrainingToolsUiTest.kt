package dev.trainingplus

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.domain.LongTermKind
import dev.trainingplus.core.domain.StrengthSets
import dev.trainingplus.core.domain.TrainingToolsData
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.TrainingResult
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TrainingToolsUiTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val device get() = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val toolsFile get() = File(context.noBackupFilesDir, "training-tools.json")

    @get:Rule(order = 0) val fresh = object : ExternalResource() {
        override fun before() {
            context.deleteDatabase("journal.db")
            toolsFile.delete()
            val database = JournalDatabase.open(context)
            try {
                database.training().saveProfile(LocalProfileRow(payload = """{"name":"Tools athlete"}"""))
            } finally {
                database.close()
            }
        }
        override fun after() { toolsFile.delete() }
    }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) = compose.waitUntil(30_000) {
        compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    }
    private fun open(tile: String, screen: String) {
        waitFor("home-feed")
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        click("home-feed", tile)
        waitFor(screen)
    }
    private fun click(container: String, tag: String) {
        compose.onNodeWithTag(container).performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo().performClick()
    }
    private fun enter(container: String, tag: String, value: String) {
        compose.onNodeWithTag(container).performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo().performClick().performTextReplacement(value)
        compose.waitForIdle()
        device.pressBack()
        compose.onNodeWithTag(tag).assertTextContains(value)
    }
    private fun tools(): TrainingToolsData = LibraryJson.decodeFromString(toolsFile.readText())

    @Test fun goalsBodyAndInventoryPersistAndInventorySkipsRepeatedQuestions() {
        open("home-weekly-goals", "goals-tool")
        enter("goals-tool", "goal-days", "3")
        enter("goals-tool", "goal-minutes", "45")
        compose.onNodeWithTag("goals-tool").performScrollToNode(hasTestTag("goal-total"))
        compose.onNodeWithTag("goal-total").assertTextContains("135", substring = true)
        click("goals-tool", "goal-save")
        compose.waitUntil(10_000) {
            toolsFile.exists() && tools().goals.singleOrNull()?.let { it.days == 3 && it.minutesPerDay == 45 } == true
        }
        click("goals-tool", "lt-kind-distance")
        enter("goals-tool", "lt-target", "20")
        click("goals-tool", "lt-add")
        compose.waitUntil(10_000) {
            tools().longTerm.singleOrNull()?.let { it.kind == LongTermKind.DISTANCE && it.target == 20_000.0 } == true
        }
        compose.onNodeWithTag("goal-week-0").assertDoesNotExist()
        click("goals-tool", "goal-weeks-toggle")
        compose.onNodeWithTag("goals-tool").performScrollToNode(hasTestTag("goal-week-0"))
        compose.onNodeWithTag("goal-week-0").assertExists()
        device.pressBack()
        waitFor("home-feed")
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("home-weekly-goal"))
        compose.onNodeWithTag("home-weekly-goal").assertExists()
        open("home-body-measurements", "body-tool")
        enter("body-tool", "body-weight", "80")
        enter("body-tool", "body-waist", "85")
        click("body-tool", "body-save")
        compose.waitUntil(10_000) { tools().body.singleOrNull()?.weightKg == 80.0 }
        compose.activityRule.scenario.recreate()
        waitFor("body-tool")
        assertEquals(85.0, tools().body.single().waistCm!!, 0.0)
        device.pressBack()
        open("home-material-profiles", "material-tool")
        click("material-tool", "material-new")
        enter("material-tool", "material-name", "Home")
        click("material-tool", "material-save")
        try {
            compose.waitUntil(10_000) { tools().profiles.singleOrNull()?.name == "Home" }
        } catch (failure: ComposeTimeoutException) {
            throw AssertionError(compose.onRoot().printToString(), failure)
        }
        compose.onNodeWithText("Back to profiles").performScrollTo().performClick()
        click("material-tool", "material-suggest")
        waitFor("routine-goal-CARDIO")
        click("routine-suggestion", "routine-goal-CARDIO")
        click("routine-suggestion", "routine-next")
        waitFor("routine-duration-20")
        compose.onNodeWithTag("routine-place-INDOOR").assertDoesNotExist()
        compose.onNodeWithTag("routine-equipment-NONE").assertDoesNotExist()
        click("routine-suggestion", "routine-duration-20")
        click("routine-suggestion", "routine-next")
        click("routine-suggestion", "routine-intensity-EASY")
        click("routine-suggestion", "routine-next")
        compose.waitUntil(20_000) {
            compose.onAllNodes(SemanticsMatcher("routine result") {
                it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("routine-open-") == true
            }).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(3, tools().goals.single().days)
        val database = JournalDatabase.open(context)
        try {
            assertTrue(database.training().results().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test fun strengthRecordsActualRepsSkipsAndSurvivesRecreation() {
        open("home-strength-sets", "strength-tool")
        enter("strength-tool", "strength-search", "Back squat")
        click("strength-tool", "strength-add-back_squat")
        compose.onNodeWithTag("strength-history-empty-back_squat").performScrollTo().assertExists()
        click("strength-tool", "strength-start")
        waitFor("log-form")
        enter("log-form", "set-0-load", "60")
        enter("log-form", "set-0-reps", "8")
        click("log-form", "set-0-optional")
        enter("log-form", "set-0-rir", "2")
        enter("log-form", "set-0-notes", "Paused, controlled reps")
        click("log-form", "set-0-complete")
        compose.activityRule.scenario.recreate()
        waitFor("log-form")
        enter("log-form", "set-1-load", "60")
        enter("log-form", "set-1-reps", "6")
        click("log-form", "set-1-complete")
        click("log-form", "set-2-skip")
        click("log-form", "set-rest-start")
        compose.onNodeWithTag("log-form").performScrollToNode(hasText("Save result"))
        compose.onNodeWithText("Save result").performScrollTo().performClick()
        val db = JournalDatabase.open(context)
        try {
            compose.waitUntil(15_000) { db.training().results().isNotEmpty() }
            val result = LibraryJson.decodeFromString<TrainingResult>(db.training().results().single().payload)
            assertEquals(840.0, StrengthSets.volumeKg(result.blocks.single().performedSets), 0.0)
            assertEquals(listOf(8, 6, null), result.blocks.single().performedSets.map { it.reps })
            assertEquals(2, result.blocks.single().performedSets.first().rir)
            assertEquals("Paused, controlled reps", result.blocks.single().performedSets.first().notes)
        } finally {
            db.close()
        }
        compose.onNodeWithText("Paused, controlled reps", substring = true).performScrollTo().assertExists()
        compose.onNodeWithTag("strength-progress-metrics", useUnmergedTree = true).performScrollTo().assertExists()
        compose.onNodeWithTag("strength-movement-history-toggle", useUnmergedTree = true).performScrollTo().performClick()
        compose.onNodeWithTag("strength-history-chart-back_squat", useUnmergedTree = true).performScrollTo().assertExists()
        compose.onNodeWithText("Log again").performScrollTo().performClick()
        waitFor("log-form")
        compose.onNodeWithTag("last-time-label").performScrollTo().assertExists()
        enter("log-form", "set-0-load", "65")
        enter("log-form", "set-0-reps", "8")
        compose.onNodeWithTag("set-0-delta").performScrollTo().assertExists()
        click("log-form", "set-0-complete")
        compose.onNodeWithTag("set-0-pr").performScrollTo().assertExists()
    }
}
