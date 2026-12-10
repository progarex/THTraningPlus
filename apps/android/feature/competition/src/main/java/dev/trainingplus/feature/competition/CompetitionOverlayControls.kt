package dev.trainingplus.feature.competition

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun CompetitionOverlayControls(
    title: String,
    tag: String,
    position: CompetitionTimerPosition,
    size: CompetitionOverlaySize,
    background: Boolean,
    onPosition: (CompetitionTimerPosition) -> Unit,
    onSize: (CompetitionOverlaySize) -> Unit,
    onBackground: (Boolean) -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    val positions =
        listOf(
            R.string.competition_position_top_left,
            R.string.competition_position_top_right,
            R.string.competition_position_bottom_left,
            R.string.competition_position_bottom_right,
        )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CompetitionTimerPosition.entries.forEach { choice ->
            FilterChip(
                selected = position == choice,
                onClick = { onPosition(choice) },
                label = { Text(stringResource(positions[choice.ordinal])) },
                modifier = Modifier.testTag("$tag-position-${choice.name.lowercase(Locale.ROOT)}"),
            )
        }
    }
    val sizes = listOf(R.string.competition_size_small, R.string.competition_size_medium, R.string.competition_size_large)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CompetitionOverlaySize.entries.forEach { choice ->
            FilterChip(
                selected = size == choice,
                onClick = { onSize(choice) },
                label = { Text(stringResource(sizes[choice.ordinal])) },
                modifier = Modifier.testTag("$tag-size-${choice.name}"),
            )
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(background, onBackground, modifier = Modifier.testTag("$tag-background"))
        Text(stringResource(R.string.competition_overlay_background))
    }
}
