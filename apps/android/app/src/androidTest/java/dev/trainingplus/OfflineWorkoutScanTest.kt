package dev.trainingplus

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.BundledLibrary
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.feature.workouts.WorkoutScanViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import java.io.File

class OfflineWorkoutScanTest {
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
                listOf("draft.json", "draft.json.bak", "draft.json.new", "id.txt", "source.jpg", "capture.jpg").forEach {
                    File(File(context.filesDir, "workout-scan"), it).delete()
                }
                listOf("eng", "spa").forEach {
                    File(File(context.noBackupFilesDir, "ocr-models/tessdata"), "$it.traineddata").delete()
                }
                database { it.training().saveProfile(LocalProfileRow(payload = """{"name":"OCR athlete"}""")) }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun openScanner(): WorkoutScanViewModel {
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasText("More tools")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        compose.waitUntil(30_000) {
            compose.onAllNodes(hasText("Scan workout")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNodeWithTag("home-scan").performScrollTo().performClick()
        val scan = ViewModelProvider(compose.activity)[WorkoutScanViewModel::class.java]
        compose.waitUntil(10_000) { !scan.state.value.busy }
        return scan
    }

    @Test
    fun manualCorrectionSavesNormalWorkoutAndRemovesTemporaryData() {
        openScanner()
        compose.onNodeWithTag("scan-source-text").performScrollTo().performTextInput(
            "Offline Fran\nFor time\n21-15-9\nThrusters 43/30 kg\nPull ups",
        )
        compose.onNodeWithTag("scan-parse").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Offline Fran")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNodeWithTag("scan-mode-full").performScrollTo().performClick()
        compose.onNodeWithTag("scan-confirm").performScrollTo().performClick()
        compose.onNodeWithTag("scan-save").performScrollTo().performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasText("Time (mm:ss)")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        database { db ->
            val workout = LibraryJson.decodeFromString<LibraryWorkout>(db.tracking().customWorkouts().single().payload)
            assertEquals(listOf(21, 15, 9), workout.blocks.single().repScheme)
            assertEquals(listOf("thruster", "pull_up"), workout.blocks.single().items.map { it.movement })
        }
        compose.waitUntil(10_000) { !File(context.filesDir, "workout-scan/draft.json").exists() }
    }

    @Test
    fun bundledOcrReadsGeneratedBoardWithoutDownloadingModel() {
        val scan = openScanner()
        val board = Bitmap.createBitmap(1600, 1100, Bitmap.Config.ARGB_8888)
        Canvas(board).apply {
            drawColor(Color.WHITE)
            val paint =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    textSize = 75f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
            listOf("OFFLINE TEST", "AMRAP 12 min", "10 wall balls", "8 burpees", "200 m run").forEachIndexed { index, text ->
                drawText(text, 80f, 160f + index * 180f, paint)
            }
        }
        scan.captureFile.outputStream().use { assertTrue(board.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        board.recycle()
        compose.runOnIdle { scan.captured() }
        compose.waitUntil(15_000) { !scan.state.value.busy && scan.state.value.image != null }
        val movements = database { BundledLibrary.read(it).movements }
        compose.runOnIdle { scan.recognise(movements) }
        compose.waitUntil(40_000) { !scan.state.value.busy }
        assertEquals(scan.state.value.error, null, scan.state.value.error)
        val draft = scan.state.value.draft
        assertEquals("AMRAP", draft.blocks.single().format)
        assertEquals("720", draft.blocks.single().durationSec)
        assertEquals(listOf("wall_ball", "burpee", "run"), draft.blocks.single().items.map { it.movement })
        assertEquals("200", draft.blocks.single().items.last().quantity)
        assertFalse(scan.captureFile.exists())
    }

    @Test
    fun unresolvedInformationBlocksSaveAndRemainsVisible() {
        val scan = openScanner()
        compose.onNodeWithTag("scan-source-text").performScrollTo().performTextInput("Unclear\nAMRAP 12\n10 mystery lift")
        compose.onNodeWithTag("scan-parse").performScrollTo().performClick()
        compose.waitUntil(10_000) { scan.state.value.review && !scan.state.value.busy }
        compose.onNodeWithTag("scan-mode-full").performScrollTo().performClick()
        compose.onNodeWithTag("scan-confirm").performScrollTo().performClick()
        compose.onNodeWithTag("scan-save").performScrollTo().performClick()
        compose.waitUntil(10_000) { scan.state.value.error != null }
        assertTrue(scan.state.value.error!!.contains("duration"))
        assertEquals("10 mystery lift", scan.state.value.draft.blocks.single().items.single().source)
        database { assertTrue(it.tracking().customWorkouts().isEmpty()) }
    }

    @Test
    fun quickLogKeepsReviewedTextAsDescriptionAndTracksOnlyTheOverallScore() {
        openScanner()
        compose.onNodeWithTag("scan-source-text").performScrollTo().performTextInput(
            "Board Fran\nFor time\n21-15-9\nThrusters 43/30 kg\nPull ups",
        )
        compose.onNodeWithTag("scan-parse").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Board Fran")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNodeWithTag("scan-type-FOR_TIME").performScrollTo().performClick()
        compose.onNodeWithTag("scan-confirm").performScrollTo().performClick()
        compose.onNodeWithTag("scan-save").performScrollTo().performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasText("Time (mm:ss)")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNodeWithTag("log-freeform-description").assertExists()
        database { db ->
            val workout = LibraryJson.decodeFromString<LibraryWorkout>(db.tracking().customWorkouts().single().payload)
            assertTrue(workout.description.orEmpty().contains("Thrusters 43/30 kg"))
            assertTrue(workout.blocks.single().freeform)
        }
    }
}
