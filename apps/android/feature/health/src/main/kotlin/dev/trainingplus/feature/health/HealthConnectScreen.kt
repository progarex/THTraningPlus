package dev.trainingplus.feature.health

import android.content.res.Configuration
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.database.HealthActivityRow
import dev.trainingplus.core.model.HealthConnectSource
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class HealthManualResult(val id: String, val name: String, val savedAtMillis: Long)

@Composable
fun HealthConnectHeaderAction(
    state: HealthConnectState,
    localeTag: String,
    onRefresh: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    HealthLocale(localeTag) {
        val action =
            stringResource(
                when {
                    state.refreshing -> R.string.health_refreshing
                    state.error != null -> R.string.health_error_refresh
                    state.connected -> R.string.health_refresh
                    else -> R.string.health_connect
                },
            )
        val lastRefresh =
            state.lastRefreshEpochMillis?.let {
                stringResource(R.string.health_last_refresh, healthTime(it, localeTag))
            }
        val description = listOfNotNull(stringResource(R.string.health_title), action, lastRefresh).joinToString(". ")
        IconButton(
            onClick = { if (state.connected && state.error == null) onRefresh() else onOpen() },
            enabled = !state.refreshing,
            modifier = modifier.semantics { contentDescription = description },
        ) {
            if (state.refreshing) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    when {
                        state.error != null -> Icons.Default.Warning
                        else -> Icons.Default.Refresh
                    },
                    contentDescription = null,
                    tint = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun HealthConnectScreen(
    viewModel: HealthConnectViewModel,
    localeTag: String,
    manualResults: List<HealthManualResult> = emptyList(),
    onBack: () -> Unit,
) {
    HealthLocale(localeTag) {
        val state by viewModel.state.collectAsStateWithLifecycle()
        val launcher =
            rememberLauncherForActivityResult(
                PermissionController.createRequestPermissionResultContract(),
            ) { viewModel.onPermissionsResult(it) }
        var selected by remember { mutableStateOf<HealthActivityRow?>(null) }
        var pickingManual by remember { mutableStateOf(false) }
        var confirmRemoval by remember { mutableStateOf(false) }
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.health_title), style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = onBack) { Text(stringResource(R.string.health_back)) }
            }
            // Setup copy remains accessible when there are no imported activities.
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text(stringResource(R.string.health_rationale)) }
                item {
                    Button(
                        enabled = state.available && !state.refreshing,
                        onClick = { launcher.launch(viewModel.requestPermissions()) },
                    ) { Text(stringResource(R.string.health_connect)) }
                }
                item { HealthRationale(localeTag, includeRationale = false) }
                if (!state.available) item { Text(stringResource(R.string.health_error_unavailable)) }
                if (state.connected) {
                    item { Text(stringResource(R.string.health_permission_summary, state.grantedPermissions.size)) }
                    if (state.exerciseImportPermissionRequired) {
                        item { Text(stringResource(R.string.health_error_permissions)) }
                    }
                    item {
                        Button(onClick = viewModel::refresh, enabled = !state.refreshing) {
                            Text(stringResource(if (state.refreshing) R.string.health_refreshing else R.string.health_refresh))
                        }
                    }
                    item {
                        TextButton(onClick = { viewModel.disconnect(false) }) { Text(stringResource(R.string.health_disconnect)) }
                    }
                }
                if (state.connected || state.activities.isNotEmpty()) {
                    item {
                        TextButton(onClick = { confirmRemoval = true }) { Text(stringResource(R.string.health_remove_all)) }
                    }
                }
                state.lastRefreshEpochMillis?.let { time ->
                    item { Text(stringResource(R.string.health_last_refresh, healthTime(time, localeTag))) }
                }
                state.error?.let { error ->
                    item {
                        Text(
                            stringResource(
                                when (error) {
                                    "permissions" -> R.string.health_error_permissions
                                    "unavailable" -> R.string.health_error_unavailable
                                    "link" -> R.string.health_error_link
                                    "profile" -> R.string.health_error_profile
                                    else -> R.string.health_error_refresh
                                },
                            ),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                item { Text(stringResource(R.string.health_not_totals)) }
                item { Text(stringResource(R.string.health_running_records_note)) }
                item { Text(stringResource(R.string.health_imported_title), style = MaterialTheme.typography.titleMedium) }
                if (state.activities.isEmpty()) item { Text(stringResource(R.string.health_empty)) }
                items(state.activities, key = { it.id }) { activity ->
                    HealthActivityCard(activity, localeTag) { selected = activity }
                }
            }
        }
        selected?.let { initial ->
            val activity = state.activities.find { it.id == initial.id }
            if (activity != null) {
                HealthActivityDetails(
                    activity,
                    localeTag,
                    onClose = { selected = null },
                    onRemove = {
                        viewModel.removeActivity(activity.id)
                        selected = null
                    },
                    onUnlink = { viewModel.linkToManual(activity.id, null) },
                    onLink = { pickingManual = true },
                )
                if (pickingManual) {
                    val linked = state.activities.mapNotNull { it.manualResultId }.toSet()
                    val candidates = manualResults.filter { it.id !in linked }.sortedByDescending { it.savedAtMillis }
                    AlertDialog(
                        onDismissRequest = { pickingManual = false },
                        title = { Text(stringResource(R.string.health_link)) },
                        text = {
                            LazyColumn {
                                item { Text(stringResource(R.string.health_link_explanation)) }
                                if (candidates.isEmpty()) item { Text(stringResource(R.string.health_no_manual_results)) }
                                items(candidates, key = { it.id }) { result ->
                                    TextButton(onClick = {
                                        viewModel.linkToManual(activity.id, result.id)
                                        pickingManual = false
                                    }) {
                                        Text("${result.name}\n${healthTime(result.savedAtMillis, localeTag)}")
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { pickingManual = false }) { Text(stringResource(R.string.health_cancel)) }
                        },
                    )
                }
            }
        }
        if (confirmRemoval) {
            AlertDialog(
                onDismissRequest = { confirmRemoval = false },
                text = { Text(stringResource(R.string.health_remove_confirm)) },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.disconnect(true)
                        confirmRemoval = false
                    }) {
                        Text(stringResource(R.string.health_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmRemoval = false }) { Text(stringResource(R.string.health_cancel)) }
                },
            )
        }
    }
}

@Composable
fun HealthActivityList(
    activities: List<HealthActivityRow>,
    localeTag: String,
    onSelect: (HealthActivityRow) -> Unit,
) {
    HealthLocale(localeTag) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (activities.isEmpty()) item { Text(stringResource(R.string.health_empty)) }
            items(HealthImportPolicy.preferredActivities(activities), key = { it.id }) { activity ->
                HealthActivityCard(activity, localeTag) { onSelect(activity) }
            }
        }
    }
}

@Composable
private fun HealthActivityCard(
    activity: HealthActivityRow,
    localeTag: String,
    onClick: () -> Unit,
) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Text(
                activity.title?.takeIf { it.isNotBlank() } ?: exerciseName(activity.exerciseType),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(healthTime(activity.startMillis, localeTag))
            Text(stringResource(R.string.health_source, HealthJournalMapping.sourceName(LocalContext.current, activity.origin)))
        }
    }
}

@Composable
fun HealthJournalMetrics(
    source: HealthConnectSource?,
    localeTag: String,
) {
    if (source == null) return
    HealthLocale(localeTag) {
        val number =
            remember(localeTag) {
                NumberFormat.getNumberInstance(Locale.forLanguageTag(localeTag)).apply { maximumFractionDigits = 1 }
            }
        Column(Modifier.testTag("health-journal-metrics"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.health_source, source.name))
            source.averageHeartRate?.let { Text(stringResource(R.string.health_average_hr, number.format(it))) }
            source.maximumHeartRate?.let { Text(stringResource(R.string.health_maximum_hr, number.format(it))) }
            source.activeKilocalories?.let { Text(stringResource(R.string.health_calories, number.format(it))) }
            source.steps?.let { Text(stringResource(R.string.health_steps, number.format(it))) }
        }
    }
}

@Composable
private fun HealthActivityDetails(
    activity: HealthActivityRow,
    localeTag: String,
    onClose: () -> Unit,
    onRemove: () -> Unit,
    onUnlink: () -> Unit,
    onLink: () -> Unit,
) {
    val number =
        remember(localeTag) { NumberFormat.getNumberInstance(Locale.forLanguageTag(localeTag)).apply { maximumFractionDigits = 1 } }
    val missing = stringResource(R.string.health_missing)

    fun formatted(value: Number?): String = value?.let(number::format) ?: missing
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(activity.title?.takeIf { it.isNotBlank() } ?: exerciseName(activity.exerciseType)) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item { Text(healthTime(activity.startMillis, localeTag) + " – " + healthTime(activity.endMillis, localeTag)) }
                item { Text(stringResource(R.string.health_duration, formatted((activity.endMillis - activity.startMillis) / 60000.0))) }
                item { Text(stringResource(R.string.health_distance, formatted(activity.distanceMeters))) }
                item { Text(stringResource(R.string.health_average_hr, formatted(activity.averageHeartRate))) }
                item { Text(stringResource(R.string.health_maximum_hr, formatted(activity.maximumHeartRate))) }
                item { Text(stringResource(R.string.health_calories, formatted(activity.activeKilocalories))) }
                item { Text(stringResource(R.string.health_steps, formatted(activity.steps))) }
                item {
                    Text(
                        stringResource(R.string.health_source, HealthJournalMapping.sourceName(LocalContext.current, activity.origin)),
                    )
                }
                activity.device?.let { item { Text(stringResource(R.string.health_device, it)) } }
                if (activity.manualResultId != null) {
                    item { Text(stringResource(R.string.health_linked)) }
                    item { TextButton(onClick = onUnlink) { Text(stringResource(R.string.health_unlink)) } }
                } else {
                    item { TextButton(onClick = onLink) { Text(stringResource(R.string.health_link)) } }
                }
                item { TextButton(onClick = onRemove) { Text(stringResource(R.string.health_remove)) } }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.health_close)) } },
    )
}

@Composable
internal fun HealthRationale(
    localeTag: String,
    includeRationale: Boolean = true,
) {
    val uriHandler = LocalUriHandler.current
    val language = Locale.forLanguageTag(localeTag).language.takeIf { it in setOf("en", "es", "ca", "it") } ?: "en"
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (includeRationale) Text(stringResource(R.string.health_rationale))
        Text(stringResource(R.string.health_local))
        Text(stringResource(R.string.health_window))
        TextButton(onClick = { uriHandler.openUri("https://opentrainingplus.opentrainingplus.workers.dev/$language/privacy") }) {
            Text(stringResource(R.string.health_policy))
        }
    }
}

@Composable
internal fun HealthLocale(
    localeTag: String,
    content: @Composable () -> Unit,
) {
    val base = LocalContext.current
    val configuration = LocalConfiguration.current
    val context =
        remember(base, configuration, localeTag) {
            android.view.ContextThemeWrapper(base, base.theme).apply {
                applyOverrideConfiguration(Configuration(configuration).apply { setLocale(Locale.forLanguageTag(localeTag)) })
            }
        }
    CompositionLocalProvider(
        LocalContext provides context,
        LocalConfiguration provides context.resources.configuration,
        content = content,
    )
}

private fun healthTime(
    millis: Long,
    localeTag: String,
): String =
    DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
        .withLocale(Locale.forLanguageTag(localeTag)).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(millis))

@Composable
private fun exerciseName(type: Int): String = stringResource(exerciseNameResource(type))
