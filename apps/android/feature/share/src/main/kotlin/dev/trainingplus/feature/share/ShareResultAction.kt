package dev.trainingplus.feature.share

import android.Manifest
import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Build
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.designsystem.LocalOpenTrainingAppearance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

/** Graphics & Media Engineer: the original public WOD entry point is unchanged. */
@Composable
fun ShareResultAction(
    sessionId: String,
    workoutName: String,
    spanish: Boolean = false,
    pounds: Boolean = false,
    modifier: Modifier = Modifier,
) {
    StudioAction(StudioSource(sessionId = sessionId, workoutName = workoutName), spanish, pounds, modifier)
}

/** Recorded GPS facts only; never creates a TrainingResult or invents a WOD score/PR. */
@Composable
fun ActivityShareAction(
    trackId: String,
    workoutName: String,
    spanish: Boolean = false,
    pounds: Boolean = false,
) {
    StudioAction(StudioSource(trackId = trackId, workoutName = workoutName), spanish, pounds)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioAction(
    source: StudioSource,
    spanish: Boolean,
    pounds: Boolean,
    modifier: Modifier = Modifier,
) {
    val resources = shareResources(LocalContext.current, spanish)
    var open by rememberSaveable(source.sessionId, source.trackId) { mutableStateOf(false) }
    IconButton(onClick = {
        open = true
    }, modifier = modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("share-action-${source.sessionId ?: source.trackId}")) {
        Icon(
            painterResource(dev.trainingplus.core.designsystem.R.drawable.ic_share),
            resources.getString(R.string.share_result_action_description, source.workoutName),
            Modifier.size(22.dp),
        )
    }
    if (open) {
        ModalBottomSheet(onDismissRequest = { open = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            StudioSheet(source, spanish, pounds) { open = false }
        }
    }
}

private class StudioViewModel(
    private val application: Application,
    private val source: StudioSource,
    private val spanish: Boolean,
    private val pounds: Boolean,
    private val localeTag: String,
) : ViewModel() {
    suspend fun observe(onData: (StudioLoaded) -> Unit) =
        withContext(Dispatchers.IO) {
            StudioFiles.cleanupExpired(application)
            ShareStore(application).use { store ->
                store.changes().collect {
                    val loaded = loadStudio(application.withShareLocale(localeTag), source, pounds, spanish)
                    withContext(Dispatchers.Main.immediate) { onData(loaded) }
                }
            }
        }

    suspend fun save(
        gps: Boolean,
        choices: StudioChoices,
    ) = withContext(Dispatchers.IO) {
        ShareStore(application).use { it.saveChoices(gps, choices) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioSheet(
    source: StudioSource,
    spanish: Boolean,
    pounds: Boolean,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val resources = remember(context, spanish) { shareResources(context, spanish) }
    val localeTag = resources.configuration.locales[0].toLanguageTag()
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val model: StudioViewModel =
        viewModel(
            key = "studio-${source.sessionId}-${source.trackId}-$localeTag-$pounds",
            factory =
                object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        StudioViewModel(context.applicationContext as Application, source, spanish, pounds, localeTag) as T
                },
        )
    var loaded by remember { mutableStateOf<StudioLoaded?>(null) }
    var failed by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var choices by remember { mutableStateOf<StudioChoices?>(null) }
    var mediaPath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var inkText by rememberSaveable { mutableStateOf(false) }
    var suggestedInk by remember { mutableStateOf<Boolean?>(null) }
    var scrim by rememberSaveable { mutableStateOf(true) }
    var zoom by rememberSaveable { mutableStateOf(1f) }
    var panX by rememberSaveable { mutableStateOf(0f) }
    var panY by rememberSaveable { mutableStateOf(0f) }
    var cropMode by rememberSaveable { mutableStateOf(false) }
    var configuring by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var editingPrivacy by rememberSaveable { mutableStateOf(false) }
    // Saved by name so restored state can never reference a retired enum entry.
    var solidKindName by rememberSaveable { mutableStateOf<String?>(null) }
    var sourceDuration by rememberSaveable { mutableStateOf(0L) }
    var startMs by rememberSaveable { mutableStateOf(0L) }
    var endMs by rememberSaveable { mutableStateOf(10_000L) }
    var mute by rememberSaveable { mutableStateOf(true) }
    val status by StudioExportService.status.collectAsStateWithLifecycle()
    var ownJob by rememberSaveable {
        mutableStateOf(StudioExportService.status.value.takeIf { it.sourceKey == (source.sessionId ?: source.trackId) }?.id)
    }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    // Normalised so a compatibility-only INK value can never be shown or saved as a selection.
    val backgroundKind = BackgroundKind.fromStored(choices?.background?.name)
    val palette = LocalOpenTrainingAppearance.current.palette
    val media = mediaPath?.let(::File)?.takeIf(File::exists)
    val trim = if (sourceDuration in 3_000..60_000) ClipTrim(startMs, endMs) else null

    LaunchedEffect(model) {
        try {
            model.observe {
                loaded = it
                if (choices == null) {
                    choices = it.choices
                }
            }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.e("ShareStudio", "Could not load recorded card data", exception)
            failed = true
        }
    }

    fun importMedia(
        uri: android.net.Uri,
        video: Boolean,
        camera: File? = null,
    ) {
        importing = true
        mediaError = false
        scope.launch {
            try {
                val imported = StudioFiles.import(context.applicationContext, uri, video)
                if (video) {
                    val milliseconds = withContext(Dispatchers.IO) { StudioFiles.videoDuration(imported) }
                    val initial = ClipTrim.initial(milliseconds)
                    sourceDuration = milliseconds
                    startMs = initial.startMs
                    endMs = initial.endMs
                    suggestedInk = null
                } else {
                    suggestedInk =
                        withContext(Dispatchers.Default) {
                            val bitmap = StudioFiles.decodePhoto(imported, 360)
                            try {
                                val samples =
                                    listOf(
                                        bitmap.getPixel(bitmap.width / 2, bitmap.height / 3),
                                        bitmap.getPixel(bitmap.width / 2, bitmap.height * 2 / 3),
                                    )
                                CardContrast.suggestedInk(samples)
                            } finally {
                                bitmap.recycle()
                            }
                        }
                }
                mediaPath = imported.absolutePath
                zoom = 1f
                panX = 0f
                panY = 0f
                choices = choices?.copy(background = if (video) BackgroundKind.VIDEO else BackgroundKind.PHOTO)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e("ShareStudio", "Media import failed (private copy or duration)", exception)
                mediaError = true
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { camera?.delete() }
                importing = false
            }
        }
    }

    val photoPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) importMedia(uri, false) }
    val videoPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) importMedia(uri, true) }
    val photoCamera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val file = cameraPath?.let(::File)
            if (success && file != null) importMedia(StudioFiles.uri(context, file), false, file) else file?.delete()
            cameraPath = null
        }
    val videoCamera =
        rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { success ->
            val file = cameraPath?.let(::File)
            if (success && file != null) importMedia(StudioFiles.uri(context, file), true, file) else file?.delete()
            cameraPath = null
        }

    fun camera(video: Boolean) {
        try {
            val file = StudioFiles.newFile(context, if (video) "mp4" else "jpg")
            cameraPath = file.absolutePath
            StudioFiles.scheduleCleanup(context)
            if (video) videoCamera.launch(StudioFiles.uri(context, file)) else photoCamera.launch(StudioFiles.uri(context, file))
        } catch (exception: Exception) {
            Log.e("ShareStudio", "No delegated camera available", exception)
            cameraPath?.let(::File)?.delete()
            cameraPath = null
            mediaError = true
        }
    }

    Column(
        Modifier.testTag("share-result-sheet").fillMaxWidth().verticalScroll(scrollState).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Text(
                resources.getString(R.string.studio_title),
                Modifier.weight(1f).testTag("share-session-${source.sessionId ?: source.trackId}"),
                style = MaterialTheme.typography.titleLarge,
            )
            IconButton(
                onClick = {
                    configuring = !configuring
                    if (!configuring) {
                        cropMode = false
                        advanced = false
                        editingPrivacy = false
                    }
                },
                enabled = loaded != null && !status.running && !importing,
                modifier = Modifier.testTag("studio-configure"),
            ) {
                Icon(
                    Icons.Default.Settings,
                    resources.getString(if (configuring) R.string.studio_hide_options else R.string.studio_configure),
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.testTag("share-close")) {
                Icon(Icons.Default.Close, resources.getString(R.string.share_result_close))
            }
        }
        val current = loaded
        val selected = choices
        if (failed) Text(resources.getString(R.string.share_result_open_error))
        if (current == null || selected == null) {
            if (!failed) CircularProgressIndicator()
            return@Column
        }
        val layouts = applicableLayouts(current.card)
        if (current.card.healthSource != null) {
            Text(resources.getString(R.string.studio_health_notice), Modifier.testTag("studio-health-notice"))
        }
        val initialIndex = layouts.indexOf(selected.layout).coerceAtLeast(0)
        val pager = rememberPagerState(initialPage = initialIndex, pageCount = { layouts.size })
        val selectedLayout = layouts[pager.currentPage.coerceIn(layouts.indices)]
        val actualBackground =
            if (backgroundKind == BackgroundKind.TRANSPARENT && !selectedLayout.overlay) BackgroundKind.Default else backgroundKind
        val solidBackgrounds = BackgroundKind.designed
        val isMedia = actualBackground == BackgroundKind.PHOTO || actualBackground == BackgroundKind.VIDEO
        val selectedSolid =
            actualBackground.takeIf { it in solidBackgrounds }
                ?: solidKindName?.let(BackgroundKind::fromStored)
                ?: BackgroundKind.Default
        val background = Background(actualBackground, inkText, scrim, zoom, panX, panY, palette)
        LaunchedEffect(selectedLayout) { choices = choices?.copy(layout = selectedLayout) }
        LaunchedEffect(choices) {
            delay(300)
            try {
                choices?.let { model.save(current.card.gps, it) }
                saveError = false
            } catch (
                exception: CancellationException,
            ) {
                throw exception
            } catch (exception: Exception) {
                Log.e("ShareStudio", "Could not persist Studio choices", exception)
                saveError = true
            }
        }
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).testTag("share-result-preview"),
        ) { index ->
            val layout = layouts[index]
            val pageBackground =
                background.copy(
                    kind =
                        if (background.kind == BackgroundKind.TRANSPARENT && !layout.overlay) {
                            BackgroundKind.Default
                        } else {
                            background.kind
                        },
                )
            val gesture =
                if (cropMode && (actualBackground == BackgroundKind.PHOTO || actualBackground == BackgroundKind.VIDEO)) {
                    Modifier.pointerInput(actualBackground) {
                        detectTransformGestures { _, pan, scale, _ ->
                            zoom = (zoom * scale).coerceIn(1f, 4f)
                            panX = (panX + pan.x / size.width * 2f).coerceIn(-1f, 1f)
                            panY = (panY + pan.y / size.height * 2f).coerceIn(-1f, 1f)
                        }
                    }
                } else {
                    Modifier
                }
            if (actualBackground == BackgroundKind.VIDEO && media != null &&
                trim?.valid(sourceDuration) == true && index == pager.currentPage
            ) {
                VideoStudioPreview(current.card, pageBackground, selected.ratio, layout, media, trim, mute, spanish, gesture)
            } else {
                CardPreview(
                    current.card,
                    pageBackground,
                    selected.ratio,
                    layout,
                    spanish,
                    media.takeIf {
                        actualBackground == BackgroundKind.PHOTO
                    },
                    gesture,
                )
            }
        }
        Text(
            resources.getString(
                R.string.share_result_preset_position,
                pager.currentPage + 1,
                layouts.size,
                resources.getString(selectedLayout.label),
            ),
        )
        if (configuring) {
            Card(Modifier.fillMaxWidth().testTag("studio-options")) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(resources.getString(R.string.studio_size), style = MaterialTheme.typography.titleMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(AspectRatio.entries) { ratio ->
                            FilterChip(
                                selected.ratio == ratio,
                                onClick = { choices = selected.copy(ratio = ratio) },
                                label = { Text(ratio.label) },
                            )
                        }
                    }
                    Text(resources.getString(R.string.studio_background), style = MaterialTheme.typography.titleMedium)
                    LazyRow(modifier = Modifier.testTag("studio-background-options"), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            listOf(BackgroundKind.Default, BackgroundKind.PHOTO, BackgroundKind.VIDEO) +
                                if (selectedLayout.overlay) listOf(BackgroundKind.TRANSPARENT) else emptyList(),
                        ) { kind ->
                            FilterChip(
                                selected =
                                    if (kind == BackgroundKind.Default) {
                                        actualBackground in solidBackgrounds
                                    } else {
                                        actualBackground == kind
                                    },
                                onClick = {
                                    if (actualBackground in solidBackgrounds) solidKindName = actualBackground.name
                                    if (kind != actualBackground && (kind == BackgroundKind.PHOTO || kind == BackgroundKind.VIDEO)) {
                                        mediaPath = null
                                        sourceDuration = 0L
                                        suggestedInk = null
                                    }
                                    cropMode = false
                                    choices = selected.copy(background = if (kind == BackgroundKind.Default) selectedSolid else kind)
                                },
                                label = {
                                    Text(
                                        resources.getString(if (kind == BackgroundKind.Default) R.string.studio_solid else kind.label),
                                    )
                                },
                            )
                        }
                    }
                    if (isMedia) {
                        TextButton(
                            onClick = {
                                if (actualBackground == BackgroundKind.VIDEO) {
                                    videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                                } else {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            },
                            enabled = !importing && !status.running,
                            modifier = Modifier.testTag("studio-select-media"),
                        ) {
                            Text(
                                resources.getString(
                                    if (actualBackground == BackgroundKind.VIDEO) {
                                        R.string.studio_choose_video
                                    } else {
                                        R.string.studio_choose_photo
                                    },
                                ),
                            )
                        }
                    }
                    if (actualBackground == BackgroundKind.VIDEO && sourceDuration >= 3_000) {
                        Text(resources.getString(R.string.studio_trim, startMs / 1000f, endMs / 1000f))
                        RangeSlider(
                            value = startMs.toFloat()..endMs.toFloat(),
                            onValueChange = { range ->
                                val start = range.start.toLong().coerceIn(0, sourceDuration - 3000)
                                val end = range.endInclusive.toLong().coerceIn(start + 3000, minOf(sourceDuration, start + 15_000))
                                startMs = start
                                endMs = end
                            },
                            valueRange = 0f..sourceDuration.toFloat(),
                            modifier = Modifier.testTag("studio-trim"),
                        )
                        Row {
                            Switch(mute, { mute = it })
                            Text(resources.getString(R.string.studio_mute))
                        }
                        Text(resources.getString(R.string.studio_video_limits))
                    }
                    TextButton(
                        onClick = {
                            advanced = !advanced
                            if (!advanced) cropMode = false
                        },
                        modifier = Modifier.testTag("studio-advanced-options"),
                    ) {
                        Text(resources.getString(if (advanced) R.string.studio_less else R.string.studio_more_options))
                    }
                    if (advanced) {
                        Column(Modifier.testTag("studio-advanced-panel"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (actualBackground in solidBackgrounds) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(solidBackgrounds) { kind ->
                                        FilterChip(
                                            selected = actualBackground == kind,
                                            onClick = {
                                                solidKindName = kind.name
                                                choices = selected.copy(background = kind)
                                            },
                                            label = { Text(resources.getString(kind.label)) },
                                        )
                                    }
                                }
                            }
                            if (isMedia) {
                                TextButton(
                                    onClick = { camera(actualBackground == BackgroundKind.VIDEO) },
                                    enabled = !importing && !status.running,
                                ) {
                                    Text(
                                        resources.getString(
                                            if (actualBackground == BackgroundKind.VIDEO) {
                                                R.string.studio_camera_video
                                            } else {
                                                R.string.studio_camera_photo
                                            },
                                        ),
                                    )
                                }
                                if (media != null) {
                                    Row {
                                        Switch(cropMode, { cropMode = it })
                                        Text(resources.getString(R.string.studio_adjust_crop))
                                    }
                                    Text(resources.getString(R.string.studio_zoom))
                                    Slider(
                                        zoom,
                                        { zoom = it },
                                        valueRange = 1f..4f,
                                        modifier =
                                            Modifier.testTag("studio-zoom").semantics {
                                                contentDescription = resources.getString(R.string.studio_zoom)
                                            },
                                    )
                                    // Sliders remain available without enabling two-finger gestures.
                                    Text(resources.getString(R.string.studio_pan_x))
                                    Slider(
                                        panX,
                                        { panX = it },
                                        valueRange = -1f..1f,
                                        modifier = Modifier.semantics { contentDescription = resources.getString(R.string.studio_pan_x) },
                                    )
                                    Text(resources.getString(R.string.studio_pan_y))
                                    Slider(
                                        panY,
                                        { panY = it },
                                        valueRange = -1f..1f,
                                        modifier = Modifier.semantics { contentDescription = resources.getString(R.string.studio_pan_y) },
                                    )
                                    Row {
                                        Switch(scrim, { scrim = it })
                                        Text(resources.getString(R.string.studio_scrim))
                                    }
                                    if (!scrim) Text(resources.getString(R.string.studio_contrast_warning))
                                    suggestedInk?.let { suggestion ->
                                        TextButton(onClick = { inkText = suggestion }) {
                                            Text(
                                                resources.getString(
                                                    if (suggestion) R.string.studio_suggest_ink else R.string.studio_suggest_white,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                            if (selectedLayout.overlay || isMedia) {
                                Text(resources.getString(R.string.studio_text_color))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        !inkText,
                                        onClick = { inkText = false },
                                        label = { Text(resources.getString(R.string.studio_white)) },
                                    )
                                    FilterChip(
                                        inkText,
                                        onClick = { inkText = true },
                                        label = { Text(resources.getString(R.string.studio_ink)) },
                                    )
                                }
                            }
                        }
                    }
                    if (current.card.gps) {
                        TextButton(
                            onClick = { editingPrivacy = !editingPrivacy },
                            modifier = Modifier.testTag("studio-privacy-options"),
                        ) {
                            Text(resources.getString(if (editingPrivacy) R.string.studio_hide_privacy else R.string.share_privacy_title))
                        }
                        if (editingPrivacy) PrivacyZoneEditor(current.zones, spanish)
                    }
                    if (advanced || editingPrivacy) {
                        if (current.card.gps) Text(resources.getString(R.string.studio_privacy_notice))
                        Text(resources.getString(R.string.studio_local_notice))
                    }
                    TextButton(
                        onClick = {
                            configuring = false
                            cropMode = false
                            advanced = false
                            editingPrivacy = false
                            scope.launch { scrollState.animateScrollTo(0) }
                        },
                        modifier = Modifier.testTag("studio-configure-done"),
                    ) { Text(resources.getString(R.string.studio_done)) }
                }
            }
        }
        if (saveError) Text(resources.getString(R.string.studio_choices_error))
        if (mediaError) Text(resources.getString(R.string.studio_media_error))
        if (importing) CircularProgressIndicator()
        if (status.running) {
            LinearProgressIndicator(progress = { status.progress / 100f }, modifier = Modifier.fillMaxWidth())
            Text(resources.getString(if (status.retrying) R.string.studio_retry else R.string.share_result_preparing))
            TextButton(onClick = { StudioExportService.cancel(context) }) { Text(resources.getString(R.string.studio_cancel)) }
        }
        if (status.failed && status.id == ownJob) {
            Text(
                resources.getString(if (status.videoFallback) R.string.studio_video_error else R.string.share_result_error),
            )
        }
        if (status.cancelled && status.id == ownJob) Text(resources.getString(R.string.studio_cancelled))

        fun startExport(
            gallery: Boolean,
            fallback: Boolean = false,
        ) {
            try {
                configuring = false
                cropMode = false
                advanced = false
                editingPrivacy = false
                if (Build.VERSION.SDK_INT >= 33 &&
                    androidx.core.content.ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                ownJob =
                    StudioExportService.start(
                        context,
                        ExportRequest(
                            source,
                            selectedLayout,
                            selected.ratio,
                            background,
                            media,
                            trim,
                            mute,
                            spanish,
                            pounds,
                            gallery,
                            fallback,
                            localeTag,
                        ),
                    )
            } catch (exception: Exception) {
                Log.e("ShareStudio", "Could not start export", exception)
                mediaError = true
            }
        }
        val ready =
            !status.running && !importing &&
                ((actualBackground != BackgroundKind.PHOTO && actualBackground != BackgroundKind.VIDEO) || media != null) &&
                (actualBackground != BackgroundKind.VIDEO || trim?.valid(sourceDuration) == true)
        Button(onClick = { startExport(false) }, enabled = ready, modifier = Modifier.fillMaxWidth().testTag("share-export")) {
            Text(
                resources.getString(
                    if (actualBackground == BackgroundKind.VIDEO) R.string.studio_export_video else R.string.share_result_png,
                ),
            )
        }
        if (Build.VERSION.SDK_INT >= 29) {
            Button(onClick = {
                startExport(true)
            }, enabled = ready, modifier = Modifier.fillMaxWidth()) { Text(resources.getString(R.string.studio_save)) }
        } else {
            Text(resources.getString(R.string.studio_legacy_gallery))
        }
        if (status.videoFallback && status.id == ownJob && !status.running) {
            Button(onClick = { startExport(false, true) }) { Text(resources.getString(R.string.studio_image_fallback)) }
        }
        val completed = status.file
        if (completed != null && !status.running && status.id == ownJob) {
            if (status.saved) Text(resources.getString(R.string.studio_saved))
            Button(onClick = {
                try {
                    StudioFiles.share(context, completed, spanish)
                } catch (exception: Exception) {
                    Log.e("ShareStudio", "No share receiver", exception)
                    mediaError = true
                }
            }, modifier = Modifier.fillMaxWidth().testTag("studio-open-chooser")) {
                Text(resources.getString(R.string.studio_open_chooser))
            }
        }
    }
}

/** Pure layout wrappers share exactly the exporter geometry; never allocate a full-size preview. */
@Composable
fun ScoreHeroLayout(
    data: ShareCardData,
    bg: Background,
    ratio: AspectRatio,
) = CardPreview(data, bg, ratio, ShareLayout.SCORE_HERO)

@Composable
fun BreakdownLayout(
    data: ShareCardData,
    bg: Background,
    ratio: AspectRatio,
) = CardPreview(data, bg, ratio, ShareLayout.BREAKDOWN)

@Composable
fun SplitsLayout(
    data: ShareCardData,
    bg: Background,
    ratio: AspectRatio,
) = CardPreview(data, bg, ratio, ShareLayout.SPLITS)

@Composable
fun RouteLayout(
    data: ShareCardData,
    bg: Background,
    ratio: AspectRatio,
) = CardPreview(data, bg, ratio, ShareLayout.ROUTE)

@Composable
fun OverlayMinimalLayout(
    data: ShareCardData,
    bg: Background,
    ratio: AspectRatio,
) = CardPreview(data, bg, ratio, ShareLayout.OVERLAY_MINIMAL)

@Composable
fun OverlayStatsLayout(
    data: ShareCardData,
    bg: Background,
    ratio: AspectRatio,
) = CardPreview(data, bg, ratio, ShareLayout.OVERLAY_STATS)

@Composable
internal fun StudioPreviewFrame(
    ratio: AspectRatio,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    Box(Modifier.fillMaxWidth().heightIn(max = 380.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
        Box(
            modifier.aspectRatio(ratio.width.toFloat() / ratio.height, matchHeightConstraintsFirst = true).testTag("studio-card-frame"),
            content = content,
        )
    }
}

@Composable
internal fun CardPreview(
    data: ShareCardData,
    background: Background,
    ratio: AspectRatio,
    layout: ShareLayout,
    spanish: Boolean = false,
    media: File? = null,
    modifier: Modifier = Modifier,
    videoOverlay: Boolean = false,
) {
    val context = LocalContext.current
    key(data, background, ratio, layout, media?.absolutePath, spanish, videoOverlay) {
        var previewFailed by remember { mutableStateOf(false) }
        val bitmap by produceState<Bitmap?>(null) {
            var rendered: Bitmap? = null
            try {
                withContext(Dispatchers.Default) {
                    val photo = media?.let { StudioFiles.decodePhoto(it, 720) }
                    try {
                        rendered =
                            ShareCardRenderer.render(
                                context,
                                data,
                                background,
                                ratio,
                                layout,
                                preview = true,
                                photo = photo,
                                videoOverlay = videoOverlay,
                                spanish = spanish,
                            )
                    } finally {
                        photo?.recycle()
                    }
                }
                value = rendered
                awaitDispose { rendered?.recycle() }
            } catch (exception: CancellationException) {
                rendered?.recycle()
                throw exception
            } catch (exception: Exception) {
                Log.e("ShareStudio", "Preview rendering failed", exception)
                rendered?.recycle()
                previewFailed = true
            }
        }
        val image = bitmap
        StudioPreviewFrame(ratio, modifier) {
            if (image != null) {
                Image(image.asImageBitmap(), data.title, Modifier.matchParentSize())
            } else {
                Text(
                    shareResources(
                        context,
                        spanish,
                    ).getString(if (previewFailed) R.string.share_result_error else R.string.share_result_preparing),
                )
            }
        }
    }
}

/** Existing dashboard entry point; shared trimming includes saved zones and pause segments. */
@Composable
fun ResultRouteThumbnail(
    trackId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val color = MaterialTheme.colorScheme.primary
    val route by produceState<List<List<RoutePoint>>>(emptyList(), trackId) {
        try {
            withContext(Dispatchers.IO) {
                ShareStore(context).use { store ->
                    store.changes().collect {
                        val masked = RoutePrivacy.trim(store.route(trackId), zones = store.privacyZones())
                        withContext(Dispatchers.Main.immediate) { value = masked }
                    }
                }
            }
        } catch (
            exception: CancellationException,
        ) {
            throw exception
        } catch (exception: Exception) {
            Log.e("ShareStudio", "Thumbnail unavailable", exception)
        }
    }
    val bitmap =
        remember(route, color) {
            Bitmap.createBitmap(600, 300, Bitmap.Config.ARGB_8888).also {
                ShareCardRenderer.drawRoute(
                    Canvas(it),
                    route,
                    RectF(16f, 16f, 584f, 284f),
                    android.graphics.Color.rgb((color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt()),
                )
            }
        }
    DisposableEffect(bitmap) { onDispose { bitmap.recycle() } }
    Image(bitmap.asImageBitmap(), shareResources(context, false).getString(R.string.share_result_route_description), modifier)
}
