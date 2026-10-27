package dev.trainingplus.feature.workouts

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.designsystem.OpenTrainingLogo
import dev.trainingplus.core.designsystem.OpenTrainingPalette
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.WorkoutClock
import dev.trainingplus.core.domain.WorkoutClockConfig
import dev.trainingplus.core.domain.WorkoutClockPhase
import dev.trainingplus.feature.competition.WorkoutClockSetupForm
import dev.trainingplus.feature.competition.label
import dev.trainingplus.feature.competition.rememberWorkoutClockSetupState

private tailrec fun Context.clockActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.takeUnless { it === this }?.clockActivity()
        else -> null
    }

@Composable
internal fun WorkoutClockScreen(
    spanish: Boolean,
    palette: OpenTrainingPalette,
    close: () -> Unit,
) {
    val model: WorkoutClockViewModel = viewModel()
    val activity = requireNotNull(LocalContext.current.clockActivity())
    DisposableEffect(model, activity) {
        onDispose {
            if (!activity.isChangingConfigurations) model.pause()
        }
    }
    val setup = rememberWorkoutClockSetupState()
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    val configuration = model.config

    fun requestClose() {
        if (configuration != null) confirm = "close" else close()
    }
    BackHandler { requestClose() }
    if (confirm != null) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(wording(spanish, "End this timer?", "¿Terminar este temporizador?")) },
            text = { Text(wording(spanish, "The current clock will be reset.", "El reloj actual se reiniciará.")) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val exit = confirm == "close"
                        confirm = null
                        model.reset()
                        if (exit) close()
                    },
                    modifier = Modifier.testTag("clock-confirm-stop"),
                ) { Text(wording(spanish, "End timer", "Terminar temporizador")) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = null }) { Text(wording(spanish, "Keep timer", "Continuar")) }
            },
        )
    }
    if (configuration != null) {
        MaterialTheme(colorScheme = palette.colorScheme(true)) {
            RunningWorkoutClock(configuration, model, spanish, setup.sound, { requestClose() }, { confirm = "stop" })
        }
        return
    }
    Surface(Modifier.fillMaxSize().testTag("clock-setup")) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    wording(spanish, "Workout timer", "Temporizador"),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineMedium,
                )
                IconButton(onClick = close) { Icon(Icons.Default.Close, wording(spanish, "Close timer", "Cerrar temporizador")) }
            }
            WorkoutClockSetupForm(setup, spanish)
            val config = setup.config()
            Button(
                enabled = config != null,
                onClick = { config?.let(model::start) },
                modifier = Modifier.fillMaxWidth().testTag("clock-start"),
            ) { Text(wording(spanish, "Start timer", "Iniciar temporizador")) }
            Text(
                wording(
                    spanish,
                    "Stays awake while running. Leaving the app pauses the timer. This timer does not log a workout.",
                    "La pantalla permanece encendida. Salir de la app pausa el reloj. Este temporizador no registra entrenamientos.",
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun RunningWorkoutClock(
    config: WorkoutClockConfig,
    model: WorkoutClockViewModel,
    spanish: Boolean,
    sound: Boolean,
    close: () -> Unit,
    stop: () -> Unit,
) {
    val view = LocalView.current
    val activity = requireNotNull(LocalContext.current.clockActivity())
    val owner = LocalLifecycleOwner.current
    val frame = WorkoutClock.frame(config, model.elapsedMs)
    var audioError by remember { mutableStateOf<String?>(null) }
    var audio by remember { mutableStateOf<ToneGenerator?>(null) }
    DisposableEffect(view, owner) {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, view)
        val insets = ViewCompat.getRootWindowInsets(view)
        val statusVisible = insets?.isVisible(WindowInsetsCompat.Type.statusBars()) != false
        val navVisible = insets?.isVisible(WindowInsetsCompat.Type.navigationBars()) != false
        val previousBehavior = controller.systemBarsBehavior
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP && !activity.isChangingConfigurations) model.pause()
            }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            controller.systemBarsBehavior = previousBehavior
            if (statusVisible) controller.show(WindowInsetsCompat.Type.statusBars())
            if (navVisible) controller.show(WindowInsetsCompat.Type.navigationBars())
        }
    }
    DisposableEffect(view, model.running) {
        val previousAwake = view.keepScreenOn
        view.keepScreenOn = model.running
        onDispose { view.keepScreenOn = previousAwake }
    }
    DisposableEffect(sound, owner) {
        fun release() {
            audio?.release()
            audio = null
        }

        fun acquire() {
            if (sound && audio == null) {
                try {
                    audio = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
                } catch (error: RuntimeException) {
                    audioError = wording(spanish, "Timer audio unavailable", "Sonido no disponible") + ": ${error.message}"
                }
            }
        }
        acquire()
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) release()
                if (event == Lifecycle.Event.ON_START) acquire()
            }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            release()
        }
    }
    var previousCue by remember { mutableStateOf("") }
    val cue = if (frame.phase == WorkoutClockPhase.PREPARE) "prepare-${frame.displaySeconds}" else "${frame.phase}-${frame.round}"
    LaunchedEffect(cue, model.running) {
        if (cue != previousCue && (model.running || frame.phase == WorkoutClockPhase.FINISHED)) {
            previousCue = cue
            audio?.let {
                val accepted =
                    it.startTone(
                        if (frame.phase == WorkoutClockPhase.PREPARE) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_ACK,
                        if (frame.phase == WorkoutClockPhase.PREPARE) 100 else 300,
                    )
                if (!accepted) audioError = wording(spanish, "Timer audio unavailable", "Sonido no disponible")
            }
        }
    }
    val accent =
        when (frame.phase) {
            WorkoutClockPhase.PREPARE -> Color(0xFFF6CF65)
            WorkoutClockPhase.REST -> Color(0xFF75E6BC)
            else -> MaterialTheme.colorScheme.primary
        }
    val phase =
        when {
            !model.running && frame.phase != WorkoutClockPhase.FINISHED -> wording(spanish, "PAUSED", "EN PAUSA")
            frame.phase == WorkoutClockPhase.PREPARE -> wording(spanish, "GET READY", "PREPÁRATE")
            frame.phase == WorkoutClockPhase.REST -> wording(spanish, "REST", "DESCANSO")
            frame.phase == WorkoutClockPhase.FINISHED -> wording(spanish, "COMPLETE", "COMPLETADO")
            else -> wording(spanish, "WORK", "TRABAJO")
        }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.radialGradient(listOf(accent.copy(alpha = .16f), Color(0xFF080E17))))
            .safeDrawingPadding().testTag("clock-fullscreen"),
    ) {
        val ringSize = minOf(maxWidth * .88f, maxHeight * .68f)
        val clockSize = minOf(maxWidth.value / 4.0f, maxHeight.value / 4.5f) / LocalDensity.current.fontScale
        Row(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(config.mode.label(spanish), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = accent)
            IconButton(onClick = close, modifier = Modifier.testTag("clock-close")) {
                Icon(Icons.Default.Close, wording(spanish, "Close timer", "Cerrar temporizador"))
            }
        }
        Box(Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { frame.progress },
                modifier = Modifier.size(ringSize),
                color = accent,
                trackColor = accent.copy(alpha = .1f),
                strokeWidth = 4.dp,
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(phase, color = accent, style = MaterialTheme.typography.labelLarge, modifier = Modifier.testTag("clock-phase"))
                Text(
                    ScoreRules.clock(frame.displaySeconds),
                    color = Color.White,
                    fontSize = clockSize.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = MaterialTheme.typography.displayLarge.fontFamily,
                    modifier = Modifier.testTag("clock-digits"),
                )
                if (config.intervalMode) {
                    Text(
                        wording(
                            spanish,
                            "ROUND ${frame.round} / ${config.effectiveRounds}",
                            "RONDA ${frame.round} / ${config.effectiveRounds}",
                        ),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.testTag("clock-round"),
                    )
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            audioError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (frame.phase != WorkoutClockPhase.FINISHED) {
                    TextButton(
                        onClick = { if (model.running) model.pause() else model.resume() },
                        modifier = Modifier.testTag("clock-pause"),
                    ) {
                        Text(if (model.running) wording(spanish, "Pause", "Pausar") else wording(spanish, "Resume", "Reanudar"))
                    }
                } else {
                    TextButton(onClick = { model.start(config) }, modifier = Modifier.testTag("clock-restart")) {
                        Text(wording(spanish, "Restart", "Reiniciar"))
                    }
                }
                TextButton(onClick = stop, modifier = Modifier.testTag("clock-stop")) {
                    Text(wording(spanish, "Stop", "Detener"))
                }
            }
            OpenTrainingLogo()
        }
    }
}
