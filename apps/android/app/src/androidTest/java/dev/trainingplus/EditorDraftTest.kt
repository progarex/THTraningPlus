package dev.trainingplus

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.trainingplus.domain.Journal
import dev.trainingplus.ui.WorkoutEditor
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorDraftTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun invalidRawInputRestoresAndEditsPreserveCanonicalTiming() {
        val workout = Journal.initialData().getJSONArray("workouts").getJSONObject(0)
        workout.put("source", false).put("inputUnit", "kg")
        val section = workout.getJSONArray("sections").getJSONObject(0)
        val rawKey = "${section.getString("id")}:durationMs"
        workout.put("rawInputs", JSONObject().put(rawKey, "not a number"))
        section.put("durationMs", JSONObject.NULL)
        section.put("canonicalTiming", JSONObject()
            .put("timeCapMs", JSONObject.NULL).put("durationMs", 900000L)
            .put("rounds", 3L).put("restMs", 30000L))
        var saved: JSONObject? = null
        compose.setContent {
            MaterialTheme {
                WorkoutEditor(workout, emptyList(), "kg", { saved = it }, {}, {})
            }
        }
        val field = compose.onNodeWithText("Work / cap (seconds)")
        field.performScrollTo().assertTextContains("not a number")
        field.performTextReplacement("42")
        compose.runOnIdle {
            val draft = requireNotNull(saved)
            assertEquals("42", draft.getJSONObject("rawInputs").getString(rawKey))
            val timing = draft.getJSONArray("sections").getJSONObject(0).getJSONObject("canonicalTiming")
            assertEquals(42000L, timing.getLong("timeCapMs"))
            assertEquals(900000L, timing.getLong("durationMs"))
        }
    }

    @Test
    fun sameFormatPreservesCanonicalTimingAndNewFormatMaterializesIt() {
        val workout = Journal.initialData().getJSONArray("workouts").getJSONObject(0)
        workout.put("source", false).put("inputUnit", "kg")
        val section = workout.getJSONArray("sections").getJSONObject(0)
        val rawKey = "${section.getString("id")}:restMs"
        workout.put("rawInputs", JSONObject().put(rawKey, "45"))
        section.put("durationMs", JSONObject.NULL).put("rounds", JSONObject.NULL).put("restMs", JSONObject.NULL)
        section.put("canonicalTiming", JSONObject()
            .put("timeCapMs", 600000L).put("rounds", 3L).put("restMs", 45000L))
        var saved: JSONObject? = null
        compose.setContent {
            MaterialTheme {
                WorkoutEditor(workout, emptyList(), "kg", { saved = it }, {}, {})
            }
        }
        compose.onNodeWithText("Format: forTime").performScrollTo().performClick()
        compose.onNodeWithText("forTime").performClick()
        compose.runOnIdle {
            val timing = requireNotNull(saved).getJSONArray("sections").getJSONObject(0).getJSONObject("canonicalTiming")
            assertEquals(600000L, timing.getLong("timeCapMs"))
        }
        compose.onNodeWithText("Format: forTime").performScrollTo().performClick()
        compose.onNodeWithText("amrap").performClick()
        compose.onNodeWithText("Work / cap (seconds)").performScrollTo().assertTextContains("600")
        compose.runOnIdle {
            val draft = requireNotNull(saved)
            val changed = draft.getJSONArray("sections").getJSONObject(0)
            assertEquals("amrap", changed.getString("format"))
            assertFalse(changed.has("canonicalTiming"))
            assertEquals(600000L, changed.getLong("durationMs"))
            assertEquals(3L, changed.getLong("rounds"))
            assertEquals(45000L, changed.getLong("restMs"))
            assertEquals("45", draft.getJSONObject("rawInputs").getString(rawKey))
        }
    }
}
