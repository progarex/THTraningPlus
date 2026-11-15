package dev.trainingplus.feature.workouts

import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.domain.BodyEntry
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.domain.TrainingToolsData
import dev.trainingplus.core.model.BlockResult
import dev.trainingplus.core.model.Division
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.PerformedScore
import dev.trainingplus.core.model.TrainingResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class TrainingToolsRepositoryTest {
    @get:Rule val directory = TemporaryFolder()

    @Test fun persistenceUpdatesByDateAndCorruptionNeverResetsTheOriginal() {
        val repo = TrainingToolsRepository(directory.root)
        val date = LocalDate.now().toString()
        repo.update { it.copy(body = listOf(BodyEntry(date, 80.0))) }
        assertEquals(80.0, TrainingToolsRepository(directory.root).read().body.single().weightKg!!, 0.0)
        val file = File(directory.root, "training-tools.json")
        val before = file.readText()
        assertThrows(IllegalArgumentException::class.java) { repo.update { it.copy(body = listOf(BodyEntry(date, Double.NaN))) } }
        assertEquals(before, file.readText())
        file.writeText("{bad")
        assertThrows(Exception::class.java) { repo.read() }
        assertThrows(Exception::class.java) { repo.update { TrainingToolsData() } }
        assertEquals("{bad", file.readText())
        repo.clear()
        assertEquals(TrainingToolsData(), repo.read())
    }

    @Test fun linkedGpsResultCountsOnceAndDraftTracksDoNotCount() {
        val workout = TrackingRules.activities.first()
        val result =
            TrainingResult(
                "result",
                workout,
                LocalProfile("Test"),
                listOf(BlockResult(PerformedScore.DistanceTime(1000.0, 300), Division.RX)),
                "2026-01-01",
                1,
                trackId = "track",
            )
        val track =
            LiveTrackRow("track", "unused", 1767225600000, elapsedMs = 300000, status = "FINISHED", resultId = "result", zoneId = "UTC")
        val rows = goalActivities(listOf(result), listOf(track, track.copy(id = "pending", status = "ACTIVE", resultId = null)))
        assertEquals(1, rows.size)
        assertEquals(300L, rows.single().durationSec)
    }

    @Test
    fun globalDeletionPreventsStaleScreenFromResurrectingData() {
        val stale = TrainingToolsRepository(directory.root)
        stale.read()
        TrainingToolsRepository(directory.root).clear()
        assertThrows(IllegalStateException::class.java) { stale.update { TrainingToolsData() } }
        assertEquals(TrainingToolsData(), stale.read())
        stale.update { it }
    }
}
