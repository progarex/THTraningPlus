@file:Suppress("UnsafeOptInUsageError")

package dev.trainingplus.feature.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Graphics & Media Engineer: geometry is identical on Player and Transformer. */
internal fun videoCropEffects(
    ratio: AspectRatio,
    background: Background,
    lower: Boolean = false,
): List<Effect> {
    val (width, height) = ratio.dimensions(lowerResolution = lower)
    return listOf(
        Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP),
        MatrixTransformation {
            Matrix().apply {
                setScale(background.zoom, background.zoom)
                postTranslate(
                    background.panX * (background.zoom - 1),
                    -background.panY * (background.zoom - 1),
                )
            }
        },
    )
}

internal fun clippedItem(
    file: File,
    trim: ClipTrim,
): MediaItem =
    MediaItem.Builder().setUri(Uri.fromFile(file)).setClippingConfiguration(
        MediaItem.ClippingConfiguration.Builder().setStartPositionMs(trim.startMs).setEndPositionMs(trim.endMs).build(),
    ).build()

internal object StudioVideo {
    suspend fun export(
        context: Context,
        input: File,
        output: File,
        trim: ClipTrim,
        mute: Boolean,
        ratio: AspectRatio,
        background: Background,
        bitmap: Bitmap,
        lower: Boolean,
        onProgress: (Int) -> Unit,
    ) = withContext(Dispatchers.Main.immediate) {
        require(trim.valid(StudioFiles.videoDuration(input)))
        val item =
            EditedMediaItem.Builder(clippedItem(input, trim))
                .setRemoveAudio(mute)
                .setEffects(Effects(emptyList(), videoCropEffects(ratio, background, lower)))
                .build()
        // Video setFrameRate is ignored by Media3. A transparent 30fps primary sequence drives
        // compositor timestamps, repeating source frames for 24fps/VFR input rather than faking metadata.
        // Do not add a source FrameDropEffect: its Media3 1.6.1 single-texture pool cannot satisfy
        // the compositor's two-queued-texture contract. The primary clock already selects frames.
        val clockFile = StudioFiles.newFile(context, "png")
        val transparent = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        try {
            clockFile.outputStream().use { check(transparent.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            transparent.recycle()
        }
        val (width, height) = ratio.dimensions(lowerResolution = lower)
        val clock =
            EditedMediaItem.Builder(
                MediaItem.Builder().setUri(Uri.fromFile(clockFile)).setImageDurationMs(trim.durationMs).build(),
            ).setFrameRate(30).setRemoveAudio(true).setEffects(
                Effects(
                    emptyList(),
                    listOf(
                        Presentation.createForWidthAndHeight(width, height, Presentation.LAYOUT_SCALE_TO_FIT),
                        OverlayEffect(ImmutableList.of<TextureOverlay>(BitmapOverlay.createStaticBitmapOverlay(bitmap))),
                    ),
                ),
            ).build()
        val composition =
            Composition.Builder(
                EditedMediaItemSequence.Builder(clock).build(),
                EditedMediaItemSequence.Builder(item).build(),
            ).setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL).build()
        val encoder =
            DefaultEncoderFactory.Builder(context)
                .setEnableFallback(false)
                .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(if (lower) 4_000_000 else 7_500_000).build())
                .build()
        val transformer =
            Transformer.Builder(context).setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC).setEncoderFactory(encoder).build()
        val progress =
            launch {
                val holder = ProgressHolder()
                while (true) {
                    if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress)
                    delay(250)
                }
            }
        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                transformer.addListener(
                    object : Transformer.Listener {
                        override fun onCompleted(
                            composition: Composition,
                            exportResult: ExportResult,
                        ) {
                            if (continuation.isActive) continuation.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            if (continuation.isActive) continuation.resumeWithException(exportException)
                        }
                    },
                )
                continuation.invokeOnCancellation {
                    val cancel =
                        Runnable {
                            transformer.cancel()
                            output.delete()
                        }
                    if (Looper.myLooper() == Looper.getMainLooper()) {
                        cancel.run()
                    } else {
                        Handler(Looper.getMainLooper()).post(cancel)
                    }
                }
                try {
                    transformer.start(composition, output.absolutePath)
                } catch (exception: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(exception)
                }
            }
        } catch (exception: CancellationException) {
            throw exception
        } finally {
            progress.cancel()
            transformer.cancel()
            clockFile.delete()
        }
    }
}
