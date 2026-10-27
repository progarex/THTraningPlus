package dev.trainingplus.feature.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.trainingplus.core.model.ClubLogoSnapshot
import java.util.Base64

object ClubLogoImages {
    fun snapshot(
        bytes: ByteArray,
        contentType: String,
    ): ClubLogoSnapshot {
        validateContainer(bytes, contentType)
        decodeBytes(bytes).recycle()
        return ClubLogoSnapshot(Base64.getEncoder().encodeToString(bytes))
    }

    fun validateContainer(
        bytes: ByteArray,
        contentType: String,
    ) {
        require(contentType == "image/webp") { "Unsupported club logo type" }
        require(bytes.size in 12..102400) { "Invalid club logo size" }
        require(String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP") {
            "Invalid club logo signature"
        }

        fun uint(offset: Int): Long =
            (bytes[offset].toLong() and 255) or ((bytes[offset + 1].toLong() and 255) shl 8) or
                ((bytes[offset + 2].toLong() and 255) shl 16) or ((bytes[offset + 3].toLong() and 255) shl 24)
        val declaredSize = uint(4)
        require(declaredSize == bytes.size.toLong() - 8) { "Invalid club logo container" }
        var offset = 12
        var imageChunks = 0
        while (offset < bytes.size) {
            require(offset + 8 <= bytes.size) { "Truncated club logo chunk" }
            val type = String(bytes, offset, 4, Charsets.US_ASCII)
            val size = uint(offset + 4)
            require(size <= bytes.size - offset - 8) { "Truncated club logo chunk" }
            require(type != "ANIM" && type != "ANMF") { "Animated club logo is not supported" }
            if (type == "VP8X") {
                require(size == 10L && bytes[offset + 8].toInt() and 2 == 0) { "Animated or invalid club logo" }
            }
            if (type == "VP8 " || type == "VP8L") imageChunks++
            offset += 8 + size.toInt() + (size.toInt() and 1)
        }
        require(offset == bytes.size && imageChunks == 1) { "Invalid club logo image" }
    }

    fun decode(snapshot: ClubLogoSnapshot): Bitmap {
        val bytes = Base64.getDecoder().decode(snapshot.base64)
        validateContainer(bytes, snapshot.contentType)
        return decodeBytes(bytes)
    }

    private fun decodeBytes(bytes: ByteArray): Bitmap {
        require(bytes.size in 12..102400) { "Invalid club logo size" }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        require(options.outMimeType == "image/webp" && options.outWidth in 1..1024 && options.outHeight in 1..1024) {
            "Invalid club logo dimensions"
        }
        return requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) { "Cannot decode club logo" }
    }
}
