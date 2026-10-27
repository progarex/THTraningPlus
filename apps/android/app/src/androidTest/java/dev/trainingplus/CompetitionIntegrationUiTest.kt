package dev.trainingplus

import android.Manifest
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.BundledLibrary
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.feature.competition.AttemptState
import dev.trainingplus.feature.competition.CompetitionAttemptStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class CompetitionIntegrationUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun <T> database(action: (JournalDatabase) -> T): T {
        val db = JournalDatabase.open(context)
        return try {
            action(db)
        } finally {
            db.close()
        }
    }

    @get:Rule(order = 0)
    val fresh =
        object : ExternalResource() {
            override fun before() {
                context.deleteDatabase("journal.db")
                database { it.training().saveProfile(LocalProfileRow(payload = """{"name":"Host integration"}""")) }
                CompetitionAttemptStore(context).use { runBlocking { it.clearLocalMetadata() } }
                listOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO).forEach { permission ->
                    val command = "pm grant ${context.packageName} $permission"
                    ParcelFileDescriptor.AutoCloseInputStream(
                        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
                    ).use { it.readBytes() }
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForTag(
        tag: String,
        enabled: Boolean = false,
    ) {
        compose.waitUntil(30_000) {
            val matcher = androidx.compose.ui.test.hasTestTag(tag)
            compose.onAllNodes(if (enabled) matcher.and(isEnabled()) else matcher)
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    @Test
    fun freeNamedTakeUsesFullscreenPauseAndConfirmedRestart() {
        waitForTag("home-more")
        compose.onNodeWithTag("home-more").performClick()
        compose.onNodeWithTag("home-competition").performScrollTo().performClick()
        waitForTag("competition-workout-picker")
        compose.onNodeWithTag("competition-picker-query").performTextInput("Saturday throwdown 2026")
        compose.onNodeWithTag("competition-name-continue").performClick()
        waitForTag("competition-workout-name")
        compose.onNodeWithTag("competition-workout-name").performScrollTo()
            .performTextReplacement("Open 26.1 custom")
        compose.onNodeWithTag("competition-category").performScrollTo().performTextInput("Open")
        compose.onNodeWithTag("competition-count-up").performScrollTo().performClick()
        compose.onNodeWithTag("competition-countdown").performScrollTo().performClick()
        compose.onNodeWithTag("competition-info").performScrollTo().performClick()
        compose.onNodeWithTag("competition-info-close").performClick()
        waitForTag("competition-start-recording", true)
        compose.onNodeWithTag("competition-start-recording").performScrollTo().performClick()
        waitForTag("competition-start-workout", true)
        compose.onNodeWithTag("competition-fullscreen-camera").assertIsDisplayed()
        compose.waitUntil(5000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.statusBars()) == false
        }
        compose.onNodeWithTag("competition-workout-name").assertDoesNotExist()
        compose.onNodeWithTag("competition-start-workout").performClick()
        Thread.sleep(1800)
        compose.onNodeWithTag("competition-pause-recording").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(context.getString(dev.trainingplus.feature.competition.R.string.competition_video_paused)))
                .fetchSemanticsNodes().isNotEmpty()
        }
        Thread.sleep(1200)
        compose.onNodeWithTag("competition-pause-recording").performClick()
        Thread.sleep(1800)
        compose.onNodeWithTag("competition-restart-recording").performClick()
        compose.onNodeWithTag("competition-confirm-restart").performClick()
        var partialId = ""
        compose.waitUntil(30_000) {
            CompetitionAttemptStore(context).use { store ->
                store.list().firstOrNull { it.detail == "RESTART" && it.published }?.also { partialId = it.id } != null
            }
        }
        waitForTag("competition-start-workout", true)
        Thread.sleep(1800)
        compose.onNodeWithTag("competition-stop-recording").performClick()
        compose.waitUntil(30_000) {
            CompetitionAttemptStore(context).use { store ->
                store.list().any { it.state == AttemptState.SAVED && it.id != partialId }
            }
        }
        CompetitionAttemptStore(context).use { store ->
            val partial = requireNotNull(store.get(partialId))
            assertEquals("Open 26.1 custom", partial.workout.title)
            assertEquals(1, partial.pauseCount)
            assertEquals(AttemptState.INTERRUPTED, partial.state)
            assertEquals(null, partial.workout.payload)
            val restarted = store.list().first { it.state == AttemptState.SAVED }
            assertEquals(partial.workout, restarted.workout)
            assertEquals(0, restarted.pauseCount)
            assertTrue(!restarted.workoutStarted)
        }
        compose.onNodeWithTag("competition-fullscreen-camera").assertDoesNotExist()
        compose.onNodeWithTag("competition-workout-name").assertExists()
        compose.waitUntil(5000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.statusBars()) == true
        }
    }

    @Test
    fun recordingFromHomeLinksImmutableWorkoutToDurableLoggedResult() {
        waitForTag("home-more")
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        waitForTag("home-competition")
        compose.onNodeWithTag("home-competition").performScrollTo().performClick()
        waitForTag("competition-workout-picker")
        compose.onNodeWithTag("competition-use-saved").performClick()
        val workout =
            database { db ->
                BundledLibrary.read(db).workouts.first {
                    it.blocks.size == 1 && it.blocks.single().effectiveScoreType == dev.trainingplus.core.model.ScoreType.TIME
                }
            }
        compose.onNodeWithTag("competition-picker-query").performTextInput(workout.name)
        compose.onNodeWithTag("competition-workout-picker")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("competition-pick-${workout.id}"))
        compose.onNodeWithTag("competition-pick-${workout.id}").performClick()
        waitForTag("competition-category")
        compose.onNodeWithTag("competition-category").performScrollTo().performTextInput("Masters Scaled")
        compose.onNodeWithTag("competition-countdown").performScrollTo().performClick()
        waitForTag("competition-start-recording", true)
        compose.onNodeWithTag("competition-start-recording").performScrollTo().performClick()
        waitForTag("competition-start-workout", true)
        compose.onNodeWithTag("competition-start-workout").performClick()
        Thread.sleep(2500)
        compose.onNodeWithTag("competition-finish-workout").performClick()
        compose.onNodeWithTag("competition-stop-recording").performClick()
        var attemptId = ""
        compose.waitUntil(30_000) {
            CompetitionAttemptStore(context).use { store ->
                store.list().firstOrNull { it.state == AttemptState.SAVED }?.also { attemptId = it.id } != null
            }
        }
        compose.onNodeWithTag("competition-review-$attemptId").performScrollTo().performClick()
        waitForTag("competition-reviewed", true)
        compose.onNodeWithTag("competition-reviewed").performScrollTo().performClick()
        compose.onNodeWithTag("competition-link-result").performScrollTo().performClick()
        waitForTag("log-competition")
        compose.onNodeWithTag("log-competition").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Time (mm:ss)").performScrollTo().performTextInput("432")
        compose.onNodeWithTag("log-form").performScrollToNode(hasText("Save result"))
        compose.onNodeWithText("Save result").performClick()
        var result: TrainingResult? = null
        compose.waitUntil(20_000) {
            database { db ->
                db.training().results().firstOrNull()?.also { result = LibraryJson.decodeFromString<TrainingResult>(it.payload) } != null
            }
        }
        assertEquals(attemptId, result!!.competitionAttemptId)
        compose.waitUntil(10_000) { CompetitionAttemptStore(context).use { it.get(attemptId)?.resultId == result!!.id } }
        CompetitionAttemptStore(context).use { store ->
            val attempt = store.get(attemptId)!!
            assertNotNull(attempt.workout.payload)
            assertEquals(result!!.workout.id, attempt.workout.id)
            assertEquals("Masters Scaled", attempt.category)
            assertTrue(attempt.published)
        }
    }

    @Test
    fun timerSlidePanelConfiguresTabataAndPersistsItWithTheTake() {
        waitForTag("home-more")
        compose.onNodeWithTag("home-more").performClick()
        compose.onNodeWithTag("home-competition").performScrollTo().performClick()
        waitForTag("competition-workout-picker")
        compose.onNodeWithTag("competition-picker-query").performTextInput("Tabata panel")
        compose.onNodeWithTag("competition-name-continue").performClick()
        waitForTag("competition-category")
        compose.onNodeWithTag("competition-category").performScrollTo().performTextInput("Open")
        compose.onNodeWithTag("competition-timer-config").performScrollTo().performClick()
        waitForTag("competition-timer-sheet")
        compose.onNodeWithTag("competition-clock-mode-TABATA").performScrollTo().performClick()
        compose.onNodeWithTag("competition-clock-total").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("competition-clock-apply").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("competition-timer-sheet"))
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()
        }
        compose.onNodeWithTag("competition-timer-summary").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("competition-countdown").assertDoesNotExist()
        compose.onNodeWithTag("competition-options").performScrollTo().performClick()
        waitForTag("competition-options-sheet")
        compose.onNodeWithTag("competition-options-sheet-close").performClick()
        waitForTag("competition-start-recording", true)
        compose.onNodeWithTag("competition-start-recording").performScrollTo().performClick()
        waitForTag("competition-start-workout", true)
        compose.onNodeWithTag("competition-start-workout").performClick()
        Thread.sleep(1500)
        compose.onNodeWithTag("competition-stop-recording").performClick()
        compose.waitUntil(30_000) {
            CompetitionAttemptStore(context).use { store -> store.list().any { it.state == AttemptState.SAVED } }
        }
        CompetitionAttemptStore(context).use { store ->
            val attempt = store.list().first { it.state == AttemptState.SAVED }
            assertTrue(attempt.clockSetup.orEmpty().startsWith("TABATA|"))
            assertEquals(dev.trainingplus.feature.competition.CompetitionTimerKind.COUNT_DOWN, attempt.timerKind)
        }
    }
}
