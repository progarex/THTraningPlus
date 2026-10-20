package dev.trainingplus.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.trainingplus.domain.Journal
import org.json.JSONArray
import org.json.JSONObject

private val formats = listOf("strength", "forTime", "amrap", "emom", "intervals", "tabata", "chipper", "maxEffort", "cardio", "notes", "free")
private val scoring = listOf("none", "time", "roundsReps", "load", "reps", "distance", "calories", "passFail")
private val LocalDraftInputs = staticCompositionLocalOf<JSONObject?> { null }
private val LocalDraftNumberEdit = staticCompositionLocalOf<((String, String, String, Long?) -> Unit)?> { null }

internal fun emptyWorkout() = JSONObject().apply {
    put("id", newId()); put("name", ""); put("notes", "")
    put("source", false); put("archived", false); put("scoring", "none")
    put("version", 1); put("sections", JSONArray())
}

@Composable
internal fun WorkoutEditor(
    initial: JSONObject, movements: List<JSONObject>, unit: String,
    autosave: (JSONObject) -> Unit, save: (JSONObject) -> Unit, discard: (String) -> Unit
) {
    var document by rememberSaveable(initial.optString("id")) { mutableStateOf(initial.toString()) }
    val draft = remember(document) { JSONObject(document) }
    val editorUnit = draft.optString("inputUnit", unit)
    var picker by rememberSaveable { mutableStateOf<String?>(null) }
    var notesConfirmation by rememberSaveable { mutableStateOf<String?>(null) }
    var discardConfirm by remember { mutableStateOf(false) }
    fun update(block: (JSONObject) -> Unit) {
        val next = draft.cloneJson()
        block(next)
        next.items("sections").filter { it.optString("format") == "notes" }.forEach { section ->
            listOf("rounds", "durationMs", "restMs").forEach { field ->
                section.put(field, JSONObject.NULL)
                next.optJSONObject("rawInputs")?.remove("${section.optString("id")}:$field")
            }
        }
        document = next.toString()
        autosave(next)
    }
    fun number(recordId: String, field: String, value: Long?, text: String? = null) = update { next ->
        val record = next.items("sections").flatMap { listOf(it) + it.items("exercises") }.first { it.optString("id") == recordId }
        record.setNullable(field, value?.takeIf { it >= 0 })
        val raw = next.optJSONObject("rawInputs") ?: JSONObject().also { next.put("rawInputs", it) }
        val rawKey = "$recordId:$field"
        raw.put(rawKey, text ?: if (value != null && value < 0) "-1" else quantity(value, if (field in listOf("durationMs", "restMs", "distanceMm")) 1000 else 1))
        next.put("inputUnit", editorUnit)
        record.optJSONObject("canonicalTiming")?.let { timing ->
            val canonicalKey = if (field == "durationMs") when (record.optString("format")) {
                "emom", "intervals", "tabata" -> "workMs"
                "forTime", "chipper" -> "timeCapMs"
                else -> "durationMs"
            } else field
            timing.setNullable(canonicalKey, value?.takeIf { it >= 0 })
        }
    }
    fun changeFormat(sectionId: String, format: String) = update { next ->
        val section = next.items("sections").first { it.optString("id") == sectionId }
        val effective = listOf("rounds", "durationMs", "restMs").associateWith { section.timingQuantity(it) }
        effective.forEach { (field, value) -> section.setNullable(field, if (format == "notes") null else value) }
        section.put("format", format)
        section.remove("canonicalTiming")
        if (format == "notes") section.put("exercises", JSONArray())
    }
    if (draft.optBoolean("source")) {
        Page { Text(tr("Original samples are read-only. Duplicate one first.", "Los ejemplos originales son de solo lectura. Duplica uno primero.")) }
        return
    }
    LaunchedEffect(initial.optString("id")) { autosave(draft) }
    CompositionLocalProvider(
        LocalDraftInputs provides draft.optJSONObject("rawInputs"),
        LocalDraftNumberEdit provides { recordId, field, text, parsed -> number(recordId, field, parsed, text) }
    ) {
      Page {
        Heading(tr("Build your next session", "Crea tu próxima sesión"), tr("Edits are saved as a local draft.", "Los cambios se guardan como borrador local."))
        Entry(tr("Workout name", "Nombre del entrenamiento"), draft.optString("name"), { v -> update { it.put("name", v.take(200)) } })
        Entry(tr("Notes / instructions", "Notas / instrucciones"), draft.optString("notes"), { v -> update { it.put("notes", v.take(10000)) } }, multiline = true)
        Choice(tr("Scoring", "Puntuación"), draft.optString("scoring", "none"), scoring) { v -> update { it.put("scoring", v) } }
        draft.items("sections").forEachIndexed { index, section ->
            key(section.optString("id")) {
                fun change(block: (JSONObject) -> Unit) = update { block(it.items("sections")[index]) }
                Panel {
                    Text("${tr("Section", "Sección")} ${index + 1}", style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(enabled = index > 0, onClick = {
                            update { val a = it.items("sections").toMutableList(); java.util.Collections.swap(a, index, index - 1); it.put("sections", a.jsonArray()) }
                        }) { Text("↑") }
                        TextButton(enabled = index < draft.items("sections").lastIndex, onClick = {
                            update { val a = it.items("sections").toMutableList(); java.util.Collections.swap(a, index, index + 1); it.put("sections", a.jsonArray()) }
                        }) { Text("↓") }
                        TextButton(onClick = { update { it.getJSONArray("sections").remove(index) } }) { Text(tr("Remove section", "Eliminar sección")) }
                    }
                    Entry(tr("Section name", "Nombre de sección"), section.optString("name"), { v -> change { it.put("name", v.take(200)) } })
                    Choice(tr("Format", "Formato"), section.optString("format"), formats) { v ->
                        if (v != section.optString("format")) {
                            if (v == "notes" && section.items("exercises").isNotEmpty()) notesConfirmation = section.optString("id")
                            else changeFormat(section.optString("id"), v)
                        }
                    }
                    if (section.optString("format") == "notes") Text(tr("Notes only — no workload or timer.", "Solo notas — sin carga ni cronómetro."))
                    Entry(tr("Section instructions", "Instrucciones de sección"), section.optString("notes"), { v -> change { it.put("notes", v.take(10000)) } }, multiline = true)
                    if (section.optString("format") != "notes") {
                        NumberEntry(section, "rounds", tr("Rounds", "Rondas")) { k, v -> number(section.optString("id"), k, v) }
                        NumberEntry(section, "durationMs", tr("Work / cap (seconds)", "Trabajo / límite (segundos)"), 1000) { k, v -> number(section.optString("id"), k, v) }
                        NumberEntry(section, "restMs", tr("Rest (seconds)", "Descanso (segundos)"), 1000) { k, v -> number(section.optString("id"), k, v) }
                    }
                    section.items("exercises").forEachIndexed { j, exercise ->
                        key(exercise.optString("id")) {
                            HorizontalDivider()
                            Text(exercise.optString("name"), style = MaterialTheme.typography.titleMedium)
                            fun metric(k: String, v: Long?) = number(exercise.optString("id"), k, v)
                            NumberEntry(exercise, "reps", tr("Target reps", "Reps objetivo"), change = ::metric)
                            LoadEntry(exercise, editorUnit, tr("Target load", "Carga objetivo"), ::metric)
                            NumberEntry(exercise, "durationMs", tr("Target duration (s)", "Duración objetivo (s)"), 1000, ::metric)
                            NumberEntry(exercise, "distanceMm", tr("Target distance (m)", "Distancia objetivo (m)"), 1000, ::metric)
                            NumberEntry(exercise, "calories", tr("Target calories", "Calorías objetivo"), change = ::metric)
                            Row {
                                TextButton(enabled = j > 0, onClick = {
                                    change { val a = it.items("exercises").toMutableList(); java.util.Collections.swap(a, j, j - 1); it.put("exercises", a.jsonArray()) }
                                }) { Text("↑") }
                                TextButton(enabled = j < section.items("exercises").lastIndex, onClick = {
                                    change { val a = it.items("exercises").toMutableList(); java.util.Collections.swap(a, j, j + 1); it.put("exercises", a.jsonArray()) }
                                }) { Text("↓") }
                                TextButton(onClick = { change { it.getJSONArray("exercises").remove(j) } }) { Text(tr("Remove", "Eliminar")) }
                            }
                        }
                    }
                    if (section.optString("format") != "notes") OutlinedButton(
                        onClick = { picker = section.optString("id") }, enabled = section.items("exercises").size < 200
                    ) { Text(tr("Add movement", "Añadir ejercicio")) }
                }
            }
        }
        OutlinedButton(enabled = draft.items("sections").size < 100, onClick = {
            update {
                it.getJSONArray("sections").put(JSONObject().apply {
                    put("id", newId()); put("name", "Section ${draft.items("sections").size + 1}")
                    put("notes", ""); put("format", "strength"); put("rounds", 3)
                    put("durationMs", 60000); put("restMs", 30000); put("exercises", JSONArray())
                })
            }
        }) { Text(tr("Add section", "Añadir sección")) }
        Button(onClick = { save(draft) }, modifier = Modifier.fillMaxWidth()) { Text(tr("Save workout", "Guardar entrenamiento")) }
        TextButton(onClick = { discardConfirm = true }) { Text(tr("Discard draft", "Descartar borrador")) }
      }
    }
    notesConfirmation?.let { sectionId ->
        Confirm(tr("Switch to notes?", "¿Cambiar a notas?"),
            tr("Notes sections cannot prescribe workload. Remove this section’s movements?", "Las secciones de notas no prescriben trabajo. ¿Eliminar los ejercicios de esta sección?"),
            { notesConfirmation = null }) {
            changeFormat(sectionId, "notes")
        }
    }
    if (discardConfirm) Confirm(tr("Discard draft?", "¿Descartar borrador?"), tr("This cannot be undone.", "No se puede deshacer."), { discardConfirm = false }) { discard(draft.optString("id")) }
    if (picker != null) {
        var query by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { picker = null }, title = { Text(tr("Choose movement", "Elegir ejercicio")) },
            text = {
                Column {
                    Entry(tr("Search movements", "Buscar ejercicios"), query, { query = it })
                    Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                        movements.filter { !it.optBoolean("archived") && it.optString("name").contains(query, true) }.forEach { movement ->
                            TextButton(onClick = {
                                val sectionId = picker
                                update { d ->
                                    d.items("sections").first { it.optString("id") == sectionId }.getJSONArray("exercises").put(JSONObject().apply {
                                        put("id", newId()); put("movementId", movement.optString("id")); put("name", movement.optString("name"))
                                        movement.optJSONObject("movement")?.let { put("movement", it.cloneJson()) }
                                        put("reps", JSONObject.NULL); put("loadGrams", JSONObject.NULL)
                                    })
                                }
                                picker = null
                            }) { Text(movement.optString("name")) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picker = null }) { Text(tr("Close", "Cerrar")) } }
        )
    }
}

@Composable
internal fun NumberEntry(
    record: JSONObject, field: String, label: String, scale: Long = 1,
    change: (String, Long?) -> Unit
) {
    val raw = LocalDraftInputs.current
    val editDraft = LocalDraftNumberEdit.current
    var text by rememberSaveable(record.optString("id"), field, record.optString("format")) {
        val initial = quantity(if (record.has("canonicalTiming")) record.timingQuantity(field) else record.numberOrNull(field), scale)
        mutableStateOf(raw?.optString("${record.optString("id")}:$field", initial) ?: initial)
    }
    var invalid by rememberSaveable(record.optString("id"), field, record.optString("format")) { mutableStateOf((Journal.parseQuantity(text, scale) ?: 0) < 0) }
    Entry(label, text, { value ->
        text = value
        val parsed = Journal.parseQuantity(value, scale)
        invalid = value.isNotBlank() && (parsed == null || parsed < 0)
        if (editDraft != null) editDraft(record.optString("id"), field, value, if (invalid) -1L else parsed)
        else change(field, if (invalid) -1L else parsed)
    }, numeric = true)
    if (invalid) Text(tr("Enter a valid non-negative number.", "Introduce un número válido no negativo."), color = MaterialTheme.colorScheme.error)
}

@Composable internal fun LoadEntry(record: JSONObject, unit: String, label: String, change: (String, Long?) -> Unit) {
    val raw = LocalDraftInputs.current
    val editDraft = LocalDraftNumberEdit.current
    var text by rememberSaveable(record.optString("id"), unit) {
        val initial = record.numberOrNull("loadGrams")?.let { Journal.displayLoad(it, unit).toString() } ?: ""
        mutableStateOf(raw?.optString("${record.optString("id")}:loadGrams", initial) ?: initial)
    }
    var invalid by rememberSaveable { mutableStateOf((Journal.parseLoad(text, unit) ?: 0) < 0) }
    Entry("$label ($unit)", text, { value ->
        text = value
        val parsed = Journal.parseLoad(value, unit)
        invalid = value.isNotBlank() && (parsed == null || parsed < 0)
        if (editDraft != null) editDraft(record.optString("id"), "loadGrams", value, if (invalid) -1L else parsed)
        else change("loadGrams", if (invalid) -1L else parsed)
    }, numeric = true)
    if (invalid) Text(tr("Enter a valid non-negative load.", "Introduce una carga válida no negativa."), color = MaterialTheme.colorScheme.error)
}
