package dev.trainingplus

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import dev.trainingplus.feature.workouts.R as WorkoutsR

@RunWith(AndroidJUnit4::class)
class RoutineSuggestionUiTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val fresh = object : ExternalResource() {
        override fun before() {
            context.deleteDatabase("journal.db")
            val db = JournalDatabase.open(context)
            try {
                db.training().saveProfile(LocalProfileRow(payload = """{"name":"Routine test athlete"}"""))
            } finally {
                db.close()
            }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) {
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    private fun click(tag: String) {
        compose.onNodeWithTag("routine-suggestion").performScrollToNode(hasTestTag(tag))
        compose.onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun choose(tag: String) {
        click(tag)
        click("routine-next")
    }

    private fun open() {
        waitFor("home-feed")
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("home-routine-suggestion"))
        compose.onNodeWithTag("home-routine-suggestion").performClick()
        waitFor("routine-suggestion")
    }

    private fun openFirstSuggestion() {
        val matcher = SemanticsMatcher("routine result action") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("routine-open-") == true
        }
        compose.waitUntil(30_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("routine-suggestion").performScrollToNode(matcher)
        compose.onAllNodes(matcher).onFirst().performClick()
        waitFor("routine-save")
    }

    @Test
    fun outdoorBikeRestoresAnswersSavesOnceAndOpensRealLoggingWithoutRecordingAResult() {
        open()
        compose.onNodeWithTag("routine-next").assertIsNotEnabled()
        choose("routine-goal-CARDIO")
        compose.onNodeWithTag("routine-focus-UPPER").assertDoesNotExist()
        choose("routine-place-OUTDOOR")
        compose.onNodeWithTag("routine-equipment-ROWER").assertDoesNotExist()
        choose("routine-equipment-BICYCLE")
        compose.activityRule.scenario.recreate()
        waitFor("routine-duration-30")
        choose("routine-duration-30")
        choose("routine-intensity-MODERATE")
        openFirstSuggestion()
        val database = JournalDatabase.open(context)
        try {
            assertTrue(database.training().results().isEmpty())
            click("routine-save")
            compose.waitUntil(10_000) { database.tracking().customWorkouts().size == 1 }
            compose.onNodeWithTag("routine-save").assertIsNotEnabled()
            compose.activityRule.scenario.recreate()
            waitFor("routine-save")
            compose.onNodeWithTag("routine-save").assertIsNotEnabled()
            assertEquals(1, database.tracking().customWorkouts().size)
            click("routine-log")
            waitFor("log-form")
            assertTrue(database.training().results().isEmpty())
            UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
            waitFor("routine-suggestion")
            assertTrue(database.training().results().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun strengthOutdoorLowerOffersOnlyBodyweightAndChangingPlaceClearsEquipment() {
        open()
        choose("routine-goal-STRENGTH")
        choose("routine-focus-LOWER")
        choose("routine-place-OUTDOOR")
        compose.onNodeWithTag("routine-equipment-GYM_MACHINES").assertDoesNotExist()
        compose.onNodeWithTag("routine-equipment-PULL_UP_BAR").assertDoesNotExist()
        choose("routine-equipment-NONE")
        click("routine-back")
        click("routine-back")
        choose("routine-place-INDOOR")
        compose.onNodeWithTag("routine-next").assertIsNotEnabled()
        choose("routine-equipment-DUMBBELLS")
        choose("routine-duration-20")
        choose("routine-intensity-EASY")
        openFirstSuggestion()
        compose.onNodeWithText(context.getString(WorkoutsR.string.routine_required)).assertExists()
        compose.onNodeWithTag("routine-log").assertIsEnabled()
    }

    @Test
    fun mixedIndoorMachinesAndExpandedLibraryPlansAreAvailable() {
        open()
        val db = JournalDatabase.open(context)
        try {
            assertEquals(36, db.library().workouts().count { it.id.startsWith("rs2-") })
            assertEquals(6, db.programs().programs().count { it.id.startsWith("prog-rs-") })
        } finally {
            db.close()
        }
        choose("routine-goal-MIXED")
        choose("routine-focus-FULL")
        choose("routine-place-INDOOR")
        choose("routine-equipment-GYM_MACHINES")
        choose("routine-duration-30")
        choose("routine-intensity-MODERATE")
        openFirstSuggestion()
        click("routine-back")
        click("routine-restart")
        compose.onNodeWithTag("routine-next").assertIsNotEnabled()
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressBack()
        waitFor("home-feed")
    }
}
