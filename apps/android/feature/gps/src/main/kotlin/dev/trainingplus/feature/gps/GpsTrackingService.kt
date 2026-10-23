package dev.trainingplus.feature.gps

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.TrackPointRow
import dev.trainingplus.core.database.freezeEnergyEstimate
import dev.trainingplus.core.domain.GpsAutoPause
import dev.trainingplus.core.domain.GpsEvent
import dev.trainingplus.core.domain.GpsFilter
import dev.trainingplus.core.domain.GpsFix
import dev.trainingplus.core.domain.GpsPausePolicy
import dev.trainingplus.core.domain.GpsSportPolicy
import dev.trainingplus.core.domain.GpsState
import dev.trainingplus.core.domain.GpsStateMachine
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.UUID
import dev.trainingplus.core.designsystem.R as BrandR

// Role: Location Engineer. Runtime means a live foreground service, not a persisted ACTIVE row.
object TrackingRuntime {
    internal val active = MutableStateFlow(false)
    internal val failure = MutableStateFlow<String?>(null)
    internal val currentState = MutableStateFlow<String?>(null)
    val running = active.asStateFlow()
    val error = failure.asStateFlow()
    val state = currentState.asStateFlow()
}

class GpsTrackingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private lateinit var database: JournalDatabase
    private val locations by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private lateinit var wakeLock: PowerManager.WakeLock
    private var track: LiveTrackRow? = null
    private var previous: GpsFix? = null
    private var nextSequence = 0
    private var accountingAnchor = 0L
    private var renewed = 0L
    private var timer: Job? = null
    private var discardTimer: Job? = null
    private var updatesRequested = false
    private val autoPause = GpsAutoPause()
    private val callback =
        object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { location ->
                    scope.launch {
                        mutex.withLock {
                            try {
                                accept(location)
                            } catch (error: Exception) {
                                fail(error)
                            }
                        }
                    }
                }
            }

            override fun onLocationAvailability(availability: LocationAvailability) {
                if (!availability.isLocationAvailable && updatesRequested) {
                    TrackingRuntime.failure.value = getString(R.string.gps_signal_unavailable)
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        database = JournalDatabase.open(this)
        wakeLock =
            getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:live-gps")
                .apply { setReferenceCounted(false) }
        createTrackingChannel(this)
        instance = this
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        try {
            check(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                getString(R.string.gps_precise_required)
            }
            val initial = notification(getString(R.string.gps_starting))
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIFICATION, initial)
            }
            TrackingRuntime.active.value = true
        } catch (error: RuntimeException) {
            report(error)
            stopSelf()
            return START_NOT_STICKY
        }
        scope.launch {
            mutex.withLock {
                try {
                    TrackingRuntime.failure.value = null
                    if (track == null) recover(intent)
                    when (intent?.action) {
                        PAUSE -> transition(GpsEvent.PAUSE)
                        RESUME -> {
                            if (intent.getBooleanExtra(START_ANYWAY, false)) {
                                account()?.let { persist(it.copy(acceptedStartAnyway = true)) }
                                configureUpdates()
                            }
                            transition(GpsEvent.RESUME)
                        }
                        STOP -> transition(GpsEvent.FINISH)
                        DISCARD -> transition(GpsEvent.DISCARD)
                        UNDO -> undoDiscard()
                    }
                    if (track == null) shutdown()
                } catch (error: Exception) {
                    fail(error)
                }
            }
        }
        return START_STICKY
    }

    private suspend fun recover(intent: Intent?) {
        val savedId = TrackingIdentity.active(this)
        val now = System.currentTimeMillis()
        val restored =
            withContext(Dispatchers.IO) {
                database.runInTransaction {
                    database.tracking().expiredDiscards(now).forEach {
                        database.tracking().deletePoints(it.id)
                        database.tracking().deleteTrack(it.id)
                    }
                }
                // Room is authoritative even if the preferences write was interrupted.
                val saved = savedId?.let { database.tracking().track(it) }
                val live = saved?.takeIf { it.status in LIVE } ?: database.tracking().active()
                live ?: if (intent?.action == UNDO) database.tracking().discarded() else null
            }
        if (restored == null) TrackingIdentity.setActive(this, null)
        track = restored ?: if (intent?.action == null && intent?.hasExtra(WORKOUT) == true) {
            val payload = requireNotNull(intent.getStringExtra(WORKOUT))
            val workout = LibraryJson.decodeFromString<LibraryWorkout>(payload)
            require(workout.supportsGps) { getString(R.string.gps_workout_unsupported) }
            val sport = workout.id.removePrefix("live-")
            val automatic =
                withContext(Dispatchers.IO) {
                    check(database.training().profile() != null) { getString(R.string.gps_profile_required) }
                    val settings = JSONObject(database.settings().read() ?: "{}")
                    settings.optJSONObject("gpsAutoPauseBySport")?.optBoolean(sport, false) ?: false
                }
            val profileSnapshot =
                withContext(Dispatchers.IO) { requireNotNull(database.training().profile()) }
            LiveTrackRow(
                id = UUID.randomUUID().toString(),
                workoutPayload = payload,
                startedAt = now,
                zoneId = java.time.ZoneId.systemDefault().id,
                movingMs = 0,
                sport = sport,
                accountedAt = now,
                autoPauseEnabled = automatic,
                acceptedStartAnyway = intent.getBooleanExtra(START_ANYWAY, false),
                profileSnapshotPayload = profileSnapshot,
            ).also { withContext(Dispatchers.IO) { database.tracking().write(it) } }
        } else {
            null
        }
        var current = track ?: return
        if (current.status == "DISCARDED") return
        val state = GpsState.valueOf(current.status)
        val pausedDelta = GpsPausePolicy.recoveryDelta(state, current.accountedAt, now)
        current =
            current.copy(
                elapsedMs = current.elapsedMs + pausedDelta,
                manualPausedMs = current.manualPausedMs + if (state == GpsState.PAUSED) pausedDelta else 0,
                autoPausedMs = current.autoPausedMs + if (state == GpsState.AUTO_PAUSED) pausedDelta else 0,
                accountedAt = now,
                segment = current.segment + 1,
                error = null,
            )
        track = current
        previous = null
        accountingAnchor = SystemClock.elapsedRealtime()
        nextSequence =
            withContext(Dispatchers.IO) {
                database.tracking().write(current)
                (database.tracking().lastPoint(current.id)?.sequence ?: -1) + 1
            }
        TrackingIdentity.setActive(this, current.id)
        acquireWakeLock()
        if (GpsPausePolicy.shouldFinish(current.pausedAt, now)) {
            finishAtPause()
            return
        }
        if (state != GpsState.ACTIVE) TrackingMaintenance.schedulePause(this, current)
        configureUpdates()
        startTimer()
        publish()
    }

    private fun account(): LiveTrackRow? {
        val current = track ?: return null
        val monotonic = SystemClock.elapsedRealtime()
        val delta = (monotonic - accountingAnchor).coerceAtLeast(0)
        accountingAnchor = monotonic
        if (current.status !in LIVE) return current
        return current.copy(
            elapsedMs = current.elapsedMs + delta,
            manualPausedMs = current.manualPausedMs + if (current.status == "PAUSED") delta else 0,
            autoPausedMs = current.autoPausedMs + if (current.status == "AUTO_PAUSED") delta else 0,
            accountedAt = System.currentTimeMillis(),
        ).also { track = it }
    }

    private fun startTimer() {
        if (timer?.isActive == true) return
        timer =
            scope.launch {
                while (isActive) {
                    delay(5_000)
                    mutex.withLock {
                        try {
                            val current = account() ?: return@withLock
                            if (current.status !in LIVE) return@withLock
                            if (GpsPausePolicy.shouldFinish(current.pausedAt, System.currentTimeMillis())) {
                                finishAtPause()
                                return@withLock
                            }
                            persist(current)
                            if (SystemClock.elapsedRealtime() - renewed >= 300_000) acquireWakeLock()
                            publish()
                        } catch (error: Exception) {
                            fail(error)
                        }
                    }
                }
            }
    }

    private suspend fun persist(
        row: LiveTrackRow,
        point: TrackPointRow? = null,
    ) {
        val actual =
            withContext(Dispatchers.IO) {
                val frozen = row.freezeEnergyEstimate()
                var result = frozen
                database.runInTransaction {
                    val stored = database.tracking().track(row.id)
                    // A maintenance worker can finalize an expired pause while this process is alive.
                    if (stored != null && stored.status !in LIVE && row.status in LIVE) {
                        result = stored
                    } else {
                        if (point != null) database.tracking().insertPoint(point)
                        database.tracking().write(frozen)
                    }
                }
                result
            }
        track = actual
        if (actual.status == "FINISHED" && row.status != "FINISHED") {
            TrackingIdentity.clearIf(this, actual.id)
            shutdown()
        }
    }

    private suspend fun accept(location: Location) {
        val current = account() ?: return
        if (current.status != "ACTIVE" && current.status != "AUTO_PAUSED") return
        if (!location.hasAccuracy()) return
        val policy = GpsSportPolicy.forSport(current.sport)
        val fix =
            GpsFix(
                location.latitude,
                location.longitude,
                location.accuracy,
                location.elapsedRealtimeNanos,
                location.time,
                if (location.hasSpeed()) location.speed.toDouble() else null,
                if (location.hasAltitude() && location.altitude.isFinite()) location.altitude else null,
            )
        val step = GpsFilter.accept(fix, previous, SystemClock.elapsedRealtimeNanos(), policy, current.acceptedStartAnyway) ?: return
        val event =
            autoPause.event(
                GpsState.valueOf(current.status),
                step.speedMps,
                fix.elapsedNanos / 1_000_000,
                policy,
                current.autoPauseEnabled,
            )
        if (event != null) {
            transition(event)
            // Transition points are anchors only; never bridge the stationary interval.
            return
        }
        val active = current.status == "ACTIVE"
        val moving = current.movingMs?.plus(if (active) step.movingMs else 0)
        val segment = current.segment + if (step.startsSegment && previous != null) 1 else 0
        val updated =
            current.copy(
                distanceM = current.distanceM + if (active) step.distanceM else 0.0,
                movingMs = moving,
                segment = segment,
                error = null,
            )
        if (active) {
            val point =
                TrackPointRow(
                    current.id, nextSequence, fix.latitude, fix.longitude, fix.accuracyM, fix.elapsedNanos,
                    fix.altitudeM, fix.timestampMs, segment, moving, updated.distanceM,
                )
            persist(updated, point)
            nextSequence++
        } else {
            persist(updated)
        }
        previous = fix
        TrackingRuntime.failure.value = null
    }

    private suspend fun transition(event: GpsEvent) {
        val current = account() ?: return
        if (current.status == "DISCARDED") return
        val old = GpsState.valueOf(current.status)
        val next = GpsStateMachine.transition(old, event)
        if (old == next) return
        val now = System.currentTimeMillis()
        val paused = next == GpsState.PAUSED || next == GpsState.AUTO_PAUSED
        val updated =
            current.copy(
                status = next.name,
                pausedAt = if (paused) now else null,
                endedAt = if (next == GpsState.FINISHED) now else null,
                segment = current.segment + 1,
                discardedAt = if (next == GpsState.DISCARDED) now else null,
                discardUndoUntil = if (next == GpsState.DISCARDED) now + GpsPausePolicy.UNDO_MS else null,
                discardPreviousStatus = if (next == GpsState.DISCARDED) old.name else null,
            )
        // Schedule before committing the state; workers always verify the matching persisted anchor.
        if (paused) TrackingMaintenance.schedulePause(this, updated)
        if (next == GpsState.DISCARDED) TrackingMaintenance.scheduleDiscard(this, updated)
        // A discard retains the original pause anchor for process-death-safe undo.
        persist(if (next == GpsState.DISCARDED) updated.copy(pausedAt = current.pausedAt) else updated)
        previous = null
        autoPause.reset()
        if (!paused) TrackingMaintenance.cancelPause(this, current.id)
        if (next == GpsState.FINISHED) {
            TrackingIdentity.clearIf(this, current.id)
            shutdown()
        } else if (next == GpsState.DISCARDED) {
            TrackingIdentity.clearIf(this, current.id)
            stopUpdates()
            discardTimer?.cancel()
            discardTimer =
                scope.launch {
                    delay(GpsPausePolicy.UNDO_MS)
                    mutex.withLock {
                        val discarded = track
                        if (discarded?.status == "DISCARDED") {
                            withContext(Dispatchers.IO) {
                                database.runInTransaction {
                                    database.tracking().deletePoints(discarded.id)
                                    database.tracking().deleteTrack(discarded.id)
                                }
                            }
                            track = null
                            shutdown()
                        }
                    }
                }
            publish()
        } else {
            configureUpdates()
            publish()
        }
    }

    private suspend fun undoDiscard() {
        val current = track ?: return
        val now = System.currentTimeMillis()
        if (current.status != "DISCARDED" || now >= (current.discardUndoUntil ?: 0)) return
        val restore = current.discardPreviousStatus?.let { GpsState.valueOf(it) } ?: GpsState.PAUSED
        val next = GpsStateMachine.transition(GpsState.DISCARDED, GpsEvent.UNDO_DISCARD, restore)
        // Undo time is an interruption, not inferred moving time or an added pause.
        val restored =
            current.copy(
                status = next.name,
                discardedAt = null,
                discardUndoUntil = null,
                discardPreviousStatus = null,
                accountedAt = now,
                segment = current.segment + 1,
            )
        withContext(Dispatchers.IO) {
            database.runInTransaction {
                val stored = database.tracking().track(current.id)
                check(stored?.status == "DISCARDED") { getString(R.string.gps_undo_expired) }
                check(database.tracking().active() == null) { getString(R.string.gps_other_activity) }
                database.tracking().write(restored)
            }
        }
        track = restored
        nextSequence = withContext(Dispatchers.IO) { (database.tracking().lastPoint(current.id)?.sequence ?: -1) + 1 }
        accountingAnchor = SystemClock.elapsedRealtime()
        discardTimer?.cancel()
        TrackingMaintenance.cancelDiscard(this, current.id)
        TrackingIdentity.setActive(this, current.id)
        previous = null
        acquireWakeLock()
        if (next != GpsState.ACTIVE) TrackingMaintenance.schedulePause(this, restored)
        configureUpdates()
        startTimer()
        publish()
    }

    private suspend fun finishAtPause() {
        val current = track ?: return
        val pausedAt = current.pausedAt ?: return
        val tail = ((current.accountedAt ?: pausedAt) - pausedAt).coerceAtLeast(0)
        val finished =
            current.copy(
                status = "FINISHED",
                endedAt = pausedAt,
                elapsedMs = GpsPausePolicy.elapsedAtPause(current.elapsedMs, current.accountedAt, pausedAt),
                manualPausedMs = (current.manualPausedMs - if (current.status == "PAUSED") tail else 0).coerceAtLeast(0),
                autoPausedMs = (current.autoPausedMs - if (current.status == "AUTO_PAUSED") tail else 0).coerceAtLeast(0),
                pausedAt = null,
            )
        persist(finished)
        TrackingMaintenance.cancelPause(this, current.id)
        TrackingIdentity.clearIf(this, current.id)
        shutdown()
    }

    @SuppressLint("MissingPermission")
    private fun configureUpdates() {
        stopUpdates()
        val current = track ?: return
        TrackingRuntime.currentState.value = current.status
        if (current.status == "PAUSED" || current.status !in LIVE) return
        val policy = GpsSportPolicy.forSport(current.sport)
        // Auto pause needs low-frequency probes to resume; manual pause releases the provider entirely.
        val interval = if (current.status == "AUTO_PAUSED") 5_000L else policy.intervalMs
        val request =
            LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, interval)
                .setMinUpdateIntervalMillis(interval)
                .setMinUpdateDistanceMeters(if (current.autoPauseEnabled) 0f else policy.minimumDistanceM)
                .setMaxUpdateDelayMillis(0)
                .setWaitForAccurateLocation(!current.acceptedStartAnyway)
                .build()
        updatesRequested = true
        locations.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener { error ->
                scope.launch { mutex.withLock { fail(error) } }
            }
    }

    private fun stopUpdates() {
        updatesRequested = false
        locations.removeLocationUpdates(callback)
    }

    private fun acquireWakeLock() {
        if (wakeLock.isHeld) wakeLock.release()
        wakeLock.acquire(600_000)
        renewed = SystemClock.elapsedRealtime()
    }

    private fun publish() {
        val current = track ?: return
        TrackingRuntime.currentState.value = current.status
        val label =
            when (current.status) {
                "PAUSED" -> getString(R.string.gps_engine_paused)
                "AUTO_PAUSED" -> getString(R.string.gps_engine_auto_paused)
                "DISCARDED" -> getString(R.string.gps_engine_discarded)
                else -> getString(R.string.gps_active)
            }
        getSystemService(NotificationManager::class.java).notify(
            NOTIFICATION,
            notification(getString(R.string.gps_progress, current.distanceM.toInt(), current.elapsedMs / 1000, label)),
        )
    }

    private fun notification(text: String): Notification {
        val current = track
        val open = trackingIntent(this, current?.id, false)
        val builder =
            Notification.Builder(this, CHANNEL)
                .setSmallIcon(BrandR.drawable.ic_stat_opentraining)
                .setContentTitle(getString(R.string.gps_notification_title))
                .setContentText(text).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        if (current?.status == "DISCARDED") {
            builder.addAction(Notification.Action.Builder(null, getString(R.string.gps_engine_undo), commandIntent(UNDO, 3)).build())
        } else if (current != null && current.status in LIVE) {
            val paused = current.status != "ACTIVE"
            builder.addAction(
                Notification.Action.Builder(
                    null,
                    getString(if (paused) R.string.gps_engine_resume else R.string.gps_engine_pause),
                    commandIntent(if (paused) RESUME else PAUSE, 1),
                ).build(),
            )
            builder.addAction(
                Notification.Action.Builder(
                    null,
                    getString(R.string.gps_engine_finish),
                    trackingIntent(this, current.id, true),
                ).build(),
            )
        }
        return builder.build()
    }

    private fun commandIntent(
        action: String,
        request: Int,
    ): PendingIntent =
        PendingIntent.getService(
            this,
            request,
            Intent(this, GpsTrackingService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private suspend fun fail(error: Exception) {
        if (error is CancellationException) throw error
        report(error)
        try {
            account()?.takeIf { it.status in LIVE }?.let { current ->
                persist(current.copy(error = TrackingRuntime.failure.value))
            }
        } catch (storage: Exception) {
            if (storage is CancellationException) throw storage
            report(storage)
        }
        shutdown()
    }

    private fun report(error: Throwable) {
        Log.e("OpenTrainingGPS", "Tracking interrupted; durable activity retained", error)
        TrackingRuntime.failure.value =
            when (error) {
                is SecurityException -> getString(R.string.gps_precise_required)
                else -> getString(R.string.gps_engine_interrupted)
            }
    }

    private fun shutdown() {
        stopUpdates()
        timer?.cancel()
        TrackingRuntime.active.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (instance === this) instance = null
        TrackingRuntime.active.value = false
        stopUpdates()
        if (wakeLock.isHeld) wakeLock.release()
        // Destruction is an interruption, never a FINISH. Last durable accounting is <=5 s old.
        scope.cancel()
        database.close()
        super.onDestroy()
    }

    companion object {
        const val WORKOUT = "workout"
        const val STOP = "finish"
        private const val START_ANYWAY = "acceptedStartAnyway"
        private const val PAUSE = "pause"
        private const val RESUME = "resume"
        private const val DISCARD = "discard"
        private const val UNDO = "undo-discard"
        internal const val CHANNEL = "live-workout-gps"
        internal const val NOTIFICATION = 410
        internal val LIVE = setOf("ACTIVE", "PAUSED", "AUTO_PAUSED")
        private var instance: GpsTrackingService? = null
        private val offlineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val offlineMutex = Mutex()

        fun start(
            context: Context,
            workoutPayload: String,
            acceptedStartAnyway: Boolean = false,
        ) {
            if (!visible(context)) {
                TrackingRuntime.failure.value = context.getString(R.string.gps_visible_required)
                return
            }
            send(
                context,
                Intent(context, GpsTrackingService::class.java)
                    .putExtra(WORKOUT, workoutPayload).putExtra(START_ANYWAY, acceptedStartAnyway),
                true,
            )
        }

        fun pause(context: Context) = command(context, PAUSE)

        fun resume(
            context: Context,
            acceptedStartAnyway: Boolean = false,
        ) = command(context, RESUME, acceptedStartAnyway)

        /** Call only after the Activity's explicit finish confirmation. Never a notification action. */
        fun finish(context: Context) = command(context, STOP)

        fun discard(context: Context) = command(context, DISCARD)

        fun undoDiscard(context: Context) = command(context, UNDO)

        private fun command(
            context: Context,
            action: String,
            acceptedStartAnyway: Boolean = false,
        ) {
            val precise = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val offlineEvent =
                when (action) {
                    PAUSE -> GpsEvent.PAUSE
                    STOP -> GpsEvent.FINISH
                    DISCARD -> GpsEvent.DISCARD
                    UNDO -> GpsEvent.UNDO_DISCARD
                    else -> null
                }
            if (offlineEvent != null && (!TrackingRuntime.running.value || !precise)) {
                if (!visible(context)) {
                    TrackingRuntime.failure.value = context.getString(R.string.gps_visible_required)
                    return
                }
                val application = context.applicationContext
                offlineScope.launch {
                    offlineMutex.withLock {
                        try {
                            instance?.let { service ->
                                service.mutex.withLock {
                                    // Detach the in-memory writer before the permission-independent transaction.
                                    service.track = null
                                    service.shutdown()
                                }
                            }
                            TrackingOfflineCommands.execute(application, offlineEvent)
                        } catch (error: Exception) {
                            if (error is CancellationException) throw error
                            Log.e("OpenTrainingGPS", "Saved activity command failed", error)
                            TrackingRuntime.failure.value = error.message ?: application.getString(R.string.gps_engine_interrupted)
                        }
                    }
                }
                return
            }
            if (action == RESUME && !precise) {
                TrackingRuntime.failure.value = context.getString(R.string.gps_precise_required)
                return
            }
            if (!TrackingRuntime.running.value && !visible(context)) {
                TrackingRuntime.failure.value = context.getString(R.string.gps_visible_required)
                return
            }
            send(
                context,
                Intent(context, GpsTrackingService::class.java).setAction(action).putExtra(START_ANYWAY, acceptedStartAnyway),
                !TrackingRuntime.running.value,
            )
        }

        private fun send(
            context: Context,
            intent: Intent,
            foreground: Boolean,
        ) {
            try {
                if (foreground) context.startForegroundService(intent) else context.startService(intent)
            } catch (error: RuntimeException) {
                TrackingRuntime.failure.value =
                    context.getString(
                        if (error is SecurityException) R.string.gps_precise_required else R.string.gps_start_restricted,
                    )
            }
        }

        private fun visible(context: Context): Boolean {
            var candidate = context
            while (candidate is ContextWrapper) {
                if (candidate is Activity) {
                    return !candidate.isFinishing && !candidate.isDestroyed &&
                        (candidate as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true
                }
                candidate = candidate.baseContext
            }
            return false
        }
    }
}

internal fun createTrackingChannel(context: Context) {
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(GpsTrackingService.CHANNEL, context.getString(R.string.gps_channel), NotificationManager.IMPORTANCE_LOW),
    )
}

internal fun trackingIntent(
    context: Context,
    id: String?,
    confirm: Boolean,
): PendingIntent {
    val launch =
        context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(Intent.ACTION_VIEW).setPackage(context.packageName)
    launch.action = Intent.ACTION_VIEW
    launch.data =
        Uri.Builder().scheme("opentraining").authority("tracking")
            .appendQueryParameter("confirmFinish", confirm.toString()).appendQueryParameter("trackId", id.orEmpty()).build()
    launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(
        context,
        if (confirm) 12 else 11,
        launch,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
