package dev.trainingplus.feature.workouts

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

/** Settings › Help & FAQ: explains each offline feature and what can be customised. */
@Composable
internal fun HelpScreen(
    language: AppLanguage,
    onAppGuide: (() -> Unit)? = null,
    onWorkoutGuide: (() -> Unit)? = null,
    back: () -> Unit,
) {
    val content = remember(language) { helpContent(language) }
    var query by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    val features = content.features.filter { it.matches(query) }
    val questions = content.questions.filter { it.matches(query) }
    val toggle: (String) -> Unit = { id -> expanded = if (id in expanded) expanded - id else expanded + id }

    LazyColumn(
        Modifier.fillMaxSize().testTag("help-screen"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.settings_help),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                TextButton(onClick = back, modifier = Modifier.testTag("help-back")) { Text(stringResource(R.string.history_back)) }
            }
        }
        item {
            Text(
                stringResource(R.string.help_offline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onAppGuide != null || onWorkoutGuide != null) {
            item {
                Column {
                    onAppGuide?.let { action ->
                        TextButton(onClick = action, modifier = Modifier.testTag("help-app-guide")) {
                            Text(stringResource(R.string.guide_replay_app))
                        }
                    }
                    onWorkoutGuide?.let { action ->
                        TextButton(onClick = action, modifier = Modifier.testTag("help-workout-guide")) {
                            Text(stringResource(R.string.guide_replay_workout))
                        }
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                query,
                { query = it.take(60) },
                Modifier.fillMaxWidth().testTag("help-search"),
                placeholder = { Text(stringResource(R.string.help_search)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }, modifier = Modifier.testTag("help-search-clear")) {
                            Icon(Icons.Default.Close, stringResource(R.string.help_clear))
                        }
                    }
                },
                singleLine = true,
            )
        }
        if (features.isNotEmpty()) {
            item { HelpSectionTitle(stringResource(R.string.help_features)) }
            items(features, key = { it.id }) { entry ->
                HelpCard(entry, entry.id in expanded || query.isNotBlank()) { toggle(entry.id) }
            }
        }
        if (questions.isNotEmpty()) {
            item { HelpSectionTitle(stringResource(R.string.help_questions)) }
            items(questions, key = { it.id }) { entry ->
                HelpCard(entry, entry.id in expanded || query.isNotBlank()) { toggle(entry.id) }
            }
        }
        if (features.isEmpty() && questions.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.help_empty),
                    Modifier.testTag("help-empty"),
                )
            }
        }
    }
}

@Composable
private fun HelpSectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun HelpCard(
    entry: HelpEntry,
    open: Boolean,
    toggle: () -> Unit,
) {
    val expandedDescription = stringResource(if (open) R.string.help_expanded else R.string.help_collapsed)
    Card(
        Modifier.fillMaxWidth().testTag("help-${entry.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = toggle)
                .semantics {
                    stateDescription = expandedDescription
                }.padding(16.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Icon(
                    Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.rotate(if (open) 45f else 0f),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            if (open) {
                Text(entry.summary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("help-${entry.id}-body"))
                entry.points.forEach { point ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("•", color = MaterialTheme.colorScheme.primary)
                        Text(point, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
