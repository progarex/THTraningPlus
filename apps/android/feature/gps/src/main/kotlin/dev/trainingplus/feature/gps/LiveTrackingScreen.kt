package dev.trainingplus.feature.gps

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingSheet
import dev.trainingplus.core.domain.DistanceFormat
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

@Composable
fun LiveTrackingScreen(
    workout: LibraryWorkout?,
    tracks: List<LiveTrackRow>,
    spanish: Boolean,
    storageError: String?,
    manual: (LibraryWorkout) -> Unit,
    logTrack: (LiveTrackRow) -> Unit,
    completeProfile: () -> Unit,
    availableWorkouts: List<LibraryWorkout> = emptyList(),
    chooseWorkout: (LibraryWorkout?) -> Unit = {},
) {
    val model: TrackingViewModel = viewModel()
    val resources = gpsResources(spanish)
    val context = LocalContext.current
    val running by TrackingRuntime.running.collectAsStateWithLifecycle()
    val serviceError by TrackingRuntime.error.collectAsStateWithLifecycle()
    val modelError by model.error.collectAsStateWithLifecycle()
    val loaded by model.loaded.collectAsStateWithLifecycle()
    val summaryId by model.summaryId.collectAsStateWithLifecycle()
    val requestedFinish by model.finishRequest.collectAsStateWithLifecycle()
    val pendingFinish by model.pendingFinish.collectAsStateWithLifecycle()
    val undoId by model.undoId.collectAsStateWithLifecycle()
    val settings by model.settings.collectAsStateWithLifecycle()
    val active = tracks.firstOrNull { it.status in setOf("ACTIVE", "PAUSED", "AUTO_PAUSED") }
    var startFlow by rememberSaveable(workout?.id) { mutableStateOf(false) }
    var resumeFlow by rememberSaveable { mutableStateOf(false) }
    var confirmFinish by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var locked by rememberSaveable(active?.id) { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val snackbars = remember { SnackbarHostState() }

    fun command(action: () -> Unit) {
        try {
            model.clearError()
            action()
        } catch (failure: RuntimeException) {
            model.report(failure)
        }
    }

    LaunchedEffect(requestedFinish, loaded) {
        val id = requestedFinish
        if (id != null && loaded) {
            if (active?.id == id) {
                confirmFinish = id
            } else {
                model.report(IllegalStateException(resources.getString(R.string.gps_missing)))
            }
            model.consumeFinishRequest()
        }
    }
    LaunchedEffect(pendingFinish, tracks) {
        pendingFinish?.let { id ->
            if (tracks.any { it.id == id && it.status == "FINISHED" }) {
                model.finishPending(null)
            }
        }
    }
    LaunchedEffect(pendingFinish) {
        if (pendingFinish != null) {
            delay(15_000)
            if (model.pendingFinish.value != null) {
                model.report(IllegalStateException(resources.getString(R.string.gps_finish_failed)))
                model.finishPending(null)
            }
        }
    }
    LaunchedEffect(undoId) {
        if (undoId != null) {
            val result =
                withTimeoutOrNull(10_000) {
                    snackbars.showSnackbar(
                        resources.getString(R.string.gps_discarded),
                        resources.getString(R.string.gps_undo),
                        duration = SnackbarDuration.Indefinite,
                    )
                }
            if (result == SnackbarResult.ActionPerformed) command { GpsTrackingService.undoDiscard(context) }
            snackbars.currentSnackbarData?.dismiss()
            model.undo(null)
        }
    }

    if (summaryId != null) {
        ActivitySummaryScreen(requireNotNull(summaryId), spanish, model, logTrack, completeProfile) { model.summary(null) }
        return
    }
    if (startFlow || resumeFlow) {
        val selected = active?.let { LibraryJson.decodeFromString<LibraryWorkout>(it.workoutPayload) } ?: workout
        if (selected != null) {
            BackHandler {
                startFlow = false
                resumeFlow = false
            }
            GpsStartFlow(
                selected,
                spanish,
                model,
                onCancel = {
                    startFlow = false
                    resumeFlow = false
                },
                onManual = {
                    startFlow = false
                    resumeFlow = false
                    manual(selected)
                },
                onReady = { acceptedStartAnyway ->
                    command {
                        if (resumeFlow) {
                            GpsTrackingService.resume(context, acceptedStartAnyway)
                        } else {
                            GpsTrackingService.start(context, LibraryJson.encodeToString(selected), acceptedStartAnyway)
                        }
                    }
                    startFlow = false
                    resumeFlow = false
                },
            )
            return
        }
    }
    if (confirmFinish != null) {
        val finishing = active?.id == confirmFinish
        AlertDialog(
            onDismissRequest = { confirmFinish = null },
            title = { Text(resources.getString(R.string.gps_finish_title)) },
            text = { Text(resources.getString(R.string.gps_finish_body)) },
            confirmButton = {
                Button(
                    enabled = finishing && pendingFinish == null,
                    onClick = {
                        val id = requireNotNull(confirmFinish)
                        command {
                            GpsTrackingService.finish(context)
                            model.finishPending(id)
                            confirmFinish = null
                        }
                    },
                    modifier = Modifier.testTag("tracking-confirm-finish"),
                ) { Text(resources.getString(R.string.gps_finish_save)) }
            },
            dismissButton = {
                OpenTrainingOutlinedButton(
                    onClick = { confirmFinish = null },
                    modifier = Modifier.testTag("tracking-cancel-finish"),
                ) {
                    Text(resources.getString(R.string.gps_keep_going))
                }
            },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(resources.getString(R.string.gps_discard_title)) },
            text = { Text(resources.getString(R.string.gps_discard_body)) },
            confirmButton = {
                Button(onClick = {
                    active?.let { current ->
                        command {
                            GpsTrackingService.discard(context)
                            model.undo(current.id)
                            confirmDiscard = false
                        }
                    }
                }, modifier = Modifier.testTag("tracking-confirm-discard")) {
                    Text(resources.getString(R.string.gps_discard))
                }
            },
            dismissButton = {
                OpenTrainingOutlinedButton(onClick = { confirmDiscard = false }) { Text(resources.getString(R.string.gps_cancel)) }
            },
        )
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp).testTag("live-tracking"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (active != null || workout?.supportsGps == true) {
                        Icon(Icons.Default.LocationOn, contentDescription = resources.getString(R.string.gps_icon))
                    }
                    Text(resources.getString(R.string.gps_heading), style = MaterialTheme.typography.headlineMedium)
                }
                (modelError ?: storageError ?: serviceError)?.let { failure ->
                    Text(failure, color = MaterialTheme.colorScheme.error)
                }
            }
            if (active != null) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            val activity = LibraryJson.decodeFromString<LibraryWorkout>(active.workoutPayload)
                            Text(active.title ?: TrackingRules.activityName(activity, spanish), style = MaterialTheme.typography.titleLarge)
                            Text("${DistanceFormat.display(active.distanceM, spanish)} · ${ScoreRules.clock(active.elapsedMs / 1000)}")
                            Text(
                                resources.getString(
                                    when {
                                        !running -> R.string.gps_interrupted
                                        active.status == "PAUSED" -> R.string.gps_paused
                                        active.status == "AUTO_PAUSED" -> R.string.gps_auto_paused
                                        else -> R.string.gps_recording
                                    },
                                ),
                            )
                            active.movingMs?.let { Text("${resources.getString(R.string.gps_moving)}: ${ScoreRules.clock(it / 1000)}") }
                            if (pendingFinish != null) Text(resources.getString(R.string.gps_finishing))
                            if (locked) {
                                Surface(
                                    modifier =
                                        Modifier.fillMaxWidth().combinedClickable(
                                            onClick = {
                                                Toast.makeText(
                                                    context,
                                                    resources.getString(R.string.gps_unlock_hint),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            },
                                            onLongClick = { locked = false },
                                            onLongClickLabel = resources.getString(R.string.gps_unlock_hint),
                                        ).testTag("tracking-unlock"),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) { Text(resources.getString(R.string.gps_unlock), Modifier.padding(16.dp)) }
                            } else {
                                Button(
                                    onClick = { confirmFinish = active.id },
                                    enabled = pendingFinish == null,
                                    modifier = Modifier.fillMaxWidth().testTag("tracking-stop"),
                                ) { Text(resources.getString(R.string.gps_finish)) }
                                if (!running || active.status != "ACTIVE") {
                                    Button(onClick = {
                                        if (running) {
                                            command { GpsTrackingService.resume(context) }
                                        } else {
                                            resumeFlow = true
                                        }
                                    }, enabled = pendingFinish == null, modifier = Modifier.fillMaxWidth().testTag("tracking-resume")) {
                                        Text(resources.getString(R.string.gps_resume))
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    var options by remember { mutableStateOf(false) }
                                    IconButton(
                                        onClick = { options = true },
                                        enabled = pendingFinish == null,
                                        modifier = Modifier.testTag("tracking-options"),
                                    ) {
                                        Icon(Icons.Default.MoreVert, resources.getString(R.string.gps_options))
                                    }
                                    if (options) {
                                        OpenTrainingSheet(
                                            title = resources.getString(R.string.gps_options),
                                            onClose = { options = false },
                                            closeLabel = resources.getString(R.string.gps_cancel),
                                            tag = "tracking-options-sheet",
                                        ) {
                                            if (active.status != "PAUSED") {
                                                OpenTrainingOutlinedButton(
                                                    onClick = {
                                                        options = false
                                                        command { GpsTrackingService.pause(context) }
                                                    },
                                                    modifier = Modifier.fillMaxWidth().testTag("tracking-pause"),
                                                ) { Text(resources.getString(R.string.gps_pause)) }
                                            }
                                            OpenTrainingOutlinedButton(
                                                onClick = {
                                                    options = false
                                                    locked = true
                                                },
                                                modifier = Modifier.fillMaxWidth().testTag("tracking-lock"),
                                            ) { Text(resources.getString(R.string.gps_lock)) }
                                            OpenTrainingOutlinedButton(
                                                onClick = {
                                                    options = false
                                                    confirmDiscard = true
                                                },
                                                modifier = Modifier.fillMaxWidth().testTag("tracking-discard"),
                                            ) {
                                                Text(resources.getString(R.string.gps_discard), color = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (workout != null) {
                item {
                    OpenTrainingOutlinedButton(onClick = { chooseWorkout(null) }) {
                        Text(if (spanish) "Elegir otra actividad" else "Choose another activity")
                    }
                    Text(TrackingRules.activityName(workout, spanish), style = MaterialTheme.typography.titleLarge)
                    if (workout.supportsGps) {
                        val sport = workout.id.removePrefix("live-")
                        val enabled = settings.optJSONObject("gpsAutoPauseBySport")?.optBoolean(sport, false) ?: false
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Switch(enabled, { model.autoPause(sport, it) })
                            Text(resources.getString(R.string.gps_auto_pause))
                        }
                        Button(
                            onClick = { startFlow = true },
                            enabled = undoId == null && pendingFinish == null,
                            modifier = Modifier.testTag("tracking-start"),
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = resources.getString(R.string.gps_icon))
                            Text(resources.getString(R.string.gps_heading))
                        }
                    } else {
                        Button(onClick = { manual(workout) }) { Text(resources.getString(R.string.gps_manual)) }
                    }
                }
            } else {
                item {
                    Text(if (spanish) "Nueva sesión" else "New session", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        query,
                        { query = it },
                        label = { Text(if (spanish) "Buscar actividades en vivo" else "Search live activities") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("live-activity-search"),
                    )
                }
                val activities =
                    (TrackingRules.activities + availableWorkouts.filter { it.supportsGps })
                        .distinctBy { it.id }.filter {
                            LibraryRules.searchable(
                                it.name + " " + TrackingRules.activityName(it, spanish) + " " + it.tags.joinToString(" "),
                            )
                                .contains(LibraryRules.searchable(query.trim()))
                        }
                val (sports, sessions) = activities.partition { it.category == "LIVE" }
                if (sports.isNotEmpty()) {
                    item(key = "live-sports") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(if (spanish) "Deportes" else "Sports", style = MaterialTheme.typography.titleMedium)
                            LiveSportGrid(sports, spanish, { if (spanish) "GPS · libre" else "GPS · open" }, chooseWorkout)
                        }
                    }
                }
                if (sessions.isNotEmpty()) {
                    item(key = "live-gps-sessions-heading") {
                        Text(if (spanish) "Sesiones con GPS" else "GPS sessions", style = MaterialTheme.typography.titleMedium)
                    }
                    items(sessions.chunked(SESSION_CHUNK), key = { chunk -> "live-gps-${chunk.first().id}" }) { chunk ->
                        LiveSportGrid(chunk, spanish, { sessionSubtitle(it, spanish) }, chooseWorkout)
                    }
                }
                if (activities.isEmpty()) item { Text(if (spanish) "No hay actividades coincidentes." else "No matching activities.") }
            }
            if (tracks.any { it.status == "FINISHED" }) {
                item {
                    Text(if (spanish) "Sesiones anteriores" else "Previous sessions", style = MaterialTheme.typography.titleLarge)
                }
            }
            items(tracks.filter { it.status == "FINISHED" }, key = { it.id }) { track ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(track.title ?: TrackingRules.activityName(LibraryJson.decodeFromString(track.workoutPayload), spanish))
                        Text("${DistanceFormat.display(track.distanceM, spanish)} · ${ScoreRules.clock(track.elapsedMs / 1000)}")
                        Button(
                            onClick = { model.summary(track.id) },
                            modifier = Modifier.testTag("tracking-view-summary-${track.id}"),
                        ) { Text(resources.getString(R.string.gps_view_summary)) }
                        if (track.resultId == null) {
                            OpenTrainingOutlinedButton(onClick = { logTrack(track) }) { Text(resources.getString(R.string.gps_log_result)) }
                        } else {
                            Text(resources.getString(R.string.gps_result_logged))
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbars)
    }
}
