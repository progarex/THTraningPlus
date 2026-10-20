package dev.trainingplus

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.trainingplus.domain.Journal
import dev.trainingplus.ui.renderResultCard
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ResultCardTest {
    @Test
    fun nativePngCardsHaveExactDimensions() {
        val session = JSONObject()
            .put("snapshot", Journal.initialData().getJSONArray("workouts").getJSONObject(0))
            .put("status", "finished").put("variant", "rx")
            .put("startedAt", "2026-10-20T10:00:00Z")
            .put("elapsedMilliseconds", 120000L).put("logs", JSONArray())
        for (height in listOf(1080, 1350, 1920)) {
            val bitmap = renderResultCard(session, "kg", height)
            try {
                assertEquals(1080, bitmap.width)
                assertEquals(height, bitmap.height)
            } finally {
                bitmap.recycle()
            }
        }
    }
}
