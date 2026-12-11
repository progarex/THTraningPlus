package dev.trainingplus.feature.competition

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.hardware.display.DisplayManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.StatFs
import android.os.SystemClock
import android.util.Rational
import android.view.View
import android.view.WindowManager
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.effects.Frame
import androidx.camera.effects.OverlayEffect
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.AudioStats
import androidx.camera.video.FileDescriptorOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import dev.trainingplus.core.domain.WorkoutClockConfig
import java.util.UUID
import java.util.concurrent.Executor

internal data class OverlayLabels(
    val athlete: String = "",
    val category: String = "",
    val workout: String = "",
    val phases: List<String> = listOf("Ready", "Countdown", "Running", "Finished"),
    val intervalLabels: List<String> = listOf("Round", "Work", "Rest", "Complete"),
)

internal class CompetitionRecorder(
    private val context: Context,
    private val activity: Activity,
    private val owner: LifecycleOwner,
    private val store: CompetitionAttemptStore,
    private val onDiscarded: () -> Unit = {},
    private val onSaved: (CompetitionAttempt) -> Unit,
) {
    private companion object {
        // CameraX returns input surfaces asynchronously, after an activity/effect has closed.
        val overlayHandler by lazy {
            Handler(HandlerThread("competition-overlay").apply { start() }.looper)
        }
    }

    private val lifecycleObserver =
        LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) stop("APP_BACKGROUNDED")
        }

    init {
        owner.lifecycle.addObserver(lifecycleObserver)
    }

    var ready by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var recording by mutableStateOf(false)
        private set
    var paused by mutableStateOf(false)
        private set
    var pauseChanging by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var qualities by mutableStateOf<List<String>>(emptyList())
        private set
    var selectedQuality by mutableStateOf("")
        private set
    var saved by mutableStateOf<CompetitionAttempt?>(null)
        private set
    var discarded by mutableStateOf(false)
        private set
    val canDiscard: Boolean get() = busy && stopReason == null
    var reading by mutableStateOf(ClockReading(ClockPhase.READY, 0, 0))
        private set
    var videoMillis by mutableStateOf(0L)
        private set
    var timerPosition by mutableStateOf(CompetitionTimerPosition.TOP_LEFT)
        private set
    var videoOrientation by mutableStateOf(
        if (context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            CompetitionVideoOrientation.LANDSCAPE
        } else {
            CompetitionVideoOrientation.PORTRAIT
        },
    )
        private set
    var audioCueUnavailable by mutableStateOf(false)
        private set

    @Volatile var labels = OverlayLabels()

    /** Saved quality chosen on the first camera bind when this camera supports it; otherwise the best available. */
    var preferredQuality: String? = null

    @Volatile private var overlayPosition = CompetitionTimerPosition.TOP_LEFT

    @Volatile private var overlayOptions = CompetitionOverlayOptions()
    private val overlayRenderer = CompetitionOverlayRenderer(context)
    private val countdownAudio = WorkoutCountdownAudio { audioCueUnavailable = true }
    private val main = Handler(Looper.getMainLooper())
    private val executor: Executor = ContextCompat.getMainExecutor(context)
    private val displayManager = context.getSystemService(DisplayManager::class.java)

    @Volatile private var clock = FrameClock()

    @Volatile private var clockSetup: WorkoutClockConfig? = null
    private var cues = true
    private var provider: ProcessCameraProvider? = null
    private var preview: Preview? = null
    private var capture: VideoCapture<Recorder>? = null
    private var effect: OverlayEffect? = null
    private var active: Recording? = null
    private var descriptor: ParcelFileDescriptor? = null
    private var attempt: CompetitionAttempt? = null
    private var leaseId: String? = null
    private var stopReason by mutableStateOf<String?>(null)
    @Volatile private var disposed = false
    @Volatile private var bindingGeneration = 0L
    private var released = false
    private var watchingDisplay = false
    private var priorOrientation: Int? = null
    private var wasKeepAwake = false
    private var foregroundLocked = false
    private var startedWorkout = false
    private var finishedWorkout = false
    private var latestStatusNanos = 0L
    private var recordingStartHostNanos = 0L
    private var lastJournalNanos = 0L
    private var view: PreviewView? = null
    private var frameReady = false
    private var previewStreaming = false
    private val previewStreamObserver =
        Observer<PreviewView.StreamState> { state ->
            previewStreaming = state == PreviewView.StreamState.STREAMING
            ready = !disposed && frameReady && previewStreaming && error == null
        }
    private val displayListener =
        object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit

            override fun onDisplayRemoved(displayId: Int) = Unit

            override fun onDisplayChanged(displayId: Int) {
                val display = view?.display ?: return
                if (disposed || display.displayId != displayId || capture?.targetRotation == display.rotation) return
                if (busy) {
                    stop("ORIENTATION_CHANGED")
                } else if (selectedQuality.isNotEmpty()) {
                    selectQuality(selectedQuality)
                }
            }
        }
    private val previewAttachmentObserver =
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                prepareCamera(view as PreviewView)
            }

            override fun onViewDetachedFromWindow(view: View) {
                ready = false
            }
        }

    @Volatile private var intervalTimeline: IntervalTimeline? = null

    @Volatile private var discontinuous = false

    fun selectTimerPosition(position: CompetitionTimerPosition) {
        check(!busy) { "Timer placement is locked for the entire recording" }
        timerPosition = position
        overlayPosition = position
    }

    fun selectOverlayOptions(options: CompetitionOverlayOptions) {
        check(!busy) { "Overlay options are locked for the entire recording" }
        overlayOptions = options
    }

    fun selectVideoOrientation(orientation: CompetitionVideoOrientation) {
        check(!busy) { "Video orientation is locked for the entire recording" }
        if (videoOrientation == orientation) return
        videoOrientation = orientation
        ready = false
        if (selectedQuality.isNotEmpty()) selectQuality(selectedQuality)
    }

    fun attach(previewView: PreviewView) {
        if (disposed || view === previewView) return
        view?.removeOnAttachStateChangeListener(previewAttachmentObserver)
        view?.previewStreamState?.removeObserver(previewStreamObserver)
        view = previewView
        frameReady = false
        previewStreaming = false
        ready = false
        previewView.previewStreamState.observe(owner, previewStreamObserver)
        if (!watchingDisplay) {
            displayManager.registerDisplayListener(displayListener, main)
            watchingDisplay = true
        }
        previewView.addOnAttachStateChangeListener(previewAttachmentObserver)
        // AndroidView's factory runs before the view has a display.
        if (previewView.isAttachedToWindow) prepareCamera(previewView)
    }

    private fun prepareCamera(previewView: PreviewView) {
        if (disposed || busy) return
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!disposed && view === previewView && previewView.isAttachedToWindow && !busy) {
                try {
                    provider = future.get()
                    val info =
                        CameraSelector.DEFAULT_BACK_CAMERA.filter(provider!!.availableCameraInfos).firstOrNull()
                            ?: error("No rear camera available")
                    val supported = Recorder.getVideoCapabilities(info).getSupportedQualities(DynamicRange.SDR)
                    qualities =
                        buildList {
                            if (Quality.FHD in supported) add("1080p")
                            if (Quality.HD in supported) add("720p")
                        }
                    check(qualities.isNotEmpty()) { "Rear camera does not support 1080p or 720p recording" }
                    selectQuality(preferredQuality?.takeIf { it in qualities } ?: qualities.first())
                } catch (failure: Exception) {
                    fail(failure)
                }
            }
        }, executor)
    }

    fun selectQuality(quality: String) {
        if (disposed) return
        check(!busy)
        require(quality in qualities)
        ready = false
        frameReady = false
        error = null
        selectedQuality = quality
        try {
            unbind()
            val generation = bindingGeneration
            val frameClock = FrameClock()
            clock = frameClock
            val previewView = checkNotNull(view)
            // A pending provider callback must not bind a detached preview.
            if (!previewView.isAttachedToWindow) return
            val targetRotation = checkNotNull(previewView.display) { "Camera preview has no display" }.rotation
            val p = Preview.Builder().setTargetRotation(targetRotation).build()
            p.setSurfaceProvider(previewView.surfaceProvider)
            val recorder =
                Recorder.Builder()
                    .setQualitySelector(QualitySelector.from(if (quality == "1080p") Quality.FHD else Quality.HD))
                    .build()
            val video = VideoCapture.Builder(recorder).setTargetRotation(targetRotation).build()
            val overlay =
                OverlayEffect(
                    CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE,
                    0,
                    overlayHandler,
                ) { failure -> main.post { if (ownsBinding(generation)) fail(failure) } }
            var firstFrame = true
            overlay.setOnDrawListener { frame ->
                if (!ownsBinding(generation)) return@setOnDrawListener false
                try {
                    draw(frame, frameClock)
                    if (firstFrame) {
                        firstFrame = false
                        main.post {
                            if (ownsBinding(generation) && effect === overlay && view?.isAttachedToWindow == true && error == null) {
                                frameReady = true
                                ready = previewStreaming
                            }
                        }
                    }
                    true
                } catch (failure: Exception) {
                    main.post { if (ownsBinding(generation)) fail(failure) }
                    false
                }
            }
            preview = p
            capture = video
            effect = overlay
            val portrait = videoOrientation == CompetitionVideoOrientation.PORTRAIT
            val viewport = ViewPort.Builder(if (portrait) Rational(9, 16) else Rational(16, 9), targetRotation).build()
            val group = UseCaseGroup.Builder().setViewPort(viewport).addUseCase(p).addUseCase(video).addEffect(overlay).build()
            provider!!.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group)
        } catch (failure: Exception) {
            fail(failure)
        }
    }

    fun start(
        athlete: String,
        category: String,
        workout: CompetitionWorkoutSnapshot,
        timerKind: CompetitionTimerKind,
        timerDurationMillis: Long?,
        audio: Boolean,
        timerPosition: CompetitionTimerPosition = this.timerPosition,
        clockSetup: WorkoutClockConfig? = null,
        cues: Boolean = true,
        overlayOptions: CompetitionOverlayOptions = this.overlayOptions,
    ) {
        if (busy) return
        error = null
        saved = null
        discarded = false
        discontinuous = false
        try {
            check(ready && clock.hasFrame()) { "Wait for camera preview" }
            check(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                "Camera permission required"
            }
            check(
                !audio || ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            ) {
                "Microphone permission required; enable it or explicitly choose silent recording"
            }
            require(validCompetitionLabels(workout.title, athlete, category)) {
                "Athlete (1–80) and workout (1–160) are required; category is optional (max 80)"
            }
            check(freeBytes() >= MIN_FREE_BYTES) { "LOW_STORAGE" }
            selectTimerPosition(timerPosition)
            selectOverlayOptions(overlayOptions)
            countdownAudio.cancel()
            audioCueUnavailable = false
            intervalTimeline = IntervalTimeline.from(workout).takeIf { clockSetup == null }
            require(clockSetup == null || CompetitionClock.fitsRecording(clockSetup)) { "Timer must fit in a 60 minute recording" }
            this.clockSetup = clockSetup
            this.cues = cues
            clock.reset(timerKind, timerDurationMillis)
            startedWorkout = false
            finishedWorkout = false
            stopReason = null
            paused = false
            pauseChanging = false
            videoMillis = 0
            latestStatusNanos = 0
            lastJournalNanos = 0
            labels = labels.copy(athlete = athlete.trim(), category = category.trim(), workout = workout.title)
            val initial =
                CompetitionAttempt(
                    id = UUID.randomUUID().toString(),
                    athlete = athlete.trim(),
                    category = category.trim(),
                    workout = workout,
                    timerKind = timerKind,
                    timerDurationMillis = timerDurationMillis,
                    quality = selectedQuality,
                    audio = audio,
                    createdAtMillis = System.currentTimeMillis(),
                    state = AttemptState.PREPARING,
                    timerPosition = timerPosition,
                    clockSetup = clockSetup?.let(CompetitionClock::encode),
                    videoOrientation = videoOrientation,
                    overlayOptions = overlayOptions,
                )
            RecorderLease.acquire(initial.id)
            leaseId = initial.id
            attempt = initial
            store.save(initial)
            val uri = store.createPending(initial.id)
            attempt = initial.copy(videoUri = uri.toString())
            store.save(attempt!!)
            descriptor = checkNotNull(context.contentResolver.openFileDescriptor(uri, "rw")) { "Cannot open pending video" }
            val output =
                FileDescriptorOutputOptions.Builder(descriptor!!)
                    .setDurationLimitMillis(MAX_RECORDING_MILLIS)
                    .build()
            var pending = capture!!.output.prepareRecording(context, output)
            if (audio) pending = pending.withAudioEnabled()
            lockForeground()
            busy = true
            active = pending.start(executor, ::onEvent)
            main.post(monitor)
        } catch (failure: Exception) {
            fail(failure)
            if (active == null) {
                cleanupFailedAttempt(failure.message ?: failure.javaClass.simpleName)
                unlockForeground()
                busy = false
                RecorderLease.release(leaseId)
                leaseId = null
            }
        }
    }

    fun startWorkout(countdownMillis: Long = 10_000) {
        try {
            check(recording && !paused && !startedWorkout)
            val now = SystemClock.elapsedRealtimeNanos()
            clock.start(now, countdownMillis)
            startedWorkout = true
            reading = clock.current(now)
            attempt =
                attempt!!.copy(
                    workoutStarted = true,
                    countdownMillis = countdownMillis,
                    workoutStartOffsetMillis = (now - recordingStartHostNanos) / 1_000_000 + countdownMillis,
                )
            store.save(attempt!!)
            startCues()
        } catch (failure: Exception) {
            fail(failure)
        }
    }

    /** Pre-start configured in the timer setup (main-timer "prepare"); falls back to the simple 10 s toggle. */
    val configuredCountdownMillis: Long?
        get() = clockSetup?.prepareSeconds?.times(1000L)

    private fun startCues() {
        if (!cues) return
        val setup = clockSetup
        countdownAudio.start(clock, setup?.takeIf { it.intervalMode }?.let { config -> { CompetitionClock.phaseKey(config, it) } })
    }

    fun togglePause() {
        try {
            check(recording && stopReason == null && !pauseChanging)
            val take = checkNotNull(active)
            pauseChanging = true
            if (paused) {
                take.resume()
            } else {
                take.pause()
            }
        } catch (failure: Exception) {
            pauseChanging = false
            fail(failure)
        }
    }

    fun finishWorkout() {
        countdownAudio.cancel()
        clock.finish(SystemClock.elapsedRealtimeNanos())
        finishedWorkout = true
        reading = clock.current(SystemClock.elapsedRealtimeNanos())
        attempt = attempt?.copy(workoutFinished = true)
        try {
            attempt?.let(store::save)
        } catch (failure: Exception) {
            fail(failure)
        }
    }

    fun discard() = stop("DISCARDED", discard = true)

    fun stop(reason: String = "USER_STOP", discard: Boolean = false) {
        countdownAudio.cancel()
        if (!busy || stopReason != null) return
        stopReason = reason
        finishedWorkout =
            finishedWorkout || (startedWorkout && clock.current(SystemClock.elapsedRealtimeNanos()).phase == ClockPhase.FINISHED)
        clock.finish(SystemClock.elapsedRealtimeNanos())
        reading = clock.current(SystemClock.elapsedRealtimeNanos())
        recording = false
        try {
            attempt =
                attempt?.copy(
                    state = AttemptState.FINALIZING,
                    elapsedMillis = reading.elapsedMillis,
                    workoutStarted = startedWorkout,
                    workoutFinished = finishedWorkout,
                    recordingDurationMillis = videoMillis,
                    detail = reason,
                    discardRequested = discard,
                )
            attempt?.let(store::save)
        } catch (failure: Exception) {
            error = failure.message
        } finally {
            active?.stop()
        }
    }

    fun dispose() {
        countdownAudio.cancel()
        disposed = true
        if (busy) stop("SCREEN_CLOSED") else release()
    }

    private fun onEvent(event: VideoRecordEvent) {
        when (event) {
            is VideoRecordEvent.Start -> {
                recordingStartHostNanos = SystemClock.elapsedRealtimeNanos()
                if (stopReason == null) {
                    recording = true
                    try {
                        attempt = attempt!!.copy(state = AttemptState.RECORDING)
                        store.save(attempt!!)
                    } catch (failure: Exception) {
                        fail(failure)
                    }
                }
            }
            is VideoRecordEvent.Status -> {
                latestStatusNanos = event.recordingStats.recordedDurationNanos
                videoMillis = latestStatusNanos / 1_000_000
                if (stopReason == null && !paused && attempt?.audio == true &&
                    event.recordingStats.audioStats.audioState != AudioStats.AUDIO_STATE_ACTIVE
                ) {
                    error = "Original audio interrupted: state ${event.recordingStats.audioStats.audioState}"
                    stop("AUDIO_INTERRUPTED")
                }
                if (latestStatusNanos - lastJournalNanos >= 5_000_000_000 && stopReason == null) {
                    lastJournalNanos = latestStatusNanos
                    try {
                        attempt =
                            attempt?.copy(
                                elapsedMillis = clock.current(SystemClock.elapsedRealtimeNanos()).elapsedMillis,
                                recordingDurationMillis = videoMillis,
                            )
                        attempt?.let(store::save)
                    } catch (failure: Exception) {
                        fail(failure)
                    }
                }
            }
            is VideoRecordEvent.Pause -> {
                pauseChanging = false
                if (stopReason != null) return
                paused = true
                discontinuous = true
                countdownAudio.cancel()
                clock.pause(SystemClock.elapsedRealtimeNanos())
                reading = clock.current(SystemClock.elapsedRealtimeNanos())
                try {
                    attempt = attempt?.copy(pauseCount = (attempt?.pauseCount ?: 0) + 1)
                    attempt?.let(store::save)
                } catch (failure: Exception) {
                    fail(failure)
                }
            }
            is VideoRecordEvent.Resume -> {
                pauseChanging = false
                if (stopReason != null) return
                clock.resume(SystemClock.elapsedRealtimeNanos())
                paused = false
                if (clock.current(SystemClock.elapsedRealtimeNanos()).phase == ClockPhase.COUNTDOWN ||
                    (clockSetup?.intervalMode == true && clock.current(SystemClock.elapsedRealtimeNanos()).phase == ClockPhase.RUNNING)
                ) {
                    startCues()
                }
            }
            is VideoRecordEvent.Finalize -> finalize(event)
        }
    }

    private fun finalize(event: VideoRecordEvent.Finalize) {
        countdownAudio.cancel()
        main.removeCallbacks(monitor)
        if (stopReason == null) {
            finishedWorkout =
                finishedWorkout || (startedWorkout && clock.current(SystemClock.elapsedRealtimeNanos()).phase == ClockPhase.FINISHED)
        }
        clock.finish(SystemClock.elapsedRealtimeNanos())
        reading = clock.current(SystemClock.elapsedRealtimeNanos())
        try {
            active?.close()
            active = null
            descriptor?.close()
            descriptor = null
            val original = checkNotNull(attempt)
            val uri = Uri.parse(checkNotNull(original.videoUri))
            if (original.discardRequested) {
                store.discardPending(original.id)
                attempt = null
                saved = null
                clock.reset(original.timerKind, original.timerDurationMillis)
                reading = clock.current(SystemClock.elapsedRealtimeNanos())
                videoMillis = 0
                startedWorkout = false
                finishedWorkout = false
                discontinuous = false
                discarded = true
            } else {
            val recoverable =
                event.error in
                    setOf(
                        VideoRecordEvent.Finalize.ERROR_NONE,
                        VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED,
                        VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE,
                        VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE,
                    )
            check(recoverable) { "CameraX finalize error ${event.error}: ${event.cause?.message.orEmpty()}" }
            validateVideo(uri, original.audio)
            val reason =
                when {
                    original.audio && event.recordingStats.audioStats.audioState != AudioStats.AUDIO_STATE_ACTIVE -> "AUDIO_INTERRUPTED"
                    event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED -> "DURATION_LIMIT"
                    event.error == VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE -> "LOW_STORAGE"
                    event.error == VideoRecordEvent.Finalize.ERROR_SOURCE_INACTIVE -> stopReason ?: "CAMERA_INTERRUPTED"
                    else -> stopReason ?: "CAMERA_INTERRUPTED"
                }
            val finalizing = original.copy(state = AttemptState.FINALIZING)
            if (original.state != AttemptState.FINALIZING) store.save(finalizing)
            store.publish(uri)
            val result =
                finalizing.copy(
                    state = if (reason == "USER_STOP") AttemptState.SAVED else AttemptState.INTERRUPTED,
                    published = true,
                    elapsedMillis = reading.elapsedMillis,
                    workoutStarted = startedWorkout,
                    workoutFinished = finishedWorkout,
                    detail = reason,
                    recordingDurationMillis = event.recordingStats.recordedDurationNanos / 1_000_000,
                )
            store.save(result)
            saved = result
            attempt = null
            }
        } catch (failure: Exception) {
            error = failure.message ?: failure.javaClass.simpleName
            cleanupFailedAttempt(error!!)
        } finally {
            busy = false
            recording = false
            paused = false
            pauseChanging = false
            unlockForeground()
            RecorderLease.release(leaseId)
            leaseId = null
            if (disposed) release()
        }
        if (discarded) {
            try {
                onDiscarded()
            } catch (failure: Exception) {
                error = "Take discarded; local list refresh failed: ${failure.message}"
            }
        }
        saved?.let { result ->
            try {
                onSaved(result)
            } catch (failure: Exception) {
                error = "Video saved; result callback failed: ${failure.message}"
            }
        }
    }

    private fun validateVideo(
        uri: Uri,
        requireAudio: Boolean,
    ) {
        val media = MediaMetadataRetriever()
        try {
            media.setDataSource(context, uri)
            check(media.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") { "Finalized file has no video" }
            check(
                (media.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) > 0,
            ) { "Finalized file has no duration" }
            check(!requireAudio || media.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes") {
                "Original audio was not captured; video rejected"
            }
        } finally {
            media.release()
        }
    }

    private fun cleanupFailedAttempt(detail: String) {
        try {
            descriptor?.close()
            descriptor = null
            attempt?.let { item ->
                if (item.discardRequested) {
                    store.save(item.copy(state = AttemptState.ERROR, detail = detail))
                } else {
                    item.videoUri?.let { store.deleteVideo(Uri.parse(it)) }
                    store.save(item.copy(state = AttemptState.ERROR, videoUri = null, published = false, detail = detail))
                }
            }
            attempt = null
        } catch (failure: Exception) {
            error = "$detail; cleanup failed (retry recovery): ${failure.message}"
        }
    }

    private val monitor =
        object : Runnable {
            override fun run() {
                if (!busy) return
                reading = clock.current(SystemClock.elapsedRealtimeNanos())
                try {
                    if (freeBytes() < MIN_FREE_BYTES) stop("LOW_STORAGE")
                    if (latestStatusNanos / 1_000_000 >= MAX_RECORDING_MILLIS) stop("DURATION_LIMIT")
                } catch (failure: Exception) {
                    fail(failure)
                }
                if (busy) main.postDelayed(this, 500)
            }
        }

    private fun freeBytes(): Long = StatFs(Environment.getExternalStorageDirectory().absolutePath).availableBytes

    private fun lockForeground() {
        priorOrientation = activity.requestedOrientation
        wasKeepAwake = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        foregroundLocked = true
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun unlockForeground() {
        if (!foregroundLocked) return
        priorOrientation?.let { activity.requestedOrientation = it }
        priorOrientation = null
        if (!wasKeepAwake) activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        foregroundLocked = false
    }

    private fun fail(failure: Throwable) {
        error = failure.message ?: failure.javaClass.simpleName
        ready = false
        if (busy) stop("ERROR: $error")
    }

    private fun unbind() {
        bindingGeneration++
        val cases = listOfNotNull(preview, capture).toTypedArray()
        val previousEffect = effect
        effect = null
        preview = null
        capture = null
        if (cases.isNotEmpty()) provider?.unbind(*cases)
        previousEffect?.clearOnDrawListener()
        previousEffect?.close()
    }

    private fun release() {
        if (released) return
        released = true
        view?.removeOnAttachStateChangeListener(previewAttachmentObserver)
        view?.previewStreamState?.removeObserver(previewStreamObserver)
        view = null
        if (watchingDisplay) displayManager.unregisterDisplayListener(displayListener)
        watchingDisplay = false
        ready = false
        countdownAudio.cancel()
        owner.lifecycle.removeObserver(lifecycleObserver)
        main.removeCallbacks(monitor)
        unbind()
    }

    private fun ownsBinding(generation: Long): Boolean = !disposed && generation == bindingGeneration

    private fun draw(frame: Frame, frameClock: FrameClock) {
        check(!frame.isMirroring) { "Mirrored recording is not supported" }
        val sample = frameClock.onFrame(frame.timestampNanos, SystemClock.elapsedRealtimeNanos())
        val canvas = frame.overlayCanvas
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val crop = frame.cropRect
        val transform =
            OverlayTransform.forCrop(
                crop.left.toFloat(),
                crop.top.toFloat(),
                crop.width().toFloat(),
                crop.height().toFloat(),
                frame.rotationDegrees,
            )
        val matrix =
            Matrix().apply {
                setValues(floatArrayOf(transform.a, transform.c, transform.tx, transform.b, transform.d, transform.ty, 0f, 0f, 1f))
            }
        val logicalWidth = if (frame.rotationDegrees % 180 == 0) crop.width().toFloat() else crop.height().toFloat()
        val logicalHeight = if (frame.rotationDegrees % 180 == 0) crop.height().toFloat() else crop.width().toFloat()
        val scale = logicalWidth / 720f
        canvas.save()
        canvas.concat(matrix)
        canvas.scale(scale, scale)
        val current =
            if (discontinuous) {
                labels.copy(category = context.getString(R.string.competition_pause_marker) + " · " + labels.category)
            } else {
                labels
            }
        val setup = clockSetup
        val (reading, interval) =
            if (setup != null) {
                CompetitionClock.overlay(setup, sample, current.intervalLabels)
            } else {
                sample to
                    intervalTimeline?.takeIf { sample.phase in setOf(ClockPhase.RUNNING, ClockPhase.FINISHED) }?.let { timeline ->
                        val step = timeline.at(sample.elapsedMillis)
                        val phase = current.intervalLabels[step.phase.ordinal + 1]
                        "${current.intervalLabels[0]} ${step.round}/${step.rounds} · $phase"
                    }
            }
        overlayRenderer.draw(canvas, logicalHeight / scale, overlayPosition, current, reading, interval, overlayOptions)
        canvas.restore()
    }
}
