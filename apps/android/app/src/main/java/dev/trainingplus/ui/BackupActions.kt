package dev.trainingplus.ui

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private const val MAX_BACKUP_BYTES = 20 * 1024 * 1024

private fun readBoundedBackup(resolver: ContentResolver, uri: Uri): String {
    return resolver.openInputStream(uri)?.use { input ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var size = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            size += count
            require(size <= MAX_BACKUP_BYTES) { "Backup exceeds the 20 MB limit." }
            output.write(buffer, 0, count)
        }
        output.toByteArray().toString(Charsets.UTF_8)
    } ?: error("Unable to open backup.")
}

@Composable
internal fun BackupActions(export: () -> String, replace: (String) -> Unit, reportError: (String) -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<String?>(null) }
    var reading by rememberSaveable { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                val backup = export()
                withContext(Dispatchers.IO) {
                    resolver.openOutputStream(uri, "wt")?.use { it.write(backup.toByteArray(Charsets.UTF_8)) }
                        ?: error("Unable to write backup.")
                }
            } catch (e: Exception) { reportError(e.message ?: "Export failed.") }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            reading = true
            try { pending = withContext(Dispatchers.IO) { readBoundedBackup(resolver, uri) } }
            catch (e: Exception) { reportError(e.message ?: "Import failed.") }
            finally { reading = false }
        }
    }
    Text(tr("YOUR DATA, IN YOUR HANDS", "TUS DATOS, EN TUS MANOS"), style = MaterialTheme.typography.titleMedium)
    Text(tr(
        "Backups contain workouts, movements, drafts, preferences and session snapshots. They are not encrypted. Import replaces all local data; it does not merge. Maximum file size: 20 MB.",
        "Las copias contienen entrenamientos, ejercicios, borradores, preferencias y sesiones. No están cifradas. Importar reemplaza todos los datos; no los combina. Tamaño máximo: 20 MB."
    ))
    OutlinedButton(enabled = !reading, onClick = { create.launch("training-plus-backup.json") }) { Text(tr("Export backup", "Exportar copia")) }
    OutlinedButton(enabled = !reading, onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text(if (reading) tr("Reading backup…", "Leyendo copia…") else tr("Import backup", "Importar copia")) }
    pending?.let { text ->
        Confirm(
            tr("Replace all local data?", "¿Reemplazar todos los datos locales?"),
            tr("This replaces your journal, including drafts and sessions. Export a backup first. The file will be validated before replacement.", "Se reemplazará tu diario, incluidos borradores y sesiones. Exporta una copia primero. Se validará el archivo antes de reemplazar."),
            { pending = null }
        ) { replace(text) }
    }
}
