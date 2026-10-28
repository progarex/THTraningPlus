@file:Suppress("UnsafeOptInUsageError")

package dev.trainingplus.feature.share

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.transformer.ExportException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.coroutineContext
import dev.trainingplus.core.designsystem.R as BrandR

internal data class ExportRequest(
    val source: StudioSource,
    val layout: ShareLayout,
    val ratio: AspectRatio,
    val background: Background,
    val media: File?,
    val trim: ClipTrim?,
    val mute: Boolean = true,
    val spanish: Boolean = false,
    val pounds: Boolean = false,
    val gallery: Boolean = false,
    val imageFallback: Boolean = false,
    val localeTag: String = if (spanish) "es" else "en",
)

internal data class ExportStatus(
    val id: String? = null,
    val sourceKey: String? = null,
    val running: Boolean = false,
    val progress: Int = 0,
    val retrying: Boolean = false,
    val file: File? = null,
    val saved: Boolean = false,
    val failed: Boolean = false,
    val videoFallback: Boolean = false,
    val cancelled: Boolean = false,
)

/** Graphics & Media Engineer: owns the job, not a sheet/Activity coroutine. No automatic restart. */
class StudioExportService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var spanish = false
    private var localeTag = "en"
    private var output: File? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == CANCEL) {
            job?.cancel()
            if (job == null) stopSelf()
            return START_NOT_STICKY
        }
        val request = pendingRequest
        if (request == null || job?.isActive == true) {
            if (job == null) stopSelf()
            return START_NOT_STICKY
        }
        pendingRequest = null
        spanish = request.spanish
        localeTag = request.localeTag
        try {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    shareResources(withShareLocale(localeTag), spanish).getString(R.string.studio_export_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
            val type =
                if (Build.VERSION.SDK_INT >= 35) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
                } else if (Build.VERSION.SDK_INT >= 29) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
            if (Build.VERSION.SDK_INT >= 35) {
                // Older Core versions mask out Android 15's media-processing type.
                startForeground(NOTIFICATION, notification(), type)
            } else {
                ServiceCompat.startForeground(this, NOTIFICATION, notification(), type)
            }
        } catch (exception: Exception) {
            Log.e(TAG, "Foreground export start rejected", exception)
            mutableStatus.value =
                mutableStatus.value.copy(
                    running = false,
                    failed = true,
                    videoFallback = request.background.kind == BackgroundKind.VIDEO,
                )
            stopSelf()
            return START_NOT_STICKY
        }
        job =
            scope.launch {
                var successful = false
                try {
                    val loaded =
                        withContext(Dispatchers.IO) {
                            loadStudio(withShareLocale(localeTag), request.source, request.pounds, spanish)
                        }
                    require(request.layout in applicableLayouts(loaded.card))
                    request.media?.setLastModified(System.currentTimeMillis())
                    val video = request.background.kind == BackgroundKind.VIDEO && !request.imageFallback
                    val file = if (video) exportVideo(request, loaded.card) else exportImage(request, loaded.card)
                    coroutineContext.ensureActive()
                    if (loaded.card.gps) {
                        val latest =
                            withContext(Dispatchers.IO) {
                                loadStudio(withShareLocale(localeTag), request.source, request.pounds, spanish)
                            }
                        check(latest.card.route == loaded.card.route) { "Privacy geometry changed during export; retry required" }
                    }
                    if (request.gallery) StudioFiles.publish(this@StudioExportService, file)
                    successful = true
                    mutableStatus.value = mutableStatus.value.copy(running = false, progress = 100, file = file, saved = request.gallery)
                    StudioFiles.scheduleCleanup(this@StudioExportService)
                } catch (exception: CancellationException) {
                    mutableStatus.value = mutableStatus.value.copy(running = false, cancelled = true)
                    throw exception
                } catch (exception: Exception) {
                    Log.e(TAG, "Offline Studio export failed", exception)
                    mutableStatus.value =
                        mutableStatus.value.copy(
                            running = false,
                            failed = true,
                            videoFallback = request.background.kind == BackgroundKind.VIDEO,
                        )
                } finally {
                    if (!successful) output?.delete()
                    output = null
                    ServiceCompat.stopForeground(this@StudioExportService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        return START_NOT_STICKY
    }

    private suspend fun exportImage(
        request: ExportRequest,
        data: ShareCardData,
    ): File =
        withContext(Dispatchers.IO) {
            val photo =
                request.media?.takeIf {
                    request.background.kind == BackgroundKind.PHOTO || request.background.kind == BackgroundKind.VIDEO
                }?.let {
                    if (request.background.kind == BackgroundKind.VIDEO) {
                        StudioFiles.videoFrame(it, request.trim?.startMs ?: 0)
                    } else {
                        StudioFiles.decodePhoto(it, maxOf(request.ratio.width, request.ratio.height))
                    }
                }
            val background = if (request.imageFallback) request.background.copy(kind = BackgroundKind.PHOTO) else request.background
            val bitmap =
                try {
                    ShareCardRenderer.render(
                        withShareLocale(localeTag),
                        data,
                        background,
                        request.ratio,
                        request.layout,
                        photo = photo,
                        spanish = spanish,
                    )
                } finally {
                    photo?.recycle()
                }
            try {
                val file = StudioFiles.newFile(this@StudioExportService, "png")
                output = file
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                coroutineContext.ensureActive()
                file
            } finally {
                bitmap.recycle()
            }
        }

    private suspend fun exportVideo(
        request: ExportRequest,
        data: ShareCardData,
    ): File {
        val input = requireNotNull(request.media)
        val trim = requireNotNull(request.trim)
        for (attempt in 0..1) {
            val lower = attempt == 1
            if (lower) {
                mutableStatus.value = mutableStatus.value.copy(retrying = true, progress = 0)
                updateNotification()
            }
            val bitmap =
                withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Default) {
                    ShareCardRenderer.render(
                        withShareLocale(localeTag),
                        data,
                        request.background,
                        request.ratio,
                        request.layout,
                        videoOverlay = true,
                        lowerResolution = lower,
                        spanish = spanish,
                    )
                }
            val file = StudioFiles.newFile(this, "mp4")
            output = file
            try {
                coroutineContext.ensureActive()
                StudioVideo.export(this, input, file, trim, request.mute, request.ratio, request.background, bitmap, lower) { value ->
                    mutableStatus.value = mutableStatus.value.copy(progress = value)
                    updateNotification()
                }
                check(file.length() > 0)
                return file
            } catch (exception: Exception) {
                file.delete()
                if (exception is CancellationException) throw exception
                val retry = exception is ExportException && shouldRetryVideoAt720p(exception.errorCode, attempt)
                if (!retry) throw exception
                Log.w(TAG, "Codec export failed; retrying once at 720p", exception)
            } finally {
                bitmap.recycle()
            }
        }
        error("Export exhausted")
    }

    private fun notification(): Notification {
        val resources = shareResources(withShareLocale(localeTag), spanish)
        val cancel =
            PendingIntent.getService(
                this,
                1,
                Intent(this, StudioExportService::class.java).setAction(CANCEL),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val launch =
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                PendingIntent.getActivity(this, 2, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            }
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(BrandR.drawable.ic_mark)
            .setContentTitle(resources.getString(R.string.studio_export_channel))
            .setContentText(
                resources.getString(if (mutableStatus.value.retrying) R.string.studio_retry else R.string.share_result_preparing),
            )
            .setOngoing(true).setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(androidx.core.app.NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setProgress(100, mutableStatus.value.progress, mutableStatus.value.progress == 0)
            .setContentIntent(launch)
            .addAction(0, resources.getString(R.string.studio_cancel), cancel).build()
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification())
    }

    override fun onTimeout(
        startId: Int,
        fgsType: Int,
    ) {
        job?.cancel()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "StudioExport"
        private const val CHANNEL = "studio-export"
        private const val NOTIFICATION = 9302
        private const val CANCEL = "dev.trainingplus.share.CANCEL"
        private var pendingRequest: ExportRequest? = null
        private val mutableStatus = MutableStateFlow(ExportStatus())
        internal val status: StateFlow<ExportStatus> = mutableStatus

        internal fun start(
            context: Context,
            request: ExportRequest,
        ): String {
            check(!mutableStatus.value.running) { "An export is already running" }
            val id = UUID.randomUUID().toString()
            mutableStatus.value = ExportStatus(id = id, sourceKey = request.source.sessionId ?: request.source.trackId, running = true)
            pendingRequest = request
            try {
                ContextCompat.startForegroundService(context, Intent(context, StudioExportService::class.java))
            } catch (exception: Exception) {
                pendingRequest = null
                mutableStatus.value =
                    mutableStatus.value.copy(
                        running = false,
                        failed = true,
                        videoFallback = request.background.kind == BackgroundKind.VIDEO,
                    )
                throw exception
            }
            return id
        }

        internal fun cancel(context: Context) {
            context.startService(Intent(context, StudioExportService::class.java).setAction(CANCEL))
        }
    }
}
