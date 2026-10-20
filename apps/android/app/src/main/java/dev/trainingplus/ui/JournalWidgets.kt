package dev.trainingplus.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal val LocalSpanish = staticCompositionLocalOf { false }
@Composable internal fun tr(en: String, es: String) = if (LocalSpanish.current) es else en
internal fun newId() = UUID.randomUUID().toString()
internal fun JSONObject.items(key: String): List<JSONObject> =
    optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
internal fun JSONObject.cloneJson() = JSONObject(toString())
internal fun JSONObject.numberOrNull(key: String): Long? =
    if (isNull(key) || !has(key)) null else optLong(key)
internal fun JSONObject.timingQuantity(field: String): Long? {
    val timing = optJSONObject("canonicalTiming") ?: return numberOrNull(field)
    val mapped = if (field == "durationMs") when (optString("format")) {
        "emom", "intervals", "tabata" -> "workMs"
        "forTime", "chipper" -> "timeCapMs"
        else -> "durationMs"
    } else field
    return timing.numberOrNull(mapped)
}
internal fun JSONObject.setNullable(key: String, value: Long?) { put(key, value ?: JSONObject.NULL) }
internal fun List<JSONObject>.jsonArray() = JSONArray().also { a -> forEach { a.put(it) } }
internal fun clock(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0) / 1000
    return "%02d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
}
internal fun quantity(value: Long?, scale: Long = 1): String =
    value?.let { if (it % scale == 0L) (it / scale).toString() else (it.toDouble() / scale).toString() } ?: ""

@Composable
internal fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), content = content
    )
}

@Composable internal fun Heading(title: String, subtitle: String = "") {
    Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    if (subtitle.isNotEmpty()) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
internal fun Entry(
    label: String, value: String, onChange: (String) -> Unit,
    numeric: Boolean = false, multiline: Boolean = false
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        modifier = Modifier.fillMaxWidth(), singleLine = !multiline,
        minLines = if (multiline) 2 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text)
    )
}

@Composable
internal fun Choice(label: String, value: String, options: List<String>, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: $value")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option) }, onClick = { open = false; onChange(option) })
            }
        }
    }
}

@Composable
internal fun Confirm(title: String, body: String, dismiss: () -> Unit, action: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(title) }, text = { Text(body) },
        confirmButton = { TextButton(onClick = { dismiss(); action() }) { Text(tr("Confirm", "Confirmar")) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel", "Cancelar")) } }
    )
}

@Composable
internal fun NameDialog(initial: String, dismiss: () -> Unit, save: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(tr("Custom movement", "Ejercicio personalizado")) },
        text = { Entry(tr("Movement name", "Nombre del ejercicio"), name, { name = it.take(200) }) },
        confirmButton = { TextButton(onClick = { save(name); dismiss() }, enabled = name.isNotBlank()) { Text(tr("Save", "Guardar")) } },
        dismissButton = { TextButton(onClick = dismiss) { Text(tr("Cancel", "Cancelar")) } }
    )
}

@Composable
internal fun WorkoutTile(workout: JSONObject, open: () -> Unit) {
    Card(onClick = open, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(workout.optString("name"), style = MaterialTheme.typography.titleMedium)
            Text(
                "${workout.items("sections").size} ${tr("sections", "secciones")} · " +
                    if (workout.optBoolean("source")) tr("Original sample • read-only", "Ejemplo original • solo lectura")
                    else tr("Your workout", "Tu entrenamiento"),
                style = MaterialTheme.typography.bodySmall
            )
            if (workout.optBoolean("archived")) Text(tr("Archived", "Archivado"))
        }
    }
}
