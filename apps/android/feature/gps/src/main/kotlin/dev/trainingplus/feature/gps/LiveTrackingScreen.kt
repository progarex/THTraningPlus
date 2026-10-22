package dev.trainingplus.feature.gps

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.encodeToString

class TrackingViewModel(application: Application) : AndroidViewModel(application) {
    private val database = JournalDatabase.open(application)
    val error = MutableStateFlow<String?>(null)
    val tracks =
        database.tracking().observe().catch { error.value = it.message ?: it.javaClass.simpleName }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    override fun onCleared() {
        database.close()
    }
}

@Composable
fun LiveTrackingScreen(
    workout: LibraryWorkout?,
    tracks: List<LiveTrackRow>,
    spanish: Boolean,
    storageError: String?,
    manual: (LibraryWorkout) -> Unit,
    logTrack: (LiveTrackRow) -> Unit,
) {
    val context = LocalContext.current
    val running by TrackingRuntime.running.collectAsStateWithLifecycle()
    val serviceError by TrackingRuntime.error.collectAsStateWithLifecycle()
    var localError by remember { mutableStateOf<String?>(null) }
    var gps by rememberSaveable(workout?.id) { mutableStateOf(false) }
    var notificationDenied by remember { mutableStateOf(false) }
    val active = tracks.firstOrNull { it.status == "ACTIVE" }

    fun text(
        en: String,
        es: String,
    ): String = if (spanish) es else en
    val start: () -> Unit = {
        try {
            val payload = active?.workoutPayload ?: LibraryJson.encodeToString(requireNotNull(workout))
            GpsTrackingService.start(context, payload)
            localError = null
        } catch (error: RuntimeException) {
            localError = error.message ?: error.javaClass.simpleName
        }
    }
    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            notificationDenied = Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED &&
                (
                    Build.VERSION.SDK_INT < 33 ||
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                )
            ) {
                start()
            } else {
                localError =
                    text(
                        "Precise location was not granted. You can still log manually.",
                        "No se concedi\u00f3 ubicaci\u00f3n precisa. Puedes registrar manualmente.",
                    )
            }
        }
    val requestStart: () -> Unit = {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            start()
        } else {
            permissions.launch(
                listOfNotNull(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null,
                ).toTypedArray(),
            )
        }
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp).testTag("live-tracking"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(text("Live tracking", "Seguimiento en vivo"), style = MaterialTheme.typography.headlineMedium)
            Text(
                text(
                    "Optional GPS. Routes stay on this device. Recording continues with the screen locked.",
                    "GPS opcional. Las rutas quedan en este dispositivo. Se graba con la pantalla bloqueada.",
                ),
            )
            (localError ?: storageError ?: serviceError)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (notificationDenied) {
                Text(
                    text(
                        "Notification permission denied. Android still lists tracking in Active apps.",
                        "Notificaciones denegadas. Android muestra el seguimiento en Apps activas.",
                    ),
                )
            }
            Text(
                text(
                    "Force-stop, reboot or battery restrictions may interrupt GPS. Resume saved sessions manually.",
                    "Forzar cierre, reiniciar o restringir la bater\u00eda interrumpe el GPS. Reanuda manualmente.",
                ),
            )
            OpenTrainingOutlinedButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }) { Text(text("Device location settings", "Ajustes de ubicaci\u00f3n")) }
            OpenTrainingOutlinedButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")),
                )
            }) { Text(text("App permissions", "Permisos de la app")) }
        }
        if (active != null) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            TrackingRules.activityName(LibraryJson.decodeFromString(active.workoutPayload), spanish),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text("${active.distanceM.toInt()} m \u00b7 ${ScoreRules.clock(active.elapsedMs / 1000)}")
                        Text(
                            if (!running) {
                                text(
                                    "Tracking interrupted. Resume explicitly; the gap is not counted.",
                                    "Seguimiento interrumpido. Reanuda; no se cuenta la pausa.",
                                )
                            } else if (active.distanceM == 0.0) {
                                text(
                                    "GPS active \u00b7 waiting for movement / reliable fix",
                                    "GPS activo \u00b7 esperando movimiento / se\u00f1al precisa",
                                )
                            } else {
                                text("GPS recording \u00b7 screen can be locked", "GPS grabando \u00b7 puedes bloquear la pantalla")
                            },
                        )
                        active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        if (!running) Button(onClick = requestStart) { Text(text("Resume GPS tracking", "Reanudar GPS")) }
                        OpenTrainingOutlinedButton(onClick = {
                            try {
                                GpsTrackingService.finish(context)
                            } catch (
                                error: RuntimeException,
                            ) {
                                localError = error.message ?: error.javaClass.simpleName
                            }
                        }) { Text(text("Finish tracking", "Finalizar seguimiento")) }
                    }
                }
            }
        } else if (workout != null) {
            item {
                Text(TrackingRules.activityName(workout, spanish), style = MaterialTheme.typography.titleLarge)
                Row(Modifier.toggleable(gps, role = Role.Checkbox, onValueChange = { gps = it }).testTag("gps-toggle")) {
                    Checkbox(gps, null)
                    Text(text("Enable GPS tracking", "Activar seguimiento GPS"))
                }
                if (gps) {
                    Button(onClick = requestStart) { Text(text("Start GPS tracking", "Iniciar seguimiento GPS")) }
                } else {
                    Button(onClick = { manual(workout) }) { Text(text("Log without GPS", "Registrar sin GPS")) }
                }
            }
        } else {
            item { Text(text("Choose a live activity from Home to start.", "Elige una actividad en Inicio para empezar.")) }
        }
        items(tracks.filter { it.status == "FINISHED" }, key = { it.id }) { track ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(TrackingRules.activityName(LibraryJson.decodeFromString(track.workoutPayload), spanish))
                    Text("${track.distanceM.toInt()} m \u00b7 ${ScoreRules.clock(track.elapsedMs / 1000)} \u00b7 GPS")
                    if (track.resultId == null) {
                        OpenTrainingOutlinedButton(
                            onClick = { logTrack(track) },
                        ) { Text(text("Log tracked result", "Registrar resultado GPS")) }
                    } else {
                        Text(text("Result logged", "Resultado registrado"))
                    }
                }
            }
        }
    }
}
