package dev.trainingplus.feature.workouts

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.domain.FreeformType
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.ScanBlock
import dev.trainingplus.core.model.ScanMovement
import dev.trainingplus.core.model.WorkoutFormat
import dev.trainingplus.core.model.WorkoutScanDraft
import kotlin.math.hypot
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

@Composable
internal fun WorkoutScanScreen(
    viewModel: WorkoutScanViewModel,
    library: LibraryState,
    save: (dev.trainingplus.core.model.LibraryWorkout) -> Unit,
    back: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val spanish = library.preferences.locale == "es"

    fun text(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    val context = LocalContext.current
    var camera by rememberSaveable { mutableStateOf(false) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var confirmed by rememberSaveable(state.draft) { mutableStateOf(false) }
    var sourceText by rememberSaveable(state.draft.sourceText) { mutableStateOf(state.draft.sourceText) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) viewModel.importImage(uri)
        }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                camera = true
            } else {
                viewModel.reportError(
                    text(
                        "Camera permission denied. Choose an image or enter text.",
                        "Cámara denegada. Elige una imagen o introduce texto.",
                    ),
                )
            }
        }
    BackHandler { if (camera) camera = false else back() }
    if (camera) {
        ScanCamera(
            viewModel,
            spanish,
            close = { camera = false },
            captured = {
                camera = false
                viewModel.captured()
            },
        )
        return
    }
    if (discard) {
        AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text(text("Discard scan?", "¿Descartar escaneo?")) },
            text = { Text(text("The temporary photo and draft will be deleted.", "Se eliminarán la foto temporal y el borrador.")) },
            confirmButton = { TextButton(onClick = { viewModel.discard(back) }) { Text(text("Discard", "Descartar")) } },
            dismissButton = { TextButton(onClick = { discard = false }) { Text(text("Keep", "Conservar")) } },
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).testTag("workout-scan"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = back, enabled = !state.busy) { Text(text("Back · keep draft", "Volver · conservar borrador")) }
        Text(text("Scan a workout", "Escanear entrenamiento"), style = MaterialTheme.typography.headlineMedium)
        Text(
            text(
                "On-device OCR + local movement lookup. Nothing is uploaded. Review every field; unknown information is yours to complete.",
                "OCR en el dispositivo + catálogo local. No se sube nada. Revisa cada campo y completa lo desconocido.",
            ),
        )
        Text(text("Reduce glare, fill the frame and keep the board in focus.", "Evita reflejos, llena el encuadre y enfoca la pizarra."))
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("scan-error")) }
        library.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.busy || library.saving) CircularProgressIndicator()
        Button(
            enabled = !state.busy && !library.saving,
            onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    camera = true
                } else {
                    permission.launch(Manifest.permission.CAMERA)
                }
            },
            modifier = Modifier.testTag("scan-camera"),
        ) { Text(text("Take photo", "Tomar foto")) }
        Button(
            enabled = !state.busy && !library.saving,
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        ) { Text(text("Choose image", "Elegir imagen")) }
        state.image?.let { image ->
            var corners by remember(image) {
                mutableStateOf(listOf(0.03f to 0.03f, 0.97f to 0.03f, 0.97f to 0.97f, 0.03f to 0.97f))
            }
            Text(text("Drag the four corners to crop and straighten the board.", "Arrastra las cuatro esquinas para recortar y enderezar."))
            // Fit the canvas to the bitmap aspect ratio so crop coordinates match image coordinates.
            Box(Modifier.fillMaxWidth().height((280f * image.height / image.width).coerceIn(160f, 420f).dp)) {
                Image(image.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                var activeCorner by remember { mutableIntStateOf(0) }
                Canvas(
                    Modifier.fillMaxSize().pointerInput(image) {
                        detectDragGestures(
                            onDragStart = { position ->
                                activeCorner =
                                    corners.indices.minBy { index ->
                                        hypot(
                                            corners[index].first * size.width - position.x,
                                            corners[index].second * size.height - position.y,
                                        )
                                    }
                            },
                        ) { change, _ ->
                            change.consume()
                            val previous = corners[activeCorner]
                            val x = (change.position.x / size.width).coerceIn(0f, 1f)
                            val y = (change.position.y / size.height).coerceIn(0f, 1f)
                            val left = activeCorner == 0 || activeCorner == 3
                            val top = activeCorner < 2
                            val oppositeX =
                                if (left) {
                                    minOf(
                                        corners[1].first,
                                        corners[2].first,
                                    )
                                } else {
                                    maxOf(corners[0].first, corners[3].first)
                                }
                            val oppositeY =
                                if (top) {
                                    minOf(
                                        corners[2].second,
                                        corners[3].second,
                                    )
                                } else {
                                    maxOf(corners[0].second, corners[1].second)
                                }
                            val validX = if (left) x < oppositeX - 0.1f else x > oppositeX + 0.1f
                            val validY = if (top) y < oppositeY - 0.1f else y > oppositeY + 0.1f
                            corners =
                                corners.mapIndexed { index, point ->
                                    if (index == activeCorner) {
                                        (if (validX) x else previous.first) to (if (validY) y else previous.second)
                                    } else {
                                        point
                                    }
                                }
                        }
                    },
                ) {
                    val path = Path()
                    corners.forEachIndexed { index, point ->
                        if (index == 0) {
                            path.moveTo(point.first * size.width, point.second * size.height)
                        } else {
                            path.lineTo(point.first * size.width, point.second * size.height)
                        }
                    }
                    path.close()
                    drawPath(path, Color.Cyan, style = Stroke(3.dp.toPx()))
                    corners.forEach { drawCircle(Color.Cyan, 8.dp.toPx(), Offset(it.first * size.width, it.second * size.height)) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(enabled = !state.busy, onClick = { viewModel.prepareImage(true) }) { Text(text("Rotate", "Girar")) }
                TextButton(
                    enabled = !state.busy,
                    onClick = { viewModel.prepareImage(false, corners) },
                ) { Text(text("Apply crop", "Aplicar recorte")) }
            }
            Button(
                onClick = { viewModel.recognise(library.movements.values) },
                enabled = !state.busy && !library.saving,
                modifier = Modifier.testTag("scan-recognise"),
            ) { Text(text("Recognise text", "Reconocer texto")) }
        }
        val quick = state.review && !state.draft.detailed
        if (!quick) {
            OutlinedTextField(
                sourceText,
                { sourceText = it.take(30_000) },
                label = { Text(text("Recognised text / manual correction", "Texto reconocido / corrección manual")) },
                modifier = Modifier.fillMaxWidth().testTag("scan-source-text"),
                minLines = 4,
                enabled = !state.busy && !library.saving,
            )
            Button(
                enabled = !state.busy && !library.saving && sourceText.isNotBlank(),
                onClick = { viewModel.parseText(sourceText, library.movements.values) },
                modifier = Modifier.testTag("scan-parse"),
            ) { Text(text("Build draft from text", "Crear borrador desde texto")) }
        }
        if (state.review) {
            val draft = state.draft
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = !draft.detailed,
                    onClick = { viewModel.edit(draft.copy(detailed = false)) },
                    label = { Text(text("Quick log", "Registro rápido")) },
                    modifier = Modifier.testTag("scan-mode-quick"),
                )
                FilterChip(
                    selected = draft.detailed,
                    onClick = { viewModel.edit(draft.copy(detailed = true)) },
                    label = { Text(text("Build full workout", "Crear entrenamiento completo")) },
                    modifier = Modifier.testTag("scan-mode-full"),
                )
                InfoTip(
                    text(
                        "Quick log saves the reviewed text as the description and tracks only your finish time, " +
                            "rounds + reps or heaviest load. Movement names vary, so these results never count as PRs. " +
                            "Build full workout matches every movement for detailed tracking and PRs.",
                        "El registro rápido guarda el texto revisado como descripción y solo registra tu tiempo, " +
                            "rondas + reps o carga máxima. Como los nombres varían, nunca cuentan como récord. " +
                            "El entrenamiento completo asocia cada movimiento para seguimiento detallado y récords.",
                    ),
                )
            }
            if (!draft.detailed) {
                QuickScanFields(draft, spanish, viewModel::edit)
            } else {
                WorkoutDraftFields(draft, library.movements.values.toList(), spanish, viewModel::edit)
            }
            Row {
                Checkbox(confirmed, { confirmed = it }, modifier = Modifier.testTag("scan-confirm"))
                Text(
                    if (draft.detailed) {
                        text(
                            "I reviewed the format, order, quantities, units and unresolved text.",
                            "He revisado formato, orden, cantidades, unidades y texto pendiente.",
                        )
                    } else {
                        text("I reviewed the text, type and duration.", "He revisado el texto, el tipo y la duración.")
                    },
                )
            }
            Button(
                onClick = { if (draft.detailed) viewModel.save(library.movements.values, save) else viewModel.saveQuick(save) },
                enabled =
                    confirmed && !state.busy && !library.saving &&
                        if (draft.detailed) draft.blocks.isNotEmpty() else draft.quickType.isNotBlank() && draft.sourceText.isNotBlank(),
                modifier = Modifier.testTag("scan-save"),
            ) { Text(text("Save workout and log result", "Guardar y registrar resultado")) }
        }
        TextButton(onClick = { discard = true }, enabled = !state.busy && !library.saving) {
            Text(text("Discard photo and draft", "Descartar foto y borrador"))
        }
    }
}

@Composable
internal fun WorkoutDraftFields(
    draft: WorkoutScanDraft,
    movements: List<CatalogMovement>,
    spanish: Boolean,
    edit: (WorkoutScanDraft) -> Unit,
) {
    OutlinedTextField(
        draft.name,
        { edit(draft.copy(name = it.take(100))) },
        label = { Text(wording(spanish, "Workout name", "Nombre")) },
        modifier = Modifier.fillMaxWidth().testTag("scan-name"),
    )
    draft.blocks.forEachIndexed { index, block ->
        ScanBlockEditor(
            index,
            block,
            movements,
            spanish,
            change = { updated -> edit(draft.copy(blocks = draft.blocks.mapIndexed { i, b -> if (i == index) updated else b })) },
            remove = { edit(draft.copy(blocks = draft.blocks.filterIndexed { i, _ -> i != index })) },
            move = { delta ->
                val target = index + delta
                if (target in draft.blocks.indices) {
                    val blocks = draft.blocks.toMutableList()
                    blocks[index] = blocks[target].also { blocks[target] = block }
                    edit(draft.copy(blocks = blocks))
                }
            },
        )
    }
    TextButton(onClick = { edit(draft.copy(blocks = draft.blocks + ScanBlock())) }) {
        Text(wording(spanish, "Add block", "Añadir bloque"))
    }
}

@Composable
private fun QuickScanFields(
    draft: WorkoutScanDraft,
    spanish: Boolean,
    edit: (WorkoutScanDraft) -> Unit,
) {
    fun text(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    OutlinedTextField(
        draft.name,
        { edit(draft.copy(name = it.take(100))) },
        label = { Text(text("Workout name", "Nombre")) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("scan-name"),
    )
    OutlinedTextField(
        draft.sourceText,
        { edit(draft.copy(sourceText = it.take(30_000))) },
        label = { Text(text("Workout description", "Descripción")) },
        minLines = 4,
        modifier = Modifier.fillMaxWidth().testTag("scan-description"),
    )
    Text(text("Workout type", "Tipo de entrenamiento"), style = MaterialTheme.typography.titleSmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FreeformType.entries.forEach { type ->
            FilterChip(
                selected = draft.quickType == type.name,
                onClick = { edit(draft.copy(quickType = type.name)) },
                label = {
                    Text(
                        when (type) {
                            FreeformType.FOR_TIME -> text("For time", "Por tiempo")
                            FreeformType.AMRAP -> "AMRAP"
                            FreeformType.MAX_LOAD -> text("Max lift", "Carga máx.")
                        },
                    )
                },
                modifier = Modifier.testTag("scan-type-${type.name}"),
            )
        }
    }
    val type = FreeformType.entries.find { it.name == draft.quickType }
    if (type != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                ScanTimeField(
                    draft.quickDurationSec,
                    when (type) {
                        FreeformType.FOR_TIME -> text("Time cap (optional)", "Tiempo límite (opcional)")
                        FreeformType.AMRAP -> text("Duration", "Duración")
                        FreeformType.MAX_LOAD -> text("Session duration (optional)", "Duración de la sesión (opcional)")
                    },
                ) { edit(draft.copy(quickDurationSec = it)) }
            }
            InfoTip(
                when (type) {
                    FreeformType.FOR_TIME ->
                        text(
                            "Log your finish time. With a time cap you can log total reps if you did not finish.",
                            "Registra tu tiempo. Con tiempo límite puedes registrar reps totales si no terminaste.",
                        )
                    FreeformType.AMRAP -> text("Log completed rounds + extra reps.", "Registra rondas completas + reps extra.")
                    FreeformType.MAX_LOAD ->
                        text("Log the heaviest load lifted in the session.", "Registra la carga más pesada de la sesión.")
                },
            )
        }
    }
}

@Composable
private fun ScanBlockEditor(
    index: Int,
    block: ScanBlock,
    movements: List<CatalogMovement>,
    spanish: Boolean,
    change: (ScanBlock) -> Unit,
    remove: () -> Unit,
    move: (Int) -> Unit,
) {
    fun text(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${text("Block", "Bloque")} ${index + 1}", style = MaterialTheme.typography.titleLarge)
            BuilderChoice(
                text("Format · choose if unknown", "Formato · elige si es desconocido"),
                block.format,
                WorkoutFormat.entries.map {
                    it.name
                },
            ) {
                change(block.copy(format = it, score = ""))
            }
            val format = WorkoutFormat.entries.find { it.name == block.format }
            if (format != null) {
                val mixed =
                    block.items.any {
                            row ->
                        movements.find { it.key == row.movement }?.measure != dev.trainingplus.core.model.Measure.REPS
                    }
                val automatic = dev.trainingplus.core.domain.WorkoutTextParser(movements).scoreFor(block).name
                BuilderChoice(
                    text("Scoring · confirm before saving", "Resultado · confirmar antes de guardar"),
                    block.score.ifBlank { automatic },
                    dev.trainingplus.core.domain.LibraryRules.allowedScores(format, block.capSec.isNotBlank()).map { it.name },
                ) { change(block.copy(score = it)) }
                if (format == WorkoutFormat.AMRAP && mixed) {
                    Text(
                        text(
                            "Mixed distances/time/calories: completed rounds only by default. " +
                                "Partial round distances are not counted as repetitions.",
                            "Distancia/tiempo/calorías mixtos: rondas completas por defecto. Las distancias parciales no son repeticiones.",
                        ),
                    )
                }
            }
            ScanField(block.rounds, text("Rounds / sets", "Rondas / series")) { change(block.copy(rounds = it)) }
            ScanField(block.scheme, text("Rep scheme (21-15-9)", "Esquema (21-15-9)")) { change(block.copy(scheme = it)) }
            ScanTimeField(block.durationSec, text("Duration", "Duración")) { change(block.copy(durationSec = it)) }
            ScanTimeField(block.capSec, text("Time cap", "Límite de tiempo")) { change(block.copy(capSec = it)) }
            ScanTimeField(block.intervalSec, text("Interval", "Intervalo")) { change(block.copy(intervalSec = it)) }
            ScanTimeField(block.restSec, text("Rest between rounds", "Descanso entre rondas")) { change(block.copy(restSec = it)) }
            block.unresolved.forEachIndexed { i, line ->
                Text("${text("Needs review", "Pendiente")}: $line", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = { change(block.copy(unresolved = block.unresolved.filterIndexed { n, _ -> n != i })) }) {
                    Text(text("I represented this in the fields or intentionally omit it", "Ya está en los campos o decido omitirlo"))
                }
            }
            block.items.forEachIndexed { rowIndex, row ->
                ScanMovementEditor(row, movements, spanish) { updated ->
                    change(block.copy(items = block.items.mapIndexed { i, item -> if (i == rowIndex) updated else item }))
                }
                Row {
                    TextButton(onClick = {
                        if (rowIndex > 0) {
                            val rows = block.items.toMutableList()
                            rows[rowIndex] = rows[rowIndex - 1].also { rows[rowIndex - 1] = row }
                            change(block.copy(items = rows))
                        }
                    }, enabled = rowIndex > 0) { Text("↑") }
                    TextButton(onClick = {
                        if (rowIndex < block.items.lastIndex) {
                            val rows = block.items.toMutableList()
                            rows[rowIndex] = rows[rowIndex + 1].also { rows[rowIndex + 1] = row }
                            change(block.copy(items = rows))
                        }
                    }, enabled = rowIndex < block.items.lastIndex) { Text("↓") }
                    TextButton(onClick = { change(block.copy(items = block.items.filterIndexed { i, _ -> i != rowIndex })) }) {
                        Text(text("Remove movement", "Quitar movimiento"))
                    }
                }
            }
            TextButton(
                onClick = { change(block.copy(items = block.items + ScanMovement())) },
            ) { Text(text("Add movement", "Añadir movimiento")) }
            Row {
                TextButton(onClick = { move(-1) }, enabled = index > 0) { Text(text("Block up", "Subir bloque")) }
                TextButton(onClick = { move(1) }) { Text(text("Block down", "Bajar bloque")) }
            }
            TextButton(onClick = remove) { Text(text("Remove block", "Quitar bloque")) }
        }
    }
}

@Composable
private fun ScanMovementEditor(
    row: ScanMovement,
    movements: List<CatalogMovement>,
    spanish: Boolean,
    change: (ScanMovement) -> Unit,
) {
    fun text(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    Text("${text("Source", "Origen")}: ${row.source}", style = MaterialTheme.typography.bodySmall)
    Text(
        movements.find {
            it.key == row.movement
        }?.name(spanish) ?: text("Unknown movement · select locally", "Movimiento desconocido · selecciona"),
    )
    MovementSearchPicker(
        movements,
        spanish,
        text("Search local movements", "Buscar movimientos locales"),
        initialCandidates = row.candidates,
    ) { movement ->
        change(row.copy(movement = movement.key, needsReview = true))
    }
    val measure = movements.find { it.key == row.movement }?.measure
    val label =
        when (measure) {
            dev.trainingplus.core.model.Measure.DISTANCE -> text("Metres", "Metros")
            dev.trainingplus.core.model.Measure.TIME -> text("Seconds", "Segundos")
            dev.trainingplus.core.model.Measure.CALORIES -> text("Machine calorie target", "Objetivo calorías de máquina")
            else -> text("Repetitions (blank when using rep scheme)", "Repeticiones (vacío con esquema)")
        }
    ScanField(row.quantity, label) { change(row.copy(quantity = it)) }
    ScanField(row.load, text("Load / male Rx (optional)", "Carga / Rx masculino (opcional)")) { change(row.copy(load = it)) }
    ScanField(row.femaleLoad, text("Female Rx load (optional)", "Carga Rx femenino (opcional)")) { change(row.copy(femaleLoad = it)) }
    BuilderChoice(text("Load unit · no inferred unit", "Unidad de carga · no se deduce"), row.loadUnit, listOf("", "kg", "lb")) {
        change(row.copy(loadUnit = it))
    }
    OutlinedTextField(row.note, {
        change(row.copy(note = it))
    }, label = { Text(text("Notes / unsupported details", "Notas / detalles no compatibles")) }, modifier = Modifier.fillMaxWidth())
    if (row.needsReview) {
        Row {
            Checkbox(false, { change(row.copy(needsReview = false)) })
            Text(text("Confirm this movement, quantity and units", "Confirmar movimiento, cantidad y unidades"))
        }
    }
}

@Composable
private fun ScanField(
    value: String,
    label: String,
    change: (String) -> Unit,
) {
    OutlinedTextField(value, { change(it.take(1000)) }, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}

/** Edits a seconds value with the shared MM:SS digit entry; invalid partial input is kept locally and saved as blank. */
@Composable
private fun ScanTimeField(
    seconds: String,
    label: String,
    change: (String) -> Unit,
) {
    fun digits(value: String) = value.toLongOrNull()?.takeIf { it > 0 }?.let(ScoreRules::timeDigits).orEmpty()
    var local by remember { mutableStateOf(digits(seconds)) }
    val parsed = runCatching { ScoreRules.time(local).toString() }.getOrDefault("")
    if (seconds != parsed && seconds.isNotBlank()) local = digits(seconds)
    NumericEntry(label, local, { typed ->
        local = typed
        change(runCatching { ScoreRules.time(typed).toString() }.getOrDefault(""))
    }, time = true)
}

@Composable
private fun ScanCamera(
    viewModel: WorkoutScanViewModel,
    spanish: Boolean,
    close: () -> Unit,
    captured: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val preview = remember { PreviewView(context) }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    var ready by remember { mutableStateOf(false) }
    var taking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        var disposed = false
        var provider: ProcessCameraProvider? = null
        val previewUseCase = Preview.Builder().build().apply { setSurfaceProvider(preview.surfaceProvider) }
        future.addListener({
            if (!disposed) {
                try {
                    provider = future.get()
                    provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, previewUseCase, capture)
                    ready = true
                } catch (exception: Exception) {
                    error = exception.message ?: "Camera unavailable."
                }
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            disposed = true
            provider?.unbind(previewUseCase, capture)
        }
    }
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = close, enabled = !taking) { Text(wording(spanish, "Back", "Volver")) }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        AndroidView(factory = { preview }, modifier = Modifier.weight(1f).fillMaxWidth())
        Button(enabled = ready && !taking, onClick = {
            taking = true
            capture.targetRotation = preview.display?.rotation ?: android.view.Surface.ROTATION_0
            capture.takePicture(
                ImageCapture.OutputFileOptions.Builder(viewModel.captureFile).build(),
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        taking = false
                        captured()
                    }

                    override fun onError(exception: ImageCaptureException) {
                        taking = false
                        error = exception.message
                    }
                },
            )
        }) { Text(wording(spanish, "Capture workout", "Capturar entrenamiento")) }
    }
}
