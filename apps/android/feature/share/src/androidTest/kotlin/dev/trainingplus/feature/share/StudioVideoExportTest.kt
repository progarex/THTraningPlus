@file:Suppress("UnsafeOptInUsageError")

package dev.trainingplus.feature.share

import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.Presentation
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer

/** Graphics & Media Engineer: fully local generated 24fps input exercises real 30fps composition. */
@RunWith(AndroidJUnit4::class)
class StudioVideoExportTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun healthSummaryExportsAsH264VideoWithSourceAttribution() =
        runBlocking {
            val input = createVideoFixture()
            val output = StudioFiles.newFile(context, "mp4")
            val card =
                ShareCardData(
                    title = "Free run",
                    date = "2026-10-28",
                    score = "12.00 km",
                    stats =
                        listOf(
                            CardStat("Distance", "12.00 km"),
                            CardStat("Elapsed", "01:00:00"),
                            CardStat("Average heart rate", "145 bpm"),
                            CardStat("Active calories", "600 kcal"),
                        ),
                    healthSource = "Source: Garmin",
                )
            val background = Background(BackgroundKind.VIDEO)
            val bitmap =
                ShareCardRenderer.render(
                    context,
                    card,
                    background,
                    AspectRatio.SQUARE,
                    ShareLayout.SCORE_HERO,
                    videoOverlay = true,
                )
            try {
                StudioVideo.export(
                    context, input, output, ClipTrim(0, 3000), true,
                    AspectRatio.SQUARE, background, bitmap, false,
                ) { }
                assertTrue(StudioFiles.videoDuration(output) in 2950..3050)
                val frame = decodeFullResolutionFrame(output, 1500)
                try {
                    assertEquals(1080, frame.width)
                    assertEquals(1080, frame.height)
                    var sourcePixels = 0
                    for (y in 940 until 980) for (x in 518 until 1008) {
                        if (android.graphics.Color.alpha(bitmap.getPixel(x, y)) == 255 &&
                            CardContrast.luminance(bitmap.getPixel(x, y)) > .95 &&
                            CardContrast.luminance(frame.getPixel(x, y)) > .6
                        ) {
                            sourcePixels++
                        }
                    }
                    assertTrue("Source attribution must survive the encoded video", sourcePixels > 50)
                } finally {
                    frame.recycle()
                }
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(output.absolutePath)
                    assertTrue(
                        (0 until extractor.trackCount).any {
                            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == "video/avc"
                        },
                    )
                } finally {
                    extractor.release()
                }
            } finally {
                bitmap.recycle()
                output.delete()
                input.delete()
            }
        }

    @Test
    fun sourceCropKeepsZoomAndPanWithoutSingleTextureFrameDropper() {
        val background = Background(BackgroundKind.VIDEO, zoom = 1.7f, panX = .25f, panY = -.5f)
        AspectRatio.entries.forEach { ratio ->
            listOf(false, true).forEach { lower ->
                val effects = videoCropEffects(ratio, background, lower)
                assertFalse(effects.any { it is FrameDropEffect })
                assertTrue(effects.first() is Presentation)
                val transform = effects.filterIsInstance<MatrixTransformation>().single { it !is Presentation }
                val values = FloatArray(9)
                transform.getMatrix(0).getValues(values)
                assertEquals(1.7f, values[Matrix.MSCALE_X], .0001f)
                assertEquals(1.7f, values[Matrix.MSCALE_Y], .0001f)
                assertEquals(.175f, values[Matrix.MTRANS_X], .0001f)
                assertEquals(.35f, values[Matrix.MTRANS_Y], .0001f)
            }
        }
    }

    @Test fun exportedH264IsClippedFullSizeThirtyFpsAndSilent() =
        runBlocking {
            val input = createVideoFixture()
            try {
                AspectRatio.entries.forEach { ratio ->
                    val output = StudioFiles.newFile(context, "mp4")
                    val bitmap =
                        ShareCardRenderer.render(
                            context,
                            ShareCardData("Device export test", "2026-10-22", "3:00"),
                            Background(BackgroundKind.VIDEO),
                            ratio,
                            ShareLayout.OVERLAY_MINIMAL,
                            videoOverlay = true,
                        )
                    try {
                        StudioVideo.export(
                            context, input, output,
                            ClipTrim(
                                0,
                                3000,
                            ),
                            true, ratio, Background(BackgroundKind.VIDEO), bitmap, false,
                        ) { }
                        val extractor = MediaExtractor()
                        try {
                            extractor.setDataSource(output.absolutePath)
                            val video =
                                (0 until extractor.trackCount).first {
                                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == "video/avc"
                                }
                            assertFalse(
                                (0 until extractor.trackCount).any {
                                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                                },
                            )
                            val format = extractor.getTrackFormat(video)
                            val width = format.getInteger(MediaFormat.KEY_WIDTH)
                            val height = format.getInteger(MediaFormat.KEY_HEIGHT)
                            val rotation =
                                if (format.containsKey(
                                        MediaFormat.KEY_ROTATION,
                                    )
                                ) {
                                    format.getInteger(MediaFormat.KEY_ROTATION)
                                } else {
                                    0
                                }
                            assertEquals(ratio.width, if (rotation % 180 == 0) width else height)
                            assertEquals(ratio.height, if (rotation % 180 == 0) height else width)
                            extractor.selectTrack(video)
                            val timestamps = mutableListOf<Long>()
                            while (extractor.sampleTime >= 0) {
                                timestamps += extractor.sampleTime
                                if (!extractor.advance()) break
                            }
                            assertTrue("frames=${timestamps.size}", timestamps.size in 89..91)
                            assertTrue(timestamps.last() in 2_930_000..3_010_000)
                            val ordered = timestamps.sorted()
                            assertTrue(ordered.zipWithNext().all { (a, b) -> b - a in 33_000..34_000 })
                        } finally {
                            extractor.release()
                        }
                        val frame = decodeFullResolutionFrame(output, 1500)
                        try {
                            assertEquals(ratio.width, frame.width)
                            assertEquals(ratio.height, frame.height)
                            // An opaque primary clock would hide the entire selected background.
                            val corner = frame.getPixel(0, 0)
                            assertTrue("Transparent clock must preserve the source video", android.graphics.Color.red(corner) > 3)
                            var verified = false
                            loop@ for (y in 4 until bitmap.height - 4 step 2) {
                                for (x in 4 until bitmap.width - 4 step 2) {
                                    val patch =
                                        listOf(
                                            bitmap.getPixel(x, y),
                                            bitmap.getPixel(x - 2, y),
                                            bitmap.getPixel(x + 2, y),
                                            bitmap.getPixel(x, y - 2),
                                            bitmap.getPixel(x, y + 2),
                                        )
                                    if (patch.all { android.graphics.Color.alpha(it) == 255 && CardContrast.luminance(it) > .95 }) {
                                        assertTrue(
                                            "Overlay must align with the rendered geometry",
                                            CardContrast.luminance(frame.getPixel(x, y)) > .7,
                                        )
                                        verified = true
                                        break@loop
                                    }
                                }
                            }
                            assertTrue("Fixture needs an opaque text patch", verified)
                        } finally {
                            frame.recycle()
                        }
                    } finally {
                        bitmap.recycle()
                        output.delete()
                    }
                }
            } finally {
                input.delete()
            }
        }

    @Test fun cancellingTransformerDeletesPrivatePartialFile() =
        runBlocking {
            val input = createVideoFixture()
            val output = StudioFiles.newFile(context, "mp4")
            val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
            try {
                val job =
                    launch(Dispatchers.Main) {
                        StudioVideo.export(
                            context, input, output,
                            ClipTrim(
                                0,
                                3000,
                            ),
                            true, AspectRatio.STORY, Background(BackgroundKind.VIDEO), bitmap, false,
                        ) { }
                    }
                delay(100)
                job.cancelAndJoin()
                assertFalse(output.exists())
            } finally {
                bitmap.recycle()
                input.delete()
                output.delete()
            }
        }

    @Test
    fun unmutedExportRetainsPlayableAacAndClippedH264() =
        runBlocking {
            val video = createVideoFixture()
            try {
                val input = withContext(Dispatchers.IO) { StudioAacFixture.muxWithVideo(context, video) }
                try {
                    val output = StudioFiles.newFile(context, "mp4")
                    val ratio = AspectRatio.SQUARE
                    val background = Background(BackgroundKind.VIDEO)
                    val bitmap =
                        ShareCardRenderer.render(
                            context,
                            ShareCardData("AAC export test", "2026-10-22", "3:00"),
                            background,
                            ratio,
                            ShareLayout.OVERLAY_MINIMAL,
                            videoOverlay = true,
                        )
                    try {
                        StudioVideo.export(
                            context,
                            input,
                            output,
                            ClipTrim(0, 3000),
                            false,
                            ratio,
                            background,
                            bitmap,
                            false,
                        ) { }
                        val extractor = MediaExtractor()
                        try {
                            extractor.setDataSource(output.absolutePath)
                            val mimeTypes =
                                (0 until extractor.trackCount).map {
                                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
                                }
                            assertEquals(1, mimeTypes.count { it == "video/avc" })
                            assertEquals(1, mimeTypes.count { it == "audio/mp4a-latm" })
                        } finally {
                            extractor.release()
                        }
                        assertTrue("AV clip must retain three seconds", StudioFiles.videoDuration(output) in 2950..3050)
                        val decodedFrame = decodeFullResolutionFrame(output, 1500)
                        try {
                            assertEquals(ratio.width, decodedFrame.width)
                            assertEquals(ratio.height, decodedFrame.height)
                        } finally {
                            decodedFrame.recycle()
                        }
                        withContext(Dispatchers.IO) { StudioAacFixture.assertPlayableAudio(output) }
                    } finally {
                        bitmap.recycle()
                        output.delete()
                    }
                } finally {
                    input.delete()
                }
            } finally {
                video.delete()
            }
        }

    @Test
    fun videoThumbnailKeepsDisplayRotationAndDoesNotUpscale() =
        runBlocking {
            listOf(0, 90, 180, 270).forEach { rotation ->
                val input = createVideoFixture(rotation)
                try {
                    val frame = StudioFiles.videoFrame(input, 1500, width = 320)
                    try {
                        assertEquals(if (rotation % 180 == 0) 160 else 96, frame.width)
                        assertEquals(if (rotation % 180 == 0) 96 else 160, frame.height)
                    } finally {
                        frame.recycle()
                    }
                    val thumbnail = StudioFiles.videoFrame(input, 1500, width = 128)
                    try {
                        assertEquals(if (rotation % 180 == 0) 128 else 77, thumbnail.width)
                        assertEquals(if (rotation % 180 == 0) 77 else 128, thumbnail.height)
                    } finally {
                        thumbnail.recycle()
                    }
                } finally {
                    input.delete()
                }
            }
        }

    private fun decodeFullResolutionFrame(
        file: File,
        milliseconds: Long,
    ): Bitmap {
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(file.absolutePath)
            val width = requireNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)).toInt()
            val height = requireNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)).toInt()
            val rotation = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
            // Platform retrieval already applies display rotation, including 180 degrees.
            val frame = requireNotNull(reader.getFrameAtTime(milliseconds * 1000, MediaMetadataRetriever.OPTION_CLOSEST))
            try {
                assertEquals(if (rotation % 180 == 0) width else height, frame.width)
                assertEquals(if (rotation % 180 == 0) height else width, frame.height)
                return frame
            } catch (exception: Throwable) {
                frame.recycle()
                throw exception
            }
        } finally {
            reader.release()
        }
    }

    private suspend fun createVideoFixture(rotation: Int = 0): File =
        withContext(Dispatchers.IO) {
            val encoderInfo =
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.firstOrNull { info ->
                    info.isEncoder && info.supportedTypes.any { it == "video/avc" } &&
                        info.getCapabilitiesForType("video/avc").colorFormats.contains(
                            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
                        )
                }
            assumeTrue("Device needs a byte-buffer H264 fixture encoder", encoderInfo != null)
            val codec = MediaCodec.createByCodecName(requireNotNull(encoderInfo).name)
            val file = StudioFiles.newFile(context, "mp4")
            val muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer.setOrientationHint(rotation)
            var started = false
            try {
                val width = 160
                val height = 96
                val frameSize = width * height * 3 / 2
                val format =
                    MediaFormat.createVideoFormat("video/avc", width, height).apply {
                        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                        setInteger(MediaFormat.KEY_BIT_RATE, 250_000)
                        setInteger(MediaFormat.KEY_FRAME_RATE, 24)
                        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                    }
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var frame = 0
                var inputEnded = false
                var outputEnded = false
                var track = -1
                val deadline = System.currentTimeMillis() + 20_000
                while (!outputEnded && System.currentTimeMillis() < deadline) {
                    if (!inputEnded) {
                        val index = codec.dequeueInputBuffer(10_000)
                        if (index >= 0) {
                            if (frame == 72) {
                                codec.queueInputBuffer(index, 0, 0, 3_000_000, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputEnded = true
                            } else {
                                val buffer = requireNotNull(codec.getInputBuffer(index))
                                buffer.clear()
                                buffer.put(ByteArray(width * height) { (48 + frame % 96).toByte() })
                                buffer.put(ByteArray(width * height / 2) { 128.toByte() })
                                codec.queueInputBuffer(index, 0, frameSize, frame * 1_000_000L / 24, 0)
                                frame++
                            }
                        }
                    }
                    when (val index = codec.dequeueOutputBuffer(info, 10_000)) {
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            track = muxer.addTrack(codec.outputFormat)
                            muxer.start()
                            started = true
                        }
                        else ->
                            if (index >= 0) {
                                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                    val buffer: ByteBuffer = requireNotNull(codec.getOutputBuffer(index))
                                    buffer.position(info.offset)
                                    buffer.limit(info.offset + info.size)
                                    muxer.writeSampleData(track, buffer, info)
                                }
                                outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                                codec.releaseOutputBuffer(index, false)
                            }
                    }
                }
                check(outputEnded) { "Fixture encoder timed out" }
                file
            } catch (exception: Throwable) {
                file.delete()
                throw exception
            } finally {
                runCatching { codec.stop() }
                codec.release()
                if (started) muxer.stop()
                muxer.release()
            }
        }
}
