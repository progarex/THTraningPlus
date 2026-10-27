package dev.trainingplus.feature.workouts

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.domain.ConflictChoice
import dev.trainingplus.core.domain.ConflictKind
import dev.trainingplus.core.domain.ImportConflict
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

internal const val EXCHANGE_EXTENSION = ".otjson"

/** Writes [json] to the private share cache and opens the Android share sheet. */
internal fun shareExchangeFile(
    context: Context,
    json: String,
    name: String,
    chooserTitle: String,
) {
    val directory = File(context.cacheDir, "share").apply { mkdirs() }
    val safe = name.replace(Regex("[^A-Za-z0-9._-]+"), "-").trim('-').take(60).ifBlank { "opentraining" }
    val file = File(directory, safe + EXCHANGE_EXTENSION)
    file.writeText(json, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    context.startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, name)
                clipData = ClipData.newRawUri(name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            chooserTitle,
        ),
    )
}

/** Settings › Data & sharing: backups, results export, import and the AI hand-off. */
@Composable
internal fun DataScreen(
    spanish: Boolean,
    exchange: ExchangeViewModel,
    state: ExchangeState,
    pounds: Boolean,
    createWithAi: () -> Unit,
    reload: () -> Unit,
    back: () -> Unit,
) {
    fun t(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var pasting by rememberSaveable { mutableStateOf(false) }
    var confirmUndo by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now().toString()

    fun write(
        uri: Uri?,
        produce: suspend () -> String,
    ) {
        if (uri == null) return
        working = true
        status = null
        failure = null
        scope.launch {
            try {
                val text = produce()
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter(Charsets.UTF_8).use { it.write(text) }
                }
                status = t("Saved.", "Guardado.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failure = t("Could not save the file: ", "No se pudo guardar el archivo: ") + (error.message ?: error.javaClass.simpleName)
            } finally {
                working = false
            }
        }
    }
    val backupLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            write(uri) { exchange.backupJson() }
        }
    val resultsLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            write(uri) { exchange.resultsJson() }
        }
    val csvLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
            write(uri) { exchange.resultsCsv(pounds) }
        }
    val openLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) exchange.openUri(uri, t("File", "Archivo"))
        }
    val busy = working || state.busy

    LazyColumn(
        Modifier.fillMaxSize().testTag("data-screen"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("Data & sharing", "Datos y compartir"),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                TextButton(onClick = back, modifier = Modifier.testTag("data-back")) { Text(t("Back", "Volver")) }
            }
        }
        item {
            Text(
                t(
                    "Files stay on this phone until you choose where to save or share them. No account or internet connection is needed.",
                    "Los archivos se quedan en este teléfono hasta que eliges dónde " +
                        "guardarlos o compartirlos. No se necesita cuenta ni internet.",
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (busy) item { CircularProgressIndicator(Modifier.testTag("data-busy")) }
        status?.let { item { Text(it, Modifier.testTag("data-status")) } }
        state.message?.let { message ->
            item {
                Text(
                    when (message) {
                        ExchangeMessage.IMPORTED -> t("Import complete.", "Importación completada.")
                        ExchangeMessage.UNDONE -> t("The last import was undone.", "Se deshizo la última importación.")
                    },
                    Modifier.testTag("data-message"),
                )
            }
        }
        (failure ?: state.error)?.let {
            item {
                Text(
                    if (failure == null) t("Import failed: ", "No se pudo importar: ") + it else it,
                    Modifier.testTag("data-error"),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        item { DataSection(t("Back up", "Copia de seguridad")) }
        item {
            DataAction(
                t("Export full backup", "Exportar copia completa"),
                t(
                    "Your workouts, programs, progress, results, profile and " +
                        "settings in one .otjson file. GPS routes and photos are not included.",
                    "Tus entrenamientos, programas, progreso, resultados, perfil y " +
                        "ajustes en un archivo .otjson. No incluye rutas GPS ni fotos.",
                ),
                "data-backup",
                !busy,
            ) { backupLauncher.launch("opentraining-backup-$today$EXCHANGE_EXTENSION") }
        }
        item { DataSection(t("Results", "Resultados")) }
        item {
            DataAction(
                t("Export results (.otjson)", "Exportar resultados (.otjson)"),
                t(
                    "Results and program progress, ready to import on another phone.",
                    "Resultados y progreso de programas, listos para importar en otro teléfono.",
                ),
                "data-results",
                !busy,
            ) { resultsLauncher.launch("opentraining-results-$today$EXCHANGE_EXTENSION") }
        }
        item {
            DataAction(
                t("Export results (CSV)", "Exportar resultados (CSV)"),
                t("One row per scored part, for spreadsheets.", "Una fila por parte puntuada, para hojas de cálculo."),
                "data-csv",
                !busy,
            ) { csvLauncher.launch("opentraining-results-$today.csv") }
        }
        item { DataSection(t("Import", "Importar")) }
        item {
            DataAction(
                t("Import from a file", "Importar desde un archivo"),
                t(
                    "Choose an .otjson or .json file. You will see a preview before anything is saved.",
                    "Elige un archivo .otjson o .json. Verás una vista previa antes de guardar nada.",
                ),
                "data-import-file",
                !busy,
            ) { openLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
        }
        item {
            DataAction(
                t("Paste text", "Pegar texto"),
                t("Paste JSON copied from another app or an AI chat.", "Pega JSON copiado de otra app o de un chat de IA."),
                "data-paste",
                !busy,
            ) { pasting = true }
        }
        state.undo?.let { undo ->
            item {
                DataAction(
                    t("Undo last import", "Deshacer última importación"),
                    if (spanish) "Disponible durante 24 horas después de importar." else undo.summary,
                    "data-undo",
                    !busy,
                ) { confirmUndo = true }
            }
        }
        item { DataSection(t("Create with AI", "Crear con IA")) }
        item {
            DataAction(
                t("Create with AI", "Crear con IA"),
                t(
                    "Ask any AI chat app for a workout or program, then share its answer back here.",
                    "Pide a cualquier app de chat con IA un entrenamiento o programa y comparte su respuesta aquí.",
                ),
                "data-ai",
                !busy,
                createWithAi,
            )
        }
    }
    if (pasting) {
        PasteDialog(
            spanish,
            initial = clipboard.getText()?.text.orEmpty(),
            dismiss = { pasting = false },
        ) { text ->
            pasting = false
            exchange.openText(text, t("Pasted text", "Texto pegado"))
        }
    }
    if (confirmUndo) {
        AlertDialog(
            onDismissRequest = { confirmUndo = false },
            title = { Text(t("Undo last import?", "¿Deshacer la última importación?")) },
            text = {
                Text(
                    t(
                        "Items added by the import are removed and replaced items are restored.",
                        "Se eliminan los elementos añadidos y se restauran los reemplazados.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmUndo = false
                    exchange.undo(reload)
                }, modifier = Modifier.testTag("data-undo-confirm")) { Text(t("Undo", "Deshacer")) }
            },
            dismissButton = { TextButton(onClick = { confirmUndo = false }) { Text(t("Cancel", "Cancelar")) } },
        )
    }
}

@Composable
internal fun PasteDialog(
    spanish: Boolean,
    initial: String,
    dismiss: () -> Unit,
    submit: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial.take(MAX_PASTE_CHARS)) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(wording(spanish, "Paste text", "Pegar texto")) },
        text = {
            OutlinedTextField(
                text,
                { text = it.take(MAX_PASTE_CHARS) },
                Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 320.dp).testTag("data-paste-field"),
                placeholder = {
                    Text(
                        wording(spanish, "Paste the JSON or the whole AI reply", "Pega el JSON o la respuesta completa de la IA"),
                    )
                },
            )
        },
        confirmButton = {
            TextButton(onClick = { submit(text) }, enabled = text.isNotBlank(), modifier = Modifier.testTag("data-paste-preview")) {
                Text(wording(spanish, "Preview", "Vista previa"))
            }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(wording(spanish, "Cancel", "Cancelar")) } },
    )
}

/** Pasted text is held in memory and the text field; the 5 MB file limit still applies on parse. */
private const val MAX_PASTE_CHARS = 1_000_000

@Composable
private fun DataSection(text: String) {
    Text(
        text,
        Modifier.padding(top = 8.dp).semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun DataAction(
    title: String,
    detail: String,
    tag: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OpenTrainingOutlinedButton(
                onClick = onClick,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag(tag),
            ) { Text(title) }
        }
    }
}

/** Shows what an import would change and lets the user resolve conflicts before anything is written. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImportPreviewScreen(
    spanish: Boolean,
    state: ExchangeState,
    exchange: ExchangeViewModel,
    imported: (dev.trainingplus.core.domain.ImportPlan) -> Unit,
    close: () -> Unit,
) {
    fun t(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    val pending = state.pending
    LazyColumn(
        Modifier.fillMaxSize().testTag("import-preview"),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    t("Review import", "Revisar importación"),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                TextButton(
                    onClick = {
                        exchange.cancel()
                        close()
                    },
                    modifier = Modifier.testTag("import-cancel-top"),
                ) { Text(t("Cancel", "Cancelar")) }
            }
        }
        if (state.busy) item { CircularProgressIndicator(Modifier.testTag("import-busy")) }
        state.error?.let {
            item {
                Text(
                    t("Import failed: ", "No se pudo importar: ") + it,
                    Modifier.testTag("import-error"),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        if (pending == null) {
            if (!state.busy) {
                item { Text(t("Nothing to import.", "No hay nada que importar."), Modifier.testTag("import-empty")) }
            }
            return@LazyColumn
        }
        val plan = pending.plan
        val envelope = pending.envelope
        item {
            Text(
                listOfNotNull(
                    envelope.metadata?.title,
                    t("From: ", "Origen: ") +
                        when (pending.source) {
                            "file" -> t("a file", "un archivo")
                            "share" -> t("another app", "otra app")
                            "link" -> t("a link", "un enlace")
                            else -> pending.source
                        },
                    envelope.app?.version?.takeIf { it.isNotBlank() }?.let { t("App version ", "Versión de la app ") + it },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (envelope.metadata?.reviewed == false || envelope.metadata?.source?.contains("ai", ignoreCase = true) == true) {
            item {
                Card(Modifier.fillMaxWidth().testTag("import-unreviewed")) {
                    Text(
                        t(
                            "Made by another app or an AI and not reviewed by a coach. Check loads and volume before training.",
                            "Creado por otra app o una IA y sin revisar por un entrenador. Revisa cargas y volumen antes de entrenar.",
                        ),
                        Modifier.padding(16.dp),
                    )
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth().testTag("import-counts")) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(t("Will be saved", "Se guardará"), style = MaterialTheme.typography.titleMedium)
                    CountLine(t("New workouts", "Entrenamientos nuevos"), plan.newWorkouts.size)
                    CountLine(t("Replaced workouts", "Entrenamientos reemplazados"), plan.replacedWorkouts.size)
                    CountLine(t("New programs", "Programas nuevos"), plan.newPrograms.size)
                    CountLine(t("Replaced programs", "Programas reemplazados"), plan.replacedPrograms.size)
                    CountLine(t("Results", "Resultados"), plan.results.size)
                    CountLine(t("Program progress", "Progreso de programas"), plan.enrollments.size + plan.completions.size)
                    if (plan.profile != null) Text(t("Profile (replaces yours)", "Perfil (reemplaza el tuyo)"))
                    if (plan.settings != null) Text(t("Settings (replace yours)", "Ajustes (reemplazan los tuyos)"))
                    if (plan.skipped > 0) CountLine(t("Skipped", "Omitidos"), plan.skipped)
                    if (plan.writes == 0) Text(t("Nothing new to save.", "No hay nada nuevo que guardar."))
                }
            }
        }
        val names = plan.newWorkouts.map { it.name } + plan.newPrograms.map { it.name }
        if (names.isNotEmpty()) {
            item {
                Text(
                    names.take(12).joinToString(", ") + if (names.size > 12) " …" else "",
                    Modifier.testTag("import-names"),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (plan.availableResults > 0 || pending.includeResults) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("Include results", "Incluir resultados"), style = MaterialTheme.typography.titleSmall)
                        Text(
                            t(
                                "For restoring a backup. ${plan.availableResults} results or progress items in the file.",
                                "Para restaurar una copia. ${plan.availableResults} resultados o elementos de progreso en el archivo.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        checked = pending.includeResults,
                        onCheckedChange = exchange::includeResults,
                        enabled = !state.busy,
                        modifier = Modifier.testTag("import-include-results"),
                    )
                }
            }
        }
        if (plan.conflicts.isNotEmpty()) {
            item { Text(t("Already on this phone", "Ya está en este teléfono"), style = MaterialTheme.typography.titleMedium) }
            items(plan.conflicts, key = { it.key }) { conflict ->
                ConflictRow(conflict, pending.choices[conflict.key] ?: conflict.default, spanish, !state.busy) {
                    exchange.choose(conflict.key, it)
                }
            }
        }
        if (plan.warnings.isNotEmpty()) {
            item { Text(t("Warnings", "Avisos"), style = MaterialTheme.typography.titleMedium) }
            items(plan.warnings) { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        }
        if (plan.errors.isNotEmpty()) {
            item { Text(t("Problems", "Problemas"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error) }
            items(plan.errors) { Text("• $it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { exchange.confirm(imported) },
                    enabled = plan.canImport && !state.busy,
                    modifier = Modifier.testTag("import-confirm"),
                ) { Text(t("Import", "Importar")) }
                OpenTrainingOutlinedButton(
                    onClick = {
                        exchange.cancel()
                        close()
                    },
                    modifier = Modifier.testTag("import-cancel"),
                ) { Text(t("Cancel", "Cancelar")) }
            }
        }
    }
}

@Composable
private fun CountLine(
    label: String,
    count: Int,
) {
    if (count > 0) Text("$label: $count")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConflictRow(
    conflict: ImportConflict,
    choice: ConflictChoice,
    spanish: Boolean,
    enabled: Boolean,
    choose: (ConflictChoice) -> Unit,
) {
    Card(Modifier.fillMaxWidth().testTag("import-conflict-${conflict.key}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(conflict.label, style = MaterialTheme.typography.titleSmall)
            Text(
                when (conflict.kind) {
                    ConflictKind.SAME_ID -> wording(spanish, "Same item already saved", "El mismo elemento ya está guardado")
                    ConflictKind.SAME_NAME -> wording(spanish, "An item with this name exists", "Ya existe un elemento con este nombre")
                },
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConflictChoice.entries
                    .filter { it != ConflictChoice.REPLACE || conflict.replaceAllowed }
                    .forEach { option ->
                        FilterChip(
                            selected = option == choice,
                            onClick = { choose(option) },
                            enabled = enabled,
                            label = {
                                Text(
                                    when (option) {
                                        ConflictChoice.SKIP -> wording(spanish, "Skip", "Omitir")
                                        ConflictChoice.COPY -> wording(spanish, "Import as copy", "Importar como copia")
                                        ConflictChoice.REPLACE -> wording(spanish, "Replace", "Reemplazar")
                                    },
                                )
                            },
                            modifier = Modifier.testTag("import-conflict-${conflict.key}-${option.name.lowercase()}"),
                        )
                    }
            }
        }
    }
}
