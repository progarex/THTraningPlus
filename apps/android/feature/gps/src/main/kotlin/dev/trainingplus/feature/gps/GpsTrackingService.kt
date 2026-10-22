package dev.trainingplus.feature.gps

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.TrackPointRow
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.util.UUID
import dev.trainingplus.core.designsystem.R as BrandR

object TrackingRuntime {
    internal val active = MutableStateFlow(false)
    internal val failure = MutableStateFlow<String?>(null)
    val running = active.asStateFlow()
    val error = failure.asStateFlow()
}

class GpsTrackingService : Service(), LocationListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private lateinit var database: JournalDatabase
    private lateinit var locations: LocationManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private var track: LiveTrackRow? = null
    private var previous: TrackPointRow? = null
    private var nextSequence = 0
    private var baseElapsed = 0L
    private var anchor = 0L
    private var renewed = 0L
    private var initializing = false

    override fun onCreate() {
        super.onCreate()
        database = JournalDatabase.open(this)
        locations = getSystemService(LocationManager::class.java)
        wakeLock =
            getSystemService(PowerManager::class.java).newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK, "$packageName:live-gps",
            ).apply { setReferenceCounted(false) }
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Live GPS workouts", NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == STOP) {
            scope.launch { mutex.withLock { finish() } }
            return START_NOT_STICKY
        }
        if (initializing || track != null) return START_NOT_STICKY
        initializing = true
        TrackingRuntime.failure.value = null
        try {
            check(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                "Precise location permission is required. Enable it and start again."
            }
            check(locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) { "Turn on device location before starting GPS tracking." }
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION, notification("Starting GPS workout"), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIFICATION, notification("Starting GPS workout"))
            }
        } catch (error: RuntimeException) {
            report(error)
            stopSelf()
            return START_NOT_STICKY
        }
        scope.launch {
            mutex.withLock {
                try {
                    val payload = intent?.getStringExtra(WORKOUT)
                    track =
                        withContext(Dispatchers.IO) {
                            check(database.training().profile() != null) { "Create your local account first." }
                            val existing = database.tracking().active()
                            if (existing != null) {
                                existing.copy(error = null)
                            } else {
                                val workout = LibraryJson.decodeFromString<LibraryWorkout>(requireNotNull(payload) { "Missing workout." })
                                require(workout.supportsGps) { "This workout does not support GPS." }
                                LiveTrackRow(UUID.randomUUID().toString(), requireNotNull(payload), System.currentTimeMillis())
                                    .also { database.tracking().write(it) }
                            }
                        }
                    baseElapsed = requireNotNull(track).elapsedMs
                    anchor = SystemClock.elapsedRealtime()
                    nextSequence = withContext(Dispatchers.IO) { database.tracking().pointCount(requireNotNull(track).id) }
                    previous = null
                    wakeLock.acquire(600_000L)
                    renewed = anchor
                    locations.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, this@GpsTrackingService)
                    TrackingRuntime.active.value = true
                    persist()
                    scope.launch {
                        while (isActive && TrackingRuntime.active.value) {
                            delay(5000)
                            mutex.withLock {
                                try {
                                    if (SystemClock.elapsedRealtime() - renewed >= 300_000L) {
                                        if (wakeLock.isHeld) wakeLock.release()
                                        wakeLock.acquire(600_000L)
                                        renewed = SystemClock.elapsedRealtime()
                                    }
                                    persist()
                                } catch (error: Exception) {
                                    if (error is CancellationException) throw error
                                    fail(error)
                                }
                            }
                        }
                    }
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    fail(error)
                } finally {
                    initializing = false
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onLocationChanged(location: Location) {
        if (!TrackingRuntime.active.value || !location.hasAccuracy()) return
        scope.launch {
            mutex.withLock {
                val current = track ?: return@withLock
                if (!TrackingRules.accepted(
                        location.latitude,
                        location.longitude,
                        location.accuracy,
                        location.elapsedRealtimeNanos,
                        SystemClock.elapsedRealtimeNanos(),
                    )
                ) {
                    return@withLock
                }
                val last = previous
                if (last != null && location.elapsedRealtimeNanos <= last.elapsedNanos) return@withLock
                val gap = if (last == null) 0.0 else (location.elapsedRealtimeNanos - last.elapsedNanos) / 1_000_000_000.0
                val distance =
                    if (last == null || gap > 30) {
                        0.0
                    } else {
                        TrackingRules.distance(last.latitude, last.longitude, location.latitude, location.longitude)
                    }
                if (last != null && gap > 0 && distance / gap > 60) return@withLock
                if (last != null && gap <= 30 && distance < 3) return@withLock
                val point =
                    TrackPointRow(
                        current.id,
                        nextSequence,
                        location.latitude,
                        location.longitude,
                        location.accuracy,
                        location.elapsedRealtimeNanos,
                    )
                try {
                    val updated = current.copy(distanceM = current.distanceM + distance, elapsedMs = elapsed(), error = null)
                    withContext(Dispatchers.IO) {
                        database.runInTransaction {
                            database.tracking().insertPoint(point)
                            database.tracking().write(updated)
                        }
                    }
                    track = updated
                    previous = point
                    nextSequence++
                } catch (error: Exception) {
                    if (error is CancellationException) throw error
                    fail(error)
                }
            }
        }
    }

    override fun onProviderDisabled(provider: String) {
        if (provider == LocationManager.GPS_PROVIDER) {
            scope.launch {
                mutex.withLock { fail(IllegalStateException("GPS was switched off. Saved track retained; enable location and resume.")) }
            }
        }
    }

    override fun onProviderEnabled(provider: String) = Unit

    @Deprecated("Legacy Android callback")
    override fun onStatusChanged(
        provider: String?,
        status: Int,
        extras: Bundle?,
    ) = Unit

    private fun elapsed(): Long = baseElapsed + (SystemClock.elapsedRealtime() - anchor).coerceAtLeast(0)

    private suspend fun persist() {
        val current = track ?: return
        val updated = current.copy(elapsedMs = elapsed())
        withContext(Dispatchers.IO) { database.tracking().write(updated) }
        track = updated
        getSystemService(NotificationManager::class.java).notify(
            NOTIFICATION,
            notification("${updated.distanceM.toInt()} m \u00b7 ${updated.elapsedMs / 1000}s \u00b7 GPS active"),
        )
    }

    private suspend fun finish() {
        try {
            val current = track ?: withContext(Dispatchers.IO) { database.tracking().active() }
            if (current != null) {
                val finished =
                    current.copy(
                        elapsedMs = if (track != null) elapsed() else current.elapsedMs,
                        status = "FINISHED",
                    )
                withContext(Dispatchers.IO) { database.tracking().write(finished) }
                track = null
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            report(error)
        } finally {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun fail(error: Exception) {
        report(error)
        try {
            val current = track
            if (current != null) {
                withContext(Dispatchers.IO) {
                    database.tracking().write(current.copy(elapsedMs = elapsed(), error = error.message))
                }
            }
        } catch (storage: Exception) {
            if (storage is CancellationException) throw storage
            report(storage)
        } finally {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun report(error: Throwable) {
        Log.e("OpenTrainingGPS", "Tracking stopped", error)
        TrackingRuntime.failure.value = error.message ?: error.javaClass.simpleName
    }

    private fun notification(text: String): Notification {
        val open =
            PendingIntent.getActivity(
                this,
                0,
                packageManager.getLaunchIntentForPackage(packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val stop =
            PendingIntent.getService(
                this,
                1,
                Intent(this, GpsTrackingService::class.java).setAction(STOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(BrandR.drawable.ic_stat_opentraining).setContentTitle("OpenTraining+ \u00b7 Live tracking")
            .setContentText(text).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "Finish workout", stop).build()).build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        TrackingRuntime.active.value = false
        locations.removeUpdates(this)
        if (wakeLock.isHeld) wakeLock.release()
        scope.cancel()
        database.close()
        super.onDestroy()
    }

    companion object {
        const val WORKOUT = "workout"
        const val STOP = "finish"
        private const val CHANNEL = "live-workout-gps"
        private const val NOTIFICATION = 410

        fun start(
            context: Context,
            workoutPayload: String,
        ) {
            context.startForegroundService(Intent(context, GpsTrackingService::class.java).putExtra(WORKOUT, workoutPayload))
        }

        fun finish(context: Context) {
            context.startService(Intent(context, GpsTrackingService::class.java).setAction(STOP))
        }
    }
}
