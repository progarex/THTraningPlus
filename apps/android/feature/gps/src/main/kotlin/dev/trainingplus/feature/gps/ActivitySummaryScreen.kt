package dev.trainingplus.feature.gps

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.database.LiveTrackRow
import dev.trainingplus.core.database.energyEstimate
import dev.trainingplus.core.designsystem.BodyMapMuscle
import dev.trainingplus.core.designsystem.MusclesWorkedCard
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingSheet
import dev.trainingplus.core.designsystem.ResultDescriptionButton
import dev.trainingplus.core.designsystem.SummaryMetricsGrid
import dev.trainingplus.core.domain.DistanceFormat
import dev.trainingplus.core.domain.MovementMuscles
import dev.trainingplus.core.domain.MuscleGroup
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.TrackingRules
import dev.trainingplus.core.domain.averageMovingSpeedKmh
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.feature.share.ActivityShareAction
import dev.trainingplus.feature.share.BasemapCapture
import dev.trainingplus.feature.share.FrozenBasemap
import dev.trainingplus.feature.share.RouteBasemapStore
import dev.trainingplus.feature.share.renderPrivateRouteSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

@Composable
internal fun ActivitySummaryScreen(
    id: String,
    spanish: Boolean,
    model: TrackingViewModel,
    logTrack: (LiveTrackRow) -> Unit,
    completeProfile: () -> Unit,
    back: () -> Unit,
) {
    val context = LocalContext.current
    val resources = gpsResources(spanish)
    val scope = rememberCoroutineScope()
    var retry by remember { mutableStateOf(0) }
    val source = remember(model, id, retry) { model.observeSummary(id) }
    val data by source.collectAsStateWithLifecycle(ActivitySummaryData(null))
    val failure by model.error.collectAsStateWithLifecycle()
    var editing by rememberSaveable(id) { mutableStateOf(false) }
    var details by rememberSaveable(id) { mutableStateOf(false) }
    var colorPace by rememberSaveable(id) { mutableStateOf(false) }
    var snapshotting by remember { mutableStateOf(false) }
    var snapshotSaved by remember { mutableStateOf(false) }
    val preferences by model.settings.collectAsStateWithLifecycle()
    val locale = remember(spanish) { Locale.forLanguageTag(if (spanish) "es-ES" else "en-GB") }
    val numbers = remember(locale) { NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 2 } }
    val track = data.track
    val speedMph = preferences.optString("gpsSpeedUnit") == "mph"

    fun speedText(kmh: Double?): String =
        kmh?.let { "${numbers.format(it / if (speedMph) 1.609344 else 1.0)} ${if (speedMph) "mph" else "km/h"}" }
            ?: resources.getString(R.string.gps_unknown)
    BackHandler(onBack = back)
    val analysis =
        remember(data.points) {
            analyzeActivity(data.points)
        }
    val privateMap =
        remember(data.privateRoute, data.points) {
            val paces =
                data.points.zipWithNext().mapNotNull { (a, b) ->
                    val beforeDistance = a.distanceM
                    val afterDistance = b.distanceM
                    val beforeTime = a.movingMs
                    val afterTime = b.movingMs
                    val distance = if (beforeDistance != null && afterDistance != null) afterDistance - beforeDistance else null
                    val time = if (beforeTime != null && afterTime != null) afterTime - beforeTime else null
                    if (a.segment == b.segment && b.sequence == a.sequence + 1 &&
                        b.elapsedNanos - a.elapsedNanos in 1..10_000_000_000L &&
                        distance != null && distance > 0 && time != null && time > 0
                    ) {
                        (b.latitude to b.longitude) to (time / distance).takeIf { it.isFinite() && it in 15.0..7200.0 }
                    } else {
                        null
                    }
                }.toMap()
            data.privateRoute.map { segment ->
                segment.map { MapCoordinate(it.latitude, it.longitude, paces[it.latitude to it.longitude]) }
            }
        }
    val basemapStore = remember(context) { RouteBasemapStore(context) }
    var basemapEnabled by remember(basemapStore) { mutableStateOf(false) }
    var basemap by remember(id) { mutableStateOf<FrozenBasemap?>(null) }
    var basemapResult by remember(id) { mutableStateOf<BasemapCapture?>(null) }
    var basemapLoading by remember(id) { mutableStateOf(false) }
    LaunchedEffect(basemapStore) { basemapEnabled = withContext(Dispatchers.IO) { basemapStore.enabled } }
    LaunchedEffect(track?.id, data.privateRoute, basemapEnabled) {
        val trackId = track?.id
        basemapResult = null
        if (!basemapEnabled || trackId == null || data.privateRoute.isEmpty()) {
            basemap = null
            return@LaunchedEffect
        }
        basemapLoading = true
        try {
            // Show already-frozen tiles immediately (offline), then refresh only the planned tiles.
            basemap = withContext(Dispatchers.IO) { basemapStore.frozen(trackId, data.privateRoute) }
            val result = withContext(Dispatchers.IO) { runCatching { basemapStore.capture(trackId, data.privateRoute) } }
            basemapResult = result.getOrElse { BasemapCapture(0, 0, it.message ?: it.javaClass.simpleName) }
            basemap = withContext(Dispatchers.IO) { basemapStore.frozen(trackId, data.privateRoute) }
        } finally {
            basemapLoading = false
        }
    }
    if (editing && track != null) {
        EditActivityDialog(track, spanish, model) { editing = false }
    }
    LazyColumn(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).testTag("activity-summary"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            OpenTrainingOutlinedButton(onClick = back) { Text(resources.getString(R.string.gps_back)) }
            Text(resources.getString(R.string.gps_summary), style = MaterialTheme.typography.headlineMedium)
            failure?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
                Button(onClick = {
                    model.clearError()
                    retry++
                }) { Text(resources.getString(R.string.gps_retry)) }
            }
        }
        if (!data.loaded) {
            if (failure == null) item { Text(resources.getString(R.string.gps_summary_loading)) }
        } else if (track == null || track.status != "FINISHED") {
            item { Text(resources.getString(R.string.gps_missing)) }
        } else {
            val workout = LibraryJson.decodeFromString<LibraryWorkout>(track.workoutPayload)
            val title = track.title ?: TrackingRules.activityName(workout, spanish)
            val zone = track.zoneId?.let(ZoneId::of) ?: ZoneOffset.UTC
            val date =
                DateTimeFormatter.ofPattern(
                    "yyyy-MM-dd HH:mm z",
                    locale,
                ).withZone(zone).format(Instant.ofEpochMilli(track.startedAt))
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    ResultDescriptionButton(workout.name, workout.description, spanish)
                }
                Text(date)
                track.notes.takeIf { it.isNotBlank() }?.let { Text(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OpenTrainingOutlinedButton(onClick = { editing = true }) { Text(resources.getString(R.string.gps_edit)) }
                    ActivityShareAction(track.id, title, spanish, preferences.optString("unit") == "lb")
                }
            }
            item {
                Card {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SummaryMetricsGrid(
                            listOf(
                                resources.getString(R.string.gps_distance) to DistanceFormat.display(track.distanceM, spanish),
                                resources.getString(R.string.gps_speed) to
                                    speedText(averageMovingSpeedKmh(track.distanceM, track.movingMs)),
                                resources.getString(R.string.gps_elevation) to
                                    (analysis.gainM?.let { "+${numbers.format(it)} m" } ?: resources.getString(R.string.gps_unknown)),
                                resources.getString(R.string.gps_moving) to
                                    (track.movingMs?.let { ScoreRules.clock(it / 1000) } ?: resources.getString(R.string.gps_unknown)),
                            ),
                            extra = listOf(energyCell(track.energyEstimate(), spanish, completeProfile)),
                        )
                        val muscleOverview = MovementMuscles.forSession(workout.blocks)
                        if (muscleOverview.primary.isNotEmpty() || muscleOverview.secondary.isNotEmpty()) {
                            val female =
                                track.profileSnapshotPayload?.let { payload ->
                                    runCatching {
                                        LibraryJson.decodeFromString<dev.trainingplus.core.model.LocalProfile>(payload).rxSex ==
                                            dev.trainingplus.core.model.RxSex.FEMALE
                                    }.getOrNull()
                                } ?: false
                            MusclesWorkedCard(
                                primary = muscleOverview.primary.toBodyMap(),
                                secondary = muscleOverview.secondary.toBodyMap(),
                                primaryLabels = muscleOverview.primary.sortedBy { it.ordinal }.map { it.label(spanish) },
                                secondaryLabels = muscleOverview.secondary.sortedBy { it.ordinal }.map { it.label(spanish) },
                                initialFemale = female,
                                spanish = spanish,
                            )
                        }
                        if (track.movingMs == null) {
                            Text(
                                resources.getString(R.string.gps_legacy_time),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        OpenTrainingOutlinedButton(onClick = { model.speedUnit(!speedMph) }) {
                            Text(resources.getString(if (speedMph) R.string.gps_use_kmh else R.string.gps_use_mph))
                        }
                    }
                }
            }
            item {
                Text(resources.getString(R.string.gps_private_route), style = MaterialTheme.typography.titleMedium)
                if (privateMap.any { it.size >= 2 }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Switch(
                            basemapEnabled,
                            {
                                basemapEnabled = it
                                scope.launch(Dispatchers.IO) { basemapStore.enabled = it }
                            },
                            Modifier.testTag("activity-basemap-toggle"),
                        )
                        Text(resources.getString(R.string.gps_basemap_toggle))
                    }
                    Text(resources.getString(R.string.gps_basemap_disclosure), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Switch(colorPace, { colorPace = it }, enabled = privateMap.flatten().any { it.pace != null })
                        Text(resources.getString(R.string.gps_color_pace))
                    }
                    PrivateRouteMap(
                        privateMap,
                        colorPace,
                        basemap,
                        resources.getString(R.string.gps_private_route),
                        modifier = Modifier.fillMaxWidth().height(300.dp).testTag("activity-private-map"),
                    )
                    Text(
                        basemapStatus(resources, basemapEnabled, basemapLoading, basemap, basemapResult),
                        Modifier.testTag("activity-basemap-status"),
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            if (basemapEnabled && basemapResult?.error != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                    )
                    Text(resources.getString(R.string.gps_route_markers), style = MaterialTheme.typography.bodySmall)
                    OpenTrainingOutlinedButton(
                        onClick = {
                            snapshotting = true
                            snapshotSaved = false
                            scope.launch {
                                var created: File? = null
                                try {
                                    val image =
                                        withContext(Dispatchers.IO) {
                                            val bitmap = renderPrivateRouteSnapshot(context, track.id, 1080, 1080)
                                            try {
                                                val directory = File(context.cacheDir, "share")
                                                check(
                                                    directory.exists() || directory.mkdirs(),
                                                ) { "Cannot create private snapshot directory" }
                                                File.createTempFile("private-map-", ".png", directory).also { file ->
                                                    created = file
                                                    file.outputStream().use {
                                                        if (!bitmap.compress(
                                                                Bitmap.CompressFormat.PNG,
                                                                100,
                                                                it,
                                                            )
                                                        ) {
                                                            throw IOException("PNG encoding failed")
                                                        }
                                                    }
                                                }
                                            } finally {
                                                bitmap.recycle()
                                            }
                                        }
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", image)
                                    context.startActivity(
                                        Intent.createChooser(
                                            Intent(Intent.ACTION_SEND).apply {
                                                type = "image/png"
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                clipData = ClipData.newRawUri("OpenTraining+", uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            },
                                            resources.getString(R.string.gps_snapshot),
                                        ),
                                    )
                                    snapshotSaved = true
                                } catch (failure: Exception) {
                                    created?.let { file ->
                                        withContext(NonCancellable + Dispatchers.IO) {
                                            if (file.exists() && !file.delete()) {
                                                android.util.Log.w(
                                                    "GpsSnapshot",
                                                    "Could not remove incomplete private snapshot",
                                                )
                                            }
                                        }
                                    }
                                    model.report(failure)
                                } finally {
                                    snapshotting = false
                                }
                            }
                        },
                        enabled = !snapshotting,
                        modifier = Modifier.testTag("activity-snapshot"),
                    ) { Text(resources.getString(R.string.gps_snapshot)) }
                    if (snapshotSaved) Text(resources.getString(R.string.gps_snapshot_saved))
                } else {
                    Text(resources.getString(R.string.gps_no_trace))
                }
            }
            item {
                Text(resources.getString(R.string.gps_splits), style = MaterialTheme.typography.titleLarge)
                if (analysis.splits.isEmpty()) Text(resources.getString(R.string.gps_no_splits))
                analysis.splits.forEach { split ->
                    val name =
                        when {
                            split.complete -> resources.getString(R.string.gps_split, split.number)
                            split.distanceM < 1 -> resources.getString(R.string.gps_partial_under_one)
                            else -> resources.getString(R.string.gps_partial_split, numbers.format(split.distanceM))
                        }
                    SummaryMetric(
                        name,
                        "${ScoreRules.clock(split.movingMs / 1000)} · ${speedText(split.averageSpeedKmh)}",
                        modifier = Modifier.testTag("activity-split-${split.number}"),
                    )
                    if (analysis.fastest?.number == split.number && split.complete) {
                        Text(resources.getString(R.string.gps_fastest), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                OpenTrainingOutlinedButton(
                    onClick = { details = !details },
                    modifier = Modifier.testTag("activity-details-toggle"),
                ) {
                    Text(resources.getString(if (details) R.string.gps_hide_details else R.string.gps_show_details))
                }
            }
            if (details) {
                item {
                    val pace =
                        track.movingMs?.takeIf { it > 0 && track.distanceM > 0 }?.let {
                            "${ScoreRules.clock((it / track.distanceM).roundToLong())} /km"
                        }
                    val accuracy = data.points.map { it.accuracyM }.filter { it.isFinite() && it > 0 }.sorted()
                    SummaryMetricsGrid(
                        buildList {
                            add(resources.getString(R.string.gps_elapsed) to ScoreRules.clock(track.elapsedMs / 1000))
                            if (track.movingMs != null) {
                                add(resources.getString(R.string.gps_manual_paused_time) to ScoreRules.clock(track.manualPausedMs / 1000))
                                add(resources.getString(R.string.gps_auto_paused_time) to ScoreRules.clock(track.autoPausedMs / 1000))
                            }
                            add(resources.getString(R.string.gps_pace) to (pace ?: resources.getString(R.string.gps_unknown)))
                            add(
                                resources.getString(R.string.gps_accuracy_label) to
                                    (
                                        accuracy.takeIf { it.isNotEmpty() }?.let { "±${numbers.format(it[it.size / 2])} m" }
                                            ?: resources.getString(R.string.gps_unknown)
                                    ),
                            )
                        },
                    )
                }
                item {
                    MetricChart(
                        analysis.pace.map { segment -> segment.map { it.distanceM to it.secondsPerKm } },
                        resources.getString(R.string.gps_pace_chart),
                        resources.getString(R.string.gps_no_splits),
                        format = { "${ScoreRules.clock(it.roundToLong())} /km" },
                    )
                }
            }
            if (track.resultId == null) {
                item { Button(onClick = { logTrack(track) }) { Text(resources.getString(R.string.gps_log_result)) } }
            } else {
                item { Text(resources.getString(R.string.gps_result_logged)) }
            }
        }
    }
}

@Composable
private fun SummaryMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun MetricChart(
    series: List<List<Pair<Double, Double>>>,
    title: String,
    empty: String,
    format: (Double) -> String,
) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    val samples = series.flatten()
    if (samples.size < 2) {
        Text(empty)
        return
    }
    val x0 = samples.minOf { it.first }
    val x1 = samples.maxOf { it.first }
    val y0 = samples.minOf { it.second }
    val y1 = samples.maxOf { it.second }
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Text("${format(y0)} – ${format(y1)}", style = MaterialTheme.typography.bodySmall)
    Canvas(Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = title }) {
        for (n in 0..4) drawLine(grid, Offset(0f, size.height * n / 4), Offset(size.width, size.height * n / 4))

        fun point(sample: Pair<Double, Double>) =
            Offset(
                ((sample.first - x0) / (x1 - x0).coerceAtLeast(1.0) * size.width).toFloat(),
                (size.height - (sample.second - y0) / (y1 - y0).coerceAtLeast(1.0) * size.height).toFloat(),
            )
        series.forEach { segment -> segment.zipWithNext().forEach { (a, b) -> drawLine(line, point(a), point(b), 2.dp.toPx()) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditActivityDialog(
    track: LiveTrackRow,
    spanish: Boolean,
    model: TrackingViewModel,
    close: () -> Unit,
) {
    val resources = gpsResources(spanish)
    val workout = remember(track.workoutPayload) { LibraryJson.decodeFromString<LibraryWorkout>(track.workoutPayload) }
    var title by rememberSaveable(track.id) { mutableStateOf(track.title ?: TrackingRules.activityName(workout, spanish)) }
    var notes by rememberSaveable(track.id) { mutableStateOf(track.notes) }
    var sport by rememberSaveable(track.id) { mutableStateOf(track.sport ?: workout.id.removePrefix("live-")) }
    val saving by model.saving.collectAsStateWithLifecycle()
    val failure by model.error.collectAsStateWithLifecycle()
    val validText = title.trim().length in 1..100 && notes.length <= 4000
    val validSport = TrackingRules.activities.any { it.id == "live-$sport" }
    val valid = validText && validSport
    OpenTrainingSheet(
        title = resources.getString(R.string.gps_edit),
        onClose = { if (!saving) close() },
        closeLabel = resources.getString(R.string.gps_cancel),
        tag = "activity-edit-sheet",
    ) {
        failure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedTextField(
            title,
            { title = it },
            label = { Text(resources.getString(R.string.gps_title)) },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            notes,
            { notes = it },
            label = { Text(resources.getString(R.string.gps_notes)) },
            enabled = !saving,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(resources.getString(R.string.gps_sport), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TrackingRules.activities.forEach { activity ->
                FilterChip(
                    activity.id == "live-$sport",
                    { sport = activity.id.removePrefix("live-") },
                    label = { Text(TrackingRules.activityName(activity, spanish)) },
                    enabled = !saving,
                )
            }
        }
        if (!validText) Text(resources.getString(R.string.gps_invalid_title), color = MaterialTheme.colorScheme.error)
        if (!validSport) Text(resources.getString(R.string.gps_invalid_sport), color = MaterialTheme.colorScheme.error)
        Button(
            onClick = { model.edit(track.id, title, notes, sport, close) },
            enabled = valid && !saving,
            modifier = Modifier.fillMaxWidth().testTag("activity-edit-save"),
        ) {
            Text(resources.getString(R.string.gps_save))
        }
    }
}

private fun basemapStatus(
    resources: android.content.res.Resources,
    enabled: Boolean,
    loading: Boolean,
    basemap: FrozenBasemap?,
    result: BasemapCapture?,
): String {
    val error = result?.error
    return when {
        !enabled -> resources.getString(R.string.gps_basemap_off)
        loading && basemap == null -> resources.getString(R.string.gps_basemap_loading)
        error != null && basemap == null -> resources.getString(R.string.gps_basemap_failed, error)
        error != null -> resources.getString(R.string.gps_basemap_partial, error, basemap?.attribution.orEmpty())
        basemap != null -> resources.getString(R.string.gps_basemap_ready, basemap.attribution)
        else -> resources.getString(R.string.gps_basemap_loading)
    }
}

private fun Set<MuscleGroup>.toBodyMap(): Set<BodyMapMuscle> = mapNotNull { group -> group.bodyMapId?.let(BodyMapMuscle::fromId) }.toSet()
