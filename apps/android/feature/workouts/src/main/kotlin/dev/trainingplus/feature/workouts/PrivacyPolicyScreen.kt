package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingCard
import dev.trainingplus.core.model.AppLanguage

/** Settings › Privacy policy: the full policy, readable offline. */
@Composable
internal fun PrivacyPolicyScreen(
    language: AppLanguage,
    back: () -> Unit,
) {
    val sections = remember(language) { privacyPolicy(language) }
    LazyColumn(
        Modifier.fillMaxSize().testTag("privacy-screen"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.settings_privacy),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                TextButton(onClick = back, modifier = Modifier.testTag("privacy-back")) { Text(stringResource(R.string.history_back)) }
            }
        }
        items(sections, key = { it.id }) { section ->
            OpenTrainingCard(Modifier.fillMaxWidth().testTag("privacy-${section.id}")) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(section.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    section.paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}
