package dev.trainingplus.ui

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.trainingplus.domain.Journal
import kotlinx.coroutines.delay
import org.json.JSONObject

@Composable
internal fun SessionScreen(
    session: JSONObject, unit: String, recovery: Boolean,
    elapsedTime: (JSONObject) -> Long,
    status: (String) -> Unit, timer: (String) -> Unit,
    saveLog: (JSONObject) -> Unit, deleteLog: (String) -> Unit, outcome: (Boolean?) -> Unit,
    reportError: (String) -> Unit
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(session.optString("status")) {
        while (true) { delay(1000); now = System.currentTimeMillis() }
    }
    val workout = session.getJSONObject("snapshot")
    val active = session.optString("status") in listOf("running", "paused")
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmStatus by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val elapsed = if (recovery) session.optLong("elapsedMilliseconds") else elapsedTime(session).also { now }
    Page {
        Heading(workout.optString("name"), "${session.optString("status")} · ${session.optString("variant").uppercase()} · ${session.optString("startedAt").take(16)}")
        Panel {
            Text(tr("SESSION TIME", "TIEMPO DE SESIÓN"), style = MaterialTheme.typography.labelLarge)
            Text(clock(elapsed), style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
            if (active) {
                Button(enabled = !recovery, onClick = { status(if (session.optString("status") == "running") "paused" else "running") }) {
                    Text(if (session.optString("status") == "running") tr("Pause", "Pausar") else tr("Resume", "Reanudar"))
                }
                Text(tr("Timer pauses never complete a movement.", "Pausar el cronómetro no completa ningún ejercicio."))
            }
        }
        val timerSection = workout.items("sections").firstOrNull { it.optString("id") == session.optString("timerSectionId") }
        if (timerSection != null) {
            Panel {
                Text("${tr("Section timer", "Cronómetro de sección")}: ${timerSection.optString("name")}")
                val sectionElapsed = (elapsed - session.optLong("timerStartedElapsedMs")).coerceAtLeast(0)
                val work = timerSection.timingQuantity("durationMs") ?: 0
                val rest = timerSection.timingQuantity("restMs") ?: 0
                val repeating = timerSection.optString("format") in listOf("emom", "intervals", "tabata")
                val cycle = if (repeating) work + rest else work
                val position = if (cycle > 0) sectionElapsed % cycle else sectionElapsed
                val round = if (cycle > 0) sectionElapsed / cycle + 1 else 1
                val rounds = if (repeating) timerSection.timingQuantity("rounds") else 1L
                if (rounds != null && round > rounds) Text(tr("Section timer complete — record actual results below.", "Cronómetro completo — registra resultados reales abajo."))
                else {
                    Text("${tr("Round", "Ronda")} $round · ${if (position < work) tr("Work", "Trabajo") else tr("Rest", "Descanso")}")
                    Text(clock(if (position < work) work - position else cycle - position), style = MaterialTheme.typography.headlineMedium)
                }
            }
        }
        val completed = session.items("logs").filter { it.optBoolean("completed") }
        Panel {
            Text("${completed.size} ${tr("completed records", "registros completados")}")
            Text("${completed.sumOf { it.optLong("reps") }} reps · ${completed.sumOf { it.optLong("distanceMm") } / 1000.0} m · ${completed.sumOf { it.optLong("calories") }} kcal")
            Text("${completed.sumOf { it.optLong("rounds") }} ${tr("actual rounds", "rondas reales")} · ${clock(completed.sumOf { it.optLong("durationMs") })} ${tr("measured duration", "duración medida")}")
            completed.mapNotNull { it.numberOrNull("loadGrams") }.maxOrNull()?.let {
                Text("${tr("Maximum measured load", "Carga máxima medida")}: ${Journal.displayLoad(it, unit)} $unit")
            }
            Text(tr("Only explicitly completed actual records count. Targets and session time are not scores.", "Solo cuentan los registros reales completados explícitamente. Los objetivos y el tiempo de sesión no son puntuaciones."))
        }
        if (workout.optString("scoring") == "passFail") {
            Choice(tr("Explicit outcome", "Resultado explícito"), when {
                session.isNull("passed") -> "unknown"
                session.optBoolean("passed") -> "pass"
                else -> "fail"
            }, listOf("unknown", "pass", "fail")) { outcome(if (it == "unknown") null else it == "pass") }
        }
        Text(tr("Targets are not results. Add a separate actual record for each set or round. Blank means unknown.", "Los objetivos no son resultados. Añade un registro real por serie o ronda. Vacío significa desconocido."))
        workout.items("sections").forEach { section ->
            Panel {
                Text(section.optString("name"), style = MaterialTheme.typography.titleLarge)
                Text(section.optString("format"))
                if (section.optString("notes").isNotBlank()) Text(section.optString("notes"))
                if (active && section.optString("format") != "notes") {
                    OutlinedButton(
                        enabled = !recovery && session.optString("status") == "running" && (section.timingQuantity("durationMs") ?: 0) > 0,
                        onClick = { timer(section.optString("id")) }
                    ) { Text(tr("Start / restart section timer", "Iniciar / reiniciar cronómetro")) }
                }
                val exercises = section.items("exercises").ifEmpty {
                    if (section.optString("format") == "free") listOf(JSONObject().put("id", section.optString("id")).put("name", section.optString("name"))) else emptyList()
                }
                exercises.forEach { exercise ->
                    HorizontalDivider()
                    Text(exercise.optString("name"), style = MaterialTheme.typography.titleMedium)
                    Text(targetText(exercise, unit), style = MaterialTheme.typography.bodySmall)
                    session.items("logs").filter { it.optString("exerciseId") == exercise.optString("id") && it.optString("sectionId") == section.optString("id") }.forEach { log ->
                        Text("${if (log.optBoolean("completed")) "✓" else "○"} ${actualText(log, unit)}")
                        Row {
                            TextButton(enabled = !recovery, onClick = { editing = "${section.optString("id")}|${exercise.optString("id")}|${log.optString("id")}" }) { Text(tr("Edit result", "Editar resultado")) }
                            TextButton(enabled = !recovery, onClick = { deleteId = log.optString("id") }) { Text(tr("Delete", "Eliminar")) }
                        }
                    }
                    TextButton(enabled = !recovery, onClick = { editing = "${section.optString("id")}|${exercise.optString("id")}|" }) { Text(tr("Add actual effort", "Añadir esfuerzo real")) }
                }
            }
        }
        if (active) {
            Button(enabled = !recovery, onClick = { confirmStatus = "finished" }, modifier = Modifier.fillMaxWidth()) { Text(tr("End session", "Finalizar sesión")) }
            TextButton(enabled = !recovery, onClick = { confirmStatus = "abandoned" }) { Text(tr("Abandon session", "Abandonar sesión")) }
        }
        Text(tr("Sharing includes workout name and actual results. Review before sharing.", "Se comparte el nombre y los resultados reales. Revisa antes de compartir."))
        PngShareAction(session, unit, reportError)
        OutlinedButton(onClick = {
            val text = buildString {
                append("Training+ • ${workout.optString("name")}\n${session.optString("status")} · ${session.optString("variant").uppercase()} · ${clock(elapsed)}\n")
                session.items("logs").forEach { log ->
                    val exercise = workout.items("sections").flatMap { it.items("exercises") }.firstOrNull { it.optString("id") == log.optString("exerciseId") }
                    append("${exercise?.optString("name") ?: "Effort"}: ${actualText(log, unit)} · ${if (log.optBoolean("completed")) "completed" else "incomplete"}\n")
                }
            }
            try {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }, "Training+"))
            } catch (e: Exception) { reportError(e.message ?: "No app is available to share this result.") }
        }) { Text(tr("Share result text", "Compartir resultado como texto")) }
    }
    confirmStatus?.let { pending ->
        Confirm(
            if (pending == "finished") tr("Finish session?", "¿Finalizar sesión?") else tr("Abandon session?", "¿Abandonar sesión?"),
            tr("Actual records are kept. Unlogged targets remain unknown.", "Se conservan los registros reales. Los objetivos sin registrar siguen siendo desconocidos."),
            { confirmStatus = null }
        ) { status(pending) }
    }
    if (deleteId != null) {
        val id = deleteId!!
        Confirm(tr("Delete result?", "¿Eliminar resultado?"), tr("This cannot be undone.", "No se puede deshacer."), { deleteId = null }) { deleteLog(id) }
    }
    editing?.let { encoded ->
        val ids = encoded.split("|")
        val section = workout.items("sections").first { it.optString("id") == ids[0] }
        val exercise = section.items("exercises").firstOrNull { it.optString("id") == ids[1] }
            ?: JSONObject().put("id", ids[1]).put("name", section.optString("name"))
        val existing = session.items("logs").firstOrNull { it.optString("id") == ids[2] }
        ActualDialog(section, exercise, existing, unit, { editing = null }) { saveLog(it); editing = null }
    }
}

private fun targetText(exercise: JSONObject, unit: String) = "Target: ${actualText(exercise, unit)}"
internal fun actualText(record: JSONObject, unit: String): String = buildList {
    record.numberOrNull("reps")?.let { add("$it reps") }
    record.numberOrNull("loadGrams")?.let { add("${Journal.displayLoad(it, unit)} $unit") }
    record.numberOrNull("durationMs")?.let { add("${quantity(it, 1000)} s") }
    record.numberOrNull("distanceMm")?.let { add("${quantity(it, 1000)} m") }
    record.numberOrNull("rounds")?.let { add("$it rounds") }
    record.numberOrNull("calories")?.let { add("$it kcal") }
}.joinToString(" · ").ifBlank { "—" }

@Composable
private fun ActualDialog(
    section: JSONObject, exercise: JSONObject, existing: JSONObject?, unit: String,
    dismiss: () -> Unit, save: (JSONObject) -> Unit
) {
    val fields = listOf("reps", "loadGrams", "durationMs", "distanceMm", "rounds", "calories")
    var document by rememberSaveable { mutableStateOf((existing?.cloneJson() ?: JSONObject().apply {
        put("id", newId()); put("sectionId", section.optString("id")); put("exerciseId", exercise.optString("id")); put("completed", false)
        fields.forEach { put(it, JSONObject.NULL) }
    }).toString()) }
    val log = JSONObject(document)
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    fun update(k: String, value: Long?) { document = log.cloneJson().apply { setNullable(k, value) }.toString() }
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(exercise.optString("name")) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Actual results only. Blank means unknown, not zero.", "Solo resultados reales. Vacío significa desconocido, no cero."))
                NumberEntry(log, "reps", tr("Actual reps", "Reps reales"), change = ::update)
                LoadEntry(log, unit, tr("Actual load", "Carga real"), ::update)
                NumberEntry(log, "durationMs", tr("Actual duration (s)", "Duración real (s)"), 1000, ::update)
                NumberEntry(log, "distanceMm", tr("Actual distance (m)", "Distancia real (m)"), 1000, ::update)
                NumberEntry(log, "rounds", tr("Actual rounds", "Rondas reales"), change = ::update)
                NumberEntry(log, "calories", tr("Actual calories", "Calorías reales"), change = ::update)
                Row {
                    Checkbox(checked = log.optBoolean("completed"), onCheckedChange = { document = log.cloneJson().put("completed", it).toString() })
                    Text(tr("I completed this effort successfully", "Completé este esfuerzo correctamente"), modifier = Modifier.padding(top = 12.dp))
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (fields.any { (log.numberOrNull(it) ?: 0) < 0 }) error = "Use valid non-negative numbers."
                else if (log.optBoolean("completed") && fields.filter { it != "loadGrams" }.none { (log.numberOrNull(it) ?: 0) > 0 } && (log.numberOrNull("loadGrams") ?: 0) <= 0) error = "Enter at least one positive measured result."
                else save(log)
            }) { Text(tr("Save actual record", "Guardar registro real")) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel", "Cancelar")) } }
    )
}
