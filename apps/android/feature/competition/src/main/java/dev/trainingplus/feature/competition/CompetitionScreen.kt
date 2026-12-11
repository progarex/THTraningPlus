package dev.trainingplus.feature.competition

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.trainingplus.core.designsystem.OpenTrainingSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Host must supply an immutable workout snapshot. Do not navigate away in onAttemptSaved:
 * it is a notification, not evidence that the athlete has reviewed the file.
 * onLinkResult is invoked only after explicit saved-file review.
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun CompetitionScreen(
    workout: CompetitionWorkoutSnapshot,
    athleteName: String,
    category: String,
    onAttemptSaved: (CompetitionAttempt) -> Unit,
    onLinkResult: (CompetitionAttempt) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (Build.VERSION.SDK_INT < 29) {
        Column(modifier.padding(16.dp)) {
            Text(stringResource(R.string.competition_android_required))
            TextButton(onClick = onClose) { Text(stringResource(R.string.competition_close)) }
        }
        return
    }
    val context = LocalContext.current
    val activity = remember(context) { context.activity() }
    val owner = LocalLifecycleOwner.current
    val store = remember(context) { CompetitionAttemptStore(context) }
    val settingsStore = remember(context) { CompetitionSettingsStore(context) }
    // Read once per opening: the athlete's last setup is the starting point for every option below.
    val saved = remember(settingsStore) { settingsStore.load() }
    val savedCallback by rememberUpdatedState(onAttemptSaved)
    var attempts by remember { mutableStateOf<List<CompetitionAttempt>>(emptyList()) }
    var recovered by remember { mutableStateOf(false) }
    var recoveryError by remember { mutableStateOf<String?>(null) }
    var permissionRevision by remember { mutableIntStateOf(0) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissionRevision++ }
    val cameraGranted =
        remember(permissionRevision) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        }
    val microphoneGranted =
        remember(permissionRevision) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        }
    LaunchedEffect(store) {
        try {
            attempts = withContext(Dispatchers.IO) { store.recoverInterrupted() }
            recovered = true
        } catch (failure: Exception) {
            recoveryError = failure.message ?: failure.javaClass.simpleName
        }
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) permissionRevision++ }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val recorder =
        remember(cameraGranted, recovered, context, activity, owner) {
            if (cameraGranted && recovered) {
                CompetitionRecorder(context, activity, owner, store, onDiscarded = { attempts = store.list() }) { attempt ->
                    attempts = store.list()
                    savedCallback(attempt)
                }.also { it.preferredQuality = settingsStore.load().quality }
            } else {
                null
            }
        }
    DisposableEffect(recorder) {
        onDispose { recorder?.dispose() }
    }
    var athlete by rememberSaveable(workout.id) { mutableStateOf(saved.athlete?.takeIf(String::isNotBlank) ?: athleteName) }
    var workoutTitle by rememberSaveable(workout.id) { mutableStateOf(workout.title) }
    var athleteCategory by rememberSaveable(workout.id) { mutableStateOf(category.ifBlank { saved.category }) }
    var silent by rememberSaveable { mutableStateOf(saved.silent) }
    var countdown by rememberSaveable { mutableStateOf(saved.countdown) }
    var timerPlacement by rememberSaveable { mutableStateOf(saved.timerPosition.name) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val videoOrientation = if (landscape) CompetitionVideoOrientation.LANDSCAPE else CompetitionVideoOrientation.PORTRAIT
    var timerSize by rememberSaveable { mutableStateOf(saved.overlay.timerSize.name) }
    var timerBackground by rememberSaveable { mutableStateOf(saved.overlay.timerBackground) }
    var identityPlacement by rememberSaveable { mutableStateOf(saved.overlay.identityPosition.name) }
    var identitySize by rememberSaveable { mutableStateOf(saved.overlay.identitySize.name) }
    var identityBackground by rememberSaveable { mutableStateOf(saved.overlay.identityBackground) }
    val overlayOptions =
        CompetitionOverlayOptions(
            CompetitionOverlaySize.valueOf(timerSize),
            timerBackground,
            CompetitionTimerPosition.valueOf(identityPlacement),
            CompetitionOverlaySize.valueOf(identitySize),
            identityBackground,
        )
    // A workout that defines its own timer (For Time, AMRAP…) keeps it; otherwise the saved timer is restored.
    val workoutTimer = workout.timerKind.takeIf { it != CompetitionTimerKind.UNKNOWN }
    var timerTouched by rememberSaveable(workout.id) { mutableStateOf(false) }
    var timing by rememberSaveable(workout.id) { mutableStateOf((workoutTimer ?: saved.timing ?: workout.timerKind).name) }
    var durationMinutes by rememberSaveable(workout.id) {
        mutableStateOf(
            workout.durationMillis?.takeIf { it % 60_000 == 0L }?.div(60_000)?.toString() ?: saved.durationMinutes,
        )
    }
    var review by remember { mutableStateOf<CompetitionAttempt?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    var restartConfirm by remember { mutableStateOf(false) }
    var discardConfirm by remember { mutableStateOf(false) }
    var restartPending by remember { mutableStateOf(false) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) restartPending = false }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var timerSheet by rememberSaveable { mutableStateOf(false) }
    var clockSetup by rememberSaveable(workout.id) { mutableStateOf(if (workoutTimer == null) saved.clockSetup else null) }
    var clockSound by rememberSaveable(workout.id) { mutableStateOf(saved.clockSound) }
    val clockForm = rememberWorkoutClockSetupState(CompetitionClock.decode(saved.clockForm) ?: DefaultClockSetup, saved.clockSound)
    val customClock = CompetitionClock.decode(clockSetup)
    val currentSettings =
        CompetitionSettings(
            // Stored only when it differs from the profile name, so a later profile rename still shows up.
            athlete = athlete.trim().takeIf { it.isNotEmpty() && it != athleteName.trim() },
            category = athleteCategory.trim(),
            timing = CompetitionTimerKind.valueOf(timing).takeIf { it != CompetitionTimerKind.UNKNOWN },
            durationMinutes = durationMinutes,
            clockSetup = clockSetup,
            clockSound = clockSound,
            clockForm = clockForm.config()?.let(CompetitionClock::encode),
            countdown = countdown,
            silent = silent,
            quality = recorder?.selectedQuality?.takeIf(String::isNotEmpty) ?: saved.quality,
            timerPosition = CompetitionTimerPosition.valueOf(timerPlacement),
            overlay =
                CompetitionOverlayOptions(
                    CompetitionOverlaySize.valueOf(timerSize),
                    timerBackground,
                    CompetitionTimerPosition.valueOf(identityPlacement),
                    CompetitionOverlaySize.valueOf(identitySize),
                    identityBackground,
                ),
        )
    LaunchedEffect(currentSettings, timerTouched) {
        // The workout's own timer is not a choice the athlete made: keep the stored timer until they change it here.
        val keepStoredTimer = workoutTimer != null && !timerTouched
        val stored = settingsStore.load()
        settingsStore.save(
            if (keepStoredTimer) {
                currentSettings.copy(
                    timing = stored.timing,
                    durationMinutes = stored.durationMinutes,
                    clockSetup = stored.clockSetup,
                )
            } else {
                currentSettings
            },
        )
    }
    val spanish = LocalConfiguration.current.locales[0].language == "es"
    val phaseLabels =
        listOf(
            stringResource(R.string.competition_ready),
            stringResource(R.string.competition_countdown_phase),
            stringResource(R.string.competition_running),
            stringResource(R.string.competition_finished),
        )
    val intervalLabels =
        listOf(
            stringResource(R.string.competition_round),
            stringResource(R.string.competition_work),
            stringResource(R.string.competition_rest),
            stringResource(R.string.competition_interval_complete),
        )
    if (recorder?.busy == false) {
        recorder.labels = OverlayLabels(athlete.trim(), athleteCategory.trim(), workoutTitle.trim(), phaseLabels, intervalLabels)
    }
    val engineBusy = recorder?.busy == true
    val busy = engineBusy || restartPending
    BackHandler(enabled = busy) { if (recorder?.canDiscard == true) discardConfirm = true }
    val position = CompetitionTimerPosition.valueOf(timerPlacement)
    LaunchedEffect(recorder, position, overlayOptions, videoOrientation) {
        if (recorder?.busy == false) {
            recorder.selectTimerPosition(position)
            recorder.selectOverlayOptions(overlayOptions)
            recorder.selectVideoOrientation(videoOrientation)
        }
    }
    val simpleKind = CompetitionTimerKind.valueOf(timing)
    val kind = customClock?.let(CompetitionClock::timerKind) ?: simpleKind
    val timerDuration =
        when {
            customClock != null -> CompetitionClock.durationMillis(customClock)
            kind == workout.timerKind && workout.durationMillis != null -> workout.durationMillis
            else -> durationMinutes.toLongOrNull()?.takeIf { it in 1..60 }?.times(60_000)
        }
    val timerValid =
        if (customClock != null) {
            CompetitionClock.fitsRecording(customClock)
        } else {
            kind != CompetitionTimerKind.UNKNOWN &&
                (kind != CompetitionTimerKind.COUNT_DOWN || timerDuration in 1..MAX_RECORDING_MILLIS)
        }
    val namedWorkout = workout.copy(title = workoutTitle.trim())

    fun startTake() {
        recorder?.start(
            athlete,
            athleteCategory,
            namedWorkout,
            kind,
            if (customClock != null || kind == CompetitionTimerKind.COUNT_DOWN) timerDuration else null,
            !silent,
            position,
            customClock,
            customClock == null || clockSound,
            overlayOptions,
        )
    }
    if (timerSheet) {
        OpenTrainingSheet(
            title = stringResource(R.string.competition_timer_setup),
            onClose = { timerSheet = false },
            closeLabel = stringResource(R.string.competition_close),
            tag = "competition-timer-sheet",
        ) {
            Text(stringResource(R.string.competition_timer_setup_note), style = MaterialTheme.typography.bodySmall)
            WorkoutClockSetupForm(
                clockForm,
                spanish,
                tagPrefix = "competition-clock",
                maxTrainingSeconds = MAX_RECORDING_MILLIS / 1000,
            )
            val candidate = clockForm.config()?.takeIf(CompetitionClock::fitsRecording)
            Button(
                onClick = {
                    clockSetup = candidate?.let(CompetitionClock::encode)
                    clockSound = clockForm.sound
                    timerTouched = true
                    timerSheet = false
                },
                enabled = candidate != null,
                modifier = Modifier.fillMaxWidth().testTag("competition-clock-apply"),
            ) { Text(stringResource(R.string.competition_timer_apply)) }
            if (customClock != null) {
                TextButton(
                    onClick = {
                        clockSetup = null
                        timerTouched = true
                        timerSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().testTag("competition-clock-remove"),
                ) { Text(stringResource(R.string.competition_timer_remove)) }
            }
        }
    }
    if (advanced && recorder != null) {
        OpenTrainingSheet(
            title = stringResource(R.string.competition_options_title),
            onClose = { advanced = false },
            closeLabel = stringResource(R.string.competition_close),
            tag = "competition-options-sheet",
        ) {
            Text(
                if (recorder.selectedQuality.isEmpty()) {
                    stringResource(R.string.competition_no_quality)
                } else {
                    stringResource(R.string.competition_quality, recorder.selectedQuality)
                },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                recorder.qualities.forEach { quality ->
                    TextButton(onClick = { recorder.selectQuality(quality) }) { Text(quality) }
                }
            }
            if (recorder.selectedQuality == "720p") {
                Text(stringResource(R.string.competition_720_warning), color = MaterialTheme.colorScheme.error)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(silent, { silent = it }, modifier = Modifier.testTag("competition-silent"))
                Text(stringResource(R.string.competition_silent))
            }
            if (silent) Text(stringResource(R.string.competition_audio_warning), color = MaterialTheme.colorScheme.error)
            CompetitionOverlayControls(
                stringResource(R.string.competition_timer_position),
                "competition",
                position,
                overlayOptions.timerSize,
                timerBackground,
                { timerPlacement = it.name },
                { timerSize = it.name },
                { timerBackground = it },
            )
            CompetitionOverlayControls(
                stringResource(R.string.competition_identity_overlay),
                "competition-identity",
                overlayOptions.identityPosition,
                overlayOptions.identitySize,
                identityBackground,
                { identityPlacement = it.name },
                { identitySize = it.name },
                { identityBackground = it },
            )
            Text(stringResource(R.string.competition_position_note), style = MaterialTheme.typography.bodySmall)
        }
    }
    LaunchedEffect(engineBusy, restartPending, recorder?.discarded, recorder?.ready, recorder?.error) {
        if (!engineBusy) {
            discardConfirm = false
            restartConfirm = false
            if (restartPending) {
                if (recorder?.discarded != true || recorder.error != null) {
                    restartPending = false
                } else if (recorder.ready && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    restartPending = false
                    startTake()
                }
            }
        }
    }
    val view = LocalView.current
    DisposableEffect(busy, view) {
        val controller = WindowCompat.getInsetsController(activity.window, view)
        val priorBehavior = controller.systemBarsBehavior
        if (busy) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (busy) {
                controller.systemBarsBehavior = priorBehavior
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    if (showInfo) {
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text(stringResource(R.string.competition_recording_info)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        R.string.competition_limits,
                        R.string.competition_clock_note,
                        R.string.competition_position_note,
                        R.string.competition_countdown_audio_note,
                        R.string.competition_audio,
                    ).forEach { Text(stringResource(it)) }
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }, modifier = Modifier.testTag("competition-info-close")) {
                    Text(stringResource(R.string.competition_close))
                }
            },
        )
    }
    if ((restartConfirm || discardConfirm) && engineBusy) {
        val restart = restartConfirm
        AlertDialog(
            onDismissRequest = {
                restartConfirm = false
                discardConfirm = false
            },
            title = { Text(stringResource(if (restart) R.string.competition_restart else R.string.competition_discard)) },
            text = { Text(stringResource(if (restart) R.string.competition_restart_note else R.string.competition_discard_note)) },
            confirmButton = {
                TextButton(onClick = {
                    restartConfirm = false
                    discardConfirm = false
                    restartPending = restart
                    recorder?.discard()
                }, modifier = Modifier.testTag(if (restart) "competition-confirm-restart" else "competition-confirm-discard")) {
                    Text(stringResource(if (restart) R.string.competition_restart else R.string.competition_discard))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        restartConfirm = false
                        discardConfirm = false
                    },
                    modifier = Modifier.testTag("competition-keep-recording"),
                ) { Text(stringResource(R.string.competition_keep_recording)) }
            },
        )
    }
    val setupControls: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp).testTag("competition-setup-panel"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!busy) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.competition_title),
                        Modifier.weight(1f),
                        style = if (landscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                    )
                    IconButton(onClick = { showInfo = true }, modifier = Modifier.testTag("competition-info")) {
                        Icon(Icons.Default.Info, stringResource(R.string.competition_recording_info))
                    }
                    IconButton(onClick = onClose, modifier = Modifier.testTag("competition-close")) {
                        Icon(Icons.Default.Close, stringResource(R.string.competition_close))
                    }
                }
                if (!recovered) Text(stringResource(R.string.competition_recovering))
                recoveryError?.let {
                    Text(
                        stringResource(R.string.competition_recovery_error, it),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (!cameraGranted) Text(stringResource(R.string.competition_permission_help))
                if (!cameraGranted || (!microphoneGranted && !silent)) {
                    Button(
                        onClick = { permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)) },
                        modifier = Modifier.testTag("competition-permissions"),
                    ) {
                        Text(stringResource(R.string.competition_permissions))
                    }
                }
                Text(
                    stringResource(
                        R.string.competition_orientation_auto,
                        stringResource(if (landscape) R.string.competition_landscape else R.string.competition_portrait),
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.testTag("competition-orientation-auto"),
                )
                Text(stringResource(R.string.competition_orientation_note), style = MaterialTheme.typography.bodySmall)
            }
            if (!busy) {
                OutlinedTextField(
                    workoutTitle,
                    { workoutTitle = it.take(160) },
                    label = { Text(stringResource(R.string.competition_workout_name)) },
                    modifier = Modifier.fillMaxWidth().testTag("competition-workout-name"),
                    singleLine = true,
                    isError = workoutTitle.trim().length !in 1..160,
                    supportingText = {
                        if (workoutTitle.trim().length !in 1..160) Text(stringResource(R.string.competition_required_name))
                    },
                )
                OutlinedTextField(
                    athlete,
                    { athlete = it.take(80) },
                    label = { Text(stringResource(R.string.competition_athlete)) },
                    modifier = Modifier.fillMaxWidth().testTag("competition-athlete"),
                    enabled = !busy,
                    singleLine = true,
                    isError = athlete.trim().length !in 1..80,
                    supportingText = {
                        if (athlete.trim().length !in 1..80) Text(stringResource(R.string.competition_required_name))
                    },
                )
                OutlinedTextField(athleteCategory, {
                    athleteCategory = it.take(80)
                }, label = {
                    Text(
                        stringResource(R.string.competition_category),
                    )
                }, modifier = Modifier.fillMaxWidth().testTag("competition-category"), enabled = !busy, singleLine = true)
                FlowRow {
                    TextButton(onClick = {
                        timing = CompetitionTimerKind.COUNT_UP.name
                        clockSetup = null
                        timerTouched = true
                    }, modifier = Modifier.testTag("competition-count-up"), enabled = !busy) {
                        Text(
                            "${if (customClock == null && kind == CompetitionTimerKind.COUNT_UP) "✓ " else ""}${stringResource(
                                R.string.competition_count_up,
                            )}",
                        )
                    }
                    TextButton(onClick = {
                        timing = CompetitionTimerKind.COUNT_DOWN.name
                        clockSetup = null
                        timerTouched = true
                    }, modifier = Modifier.testTag("competition-count-down"), enabled = !busy) {
                        Text(
                            "${if (customClock == null && kind == CompetitionTimerKind.COUNT_DOWN) "✓ " else ""}${stringResource(
                                R.string.competition_count_down,
                            )}",
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        customClock?.let(clockForm::load)
                        if (customClock != null) clockForm.sound = clockSound
                        timerSheet = true
                    },
                    modifier = Modifier.fillMaxWidth().testTag("competition-timer-config"),
                ) {
                    Icon(Icons.Default.Settings, null)
                    Text(stringResource(R.string.competition_timer_config), Modifier.padding(start = 8.dp))
                }
                customClock?.let {
                    Text(
                        stringResource(R.string.competition_timer_custom, it.summary(spanish)),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("competition-timer-summary"),
                    )
                }
                if (customClock == null &&
                    kind == CompetitionTimerKind.COUNT_DOWN &&
                    !(kind == workout.timerKind && workout.durationMillis != null)
                ) {
                    OutlinedTextField(
                        durationMinutes,
                        {
                            durationMinutes = it.filter(Char::isDigit).take(2)
                            timerTouched = true
                        },
                        label = { Text(stringResource(R.string.competition_duration)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        enabled = !busy,
                    )
                }
                TextButton(onClick = { advanced = true }, modifier = Modifier.testTag("competition-options")) {
                    Icon(Icons.Default.MoreVert, null)
                    Text(stringResource(R.string.competition_options), Modifier.padding(start = 8.dp))
                }
                if (customClock == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(countdown, { countdown = it }, modifier = Modifier.testTag("competition-countdown"), enabled = !busy)
                        Text(stringResource(R.string.competition_countdown))
                    }
                }
            }
            recorder?.let { engine ->
                engine.error?.let {
                    Text(stringResource(R.string.competition_error, it), color = MaterialTheme.colorScheme.error)
                    if (!busy && engine.selectedQuality.isNotBlank()) {
                        TextButton(
                            onClick = { engine.selectQuality(engine.selectedQuality) },
                        ) { Text(stringResource(R.string.competition_reload)) }
                    }
                }
                if (engine.audioCueUnavailable) {
                    Text(stringResource(R.string.competition_cue_unavailable), color = MaterialTheme.colorScheme.error)
                }
                if (!busy) {
                    Button(
                        onClick = { startTake() },
                        modifier = Modifier.testTag("competition-start-recording"),
                        enabled =
                            canStartCompetitionRecording(
                                engine.ready && engine.videoOrientation == videoOrientation,
                                cameraGranted,
                                microphoneGranted,
                                silent,
                                timerValid,
                                workoutTitle,
                                athlete,
                                athleteCategory,
                            ),
                    ) { Text(stringResource(R.string.competition_start_recording)) }
                }
            }
            if (!busy) {
                Text(stringResource(R.string.competition_attempts), style = MaterialTheme.typography.titleMedium)
                attempts.forEach { attempt ->
                    Text(
                        listOf(
                            attempt.athlete,
                            attempt.category,
                            attempt.workout.title,
                            attempt.quality,
                        ).filter(String::isNotBlank).joinToString(" · "),
                    )
                    if (attempt.pauseCount > 0) {
                        Text(
                            stringResource(R.string.competition_paused_take),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Text(
                        when (attempt.state) {
                            AttemptState.SAVED -> stringResource(R.string.competition_saved)
                            AttemptState.INTERRUPTED -> stringResource(R.string.competition_interrupted, attempt.detail.orEmpty())
                            else -> stringResource(R.string.competition_failed, attempt.detail.orEmpty())
                        },
                    )
                    if (attempt.published && attempt.videoUri != null) {
                        TextButton(onClick = { review = attempt }, modifier = Modifier.testTag("competition-review-${attempt.id}")) {
                            Text(stringResource(R.string.competition_review))
                        }
                    }
                }
                TextButton(onClick = onClose) { Text(stringResource(R.string.competition_close)) }
            }
        }
    }
    val recordingControls: @Composable () -> Unit = {
        if (busy && recorder != null) {
            val engine = recorder
            Column(
                Modifier.fillMaxWidth().background(Color.Black).verticalScroll(rememberScrollState())
                    .padding(12.dp).testTag("competition-recording-controls"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                engine.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text(
                    if (engine.paused) {
                        stringResource(R.string.competition_video_paused)
                    } else {
                        stringResource(R.string.competition_video_time, timerText(engine.videoMillis))
                    },
                    color = Color.White,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { engine.togglePause() },
                        enabled = engine.recording && !engine.pauseChanging,
                        modifier = Modifier.testTag("competition-pause-recording"),
                    ) {
                        Text(stringResource(if (engine.paused) R.string.competition_resume_video else R.string.competition_pause_video))
                    }
                    TextButton(
                        onClick = { restartConfirm = true },
                        enabled = engine.recording && engine.canDiscard,
                        modifier = Modifier.testTag("competition-restart-recording"),
                    ) {
                        Text(stringResource(R.string.competition_restart))
                    }
                    TextButton(
                        onClick = { discardConfirm = true },
                        enabled = engine.canDiscard,
                        modifier = Modifier.testTag("competition-discard-recording"),
                    ) {
                        Text(stringResource(R.string.competition_discard))
                    }
                    TextButton(
                        onClick = { engine.stop() },
                        enabled = engine.recording,
                        modifier = Modifier.testTag("competition-stop-recording"),
                    ) {
                        Text(stringResource(R.string.competition_stop_recording))
                    }
                }
                if (engine.reading.phase == ClockPhase.READY) {
                    Button(
                        onClick = { engine.startWorkout(engine.configuredCountdownMillis ?: if (countdown) 10_000 else 0) },
                        modifier = Modifier.testTag("competition-start-workout"),
                        enabled = engine.recording && !engine.paused,
                    ) { Text(stringResource(R.string.competition_start_workout)) }
                } else if (engine.reading.phase in setOf(ClockPhase.RUNNING, ClockPhase.COUNTDOWN)) {
                    TextButton(
                        onClick = engine::finishWorkout,
                        modifier = Modifier.testTag("competition-finish-workout"),
                        enabled = engine.recording && !engine.paused,
                    ) { Text(stringResource(R.string.competition_finish_workout)) }
                }
                if (!engine.recording) Text(stringResource(R.string.competition_finalizing), color = Color.White)
                if (engine.audioCueUnavailable) Text(stringResource(R.string.competition_cue_unavailable), color = Color.White)
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().testTag("competition-layout")) {
        val controlsWidth = (maxWidth * .30f).coerceIn(240.dp, 320.dp)
        if (landscape && maxWidth >= 600.dp) {
            Row(Modifier.fillMaxSize()) {
                CompetitionCameraPreview(recorder, busy, Modifier.weight(1f).fillMaxHeight())
                Box(Modifier.width(controlsWidth).fillMaxHeight()) {
                    if (busy) recordingControls() else setupControls()
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                CompetitionCameraPreview(
                    recorder,
                    busy,
                    if (busy) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().height(220.dp),
                )
                Box(if (busy) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().weight(1f)) {
                    if (busy) recordingControls() else setupControls()
                }
            }
        }
    }
    review?.let { attempt ->
        ReviewVideo(
            attempt,
            onClose = { review = null },
            onLink = {
                review = null
                onLinkResult(attempt)
            },
        )
    }
}

@Composable
private fun CompetitionCameraPreview(
    recorder: CompetitionRecorder?,
    busy: Boolean,
    modifier: Modifier,
) {
    val frame = modifier.background(Color.Black).testTag(if (busy) "competition-fullscreen-camera" else "competition-preview")
    if (recorder == null) {
        Box(frame)
    } else {
        AndroidView(
            factory = { context ->
                PreviewView(context).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FIT_CENTER
                }
            },
            update = { recorder.attach(it) },
            modifier = frame,
        )
    }
}

@Composable
private fun ReviewVideo(
    attempt: CompetitionAttempt,
    onClose: () -> Unit,
    onLink: () -> Unit,
) {
    val context = LocalContext.current
    var prepared by remember(attempt.id) { mutableStateOf(false) }
    var reviewed by remember(attempt.id) { mutableStateOf(false) }
    var failure by remember(attempt.id) { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<VideoView?>(null) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player?.pause() }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            player?.stopPlayback()
        }
    }
    Dialog(onDismissRequest = onClose) {
        Surface {
            Column(Modifier.padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.competition_review))
                if (attempt.state == AttemptState.INTERRUPTED) {
                    Text(
                        stringResource(R.string.competition_interrupted, attempt.detail.orEmpty()),
                    )
                }
                if (!attempt.audio) Text(stringResource(R.string.competition_audio_warning))
                if (attempt.pauseCount > 0) Text(stringResource(R.string.competition_paused_take))
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            player = this
                            setMediaController(MediaController(ctx).also { it.setAnchorView(this) })
                            setOnPreparedListener {
                                prepared = true
                                start()
                            }
                            setOnErrorListener { _, what, extra ->
                                failure = "MediaPlayer $what/$extra"
                                prepared = false
                                true
                            }
                            try {
                                setVideoURI(Uri.parse(attempt.videoUri))
                            } catch (error: Exception) {
                                failure = error.message
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                )
                failure?.let { Text(stringResource(R.string.competition_playback_error, it), color = MaterialTheme.colorScheme.error) }
                Text(
                    attempt.resultId?.let { stringResource(R.string.competition_result, it) }
                        ?: stringResource(R.string.competition_no_result),
                )
                Row {
                    Checkbox(reviewed, { reviewed = it }, modifier = Modifier.testTag("competition-reviewed"), enabled = prepared)
                    Text(stringResource(R.string.competition_reviewed))
                }
                Button(
                    onClick = {
                        try {
                            val uri = Uri.parse(attempt.videoUri)
                            context.contentResolver.openFileDescriptor(uri, "r")?.use { check(it.statSize > 0) }
                                ?: error("Saved video missing")
                            val intent =
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "video/mp4"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    clipData = ClipData.newRawUri("Competition video", uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                            context.startActivity(Intent.createChooser(intent, context.getString(R.string.competition_share)))
                        } catch (error: Exception) {
                            failure = error.message ?: error.javaClass.simpleName
                        }
                    },
                    enabled = reviewed && prepared,
                ) { Text(stringResource(R.string.competition_share)) }
                if (attempt.workout.payload != null) {
                    Button(onClick = onLink, modifier = Modifier.testTag("competition-link-result"), enabled = reviewed && prepared) {
                        Text(stringResource(R.string.competition_link))
                    }
                }
                TextButton(onClick = onClose) { Text(stringResource(R.string.competition_close)) }
            }
        }
    }
}

private fun Context.activity(): Activity =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> error("CompetitionScreen requires an Activity context")
    }
