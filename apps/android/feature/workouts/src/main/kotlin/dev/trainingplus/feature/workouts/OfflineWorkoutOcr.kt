package dev.trainingplus.feature.workouts

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.util.AtomicFile
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.security.MessageDigest

internal data class OcrLine(val text: String, val bounds: Rect)

internal data class OfflineOcrResult(val text: String, val columns: Boolean)

/** Native OCR with APK-bundled language data. No network or telemetry client. */
internal object OfflineWorkoutOcr {
    private val models =
        mapOf(
            "eng" to "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2",
            "spa" to "6f2e04d02774a18f01bed44b1111f2cd7f3ba7ac9dc4373cd3f898a40ea6b464",
            "cat" to "250db73cd5b380d2798581295dc12f20d0828cdb335a65d833d12dfdbf57117d",
            "ita" to "b8f89e1e785118dac4d51ae042c029a64edb5c3ee42ef73027a6d412748d8827",
        )

    fun recognise(
        context: Context,
        bitmap: Bitmap,
    ): OfflineOcrResult {
        val root = File(context.noBackupFilesDir, "ocr-models")
        val tessdata = File(root, "tessdata")
        check(tessdata.isDirectory || tessdata.mkdirs()) { "Cannot prepare offline OCR storage." }
        models.forEach { (language, expected) ->
            val target = File(tessdata, "$language.traineddata")
            if (!target.exists() || digest(target) != expected) {
                val file = AtomicFile(target)
                val output = file.startWrite()
                try {
                    context.assets.open("ocr/$language.traineddata").use { it.copyTo(output) }
                    file.finishWrite(output)
                } catch (error: Exception) {
                    file.failWrite(output)
                    throw error
                }
            }
            check(digest(target) == expected) { "Bundled $language OCR data failed integrity verification." }
        }
        val engine = TessBaseAPI()
        try {
            check(engine.init(root.absolutePath, models.keys.joinToString("+"))) { "Cannot initialise bundled offline OCR." }
            engine.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
            engine.setImage(bitmap)
            val raw = engine.getUTF8Text().orEmpty()
            require(raw.isNotBlank()) { "No text found. Crop the workout, reduce glare, retake or type the text." }
            val iterator = requireNotNull(engine.resultIterator) { "OCR layout is unavailable. Retake or enter the text." }
            val lines = mutableListOf<OcrLine>()
            iterator.begin()
            do {
                val line = iterator.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE).orEmpty().trim()
                if (line.isNotEmpty()) lines.add(OcrLine(line, iterator.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE)))
            } while (iterator.next(TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE))
            require(lines.isNotEmpty()) { "No readable workout lines found. Retake or enter the text." }
            val columns =
                lines.any { a ->
                    lines.any {
                            b ->
                        a !== b && a.bounds.right < b.bounds.left && a.bounds.top < b.bounds.bottom && b.bounds.top < a.bounds.bottom
                    }
                }
            return OfflineOcrResult(
                lines.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left })).joinToString("\n") { it.text },
                columns,
            )
        } finally {
            engine.recycle()
        }
    }

    private fun digest(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
