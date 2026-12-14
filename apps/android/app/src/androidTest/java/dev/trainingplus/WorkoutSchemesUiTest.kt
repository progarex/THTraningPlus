package dev.trainingplus

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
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
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.database.TrainingResultRow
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
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class WorkoutSchemesUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val legacy =
        TrainingResult(
            "existing-result",
            LibraryWorkout(
                "existing-workout",
                "Existing workout",
                "CUSTOM",
                blocks = listOf(WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(Prescription("air_squat", reps = 10)))),
                tags = emptyList(),
            ),
            LocalProfile("Scheme athlete"),
            listOf(BlockResult(PerformedScore.Time(60), Division.RX)),
            "2026-10-20",
            1,
        )

    @get:Rule(order = 0)
    val fresh =
        object : ExternalResource() {
            override fun before() {
                context.deleteDatabase("journal.db")
                val db = JournalDatabase.open(context)
                try {
                    db.training().saveProfile(LocalProfileRow(payload = """{"name":"Scheme athlete"}"""))
                    db.training().insertResult(TrainingResultRow(legacy.id, legacy.savedAt, LibraryJson.encodeToString(legacy)))
                } finally {
                    db.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    private fun begin(name: String) {
        waitFor("More tools")
        // New workout is the first tool inside More tools.
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        compose.onNodeWithText("New workout").performScrollTo().performClick()
        compose.onNodeWithText("Workout name").performScrollTo().performTextInput(name)
    }

    private fun addMovement(name: String) {
        compose.onNodeWithText("Search movements").performScrollTo().performTextInput(name)
        compose.onNode(
            hasText(name, substring = false) and
                SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) and
                hasAnyAncestor(hasTestTag("movement-picker-results")),
        )
            .performScrollTo().performClick()
    }

    @Test
    fun movementSearchResultsRemainReachableWithTheKeyboard() {
        begin("Keyboard-safe builder")
        compose.onNodeWithText("Search movements").performScrollTo().performTextInput("squat")
        compose.onNodeWithTag("movement-picker-search").assertIsFocused()
        compose.onNodeWithTag("movement-picker-results").assertIsDisplayed().performScrollToNode(hasText("Air squat"))
        compose.onNodeWithText("Air squat").performClick()
        compose.onNodeWithTag("movement-picker").assertDoesNotExist()
        compose.onNodeWithTag("builder-row-0").performScrollTo().assertIsDisplayed()
    }
    private fun rowInput(
        index: Int,
        label: String,
        value: String,
    ) {
        compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("builder-row-$index")))
            .performScrollTo().performTextInput(value)
    }

    private fun saveWorkout(): LibraryWorkout {
        compose.onNodeWithText("Save workout").performScrollTo().performClick()
        waitFor("Time (mm:ss)")
        val db = JournalDatabase.open(context)
        return try {
            assertTrue(db.settings().read().orEmpty().contains("\"workoutGuide\":\"seen\""))
            LibraryJson.decodeFromString<LibraryWorkout>(db.tracking().customWorkouts().single().payload)
        } finally {
            db.close()
        }
    }

    private fun saveTimeAndCheck(workout: LibraryWorkout) {
        compose.onNodeWithText("Time (mm:ss)").performScrollTo().performTextInput("432")
        compose.onNodeWithTag("log-form").performScrollToNode(hasText("Save result"))
        compose.onNodeWithText("Save result").performClick()
        compose.waitUntil(20_000) {
            val db = JournalDatabase.open(context)
            try {
                db.training().results().size == 2
            } finally {
                db.close()
            }
        }
        compose.activityRule.scenario.recreate()
        waitFor("04:32")
        assertTrue(compose.onAllNodes(hasTestTag("summary-metrics-grid"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        val db = JournalDatabase.open(context)
        try {
            val records = db.training().results().map { LibraryJson.decodeFromString<TrainingResult>(it.payload) }
            assertEquals(legacy, records.single { it.id == legacy.id })
            val saved = records.single { it.id != legacy.id }
            assertEquals(workout, saved.workout)
            assertEquals(PerformedScore.Time(272), saved.blocks.single().score)
            assertTrue(db.training().drafts().isEmpty())
        } finally {
            db.close()
        }
    }

    private fun scheme(
        raw: String,
        expected: List<Int>,
    ) {
        begin("Scheme $raw")
        compose.onNodeWithTag("builder-rep-scheme").performScrollTo().performTextInput(raw)
        addMovement("Air squat")
        addMovement("Push-up")
        val workout = saveWorkout()
        assertEquals(expected, workout.blocks.single().repScheme)
        assertEquals(listOf("air_squat", "push_up"), workout.blocks.single().items.map { it.movement })
        compose.onNodeWithText("Rep scheme: $raw").performScrollTo().assertExists()
        saveTimeAndCheck(workout)
    }

    @Test
    fun descending21159CreatesPersistsAndLogsWithoutChangingExistingResults() {
        scheme("21-15-9", listOf(21, 15, 9))
    }

    @Test
    fun increasingLadderCreatesPersistsAndLogsWithoutChangingExistingResults() {
        scheme("3-6-9-12", listOf(3, 6, 9, 12))
    }

    @Test
    fun repeatedChipperRowsKeepIndependentQuantitiesWhenReorderedAndRemoved() {
        begin("Repeated chipper")
        addMovement("Air squat")
        rowInput(0, "Prescribed reps", "21")
        addMovement("Push-up")
        rowInput(1, "Prescribed reps", "15")
        addMovement("Air squat")
        rowInput(2, "Prescribed reps", "9")
        addMovement("Air squat")
        rowInput(3, "Prescribed reps", "3")
        compose.onNode(hasText("Move up") and hasAnyAncestor(hasTestTag("builder-row-3")))
            .performScrollTo().performClick()
        compose.onNode(hasText("Remove movement") and hasAnyAncestor(hasTestTag("builder-row-2")))
            .performScrollTo().performClick()
        val workout = saveWorkout()
        assertEquals(listOf("air_squat", "push_up", "air_squat"), workout.blocks.single().items.map { it.movement })
        assertEquals(listOf(21, 15, 9), workout.blocks.single().items.map { it.reps })
        saveTimeAndCheck(workout)
    }
}
