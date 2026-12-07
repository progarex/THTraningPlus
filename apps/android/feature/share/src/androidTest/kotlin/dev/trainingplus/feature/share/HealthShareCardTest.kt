package dev.trainingplus.feature.share

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.HealthConnectSource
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID

class HealthShareCardTest {
    @get:Rule
    val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun fixture(running: Boolean = true): TrainingResult {
        val workout =
            LibraryWorkout(
                id = "health-image-fixture",
                name = if (running) "Free run" else "Yoga",
                category = "CUSTOM",
                blocks =
                    listOf(
                        WorkoutBlock(
                            WorkoutFormat.FOR_TIME,
                            if (running) ScoreType.DISTANCE_TIME else ScoreType.TIME,
                            listOf(Prescription("Activity")),
                        ),
                    ),
                tags = listOf(HealthConnectSource.WORKOUT_TAG),
            )
        return TrainingResult(
            id = "health-image-${UUID.randomUUID()}",
            workout = workout,
            profile = LocalProfile("private-profile"),
            blocks =
                listOf(
                    BlockResult(if (running) PerformedScore.DistanceTime(12000.0, 3600) else PerformedScore.Time(1800), Division.RX),
                ),
            date = "2026-10-28",
            savedAt = 1L,
            performedDurationSec = if (running) 3600 else 1800,
            notes = "private-notes",
            healthConnect =
                HealthConnectSource(
                    "private-record-id",
                    "private.package",
                    "Garmin",
                    0,
                    averageHeartRate = 145,
                    maximumHeartRate = 175,
                    activeKilocalories = 600.0,
                    steps = 12000,
                ),
        )
    }

    @Test
    fun runningSummaryUsesMeasuredFactsAndOmitsPrivateMetadataAndInventedScores() {
        val card = healthShareCard(context, fixture(), false, false)
        assertEquals("12.00 km", card.score)
        assertEquals("Source: Garmin", card.healthSource)
        assertEquals(listOf("12.00 km", "01:00:00", "05:00 /km", "145 bpm", "175 bpm", "600 kcal", "12,000"), card.stats.map { it.value })
        assertTrue(card.healthSource != null)
        assertTrue(card.route.isEmpty())
        assertTrue(card.splits.isEmpty())
        assertFalse(card.gps)
        assertFalse(card.personalRecord)
        assertFalse(card.toString().contains("private-"))
        assertFalse(card.rows.any { it.value == "Rx" })
    }

    @Test
    fun otherActivitiesKeepAvailableReadingsButNeverInventMissingValues() {
        val result = fixture(false)
        val card = healthShareCard(context, result, false, false)
        assertEquals("Yoga", card.title)
        assertEquals("30:00", card.score)
        assertEquals(listOf("30:00", "145 bpm", "175 bpm", "600 kcal", "12,000"), card.stats.map { it.value })
        val missing =
            healthShareCard(
                context,
                result.copy(
                    healthConnect =
                        result.healthConnect?.copy(
                            averageHeartRate = null,
                            maximumHeartRate = null,
                            activeKilocalories = 0.0,
                            steps = 0,
                        ),
                ),
                false,
                false,
            )
        assertEquals(listOf("30:00", "0 kcal", "0"), missing.stats.map { it.value })
        val legacy = healthShareCard(context, result.copy(healthConnect = null), false, false)
        assertEquals("Source: Health Connect", legacy.healthSource)
        assertEquals(listOf("30:00"), legacy.stats.map { it.value })
    }

    @Test
    fun sourceAndReadingsAreLocalizedInAllFourAppLanguages() {
        mapOf("en" to "Source: Garmin", "es" to "Origen: Garmin", "ca" to "Origen: Garmin", "it" to "Fonte: Garmin").forEach {
                (tag, source) ->
            val localized =
                context.createConfigurationContext(
                    Configuration(context.resources.configuration).apply {
                        setLocale(Locale.forLanguageTag(tag))
                    },
                )
            val card = healthShareCard(localized, fixture(), false, tag == "es")
            assertEquals(source, card.healthSource)
            assertEquals(7, card.stats.size)
            if (tag != "en") assertFalse(card.stats.any { it.label == "Average heart rate" })
        }
    }

    @Test
    fun everyImageLayoutAndRatioRendersAndEncodesPngAndVideoOverlays() {
        val card = healthShareCard(context, fixture(), false, false)
        applicableLayouts(card).forEach { layout ->
            AspectRatio.entries.forEach { ratio ->
                val bitmap = ShareCardRenderer.render(context, card, Background(), ratio, layout)
                try {
                    assertEquals(ratio.width, bitmap.width)
                    assertEquals(ratio.height, bitmap.height)
                    val png = ByteArrayOutputStream()
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, png))
                    assertTrue(png.size() > 100)
                } finally {
                    bitmap.recycle()
                }
            }
        }
        val overlay =
            ShareCardRenderer.render(
                context,
                card,
                Background(BackgroundKind.VIDEO),
                AspectRatio.SQUARE,
                ShareLayout.SCORE_HERO,
                videoOverlay = true,
            )
        assertTrue(overlay.hasAlpha())
        overlay.recycle()
    }

    @Test
    fun importedCardsRetainVideoOptionsAndCanAlsoExportImages() {
        val result = fixture()
        val database = JournalDatabase.open(context)
        val previous = ShareStore(context).use { it.choices(false) }
        try {
            database.training().insertResult(TrainingResultRow(result.id, result.savedAt, LibraryJson.encodeToString(result)))
            ShareStore(context).use { it.saveChoices(false, previous.copy(background = BackgroundKind.VIDEO)) }
            val loaded = loadStudio(context, StudioSource(sessionId = result.id, workoutName = result.workout.name), false, false)
            assertEquals("Source: Garmin", loaded.card.healthSource)
            assertEquals(BackgroundKind.VIDEO, loaded.choices.background)
            compose.setContent { MaterialTheme { ShareResultAction(result.id, result.workout.name) } }
            compose.onNodeWithTag("share-action-${result.id}").performClick()
            compose.waitUntil(30_000) { compose.onAllNodesWithTag("studio-health-notice").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("studio-configure").performClick()
            compose.onNodeWithTag("studio-background-options").performScrollTo()
            compose.onNodeWithText("Video").assertIsDisplayed()
            compose.onNodeWithText("Designed").performClick()
            compose.onNodeWithTag("studio-configure-done").performScrollTo().performClick()
            compose.onNodeWithTag("share-export").performScrollTo().performClick()
            compose.waitUntil(60_000) {
                val status = StudioExportService.status.value
                status.sourceKey == result.id && !status.running
            }
            val status = StudioExportService.status.value
            assertFalse("Image export failed: $status", status.failed)
            val file = requireNotNull(status.file)
            assertEquals("png", file.extension)
            val bitmap = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
            bitmap.recycle()
            assertEquals(
                result.id,
                LibraryJson.decodeFromString<TrainingResult>(
                    database.training().results().single { it.id == result.id }.payload,
                ).id,
            )
        } finally {
            StudioExportService.status.value.takeIf { it.sourceKey == result.id }?.file?.delete()
            ShareStore(context).use { it.saveChoices(false, previous) }
            database.training().deleteResult(result.id)
            database.close()
        }
    }
}
