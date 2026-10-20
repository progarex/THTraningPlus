package dev.trainingplus.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

internal fun renderResultCard(session: JSONObject, unit: String, height: Int): Bitmap {
    require(height in listOf(1080, 1350, 1920)) { "Unsupported result-card dimensions." }
    val bitmap = Bitmap.createBitmap(1080, height, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bitmap)
        val background = Paint().apply {
            shader = LinearGradient(0f, 0f, 1080f, height.toFloat(), Color.rgb(45, 40, 90), Color.rgb(16, 19, 27), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, 1080f, height.toFloat(), background)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        var y = 78f
        fun text(value: String, size: Float, color: Int = Color.WHITE, maxLines: Int = 2, bold: Boolean = false): Int {
            paint.textSize = size
            paint.color = color
            paint.typeface = android.graphics.Typeface.create("sans-serif", if (bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            val layout = StaticLayout.Builder.obtain(value, 0, value.length, paint, 924)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false)
                .setMaxLines(maxLines).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
            canvas.save()
            canvas.translate(78f, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 22
            return layout.height
        }
        val mint = Color.rgb(131, 239, 196)
        val muted = Color.rgb(191, 194, 214)
        val spanish = session.optString("_shareLocale") == "es"
        fun label(en: String, es: String) = if (spanish) es else en
        val workout = session.getJSONObject("snapshot")
        text("TRAINING+", 38f, mint, bold = true)
        y += 20
        text(workout.optString("name"), 68f, maxLines = 3, bold = true)
        text("${session.optString("variant").uppercase()} · ${session.optString("status")} · ${session.optString("startedAt").take(10)}", 30f, muted, maxLines = 1)
        val logs = session.items("logs")
        val completed = logs.count { it.optBoolean("completed") }
        text("$completed ${label("COMPLETED RECORDS", "REGISTROS COMPLETADOS")}", 40f, mint, bold = true)
        text("${label("Saved session time", "Tiempo de sesión guardado")}: ${clock(session.optLong("elapsedMilliseconds"))}", 30f, muted, maxLines = 1)
        y += 12
        val exercises = workout.items("sections").flatMap { section ->
            section.items("exercises").ifEmpty {
                if (section.optString("format") == "free") listOf(JSONObject().put("id", section.optString("id")).put("name", section.optString("name"))) else emptyList()
            }
        }.associateBy { it.optString("id") }
        var shown = 0
        for (log in logs) {
            if (y + 200 > height - 130) break
            text(exercises[log.optString("exerciseId")]?.optString("name") ?: label("Actual effort", "Esfuerzo real"), 36f, maxLines = 1, bold = true)
            val status = if (log.optBoolean("completed")) label("Completed", "Completado") else label("Incomplete", "Incompleto")
            text("$status · ${actualText(log, unit)}", 29f, muted, maxLines = 2)
            shown++
        }
        if (logs.isEmpty()) text(label("No measured efforts recorded.", "No hay esfuerzos reales registrados."), 32f, muted)
        if (shown < logs.size) text("+ ${logs.size - shown} ${label("more records in your journal", "registros más en tu diario")}", 28f, muted, maxLines = 1)
        y = height - 85f
        text(label("Actual results only. Targets are not results.", "Solo resultados reales. Los objetivos no son resultados."), 25f, muted, maxLines = 1)
        return bitmap
    } catch (e: Exception) {
        bitmap.recycle()
        throw e
    }
}

private suspend fun createShareFile(context: Context, session: JSONObject, unit: String, height: Int): File =
    withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "share")
        check(directory.isDirectory || directory.mkdirs()) { "Unable to create private sharing folder." }
        val file = File(directory, "training-plus-${newId()}-1080x$height.png")
        val bitmap = renderResultCard(session, unit, height)
        try {
            FileOutputStream(file).use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "PNG encoding failed." } }
        } catch (e: Exception) {
            file.delete()
            throw e
        } finally {
            bitmap.recycle()
        }
        file
    }

@Composable
internal fun PngShareAction(session: JSONObject, unit: String, reportError: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spanish = LocalSpanish.current
    var height by rememberSaveable { mutableIntStateOf(1080) }
    var busy by remember { mutableStateOf(false) }
    Choice(tr("PNG dimensions", "Dimensiones del PNG"), "1080 × $height", listOf("1080 × 1080", "1080 × 1350", "1080 × 1920")) {
        height = it.substringAfterLast(" ").toInt()
    }
    OutlinedButton(enabled = !busy, onClick = {
        busy = true
        val snapshot = session.cloneJson().put("_shareLocale", if (spanish) "es" else "en")
        scope.launch {
            try {
                val file = createShareFile(context, snapshot, unit, height)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = ClipData.newUri(context.contentResolver, "Training+ result", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Training+"))
            } catch (e: Exception) {
                reportError(e.message ?: "Unable to share PNG.")
            } finally {
                busy = false
            }
        }
    }) { Text(if (busy) tr("Rendering PNG…", "Generando PNG…") else tr("Share PNG", "Compartir PNG")) }
}
