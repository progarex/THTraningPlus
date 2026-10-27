package dev.trainingplus

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.feature.workouts.LibraryViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class ScoreRoutingUiTest {
    @get:Rule(order = 0)
    val profile =
        object : ExternalResource() {
            override fun before() {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                context.deleteDatabase("journal.db")
                val database = JournalDatabase.open(context)
                try {
                    database.settings().write(AppSettingsRow(payload = """{"locale":"en","unit":"kg","theme":"dark"}"""))
                    database.training().saveProfile(LocalProfileRow(payload = """{"name":"Score tester","bodyweightKg":75.0}"""))
                } finally {
                    database.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun allThirteenTypesRouteToOnlyTheirRequiredScoreFields() {
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasText("Find workout")).fetchSemanticsNodes().isNotEmpty()
        }
        val viewModel = ViewModelProvider(compose.activity)[LibraryViewModel::class.java]
        val expected =
            mapOf(
                ScoreType.TIME to "Time (mm:ss)",
                ScoreType.TIME_OR_REPS to "Time-capped",
                ScoreType.ROUNDS_REPS to "Extra reps",
                ScoreType.ROUNDS to "Rounds",
                ScoreType.REPS to "Total reps",
                ScoreType.LOAD to "Load (kg)",
                ScoreType.LOAD_SETS to "Round / set 1 (kg)",
                ScoreType.DISTANCE to "Distance (m)",
                ScoreType.DISTANCE_TIME to "Distance (m)",
                ScoreType.CALORIES to "Calories",
                ScoreType.EACH_ROUND_REPS to "Round / set 1",
                ScoreType.EACH_ROUND_TIME to "Round / set 1",
                ScoreType.COMPLETION to "Done",
            )
        expected.forEach { (type, field) ->
            compose.runOnIdle {
                viewModel.closeLog()
                val base =
                    viewModel.state.value.workouts.first {
                        it.blocks.size == 1 &&
                            it.blocks.single().effectiveScoreType == if (type == ScoreType.TIME_OR_REPS) ScoreType.TIME else type
                    }
                val workout =
                    if (type == ScoreType.TIME_OR_REPS) {
                        base.copy(id = "test-cap", blocks = listOf(base.blocks.single().copy(timeCapSec = 600)))
                    } else {
                        base
                    }
                viewModel.beginLog(workout)
            }
            compose.onNodeWithText(field).assertExists()
            if (type != ScoreType.ROUNDS_REPS) compose.onNodeWithText("Extra reps").assertDoesNotExist()
            if (type !in setOf(ScoreType.LOAD, ScoreType.LOAD_SETS)) compose.onNodeWithText("Load (kg)").assertDoesNotExist()
        }
    }
}
