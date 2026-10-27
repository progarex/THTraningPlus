package dev.trainingplus.feature.share

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LogDraftRow
import dev.trainingplus.core.database.TrainingResultRow
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.ClubProvenance
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.LogDraft
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.TrainingResult
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ClubBrandRendererTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Suppress("DEPRECATION")
    private fun webp(size: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        return try {
            bitmap.eraseColor(Color.RED)
            java.io.ByteArrayOutputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.WEBP, 100, it))
                it.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun validatedPrivateSnapshotRendersInPreviewPngAndVideoOverlayWithoutNetwork() {
        val snapshot = ClubLogoImages.snapshot(webp(48), "image/webp")
        val decoded = ClubLogoImages.decode(snapshot)
        assertEquals(48, decoded.width)
        decoded.recycle()
        val provenance =
            ClubProvenance(
                "c1c40526-b908-4f09-ac5e-682df787c812", "Original Club",
                "c1c40526-b908-4f09-ac5e-682df787c813", "2026-10-23", "club-v1", "wod-v1", "fran",
                "/clubs/c1c40526-b908-4f09-ac5e-682df787c812/logo", snapshot,
            )
        val data = ShareCardData("Fran", "2026-10-23", "4:25", clubProvenance = provenance)
        listOf(false, true).forEach { preview ->
            listOf(false, true).forEach { videoOverlay ->
                val bitmap =
                    ShareCardRenderer.render(
                        context,
                        data,
                        Background(),
                        AspectRatio.SQUARE,
                        ShareLayout.SCORE_HERO,
                        preview = preview,
                        videoOverlay = videoOverlay,
                    )
                try {
                    val scale = bitmap.width / 1080f
                    val pixel = bitmap.getPixel((540 * scale).toInt(), (960 * scale).toInt())
                    assertTrue(Color.red(pixel) > 220 && Color.green(pixel) < 40)
                    val output = java.io.ByteArrayOutputStream()
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                    assertTrue(output.size() > 100)
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    @Test fun absentLogoUsesInitialsAndLocalResultsHaveNoClubArtwork() {
        val data = ShareCardData("Local Fran", "2026-10-23", "4:25")
        val local = ShareCardRenderer.render(context, data, Background(BackgroundKind.INK), AspectRatio.SQUARE, ShareLayout.SCORE_HERO)
        try {
            assertEquals(CardContrast.INK, local.getPixel(540, 960))
        } finally {
            local.recycle()
        }
        assertTrue(runCatching { ClubLogoImages.snapshot(webp(1025), "image/webp") }.isFailure)
        assertTrue(runCatching { ClubLogoImages.snapshot(webp(48), "image/png") }.isFailure)
    }

    @Test fun privateLogoAndProvenanceSurviveJournalReopenThenDeleteWithOwningDraftOrResult() {
        val name = "club-lifecycle-${java.util.UUID.randomUUID()}.db"
        val snapshot = ClubLogoImages.snapshot(webp(48), "image/webp")
        val provenance =
            ClubProvenance(
                "c1c40526-b908-4f09-ac5e-682df787c812", "Original Club",
                "c1c40526-b908-4f09-ac5e-682df787c813", "2026-10-23", "club-v1", "wod-v1", "fran",
                "/clubs/c1c40526-b908-4f09-ac5e-682df787c812/logo", snapshot,
            )
        val workout =
            LibraryWorkout(
                "local",
                "Local Workout",
                "CUSTOM",
                blocks =
                    listOf(
                        WorkoutBlock(WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(Prescription("run", distanceM = 1000.0))),
                    ),
                tags = emptyList(),
            )
        val draft = LogDraft(workout.copy(id = "club-wod", clubProvenance = provenance), date = "2026-10-23")
        val local =
            TrainingResult(
                "local-result",
                workout,
                LocalProfile("Athlete"),
                listOf(BlockResult(PerformedScore.Time(300), Division.RX)),
                "2026-10-23",
                1L,
            )
        var db: JournalDatabase? = null
        try {
            db = JournalDatabase.open(context, name)
            db.training().insertResult(TrainingResultRow(local.id, local.savedAt, LibraryJson.encodeToString(local)))
            db.training().saveDraft(LogDraftRow(draft.workout.id, LibraryJson.encodeToString(draft)))
            db.close()
            db = JournalDatabase.open(context, name)
            val restored = LibraryJson.decodeFromString<LogDraft>(db.training().drafts().single().payload)
            assertEquals(draft, restored)
            val result = local.copy(id = "club-result", workout = restored.workout, clubProvenance = restored.clubProvenance)
            db.training().complete(TrainingResultRow(result.id, result.savedAt, LibraryJson.encodeToString(result)), restored.workout.id)
            assertTrue(db.training().drafts().isEmpty())
            db.close()
            db = JournalDatabase.open(context, name)
            val retained = LibraryJson.decodeFromString<TrainingResult>(db.training().results().first { it.id == result.id }.payload)
            assertEquals(snapshot, retained.clubProvenance?.logoSnapshot)
            ClubLogoImages.decode(requireNotNull(retained.clubProvenance?.logoSnapshot)).recycle()
            db.training().deleteResult(result.id)
            assertEquals(local.id, db.training().results().single().id)
            assertTrue(!db.training().results().single().payload.contains(snapshot.base64))
            db.clearAllTables()
            assertTrue(db.training().results().isEmpty())
        } finally {
            db?.close()
            context.deleteDatabase(name)
        }
    }
}
