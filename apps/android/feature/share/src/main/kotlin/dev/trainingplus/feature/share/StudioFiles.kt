package dev.trainingplus.feature.share

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

internal object StudioFiles {
    fun directory(context: Context) = File(context.cacheDir, "share").apply { check(mkdirs() || isDirectory) }

    fun newFile(
        context: Context,
        extension: String,
    ) = File(directory(context), "studio-${UUID.randomUUID()}.$extension")

    fun uri(
        context: Context,
        file: File,
    ): Uri = FileProvider.getUriForFile(context, "${context.packageName}.share.studio", file)

    fun cleanupExpired(context: Context) {
        val expiry = System.currentTimeMillis() - 86_400_000L
        directory(context).listFiles().orEmpty()
            .filter { it.name.startsWith("studio-") && it.lastModified() <= expiry }
            .forEach { it.delete() }
    }

    fun scheduleCleanup(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "studio-expiry",
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<StudioCleanupWorker>().setInitialDelay(24, TimeUnit.HOURS).build(),
        )
    }

    suspend fun import(
        context: Context,
        uri: Uri,
        video: Boolean,
    ): File =
        withContext(Dispatchers.IO) {
            val file = newFile(context, if (video) "mp4" else "jpg")
            try {
                require(uri.scheme == "content" || uri.scheme == "file")
                requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= 512L * 1024 * 1024) { "Media exceeds private import limit" }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                if (video) ClipTrim.initial(videoDuration(file)) else decodePhoto(file, 360).recycle()
                scheduleCleanup(context)
                file
            } catch (exception: Throwable) {
                file.delete()
                throw exception
            }
        }

    fun videoDuration(file: File): Long {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.absolutePath)
            return requireNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)).toLong()
        } finally {
            reader.release()
        }
    }

    fun videoFrame(
        file: File,
        milliseconds: Long,
        width: Int = 1920,
    ): Bitmap {
        require(width > 0)
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.absolutePath)
            val sourceWidth = requireNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)).toInt()
            val sourceHeight = requireNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)).toInt()
            require(sourceWidth > 0 && sourceHeight > 0)
            val rotation = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
            val displayWidth = if (rotation % 180 == 0) sourceWidth else sourceHeight
            val displayHeight = if (rotation % 180 == 0) sourceHeight else sourceWidth
            val scale = minOf(1.0, width.toDouble() / maxOf(displayWidth, displayHeight))
            val targetWidth = (displayWidth * scale).roundToInt().coerceAtLeast(1)
            val targetHeight = (displayHeight * scale).roundToInt().coerceAtLeast(1)
            // Both retriever APIs already rotate pixels into display orientation. Do not rotate again.
            // Supply display-oriented bounds and never upscale a small source into a large thumbnail.
            val frame =
                requireNotNull(
                    if (Build.VERSION.SDK_INT >= 27) {
                        reader.getScaledFrameAtTime(
                            milliseconds * 1000,
                            MediaMetadataRetriever.OPTION_CLOSEST,
                            targetWidth,
                            targetHeight,
                        )
                    } else {
                        require(maxOf(sourceWidth, sourceHeight) <= 4096) { "Frame exceeds Android 8 memory budget" }
                        reader.getFrameAtTime(milliseconds * 1000, MediaMetadataRetriever.OPTION_CLOSEST)
                    },
                )
            return if (frame.width <= width && frame.height <= width) {
                frame
            } else {
                val boundedScale = width.toFloat() / maxOf(frame.width, frame.height)
                Bitmap.createScaledBitmap(
                    frame,
                    (frame.width * boundedScale).roundToInt().coerceAtLeast(1),
                    (frame.height * boundedScale).roundToInt().coerceAtLeast(1),
                    true,
                ).also {
                    if (it !== frame) frame.recycle()
                }
            }
        } finally {
            reader.release()
        }
    }

    fun decodePhoto(
        file: File,
        size: Int,
    ): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported photo" }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > size * 2) sample *= 2
        val decoded = requireNotNull(BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }))
        // Platform ExifInterface handles JPEG orientation without adding a media/storage SDK.
        val orientation =
            try {
                android.media.ExifInterface(file.absolutePath).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL,
                )
            } catch (exception: Exception) {
                android.util.Log.e("ShareStudio", "Could not read imported photo orientation", exception)
                decoded.recycle()
                throw IllegalArgumentException("Could not read photo orientation", exception)
            }
        val matrix = Matrix()
        when (orientation) {
            2 -> matrix.setScale(-1f, 1f)
            3 -> matrix.setRotate(180f)
            4 -> matrix.setScale(1f, -1f)
            5 -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            6 -> matrix.setRotate(90f)
            7 -> {
                matrix.setRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            8 -> matrix.setRotate(270f)
        }
        return Bitmap.createBitmap(
            decoded,
            0,
            0,
            decoded.width,
            decoded.height,
            matrix,
            true,
        ).also { if (it !== decoded) decoded.recycle() }
    }

    fun share(
        context: Context,
        file: File,
        spanish: Boolean,
    ) {
        val resources = shareResources(context, spanish)
        val uri = uri(context, file)
        val intent =
            Intent(Intent.ACTION_SEND).apply {
                type = if (file.extension == "mp4") "video/mp4" else "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(resources.getString(R.string.share_result_clip_label), uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        context.startActivity(Intent.createChooser(intent, resources.getString(R.string.share_result_title)))
    }

    suspend fun publish(
        context: Context,
        file: File,
    ): Uri =
        withContext(Dispatchers.IO) {
            require(Build.VERSION.SDK_INT >= 29) { "Gallery saving needs Android 10; use Share on older devices" }
            val video = file.extension == "mp4"
            val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val values =
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, if (video) "video/mp4" else "image/png")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, if (video) "Movies/OpenTraining+" else "Pictures/OpenTraining+")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            val resolver = context.contentResolver
            val uri = requireNotNull(resolver.insert(collection, values))
            try {
                requireNotNull(resolver.openOutputStream(uri)).use { output ->
                    file.inputStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                    }
                }
                coroutineContext.ensureActive()
                check(resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1)
                uri
            } catch (exception: Throwable) {
                resolver.delete(uri, null, null)
                throw exception
            }
        }
}

/** Graphics & Media Engineer: receiver processes retain URI access for up to 24h, never deleted early. */
class StudioCleanupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            StudioFiles.cleanupExpired(applicationContext)
            val files = StudioFiles.directory(applicationContext).listFiles().orEmpty().filter { it.name.startsWith("studio-") }
            val pending = files.filter { it.exists() }
            if (pending.isNotEmpty()) {
                val delay = (pending.minOf { it.lastModified() } + 86_400_000L - now).coerceAtLeast(60_000L)
                WorkManager.getInstance(applicationContext).enqueue(
                    OneTimeWorkRequestBuilder<StudioCleanupWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
                )
            }
            Result.success()
        }
}
