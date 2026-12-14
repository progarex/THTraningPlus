package dev.trainingplus

import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.database.SessionIndex
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.domain.QuickJournal
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.JournalBlock
import dev.trainingplus.core.model.JournalBlockType
import dev.trainingplus.core.model.JournalDay
import dev.trainingplus.core.model.JournalSet
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.StrengthSetStatus
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.time.LocalDate

/**
 * Quick Journal acceptance criteria 1-5 (docs/PLAN-QUICK-JOURNAL.md): a real session saves without intermediate
 * screens as one result with three blocks, PR badges need a previous record, duplicated sets stay pending until the
 * save prompt marks them, and re-saving the day updates the same result.
 */
@RunWith(AndroidJUnit4::class)
class QuickJournalUiTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.now().toString()
    private val profileJson = """{"name":"Journal athlete"}"""

    /** A fresh journal with a profile; tests named `previousRecord…` also get yesterday's Back Squat 110 kg x 5. */
    @get:Rule(order = 0)
    val fresh =
        TestRule { base, description ->
            object : Statement() {
                override fun evaluate() {
                    context.deleteDatabase("journal.db")
                    val database = JournalDatabase.open(context)
                    try {
                        database.training().saveProfile(LocalProfileRow(payload = profileJson))
                        if (description.methodName.startsWith("previousRecord")) seedPreviousSquat(database)
                    } finally {
                        database.close()
                    }
                    base.evaluate()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun realSessionSavesThreeBlocksDuplicatesSetsAndAppearsInHistory() {
        openJournal()
        addSetsBlock(0, "Back squat", "back_squat", load = "120", reps = "5")
        addSetsBlock(1, "Push press", "push_press", load = "80", reps = "5")
        // The duplicated sets repeat 120 x 5 and are not confirmed.
        assertField("journal-set-0-1-load", "120")
        assertField("journal-set-0-1-reps", "5")
        assertField("journal-set-0-2-load", "120")
        addForTime(2)
        click("journal-save")
        // Two duplicated sets per strength block are still pending: saving asks first.
        waitFor("journal-pending-mark")
        click("journal-pending-mark")
        val result = waitForResult()
        assertEquals(QuickJournal.resultId(today), result.id)
        assertEquals(today, result.date)
        assertTrue(QuickJournal.isJournal(result.workout))
        assertEquals(3, result.workout.blocks.size)
        assertEquals(3, result.blocks.size)
        listOf("back_squat" to 120.0, "push_press" to 80.0).forEachIndexed { index, (movement, kg) ->
            val block = result.workout.blocks[index]
            assertEquals(WorkoutFormat.STRENGTH, block.format)
            assertEquals(ScoreType.LOAD_SETS, block.scoreType)
            assertTrue(block.recordActualSets)
            assertEquals(listOf(movement), block.items.map { it.movement })
            assertEquals(3, block.rounds)
            val sets = result.blocks[index].performedSets
            assertEquals(3, sets.size)
            assertTrue(sets.all { it.loadKg == kg && it.reps == 5 && it.status == StrengthSetStatus.COMPLETED })
        }
        val wod = result.workout.blocks[2]
        assertEquals(WorkoutFormat.FOR_TIME, wod.format)
        assertEquals(1200, wod.timeCapSec)
        assertEquals(listOf("row_cal", "box_jump", "burpee"), wod.items.map { it.movement })
        assertEquals(100, wod.items[0].calories)
        assertEquals(90, wod.items[1].reps)
        assertEquals(80, wod.items[2].reps)
        // 15:00 under the 20 min cap.
        assertEquals(PerformedScore.Capped(true, seconds = 900), result.blocks[2].score)
        click("journal-close")
        waitFor("home-feed")
        compose.onNodeWithTag("nav-history").performClick()
        waitFor("history-open-journal")
        click("history-open-journal")
        waitFor("journal-screen")
        assertField("journal-set-0-0-load", "120")
    }

    @Test
    fun previousRecordShowsPrForHeavierSet() {
        openJournal()
        addSetsBlock(0, "Back squat", "back_squat", load = "120", reps = "5", duplicate = false)
        waitFor("journal-set-0-0-pr")
    }

    @Test
    fun noPreviousRecordShowsNoPr() {
        openJournal()
        addSetsBlock(0, "Back squat", "back_squat", load = "120", reps = "5", duplicate = false)
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(hasTestTag("journal-set-0-0-pr")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun pendingSetsAreOfferedOnSaveAndResavingUpdatesTheSameResult() {
        openJournal()
        addSetsBlock(0, "Back squat", "back_squat", load = "100", reps = "5")
        click("journal-save")
        waitFor("journal-pending-mark")
        click("journal-pending-mark")
        val first = waitForResult()
        assertEquals(3, first.blocks.single().performedSets.size)
        enter("journal-set-0-0-load", "105")
        click("journal-save")
        compose.waitUntil(TIMEOUT) {
            results().singleOrNull()?.blocks?.singleOrNull()?.performedSets?.firstOrNull()?.loadKg == 105.0
        }
        val all = results()
        assertEquals(1, all.size)
        assertEquals(QuickJournal.resultId(today), all.single().id)
        assertEquals(first.savedAt, all.single().savedAt)
    }

    private fun openJournal() {
        waitFor("home-feed")
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("home-journal"))
        compose.onNodeWithTag("home-journal").performClick()
        waitFor("journal-screen")
    }

    private fun addBlock(type: JournalBlockType) {
        click("journal-add-block")
        waitFor("journal-block-type-${type.name}")
        compose.onNodeWithTag("journal-block-type-${type.name}").performClick()
    }

    private fun pick(
        opener: String,
        query: String,
        key: String,
    ) {
        // Adding a block or a movement row opens the picker by itself; tap the opener only when it did not.
        compose.waitForIdle()
        if (compose.onAllNodes(hasTestTag("movement-picker-query")).fetchSemanticsNodes().isEmpty()) click(opener)
        waitFor("movement-picker-query")
        compose.onNodeWithTag("movement-picker-query").performTextReplacement(query)
        waitFor("movement-picker-option-$key")
        compose.onNodeWithTag("movement-picker-option-$key").performScrollTo().performClick()
        compose.waitUntil(TIMEOUT) { compose.onAllNodes(hasTestTag("movement-picker-query")).fetchSemanticsNodes().isEmpty() }
    }

    private fun addSetsBlock(
        block: Int,
        query: String,
        key: String,
        load: String,
        reps: String,
        duplicate: Boolean = true,
    ) {
        addBlock(JournalBlockType.SETS)
        pick("journal-block-$block-movement", query, key)
        enter("journal-set-$block-0-load", load)
        enter("journal-set-$block-0-reps", reps)
        click("journal-set-$block-0-done")
        if (duplicate) {
            click("journal-add-set-$block")
            click("journal-add-set-$block")
            waitFor("journal-set-$block-2-load")
        }
    }

    private fun addForTime(block: Int) {
        addBlock(JournalBlockType.WORKOUT)
        listOf(Triple("Row (calories)", "row_cal", "100"), Triple("Box jump", "box_jump", "90"), Triple("Burpee", "burpee", "80"))
            .forEachIndexed { row, (query, key, amount) ->
                if (row > 0) click("journal-add-row-$block")
                pick("journal-row-$block-$row-movement", query, key)
                enter("journal-row-$block-$row-amount", amount)
            }
        click("journal-format-$block-FOR_TIME")
        enter("journal-timecap-$block", "20")
        enter("journal-result-$block", "1500")
    }

    private fun seedPreviousSquat(database: JournalDatabase) {
        val yesterday = LocalDate.now().minusDays(1).toString()
        val squat = CatalogMovement("back_squat", "Back squat", "Sentadilla trasera", Measure.REPS, "WEIGHTLIFTING")
        val day =
            JournalDay(
                yesterday,
                blocks = listOf(JournalBlock("block-1", JournalBlockType.SETS, movement = "back_squat", sets = listOf(JournalSet("110", "5", true)))),
            )
        val build =
            QuickJournal.build(
                day,
                LibraryJson.decodeFromString<LocalProfile>(profileJson),
                mapOf(squat.key to squat),
                "Quick Journal · $yesterday",
                System.currentTimeMillis() - 86_400_000,
                markPendingDone = false,
            )
        val result = requireNotNull(build.result) { "Seed journal did not build: ${build.errors} ${build.dayError}" }
        assertEquals(listOf(110.0), result.blocks.single().performedSets.map { it.loadKg })
        database.runInTransaction {
            database.training().insertResult(TrainingResultRow(result.id, result.savedAt, LibraryJson.encodeToString(result)))
            SessionIndex.rebuild(database)
        }
    }

    private fun results(): List<TrainingResult> {
        val database = JournalDatabase.open(context)
        return try {
            database.training().results().map { LibraryJson.decodeFromString<TrainingResult>(it.payload) }
        } finally {
            database.close()
        }
    }

    private fun waitForResult(): TrainingResult {
        compose.waitUntil(TIMEOUT) { results().any { it.id == QuickJournal.resultId(today) } }
        return results().single { it.id == QuickJournal.resultId(today) }
    }

    private fun waitFor(tag: String) =
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }

    /** Brings a lazily composed node of the journal into view. */
    private fun reveal(tag: String) {
        // A lazy item can be composed yet off screen (prefetch); scroll unless it is actually displayed.
        val nodes = compose.onAllNodes(hasTestTag(tag))
        val shown = nodes.fetchSemanticsNodes().isNotEmpty() && runCatching { nodes.onFirst().isDisplayed() }.getOrDefault(false)
        if (!shown) {
            // The journal is a lazy list inside the tagged screen; scroll the list itself.
            runCatching {
                compose.onAllNodes(hasScrollToNodeAction() and hasAnyAncestor(hasTestTag("journal-screen")))
                    .onFirst()
                    .performScrollToNode(hasTestTag(tag))
            }
        }
        waitFor(tag)
        runCatching { compose.onNodeWithTag(tag).performScrollTo() }
    }

    private fun click(tag: String) {
        hideKeyboard()
        reveal(tag)
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun enter(
        tag: String,
        value: String,
    ) {
        reveal(tag)
        compose.onNodeWithTag(tag).performClick().performTextReplacement(value)
        compose.waitForIdle()
    }

    private fun assertField(
        tag: String,
        value: String,
    ) {
        reveal(tag)
        val text =
            compose.onNodeWithTag(tag).fetchSemanticsNode().config.let { config ->
                config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.EditableText) { null }?.text
            }
        assertEquals(tag, value, text)
    }

    /** An open keyboard can cover the next button and swallow the click. */
    private fun hideKeyboard() {
        compose.runOnUiThread {
            val window = compose.activity.window
            androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                .hide(androidx.core.view.WindowInsetsCompat.Type.ime())
        }
        compose.waitForIdle()
    }

    private companion object {
        const val TIMEOUT = 20_000L
    }
}
