package dev.trainingplus.feature.health

import android.os.SystemClock
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun Vo2AssessmentScreen(
    healthState: HealthConnectState,
    localeTag: String,
    onBack: () -> Unit,
    onOpenHealth: () -> Unit,
    onChanged: () -> Unit,
) {
    HealthLocale(localeTag) {
        Box(Modifier.fillMaxSize().testTag("vo2-screen")) {
            Vo2AssessmentContent(healthState, localeTag, onBack, onOpenHealth, onChanged)
        }
    }
}

@Composable
private fun Vo2AssessmentContent(
    healthState: HealthConnectState,
    localeTag: String,
    onBack: () -> Unit,
    onOpenHealth: () -> Unit,
    onChanged: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember(context.applicationContext) { Vo2AssessmentStore(context) }
    val scope = rememberCoroutineScope()
    val currentHealth by rememberUpdatedState(healthState)
    val currentOnChanged by rememberUpdatedState(onChanged)
    var history by remember { mutableStateOf<List<Vo2AssessmentResult>>(emptyList()) }
    var loadedState by remember { mutableStateOf<HealthConnectState?>(null) }
    var revision by remember { mutableLongStateOf(0) }
    var error by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var protocolConfirmed by remember { mutableStateOf(false) }
    var confirmingClear by remember { mutableStateOf(false) }
    val access = Vo2AssessmentEligibility.access(healthState)
    val candidates = Vo2AssessmentEligibility.sources(healthState)
    // Hide synchronously, before a new asynchronous disk read can finish after revocation/deletion.
    val visibleHistory =
        if (loadedState == healthState && access.allowed && !error) history else emptyList()
    val number =
        remember(localeTag) {
            NumberFormat.getNumberInstance(Locale.forLanguageTag(localeTag)).apply {
                minimumFractionDigits = 1
                maximumFractionDigits = 1
            }
        }
    val sources = candidates.filterNot { candidate -> visibleHistory.any { it.sourceId == candidate.id } }
    val selected = sources.firstOrNull { it.id == selectedId }

    LaunchedEffect(healthState, revision) {
        loadedState = null
        history = emptyList()
        error = false
        try {
            val loaded = withContext(Dispatchers.IO) { store.listEligible(healthState) }
            if (currentHealth == healthState) {
                history = loaded
                loadedState = healthState
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = true
        }
    }
    LaunchedEffect(healthState) { protocolConfirmed = false }

    fun mutate(action: () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { action() }
                protocolConfirmed = false
                selectedId = null
                history = emptyList()
                loadedState = null
                revision++
                currentOnChanged()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(16.dp).testTag("vo2-assessment-screen")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                stringResource(R.string.vo2_assessment_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onBack, modifier = Modifier.testTag("vo2-back")) {
                Text(stringResource(R.string.vo2_assessment_back))
            }
        }
        LazyColumn(
            modifier = Modifier.testTag("vo2-content"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.vo2_assessment_optional), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.vo2_assessment_safety))
                        Text(stringResource(R.string.vo2_assessment_instructions))
                        Text(stringResource(R.string.vo2_assessment_limitations))
                        Text(stringResource(R.string.vo2_assessment_formula))
                        val uri = LocalUriHandler.current
                        TextButton(onClick = { uri.openUri(CooperVo2Assessment.RESEARCH_URL) }) {
                            Text(stringResource(R.string.vo2_assessment_research))
                        }
                    }
                }
            }
            item { Vo2AssessmentTimer() }
            item {
                Text(stringResource(R.string.vo2_assessment_select), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.vo2_assessment_source_rules))
                if (!access.allowed) {
                    Text(
                        stringResource(R.string.vo2_assessment_requires_health),
                        modifier = Modifier.testTag("vo2-access-required"),
                    )
                }
                TextButton(onClick = onOpenHealth, modifier = Modifier.testTag("vo2-connect")) {
                    Text(stringResource(R.string.vo2_assessment_open_health))
                }
            }
            if (access.allowed && sources.isEmpty()) {
                item { Text(stringResource(R.string.vo2_assessment_no_sources)) }
            }
            items(sources, key = { "source-${it.id}" }) { source ->
                val sourceText =
                    stringResource(
                        R.string.vo2_assessment_source,
                        vo2Date(source.startMillis, localeTag),
                        number.format(source.distanceMeters),
                        HealthJournalMapping.sourceName(context, source.origin),
                    )
                Card(
                    Modifier.fillMaxWidth().clickable(enabled = !busy) {
                        selectedId = source.id
                        protocolConfirmed = false
                    },
                ) {
                    Row(Modifier.padding(8.dp)) {
                        RadioButton(
                            selected = selectedId == source.id,
                            enabled = !busy,
                            onClick = {
                                selectedId = source.id
                                protocolConfirmed = false
                            },
                        )
                        Text(sourceText, Modifier.padding(top = 12.dp))
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth()) {
                    Checkbox(
                        checked = protocolConfirmed && selected != null,
                        enabled = selected != null && !busy,
                        onCheckedChange = { protocolConfirmed = it },
                    )
                    Text(stringResource(R.string.vo2_assessment_confirmation), Modifier.weight(1f).padding(top = 12.dp))
                }
                Button(
                    enabled = !busy && !error && loadedState == healthState && access.allowed && selected != null && protocolConfirmed,
                    onClick = {
                        val id = selected?.id
                        if (id != null) {
                            mutate { store.save(currentHealth, id, protocolConfirmed = true) }
                        }
                    },
                    modifier = Modifier.testTag("vo2-assessment-save"),
                ) { Text(stringResource(R.string.vo2_assessment_save)) }
            }
            if (error) {
                item {
                    Text(stringResource(R.string.vo2_assessment_storage_error), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { revision++ }, enabled = !busy) {
                        Text(stringResource(R.string.vo2_assessment_retry))
                    }
                }
            }
            item {
                Column(Modifier.testTag("vo2-history")) {
                    Text(stringResource(R.string.vo2_assessment_history), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.vo2_assessment_local))
                    if (visibleHistory.isEmpty()) Text(stringResource(R.string.vo2_assessment_history_empty))
                }
            }
            CooperVo2Assessment.change(visibleHistory)?.let { change ->
                item {
                    Text(
                        stringResource(
                            R.string.vo2_assessment_change,
                            number.format(change.delta),
                            vo2Date(change.previous.startMillis, localeTag),
                            vo2Date(change.latest.startMillis, localeTag),
                        ),
                        modifier = Modifier.testTag("vo2-assessment-change"),
                    )
                }
            }
            items(visibleHistory, key = { "saved-${it.sourceId}" }) { result ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.vo2_assessment_value, number.format(result.predictedVo2Max)))
                        Text(
                            stringResource(
                                R.string.vo2_assessment_source,
                                vo2Date(result.startMillis, localeTag),
                                number.format(result.distanceMeters),
                                HealthJournalMapping.sourceName(context, result.sourceOrigin),
                            ),
                        )
                        Text(stringResource(R.string.vo2_assessment_method))
                        TextButton(onClick = { mutate { store.delete(result.sourceId) } }, enabled = !busy) {
                            Text(stringResource(R.string.vo2_assessment_delete))
                        }
                    }
                }
            }
            item {
                TextButton(onClick = { confirmingClear = true }, enabled = !busy) {
                    Text(stringResource(R.string.vo2_assessment_clear))
                }
            }
        }
    }
    if (confirmingClear) {
        AlertDialog(
            onDismissRequest = { confirmingClear = false },
            title = { Text(stringResource(R.string.vo2_assessment_clear)) },
            text = { Text(stringResource(R.string.vo2_assessment_clear_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingClear = false
                    mutate { store.clear() }
                }) { Text(stringResource(R.string.vo2_assessment_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingClear = false }) { Text(stringResource(R.string.vo2_assessment_cancel)) }
            },
        )
    }
}

@Composable
private fun Vo2AssessmentTimer() {
    var startedAt by remember { mutableStateOf<Long?>(null) }
    var remainingMillis by remember { mutableLongStateOf(CooperVo2Assessment.DURATION_MILLIS) }
    val running = startedAt != null && remainingMillis > 0
    val view = LocalView.current
    DisposableEffect(view, running) {
        val previous = view.keepScreenOn
        if (running) view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }
    LaunchedEffect(startedAt) {
        val start = startedAt ?: return@LaunchedEffect
        do {
            remainingMillis = (CooperVo2Assessment.DURATION_MILLIS - (SystemClock.elapsedRealtime() - start)).coerceAtLeast(0)
            if (remainingMillis > 0) delay(200)
        } while (remainingMillis > 0)
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.vo2_assessment_timer), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.vo2_assessment_timer_note))
            val seconds = (remainingMillis + 999) / 1000
            Text(
                String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.testTag("vo2-assessment-timer"),
            )
            if (startedAt != null && remainingMillis == 0L) Text(stringResource(R.string.vo2_assessment_timer_done))
            Row {
                Button(
                    enabled = startedAt == null,
                    modifier = Modifier.testTag("vo2-start-test"),
                    onClick = {
                        remainingMillis = CooperVo2Assessment.DURATION_MILLIS
                        startedAt = SystemClock.elapsedRealtime()
                    },
                ) { Text(stringResource(R.string.vo2_assessment_timer_start)) }
                TextButton(onClick = {
                    startedAt = null
                    remainingMillis = CooperVo2Assessment.DURATION_MILLIS
                }) { Text(stringResource(R.string.vo2_assessment_timer_reset)) }
            }
        }
    }
}

private fun vo2Date(
    millis: Long,
    localeTag: String,
): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
        .withLocale(Locale.forLanguageTag(localeTag))
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(millis))
