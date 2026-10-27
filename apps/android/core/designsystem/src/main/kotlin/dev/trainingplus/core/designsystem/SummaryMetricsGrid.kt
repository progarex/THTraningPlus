package dev.trainingplus.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** One labelled grid value; [trailing] holds an optional compact action such as an info icon. */
data class SummaryCell(
    val label: String,
    val value: String,
    val valueTag: String? = null,
    val trailing: (@Composable () -> Unit)? = null,
)

@Composable
fun SummaryMetricsGrid(
    metrics: List<Pair<String, String>>,
    modifier: Modifier = Modifier,
    extra: List<SummaryCell> = emptyList(),
) {
    SummaryCellsGrid(metrics.map { (label, value) -> SummaryCell(label, value) } + extra, modifier)
}

@Composable
fun SummaryCellsGrid(
    cells: List<SummaryCell>,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns =
            when {
                maxWidth < 280.dp || fontScale >= 1.6f -> 1
                maxWidth >= 600.dp && cells.size > 4 -> 4
                else -> 2
            }
        Column(Modifier.testTag("summary-metrics-grid"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            cells.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { cell ->
                        Row(
                            Modifier.weight(1f).heightIn(min = 64.dp).testTag("summary-cell"),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    cell.label,
                                    Modifier.heightIn(min = 20.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    cell.value,
                                    cell.valueTag?.let { Modifier.testTag(it) } ?: Modifier,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }
                            cell.trailing?.invoke()
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
