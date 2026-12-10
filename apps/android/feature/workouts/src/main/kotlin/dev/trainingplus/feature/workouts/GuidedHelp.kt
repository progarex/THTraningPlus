package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingCard

internal data class GuideStep(val title: Int, val body: Int)

internal val appGuideSteps =
    listOf(
        GuideStep(R.string.guide_profile_title, R.string.guide_profile_body),
        GuideStep(R.string.guide_home_title, R.string.guide_home_body),
        GuideStep(R.string.guide_library_title, R.string.guide_library_body),
        GuideStep(R.string.guide_programs_title, R.string.guide_programs_body),
        GuideStep(R.string.guide_results_title, R.string.guide_results_body),
        GuideStep(R.string.guide_settings_title, R.string.guide_settings_body),
    )

internal val workoutGuideSteps =
    listOf(
        GuideStep(R.string.guide_workout_name_title, R.string.guide_workout_name_body),
        GuideStep(R.string.guide_workout_format_title, R.string.guide_workout_format_body),
        GuideStep(R.string.guide_workout_timing_title, R.string.guide_workout_timing_body),
        GuideStep(R.string.guide_workout_movements_title, R.string.guide_workout_movements_body),
        GuideStep(R.string.guide_workout_save_title, R.string.guide_workout_save_body),
    )

@Composable
internal fun AppGuideDialog(
    onFinish: () -> Unit,
    error: String? = null,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val entry = appGuideSteps[step]
    val scroll = rememberScrollState()
    LaunchedEffect(step) { scroll.scrollTo(0) }
    AlertDialog(
        onDismissRequest = onFinish,
        modifier = Modifier.testTag("app-guide"),
        title = { Text(stringResource(R.string.guide_app_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GuideStepText(entry, step, appGuideSteps.size)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(stringResource(R.string.guide_replay_note), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = { if (step == appGuideSteps.lastIndex) onFinish() else step++ },
                modifier = Modifier.testTag("guide-next"),
            ) { Text(stringResource(if (step == appGuideSteps.lastIndex) R.string.guide_finish else R.string.guide_next)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onFinish, modifier = Modifier.testTag("guide-skip")) {
                    Text(stringResource(R.string.guide_skip))
                }
                if (step > 0) {
                    TextButton(onClick = { step-- }, modifier = Modifier.testTag("guide-previous")) {
                        Text(stringResource(R.string.guide_previous))
                    }
                }
            }
        },
    )
}

@Composable
internal fun WorkoutGuideCard(
    step: Int,
    onStep: (Int) -> Unit,
    onFinish: () -> Unit,
    error: String?,
    modifier: Modifier = Modifier,
) {
    OpenTrainingCard(modifier.fillMaxWidth().testTag("workout-guide")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.guide_workout_title), style = MaterialTheme.typography.labelLarge)
            GuideStepText(workoutGuideSteps[step], step, workoutGuideSteps.size)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Text(stringResource(R.string.guide_workout_edit_note), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onFinish, modifier = Modifier.testTag("guide-skip")) {
                Text(stringResource(R.string.guide_skip))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    onClick = { onStep(step - 1) },
                    enabled = step > 0,
                    modifier = Modifier.testTag("guide-previous"),
                ) { Text(stringResource(R.string.guide_previous)) }
                Button(
                    onClick = { if (step == workoutGuideSteps.lastIndex) onFinish() else onStep(step + 1) },
                    modifier = Modifier.testTag("guide-next"),
                ) { Text(stringResource(if (step == workoutGuideSteps.lastIndex) R.string.guide_finish else R.string.guide_next)) }
            }
        }
    }
}

@Composable
internal fun WorkoutGuideAnchor(
    index: Int,
    current: Int?,
    onStep: (Int) -> Unit,
    onFinish: () -> Unit,
    error: String?,
) {
    if (index != current) return
    val requester = remember { BringIntoViewRequester() }
    WorkoutGuideCard(index, onStep, onFinish, error, Modifier.bringIntoViewRequester(requester))
    LaunchedEffect(index) { requester.bringIntoView() }
}

@Composable
private fun GuideStepText(
    entry: GuideStep,
    step: Int,
    count: Int,
) {
    Text(
        stringResource(R.string.guide_progress, step + 1, count),
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.testTag("guide-progress"),
    )
    Text(
        stringResource(entry.title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() }.testTag("guide-step-title"),
    )
    Text(stringResource(entry.body), modifier = Modifier.testTag("guide-step-body"))
}
