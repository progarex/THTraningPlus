package dev.trainingplus.feature.competition

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.SystemClock
import java.io.File

/** Real small H.264 file: MediaStore may remove empty/invalid published test rows asynchronously. */
internal fun writeVideoFixture(
    context: Context,
    uri: Uri,
) {
    val file = File(context.filesDir, "competition-persistence-fixture.mp4")
    val codec = MediaCodec.createEncoderByType("video/avc")
    var muxer: MediaMuxer? = null
    var started = false
    try {
        val format =
            MediaFormat.createVideoFormat("video/avc", 320, 240).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, 200_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, 10)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        muxer = MediaMuxer(file.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val pixels = ByteArray(320 * 240 * 3 / 2) { 100 }
        val info = MediaCodec.BufferInfo()
        var frame = 0
        var track = -1
        var eos = false
        val deadline = SystemClock.elapsedRealtime() + 15_000
        while (!eos && SystemClock.elapsedRealtime() < deadline) {
            if (frame <= 10) {
                val input = codec.dequeueInputBuffer(10_000)
                if (input >= 0) {
                    if (frame == 10) {
                        codec.queueInputBuffer(input, 0, 0, frame * 100_000L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    } else {
                        codec.getInputBuffer(input)!!.apply {
                            clear()
                            put(pixels)
                        }
                        codec.queueInputBuffer(input, 0, pixels.size, frame * 100_000L, 0)
                    }
                    frame++
                }
            }
            val output = codec.dequeueOutputBuffer(info, 10_000)
            if (output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
                started = true
            } else if (output >= 0) {
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    check(started)
                    muxer.writeSampleData(track, codec.getOutputBuffer(output)!!, info)
                }
                eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                codec.releaseOutputBuffer(output, false)
            }
        }
        check(eos && started) { "Could not encode persistence test fixture" }
        muxer.stop()
        muxer.release()
        muxer = null
        context.contentResolver.openOutputStream(uri, "w")!!.use { output -> file.inputStream().use { it.copyTo(output) } }
    } finally {
        codec.stop()
        codec.release()
        muxer?.release()
        file.delete()
    }
}
