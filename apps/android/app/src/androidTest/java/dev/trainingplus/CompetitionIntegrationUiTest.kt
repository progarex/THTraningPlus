package dev.trainingplus

import android.Manifest
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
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
import androidx.test.uiautomator.UiDevice
import dev.trainingplus.core.database.BundledLibrary
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.feature.competition.AttemptState
import dev.trainingplus.feature.competition.CompetitionAttemptStore
import dev.trainingplus.feature.competition.CompetitionVideoOrientation
import dev.trainingplus.feature.competition.CompetitionOverlayOptions
import dev.trainingplus.feature.competition.CompetitionOverlaySize
import dev.trainingplus.feature.competition.CompetitionTimerPosition
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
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
            override fun after() {
                UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).apply {
                    setOrientationNatural()
                    unfreezeRotation()
                }
            }

            override fun before() {
                context.deleteDatabase("journal.db")
                database { it.training().saveProfile(LocalProfileRow(payload = """{"name":"Host integration"}""")) }
                CompetitionAttemptStore(context).use { runBlocking { it.clearLocalMetadata() } }
                dev.trainingplus.feature.competition.CompetitionSettingsStore(context).clear()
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
        val original = CompetitionAttemptStore(context).use { store -> store.list().single { it.state == AttemptState.RECORDING } }
        compose.onNodeWithTag("competition-restart-recording").performClick()
        compose.onNodeWithTag("competition-keep-recording").performClick()
        CompetitionAttemptStore(context).use { assertNotNull(it.get(original.id)) }
        compose.onNodeWithTag("competition-restart-recording").performClick()
        compose.onNodeWithTag("competition-confirm-restart").performClick()
        compose.waitUntil(30_000) {
            CompetitionAttemptStore(context).use { it.get(original.id) == null }
        }
        waitForTag("competition-start-workout", true)
        assertFalse(videoExists(requireNotNull(original.videoUri)))
        Thread.sleep(1800)
        compose.onNodeWithTag("competition-stop-recording").performClick()
        compose.waitUntil(30_000) {
            CompetitionAttemptStore(context).use { store ->
                store.list().any { it.state == AttemptState.SAVED && it.id != original.id }
            }
        }
        CompetitionAttemptStore(context).use { store ->
            assertNull(store.get(original.id))
            val restarted = store.list().single { it.state == AttemptState.SAVED }
            assertEquals(original.workout, restarted.workout)
            assertEquals(original.overlayOptions, restarted.overlayOptions)
            assertEquals(0, restarted.pauseCount)
            assertTrue(!restarted.workoutStarted)
            assertEquals(0L, restarted.elapsedMillis)
            assertTrue(restarted.id != original.id)
        }
        compose.onNodeWithTag("competition-fullscreen-camera").assertDoesNotExist()
        compose.onNodeWithTag("competition-workout-name").assertExists()
        compose.waitUntil(5000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.statusBars()) == true
        }
    }

    private fun videoExists(uri: String): Boolean =
        context.contentResolver.query(Uri.parse(uri), arrayOf(android.provider.MediaStore.Video.Media._ID), null, null, null)?.use {
            it.moveToFirst()
        } ?: false

    @Test
    fun cancelCanKeepAPausedTakeOrDiscardItWithoutDeletingPreviouslySavedVideo() {
        waitForTag("home-more")
        compose.onNodeWithTag("home-more").performClick()
        compose.onNodeWithTag("home-competition").performScrollTo().performClick()
        waitForTag("competition-workout-picker")
        compose.onNodeWithTag("competition-picker-query").performTextInput("Discard regression")
        compose.onNodeWithTag("competition-name-continue").performClick()
        waitForTag("competition-count-up")
        compose.onNodeWithTag("competition-count-up").performScrollTo().performClick()
        waitForTag("competition-start-recording", true)
        compose.onNodeWithTag("competition-start-recording").performScrollTo().performClick()
        waitForTag("competition-start-workout", true)
        Thread.sleep(2200)
        compose.onNodeWithTag("competition-stop-recording").performClick()
        compose.waitUntil(30_000) {
            CompetitionAttemptStore(context).use { it.list().any { row -> row.state == AttemptState.SAVED } }
        }
        val saved = CompetitionAttemptStore(context).use { it.list().single { row -> row.state == AttemptState.SAVED } }
        waitForTag("competition-start-recording", true)
        compose.onNodeWithTag("competition-start-recording").performScrollTo().performClick()
        waitForTag("competition-start-workout", true)
        compose.onNodeWithTag("competition-start-workout").performClick()
        compose.onNodeWithTag("competition-pause-recording").performClick()
        val pending = CompetitionAttemptStore(context).use { it.list().single { row -> row.state == AttemptState.RECORDING } }
        compose.onNodeWithTag("competition-discard-recording").performClick()
        compose.onNodeWithTag("competition-keep-recording").performClick()
        assertTrue(videoExists(requireNotNull(pending.videoUri)))
        androidx.test.espresso.Espresso.pressBack()
        compose.onNodeWithTag("competition-confirm-discard").performClick()
        waitForTag("competition-setup-panel")
        compose.waitUntil(30_000) { CompetitionAttemptStore(context).use { it.get(pending.id) == null } }
        assertFalse(videoExists(requireNotNull(pending.videoUri)))
        assertTrue(videoExists(requireNotNull(saved.videoUri)))
        CompetitionAttemptStore(context).use { assertEquals(saved, it.get(saved.id)) }
        waitForTag("competition-start-recording", true)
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

    private fun openFreeNamedCompetition(name: String) {
        waitForTag("home-more")
        compose.onNodeWithTag("home-more").performClick()
        compose.onNodeWithTag("home-competition").performScrollTo().performClick()
        waitForTag("competition-workout-picker")
        compose.onNodeWithTag("competition-picker-query").performTextInput(name)
        compose.onNodeWithTag("competition-name-continue").performClick()
        waitForTag("competition-workout-name")
    }

    @Test
    fun setupChoicesAreRestoredWhenCompetitionRecordingOpensAgain() {
        openFreeNamedCompetition("First session")
        compose.onNodeWithTag("competition-athlete").performScrollTo().performTextReplacement("Saved athlete")
        compose.onNodeWithTag("competition-category").performScrollTo().performTextInput("Masters")
        compose.onNodeWithTag("competition-timer-config").performScrollTo().performClick()
        waitForTag("competition-timer-sheet")
        compose.onNodeWithTag("competition-clock-mode-TABATA").performScrollTo().performClick()
        compose.onNodeWithTag("competition-clock-rounds").performScrollTo().performTextReplacement("3")
        compose.onNodeWithTag("competition-clock-sound").performScrollTo().performClick()
        compose.onNodeWithTag("competition-clock-apply").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("competition-timer-sheet"))
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()
        }
        compose.onNodeWithTag("competition-options").performScrollTo().performClick()
        waitForTag("competition-options-sheet")
        compose.onNodeWithTag("competition-silent").performScrollTo().performClick()
        compose.onNodeWithTag("competition-position-bottom_right").performScrollTo().performClick()
        compose.onNodeWithTag("competition-size-LARGE").performScrollTo().performClick()
        compose.onNodeWithTag("competition-background").performScrollTo().performClick()
        compose.onNodeWithTag("competition-identity-position-top_right").performScrollTo().performClick()
        compose.onNodeWithTag("competition-identity-size-SMALL").performScrollTo().performClick()
        compose.onNodeWithTag("competition-identity-background").performScrollTo().performClick()
        compose.onNodeWithTag("competition-options-sheet-close").performClick()
        compose.onNodeWithTag("competition-close").performScrollTo().performClick()
        waitForTag("home-feed")

        openFreeNamedCompetition("Second session")
        compose.onNodeWithTag("competition-workout-name").performScrollTo().assertTextContains("Second session")
        compose.onNodeWithTag("competition-athlete").performScrollTo().assertTextContains("Saved athlete")
        compose.onNodeWithTag("competition-category").performScrollTo().assertTextContains("Masters")
        compose.onNodeWithTag("competition-timer-summary").performScrollTo().assertTextContains("Tabata", substring = true)
        compose.onNodeWithTag("competition-options").performScrollTo().performClick()
        waitForTag("competition-options-sheet")
        compose.onNodeWithTag("competition-silent").performScrollTo().assertIsOn()
        compose.onNodeWithTag("competition-position-bottom_right").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("competition-size-LARGE").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("competition-background").performScrollTo().assertIsOff()
        compose.onNodeWithTag("competition-identity-position-top_right").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("competition-identity-size-SMALL").performScrollTo().assertIsSelected()
        compose.onNodeWithTag("competition-identity-background").performScrollTo().assertIsOff()
        compose.onNodeWithTag("competition-options-sheet-close").performClick()
        compose.onNodeWithTag("competition-timer-config").performScrollTo().performClick()
        waitForTag("competition-timer-sheet")
        compose.onNodeWithTag("competition-clock-rounds").performScrollTo().assertTextContains("3")
        compose.onNodeWithTag("competition-clock-sound").performScrollTo().assertIsOff()
        compose.onNodeWithTag("competition-timer-sheet-close").performClick()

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
            val saved = store.list().first { it.state == AttemptState.SAVED }
            assertEquals("Saved athlete", saved.athlete)
            assertEquals("Masters", saved.category)
            assertEquals("Second session", saved.workout.title)
            assertFalse(saved.audio)
            assertTrue(saved.clockSetup.orEmpty().startsWith("TABATA|"))
            assertEquals(CompetitionTimerPosition.BOTTOM_RIGHT, saved.timerPosition)
            assertEquals(
                CompetitionOverlayOptions(
                    timerSize = CompetitionOverlaySize.LARGE,
                    timerBackground = false,
                    identityPosition = CompetitionTimerPosition.TOP_RIGHT,
                    identitySize = CompetitionOverlaySize.SMALL,
                    identityBackground = false,
                ),
                saved.overlayOptions,
            )
        }
    }

    @Test
    fun repeatedAutomaticRotationsKeepPreviewLargeAndCameraUsable() {
        waitForTag("home-more")
        compose.onNodeWithTag("home-more").performClick()
        compose.onNodeWithTag("home-competition").performScrollTo().performClick()
        waitForTag("competition-workout-picker")
        compose.onNodeWithTag("competition-picker-query").performTextInput("Rotation regression")
        compose.onNodeWithTag("competition-name-continue").performClick()
        waitForTag("competition-workout-name")
        compose.onNodeWithTag("competition-count-up").performScrollTo().performClick()
        waitForTag("competition-start-recording", true)
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        try {
            repeat(4) {
                device.setOrientationLeft()
                compose.waitUntil(10_000) {
                    compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                }
                waitForTag("competition-start-recording", true)
                assertLandscapeCamera("competition-preview", "competition-setup-panel")
                device.setOrientationNatural()
                compose.waitUntil(10_000) {
                    compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
                }
                waitForTag("competition-start-recording", true)
            }
            compose.onNodeWithTag("competition-workout-name").performScrollTo().assertTextContains("Rotation regression")
            device.setOrientationLeft()
            compose.waitUntil(10_000) {
                compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            }
            waitForTag("competition-start-recording", true)
            assertLandscapeCamera("competition-preview", "competition-setup-panel")
            captureRecordingClockEvidence("competition-auto-landscape-preview")
            device.setOrientationRight()
            compose.waitUntil(10_000) {
                compose.activity.windowManager.defaultDisplay.rotation == android.view.Surface.ROTATION_270
            }
            waitForTag("competition-start-recording", true)
            assertLandscapeCamera("competition-preview", "competition-setup-panel")
        } finally {
            device.setOrientationNatural()
            device.unfreezeRotation()
        }
    }

    private fun assertLandscapeCamera(previewTag: String, controlsTag: String) {
        val root = compose.onNodeWithTag("competition-layout").fetchSemanticsNode().boundsInRoot
        val preview = compose.onNodeWithTag(previewTag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val controls = compose.onNodeWithTag(controlsTag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Controls must be beside, not over the video", preview.right <= controls.left + 1f)
        val videoHeight = minOf(preview.height, preview.width * 9f / 16f)
        val videoWidth = videoHeight * 16f / 9f
        assertTrue("Landscape video must occupy at least half the usable screen", videoHeight * videoWidth >= root.height * root.width * .50f)
    }

    @Test
    fun horizontalTakeAllowsBlankCategoryAndPersistsIndependentOverlayOptions() {
        waitForTag("home-more")
        val originalOrientation = compose.activity.requestedOrientation
        compose.onNodeWithTag("home-more").performClick()
        compose.onNodeWithTag("home-competition").performScrollTo().performClick()
        waitForTag("competition-workout-picker")
        compose.onNodeWithTag("competition-picker-query").performTextInput("Horizontal take")
        compose.onNodeWithTag("competition-name-continue").performClick()
        waitForTag("competition-workout-name")
        compose.onNodeWithTag("competition-athlete").performScrollTo().performTextReplacement("")
        compose.onNodeWithTag("competition-start-recording").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("competition-athlete").performScrollTo().performTextReplacement("Landscape athlete")
        compose.onNodeWithTag("competition-workout-name").performScrollTo().performTextReplacement(" ")
        compose.onNodeWithTag("competition-start-recording").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag("competition-workout-name").performScrollTo().performTextReplacement("Horizontal take")
        compose.onNodeWithTag("competition-count-up").performScrollTo().performClick()
        waitForTag("competition-start-recording", true)
        compose.onNodeWithTag("competition-orientation-auto").performScrollTo()
        captureRecordingClockEvidence("competition-portrait-setup")
        compose.onNodeWithTag("competition-options").performScrollTo().performClick()
        waitForTag("competition-options-sheet")
        compose.onNodeWithTag("competition-position-top_right").performScrollTo().performClick()
        compose.onNodeWithTag("competition-size-SMALL").performScrollTo().performClick()
        compose.onNodeWithTag("competition-background").performScrollTo().performClick()
        compose.onNodeWithTag("competition-identity-position-bottom_left").performScrollTo().performClick()
        compose.onNodeWithTag("competition-identity-size-LARGE").performScrollTo().performClick()
        compose.onNodeWithTag("competition-identity-background").performScrollTo().performClick()
        compose.onNodeWithTag("competition-position-top_right").performScrollTo()
        captureRecordingClockEvidence("competition-overlay-options")
        compose.onNodeWithTag("competition-options-sheet-close").performClick()
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        device.setOrientationLeft()
        compose.waitUntil(10_000) {
            compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
        waitForTag("competition-workout-name")
        waitForTag("competition-start-recording", true)
        assertLandscapeCamera("competition-preview", "competition-setup-panel")
        captureRecordingClockEvidence("competition-landscape-setup")
        compose.onNodeWithTag("competition-workout-name").performScrollTo().assertTextContains("Horizontal take")
        compose.onNodeWithTag("competition-count-up").performScrollTo().performClick()
        waitForTag("competition-start-recording", true)
        compose.onNodeWithTag("competition-start-recording").performScrollTo().performClick()
        waitForTag("competition-start-workout", true)
        assertLandscapeCamera("competition-fullscreen-camera", "competition-recording-controls")
        Thread.sleep(2500)
        captureRecordingClockEvidence("competition-landscape-recording")
        compose.onNodeWithTag("competition-stop-recording").performClick()
        compose.waitUntil(30_000) {
            CompetitionAttemptStore(context).use { store -> store.list().any { it.state == AttemptState.SAVED } }
        }
        CompetitionAttemptStore(context).use { store ->
            val saved = store.list().first { it.state == AttemptState.SAVED }
            assertEquals("", saved.category)
            assertEquals("Landscape athlete", saved.athlete)
            assertEquals(CompetitionVideoOrientation.LANDSCAPE, saved.videoOrientation)
            assertEquals(CompetitionTimerPosition.TOP_RIGHT, saved.timerPosition)
            val media = MediaMetadataRetriever()
            try {
                media.setDataSource(context, Uri.parse(requireNotNull(saved.videoUri)))
                val frame = requireNotNull(media.getFrameAtTime(1_000_000))
                try {
                    assertTrue("Saved video must display in landscape", frame.width > frame.height)
                } finally {
                    frame.recycle()
                }
                assertEquals("yes", media.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
            } finally {
                media.release()
            }
            assertEquals(
                CompetitionOverlayOptions(
                    timerSize = CompetitionOverlaySize.SMALL,
                    timerBackground = false,
                    identityPosition = CompetitionTimerPosition.BOTTOM_LEFT,
                    identitySize = CompetitionOverlaySize.LARGE,
                    identityBackground = false,
                ),
                saved.overlayOptions,
            )
        }
        compose.onNodeWithText(context.getString(dev.trainingplus.feature.competition.R.string.competition_close), substring = false)
            .performScrollTo().performClick()
        waitForTag("home-feed")
        compose.waitUntil(10_000) { compose.activity.requestedOrientation == originalOrientation }
        device.setOrientationNatural()
        device.unfreezeRotation()
    }
}
