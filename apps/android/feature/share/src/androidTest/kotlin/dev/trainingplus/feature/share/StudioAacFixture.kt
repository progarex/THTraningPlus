package dev.trainingplus.feature.share

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/** Graphics & Media Engineer: deterministic 440Hz PCM -> real AAC, with no external asset or decoder skip. */
internal object StudioAacFixture {
    private const val RATE = 48_000
    private const val TOTAL_SAMPLES = RATE * 3
    private const val MIME = "audio/mp4a-latm"

    private data class Packet(val bytes: ByteArray, val timeUs: Long, val flags: Int)

    private data class Encoded(val format: MediaFormat, val packets: List<Packet>)

    fun muxWithVideo(
        context: Context,
        video: File,
    ): File {
        val audio = encodeTone()
        val output = StudioFiles.newFile(context, "mp4")
        val extractor = MediaExtractor()
        val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            extractor.setDataSource(video.absolutePath)
            val sourceTrack =
                (0 until extractor.trackCount).single {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == "video/avc"
                }
            val videoTrack = muxer.addTrack(extractor.getTrackFormat(sourceTrack))
            val audioTrack = muxer.addTrack(audio.format)
            muxer.start()
            started = true
            extractor.selectTrack(sourceTrack)
            val buffer = ByteBuffer.allocateDirect(1024 * 1024)
            val info = MediaCodec.BufferInfo()
            while (extractor.sampleTime >= 0) {
                buffer.clear()
                val count = extractor.readSampleData(buffer, 0)
                if (count < 0) break
                info.set(0, count, extractor.sampleTime, extractor.sampleFlags)
                muxer.writeSampleData(videoTrack, buffer, info)
                if (!extractor.advance()) break
            }
            // Normalize encoder priming timestamps, retaining every AAC packet and its real cadence.
            val origin = audio.packets.first().timeUs
            audio.packets.forEach { packet ->
                info.set(0, packet.bytes.size, packet.timeUs - origin, packet.flags)
                muxer.writeSampleData(audioTrack, ByteBuffer.wrap(packet.bytes), info)
            }
            return output
        } catch (exception: Throwable) {
            output.delete()
            throw exception
        } finally {
            extractor.release()
            try {
                if (started) muxer.stop()
            } finally {
                muxer.release()
            }
        }
    }

    private fun encodeTone(): Encoded {
        val codec = MediaCodec.createEncoderByType(MIME)
        var started = false
        try {
            val format =
                MediaFormat.createAudioFormat(MIME, RATE, 1).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 4096)
                }
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            started = true
            var samplesQueued = 0
            var inputEnded = false
            var outputEnded = false
            var outputFormat: MediaFormat? = null
            val packets = mutableListOf<Packet>()
            val info = MediaCodec.BufferInfo()
            val deadline = System.currentTimeMillis() + 20_000
            while (!outputEnded && System.currentTimeMillis() < deadline) {
                if (!inputEnded) {
                    val index = codec.dequeueInputBuffer(10_000)
                    if (index >= 0) {
                        val timeUs = samplesQueued * 1_000_000L / RATE
                        if (samplesQueued == TOTAL_SAMPLES) {
                            codec.queueInputBuffer(index, 0, 0, timeUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            val input = requireNotNull(codec.getInputBuffer(index)).order(ByteOrder.LITTLE_ENDIAN)
                            input.clear()
                            val count = minOf(1024, TOTAL_SAMPLES - samplesQueued, input.remaining() / 2)
                            check(count > 0)
                            repeat(count) { sample ->
                                val phase = 2 * PI * 440 * (samplesQueued + sample).toDouble() / RATE
                                input.putShort((sin(phase) * 12_000).toInt().toShort())
                            }
                            codec.queueInputBuffer(index, 0, count * 2, timeUs, 0)
                            samplesQueued += count
                        }
                    }
                }
                when (val index = codec.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outputFormat = codec.outputFormat
                    else ->
                        if (index >= 0) {
                            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                val bytes = ByteArray(info.size)
                                requireNotNull(codec.getOutputBuffer(index)).apply {
                                    position(info.offset)
                                    limit(info.offset + info.size)
                                    get(bytes)
                                }
                                packets += Packet(bytes, info.presentationTimeUs, info.flags)
                            }
                            outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            codec.releaseOutputBuffer(index, false)
                        }
                }
            }
            check(outputEnded && packets.isNotEmpty()) { "AAC fixture encoder timed out or returned no samples" }
            return Encoded(requireNotNull(outputFormat), packets)
        } finally {
            try {
                if (started) codec.stop()
            } finally {
                codec.release()
            }
        }
    }

    fun assertPlayableAudio(file: File) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var started = false
        try {
            extractor.setDataSource(file.absolutePath)
            val audioTrack =
                (0 until extractor.trackCount).single {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MIME
                }
            val format = extractor.getTrackFormat(audioTrack)
            org.junit.Assert.assertEquals(RATE, format.getInteger(MediaFormat.KEY_SAMPLE_RATE))
            extractor.selectTrack(audioTrack)
            val timestamps = mutableListOf<Long>()
            while (extractor.sampleTime >= 0) {
                timestamps += extractor.sampleTime
                if (!extractor.advance()) break
            }
            org.junit.Assert.assertTrue("AAC packets must cover the clip", timestamps.size >= 100)
            org.junit.Assert.assertTrue("AAC starts at the clipped origin", timestamps.first() in 0..30_000)
            org.junit.Assert.assertTrue("AAC must retain three seconds", timestamps.last() in 2_900_000..3_050_000)
            org.junit.Assert.assertTrue(timestamps.zipWithNext().all { (a, b) -> b > a && b - a <= 30_000 })
            extractor.seekTo(0, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val codec = MediaCodec.createDecoderByType(MIME)
            decoder = codec
            codec.configure(format, null, null, 0)
            codec.start()
            started = true
            val info = MediaCodec.BufferInfo()
            var inputEnded = false
            var outputEnded = false
            var pcmBytes = 0L
            var nonSilent = false
            var bytesPerSample = 2
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var sampleRate = RATE
            val deadline = System.currentTimeMillis() + 20_000
            while (!outputEnded && System.currentTimeMillis() < deadline) {
                if (!inputEnded) {
                    val index = codec.dequeueInputBuffer(10_000)
                    if (index >= 0) {
                        val input = requireNotNull(codec.getInputBuffer(index))
                        input.clear()
                        val count = extractor.readSampleData(input, 0)
                        if (count < 0) {
                            codec.queueInputBuffer(index, 0, 0, 3_000_000, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            codec.queueInputBuffer(index, 0, count, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                when (val index = codec.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val output = codec.outputFormat
                        channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        sampleRate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (output.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            bytesPerSample =
                                if (output.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                        }
                    }
                    else ->
                        if (index >= 0) {
                            if (info.size > 0) {
                                val output = requireNotNull(codec.getOutputBuffer(index))
                                output.position(info.offset)
                                output.limit(info.offset + info.size)
                                while (output.hasRemaining()) if (output.get().toInt() != 0) nonSilent = true
                                pcmBytes += info.size
                            }
                            outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            codec.releaseOutputBuffer(index, false)
                        }
                }
            }
            org.junit.Assert.assertTrue("AAC decoder must reach EOS", outputEnded)
            org.junit.Assert.assertTrue("Retained tone must decode to non-silent PCM", nonSilent)
            val decodedDurationUs = pcmBytes * 1_000_000 / (sampleRate * channels * bytesPerSample)
            org.junit.Assert.assertTrue("Decoded AAC duration: $decodedDurationUs", decodedDurationUs in 2_900_000..3_100_000)
        } finally {
            extractor.release()
            try {
                if (started) decoder?.stop()
            } finally {
                decoder?.release()
            }
        }
    }
}
