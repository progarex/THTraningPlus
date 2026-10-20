package dev.trainingplus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalApp(viewModel: JournalViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val data = state.data
    val preferences = data?.optJSONObject("preferences")
    val spanish = preferences?.optString("locale") == "es"
    val dark = when (preferences?.optString("theme")) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val scheme = if (dark) darkColorScheme(primary = Color(0xffb7b0ff), secondary = Color(0xff83efc4))
        else lightColorScheme(primary = Color(0xff5148c9), secondary = Color(0xff167456))
    var route by rememberSaveable { mutableStateOf("dashboard") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmation by rememberSaveable { mutableStateOf<String?>(null) }
    val root = route.substringBefore("/")
    val id = route.substringAfter("/", "")
    val navigate: (String) -> Unit = { route = it }
    BackHandler(enabled = root !in listOf("dashboard", "library", "history", "settings")) {
        route = if (root == "session") "history" else "library"
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalSpanish provides spanish) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Training+") },
                        navigationIcon = {
                            if (root !in listOf("dashboard", "library", "history", "settings"))
                                TextButton(onClick = { route = if (root == "session") "history" else "library" }) { Text(tr("Back", "Volver")) }
                        },
                        actions = { Text(tr("Local only", "Solo local"), modifier = Modifier.padding(end = 16.dp), style = MaterialTheme.typography.labelMedium) }
                    )
                },
                bottomBar = {
                    NavigationBar {
                        listOf("dashboard" to tr("Today", "Hoy"), "library" to tr("Library", "Biblioteca"), "history" to tr("History", "Historial"), "settings" to tr("Settings", "Ajustes")).forEachIndexed { index, (target, label) ->
                            NavigationBarItem(
                                selected = root == target, onClick = { route = target },
                                icon = { Text(listOf("◉", "▤", "◷", "⚙")[index]) }, label = { Text(label) }
                            )
                        }
                    }
                }
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    val error = localError ?: state.error
                    if (error != null) {
                        Surface(color = MaterialTheme.colorScheme.errorContainer) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(error, color = MaterialTheme.colorScheme.onErrorContainer)
                                TextButton(onClick = { localError = null; viewModel.clearError() }) { Text(tr("Dismiss", "Cerrar")) }
                            }
                        }
                    }
                    if (data == null) {
                        Page {
                            if (state.loading) CircularProgressIndicator()
                            else Button(onClick = { viewModel.retryOpen() }) { Text(tr("Retry opening journal", "Reintentar abrir diario")) }
                        }
                    } else {
                        val unit = preferences?.optString("unit", "kg") ?: "kg"
                        val active = data.items("sessions").firstOrNull { it.optString("status") in listOf("running", "paused") }
                        if (active != null && root != "session") {
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer) {
                                TextButton(onClick = { route = "session/${active.optString("id")}" }, modifier = Modifier.fillMaxWidth()) {
                                    Text(tr("Return to active session", "Volver a la sesión activa") + " · " + active.getJSONObject("snapshot").optString("name"))
                                }
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            when (root) {
                                "dashboard" -> Dashboard(data, navigate)
                                "library" -> Library(data, navigate)
                                "movements" -> Movements(data, viewModel)
                                "history" -> History(data, navigate)
                                "settings" -> Settings(data.getJSONObject("preferences"), viewModel) { localError = it }
                                "workout" -> {
                                    val workout = data.items("workouts").firstOrNull { it.optString("id") == id }
                                    if (workout == null) Page { Text(tr("Workout not found.", "Entrenamiento no encontrado.")) }
                                    else WorkoutDetail(workout, unit,
                                        start = { viewModel.start(id) { route = "session/$it" } },
                                        edit = { route = "editor/$id" },
                                        duplicate = { viewModel.duplicateWorkout(id) { route = "editor/$it" } },
                                        archive = { viewModel.archiveWorkout(id) },
                                        delete = { confirmation = "deleteWorkout/$id" })
                                }
                                "editor" -> {
                                    val initial = data.items("drafts").firstOrNull { it.optString("id") == id }
                                        ?: data.items("workouts").firstOrNull { it.optString("id") == id }
                                    if (initial == null) Page { Text(tr("Draft not found.", "Borrador no encontrado.")) }
                                    else key(id) {
                                        WorkoutEditor(initial, data.items("movements"), unit,
                                            autosave = { viewModel.saveDraft(it) },
                                            save = { workout -> viewModel.saveWorkout(workout) { route = "workout/${workout.optString("id")}" } },
                                            discard = { draftId -> viewModel.discardDraft(draftId) { route = "library" } })
                                    }
                                }
                                "new" -> {
                                    val draft = remember { emptyWorkout() }
                                    LaunchedEffect(Unit) {
                                        viewModel.saveDraft(draft).join()
                                        if (viewModel.state.value.data?.items("drafts")?.any { it.optString("id") == draft.optString("id") } == true)
                                            route = "editor/${draft.optString("id")}"
                                    }
                                    Page { CircularProgressIndicator() }
                                }
                                "session" -> {
                                    val session = data.items("sessions").firstOrNull { it.optString("id") == id }
                                    if (session == null) Page { Text(tr("Session not found.", "Sesión no encontrada.")) }
                                    else key(id) {
                                        SessionScreen(session, unit, state.recovery, viewModel::elapsed,
                                            status = { viewModel.sessionStatus(id, it) }, timer = { viewModel.startSectionTimer(id, it) },
                                            saveLog = { viewModel.saveLog(id, it) }, deleteLog = { viewModel.deleteLog(id, it) },
                                            outcome = { viewModel.setSessionOutcome(id, it) }, reportError = { localError = it })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (state.recovery) {
                AlertDialog(
                    onDismissRequest = {},
                    title = { Text(tr("Recover your timer", "Recuperar el cronómetro")) },
                    text = { Text(tr(
                        "A running timer was interrupted or the device clock changed. Include the estimated gap, or keep only the last saved elapsed time? Both choices pause the session for review.",
                        "Se interrumpió el cronómetro o cambió el reloj. ¿Incluir el tiempo estimado o conservar solo el último tiempo guardado? Ambas opciones pausan la sesión."
                    )) },
                    confirmButton = { TextButton(onClick = { viewModel.recover(true) }) { Text(tr("Include gap", "Incluir tiempo")) } },
                    dismissButton = { TextButton(onClick = { viewModel.recover(false) }) { Text(tr("Keep saved time", "Conservar tiempo")) } }
                )
            }
            confirmation?.let { pending ->
                Confirm(tr("Delete workout?", "¿Eliminar entrenamiento?"),
                    tr("Its saved session snapshots are retained. This cannot be undone.", "Se conservan las copias de sesiones. No se puede deshacer."),
                    { confirmation = null }) {
                    viewModel.deleteWorkout(pending.substringAfter("/")) { route = "library" }
                }
            }
        }
    }
}

@Composable private fun Dashboard(data: JSONObject, navigate: (String) -> Unit) {
    Page {
        Heading(tr("Make room for progress.", "Haz espacio para progresar."), tr("Your training. Your pace. Everything on this device.", "Tu entrenamiento. Tu ritmo. Todo en este dispositivo."))
        Panel {
            Text(tr("A little stronger, every day.", "Un poco más fuerte, cada día."), style = MaterialTheme.typography.headlineSmall)
            Text(tr("Start with an original sample, or build a session that fits you.", "Empieza con un ejemplo original o crea una sesión a tu medida."))
            Button(onClick = { navigate("library") }) { Text(tr("Find a workout", "Buscar entrenamiento")) }
        }
        val finished = data.items("sessions").filter { it.optString("status") == "finished" }
        Text("${finished.size} ${tr("sessions finished", "sesiones finalizadas")} · ${finished.sumOf { s -> s.items("logs").count { it.optBoolean("completed") } }} ${tr("completed records", "registros completados")}")
        if (data.items("drafts").isNotEmpty()) Text(tr("PICK UP YOUR DRAFT", "CONTINÚA TU BORRADOR"), style = MaterialTheme.typography.labelLarge)
        data.items("drafts").forEach { draft ->
            Card(onClick = { navigate("editor/${draft.optString("id")}") }, modifier = Modifier.fillMaxWidth()) {
                Text(draft.optString("name").ifBlank { tr("Untitled workout", "Sin título") }, Modifier.padding(18.dp))
            }
        }
        Text(tr("READY WHEN YOU ARE", "LISTO CUANDO TÚ LO ESTÉS"), style = MaterialTheme.typography.labelLarge)
        data.items("workouts").filter { !it.optBoolean("archived") }.take(3).forEach { workout -> WorkoutTile(workout) { navigate("workout/${workout.optString("id")}") } }
        Text(tr("Starter collection: 1 original workout and 6 movements. Not the complete 100/141 collection. No account, cloud sync or backend connection.", "Colección inicial: 1 entrenamiento original y 6 ejercicios. No es la colección completa 100/141. Sin cuenta, nube ni conexión al servidor."), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun Library(data: JSONObject, navigate: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var archived by rememberSaveable { mutableStateOf(false) }
    Page {
        Heading(tr("Your training library", "Tu biblioteca"), tr("Built for real life. Saved for your next session.", "Hecha para la vida real. Lista para tu próxima sesión."))
        Button(onClick = { navigate("new") }) { Text(tr("Create workout", "Crear entrenamiento")) }
        OutlinedButton(onClick = { navigate("movements") }) { Text(tr("Movement studio", "Estudio de ejercicios")) }
        Entry(tr("Search workouts or movements", "Buscar entrenamientos o ejercicios"), query, { query = it })
        FilterChip(selected = archived, onClick = { archived = !archived }, label = { Text(tr("Include archived", "Incluir archivados")) })
        val workouts = data.items("workouts").filter {
            (archived || !it.optBoolean("archived")) &&
                (it.optString("name") + " " + it.optString("notes") + " " +
                    it.items("sections").flatMap { section -> section.items("exercises") }.joinToString(" ") { e -> e.optString("name") }).contains(query, true)
        }
        if (workouts.isEmpty()) Text(tr("No workouts found.", "No se encontraron entrenamientos."))
        workouts.forEach { workout -> WorkoutTile(workout) { navigate("workout/${workout.optString("id")}") } }
    }
}

@Composable private fun WorkoutDetail(workout: JSONObject, unit: String, start: () -> Unit, edit: () -> Unit, duplicate: () -> Unit, archive: () -> Unit, delete: () -> Unit) {
    Page {
        Heading(workout.optString("name"), workout.optString("notes"))
        if (workout.optBoolean("source")) Text(tr("Original sample • read-only. Duplicate to customize.", "Ejemplo original • solo lectura. Duplica para personalizar."))
        Button(onClick = start, enabled = !workout.optBoolean("archived")) { Text(tr("Start session", "Iniciar sesión")) }
        OutlinedButton(onClick = duplicate) { Text(tr("Duplicate workout", "Duplicar entrenamiento")) }
        if (!workout.optBoolean("source")) {
            OutlinedButton(onClick = edit) { Text(tr("Edit workout", "Editar entrenamiento")) }
            TextButton(onClick = archive) { Text(if (workout.optBoolean("archived")) tr("Restore", "Restaurar") else tr("Archive", "Archivar")) }
            TextButton(onClick = delete) { Text(tr("Delete workout", "Eliminar entrenamiento")) }
        }
        Text("${tr("Scoring", "Puntuación")}: ${workout.optString("scoring", "none")}")
        workout.items("sections").forEach { section ->
            Panel {
                Text(section.optString("name"), style = MaterialTheme.typography.titleLarge)
                Text("${section.optString("format")} · ${quantity(section.timingQuantity("rounds")).ifBlank { "?" }} ${tr("rounds", "rondas")}")
                Text("${tr("Work / cap", "Trabajo / límite")}: ${quantity(section.timingQuantity("durationMs"), 1000).ifBlank { "?" }} s · ${tr("Rest", "Descanso")}: ${quantity(section.timingQuantity("restMs"), 1000).ifBlank { "?" }} s")
                if (section.optString("notes").isNotBlank()) Text(section.optString("notes"))
                section.items("exercises").forEach { Text("${it.optString("name")}\n${actualText(it, unit)}") }
            }
        }
    }
}

@Composable private fun Movements(data: JSONObject, viewModel: JournalViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var archived by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    Page {
        Heading(tr("Movement studio", "Estudio de ejercicios"), tr("Six original starters. Add your own vocabulary.", "Seis ejercicios iniciales originales. Añade los tuyos."))
        Button(onClick = { editing = "new" }) { Text(tr("Add custom movement", "Añadir ejercicio personalizado")) }
        Entry(tr("Search movements", "Buscar ejercicios"), query, { query = it })
        FilterChip(selected = archived, onClick = { archived = !archived }, label = { Text(tr("Include archived", "Incluir archivados")) })
        val movements = data.items("movements").filter { (archived || !it.optBoolean("archived")) && it.optString("name").contains(query, true) }
        if (movements.isEmpty()) Text(tr("No movements found.", "No se encontraron ejercicios."))
        movements.forEach { movement ->
            Panel {
                Text(movement.optString("name"), style = MaterialTheme.typography.titleMedium)
                Text(if (movement.optBoolean("custom")) tr("Custom movement", "Ejercicio personalizado") else tr("Original sample • read-only", "Ejemplo original • solo lectura"))
                if (movement.optBoolean("custom")) Row {
                    TextButton(onClick = { editing = movement.optString("id") }) { Text(tr("Rename", "Renombrar")) }
                    TextButton(onClick = { viewModel.archiveMovement(movement.optString("id")) }) { Text(if (movement.optBoolean("archived")) tr("Restore", "Restaurar") else tr("Archive", "Archivar")) }
                }
            }
        }
    }
    editing?.let { editId ->
        NameDialog(data.items("movements").firstOrNull { it.optString("id") == editId }?.optString("name") ?: "", { editing = null }) {
            if (editId == "new") viewModel.addMovement(it) else viewModel.renameMovement(editId, it)
        }
    }
}

@Composable private fun History(data: JSONObject, navigate: (String) -> Unit) {
    Page {
        Heading(tr("Your work, remembered.", "Tu esfuerzo, recordado."), tr("Actual results. Immutable workout snapshots.", "Resultados reales. Copias inmutables del entrenamiento."))
        if (data.items("sessions").isEmpty()) Text(tr("No sessions yet. Your first effort starts in the library.", "Aún no hay sesiones. Tu primer esfuerzo empieza en la biblioteca."))
        data.items("sessions").sortedByDescending { it.optString("startedAt") }.forEach { session ->
            Card(onClick = { navigate("session/${session.optString("id")}") }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(session.getJSONObject("snapshot").optString("name"), style = MaterialTheme.typography.titleMedium)
                    Text("${session.optString("startedAt").take(16)} · ${session.optString("status")}")
                    Text("${session.items("logs").count { it.optBoolean("completed") }} ${tr("completed records", "registros completados")} · ${clock(session.optLong("elapsedMilliseconds"))}")
                }
            }
        }
    }
}

@Composable private fun Settings(preferences: JSONObject, viewModel: JournalViewModel, error: (String) -> Unit) {
    Page {
        Heading(tr("Make it yours", "Hazlo tuyo"), tr("Local preferences. No account required.", "Preferencias locales. No necesitas cuenta."))
        Panel {
            Text(tr("Personal sync disabled", "Sincronización personal desactivada"), style = MaterialTheme.typography.titleMedium)
            Text(tr("Your journal stays on this device. Use manual backups to transfer your data.", "Tu diario permanece en este dispositivo. Usa copias manuales para transferir tus datos."))
        }
        Choice(tr("Weight display", "Unidad de peso"), preferences.optString("unit"), listOf("kg", "lb")) { viewModel.preferences(JSONObject().put("unit", it)) }
        Text(tr("Loads are stored as integer grams. Switching display units never changes the original load.", "Las cargas se guardan en gramos enteros. Cambiar unidades no modifica la carga original."))
        Choice(tr("Default variant", "Variante predeterminada"), preferences.optString("variant"), listOf("rx", "scaled")) { viewModel.preferences(JSONObject().put("variant", it)) }
        Choice(tr("Appearance", "Apariencia"), preferences.optString("theme"), listOf("system", "light", "dark")) { viewModel.preferences(JSONObject().put("theme", it)) }
        Choice(tr("Language", "Idioma"), preferences.optString("locale"), listOf("en", "es")) { viewModel.preferences(JSONObject().put("locale", it)) }
        HorizontalDivider()
        BackupActions(viewModel::exportBackup, { viewModel.importBackup(it) }, error)
    }
}
