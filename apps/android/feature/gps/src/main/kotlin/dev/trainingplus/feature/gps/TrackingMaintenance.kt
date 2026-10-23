package dev.trainingplus.feature.gps

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.freezeEnergyEstimate
import dev.trainingplus.core.domain.GpsPausePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import dev.trainingplus.core.designsystem.R as BrandR

// Role: Location Engineer. Preferences are an index, never a second source of activity truth.
private val Context.trackingPreferences by preferencesDataStore("gps_tracking")

internal object TrackingIdentity {
    private val activeId = stringPreferencesKey("active_track_id")

    suspend fun active(context: Context): String? = context.trackingPreferences.data.first()[activeId]

    suspend fun setActive(
        context: Context,
        id: String?,
    ) {
        context.trackingPreferences.edit { if (id == null) it.remove(activeId) else it[activeId] = id }
    }

    suspend fun clearIf(
        context: Context,
        id: String,
    ) {
        context.trackingPreferences.edit { if (it[activeId] == id) it.remove(activeId) }
    }
}

internal object TrackingMaintenance {
    fun schedulePause(
        context: Context,
        row: LiveTrackRow,
    ) {
        val pausedAt = row.pausedAt ?: return
        listOf("remind" to GpsPausePolicy.REMINDER_MS, "finish" to GpsPausePolicy.FINISH_MS).forEach { (action, after) ->
            val work =
                OneTimeWorkRequestBuilder<TrackingMaintenanceWorker>()
                    .setInputData(workDataOf("id" to row.id, "action" to action, "pausedAt" to pausedAt))
                    .setInitialDelay((pausedAt + after - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                    .build()
            WorkManager.getInstance(context).enqueueUniqueWork("gps-$action-${row.id}", ExistingWorkPolicy.REPLACE, work)
        }
    }

    fun cancelPause(
        context: Context,
        id: String,
    ) {
        WorkManager.getInstance(context).cancelUniqueWork("gps-remind-$id")
        WorkManager.getInstance(context).cancelUniqueWork("gps-finish-$id")
    }

    fun scheduleDiscard(
        context: Context,
        row: LiveTrackRow,
    ) {
        val work =
            OneTimeWorkRequestBuilder<TrackingMaintenanceWorker>()
                .setInputData(workDataOf("id" to row.id, "action" to "discard"))
                .setInitialDelay(((row.discardUndoUntil ?: 0) - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .build()
        WorkManager.getInstance(context).enqueueUniqueWork("gps-discard-${row.id}", ExistingWorkPolicy.REPLACE, work)
    }

    fun cancelDiscard(
        context: Context,
        id: String,
    ) {
        WorkManager.getInstance(context).cancelUniqueWork("gps-discard-$id")
    }
}

class TrackingMaintenanceWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val id = inputData.getString("id") ?: return@withContext Result.failure()
            val action = inputData.getString("action") ?: return@withContext Result.failure()
            val now = System.currentTimeMillis()
            val database = JournalDatabase.open(applicationContext)
            var cleared = false
            var notification: Int? = null
            try {
                database.runInTransaction {
                    val row = database.tracking().track(id) ?: return@runInTransaction
                    if (action == "discard") {
                        if (row.status == "DISCARDED" && now >= (row.discardUndoUntil ?: Long.MAX_VALUE)) {
                            database.tracking().deletePoints(id)
                            database.tracking().deleteTrack(id)
                            cleared = true
                        }
                    } else if (row.status in setOf("PAUSED", "AUTO_PAUSED") &&
                        row.pausedAt == inputData.getLong("pausedAt", -1)
                    ) {
                        val pausedAt = requireNotNull(row.pausedAt)
                        if (action == "finish" && GpsPausePolicy.shouldFinish(pausedAt, now)) {
                            val tail = ((row.accountedAt ?: pausedAt) - pausedAt).coerceAtLeast(0)
                            database.tracking().write(
                                row.copy(
                                    status = "FINISHED",
                                    endedAt = pausedAt,
                                    pausedAt = null,
                                    elapsedMs = GpsPausePolicy.elapsedAtPause(row.elapsedMs, row.accountedAt, pausedAt),
                                    manualPausedMs = (row.manualPausedMs - if (row.status == "PAUSED") tail else 0).coerceAtLeast(0),
                                    autoPausedMs = (row.autoPausedMs - if (row.status == "AUTO_PAUSED") tail else 0).coerceAtLeast(0),
                                ).freezeEnergyEstimate(),
                            )
                            cleared = true
                            notification = R.string.gps_pause_saved
                        } else if (action == "remind" && now - pausedAt >= GpsPausePolicy.REMINDER_MS) {
                            notification = R.string.gps_pause_reminder
                        }
                    }
                }
                if (cleared) TrackingIdentity.clearIf(applicationContext, id)
                notification?.let { notify(id, it) }
                Result.success()
            } finally {
                database.close()
            }
        }

    private fun notify(
        id: String,
        text: Int,
    ) {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        createTrackingChannel(context)
        context.getSystemService(NotificationManager::class.java).notify(
            id.hashCode(),
            Notification.Builder(context, GpsTrackingService.CHANNEL)
                .setSmallIcon(BrandR.drawable.ic_stat_opentraining)
                .setContentTitle(context.getString(R.string.gps_notification_title))
                .setContentText(context.getString(text))
                .setContentIntent(trackingIntent(context, id, false))
                .setAutoCancel(true)
                .build(),
        )
    }
}
