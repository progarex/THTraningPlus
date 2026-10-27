package dev.trainingplus.feature.gps

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.database.energyEstimate
import dev.trainingplus.core.designsystem.SummaryMetricsGrid
import dev.trainingplus.core.domain.DistanceFormat
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.averageMovingSpeedKmh
import java.util.Locale

@Composable
fun GpsResultMetrics(
    trackId: String,
    spanish: Boolean,
    completeProfile: (() -> Unit)? = null,
) {
    val model: TrackingViewModel = viewModel()
    var retry by remember(trackId) { mutableStateOf(0) }
    val source = remember(model, trackId, retry) { model.observeSummary(trackId) }
    val data by source.collectAsStateWithLifecycle(ActivitySummaryData(null))
    val failure by model.error.collectAsStateWithLifecycle()
    val track = data.track

    fun text(
        en: String,
        es: String,
    ) = if (spanish) es else en
    failure?.let {
        Text(it, color = MaterialTheme.colorScheme.error)
        TextButton(onClick = {
            model.clearError()
            retry++
        }) { Text(text("Retry GPS metrics", "Reintentar datos GPS")) }
    }
    if (track == null) {
        Text(
            if (data.loaded) {
                text("Linked GPS activity unavailable.", "Actividad GPS vinculada no disponible.")
            } else {
                text("Loading GPS metrics...", "Cargando datos GPS...")
            },
            color = if (data.loaded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        return
    }
    val gain = remember(data.points) { analyzeActivity(data.points).gainM }
    val locale = if (spanish) Locale.forLanguageTag("es") else Locale.UK
    SummaryMetricsGrid(
        listOf(
            text("Distance", "Distancia") to DistanceFormat.display(track.distanceM, spanish),
            text("Moving time", "Tiempo en movimiento") to (track.movingMs?.let { ScoreRules.clock(it / 1000) } ?: "\u2014"),
            text("Average speed", "Velocidad media") to (
                averageMovingSpeedKmh(track.distanceM, track.movingMs)?.let {
                    String.format(locale, "%.2f km/h", it)
                } ?: "\u2014"
            ),
            text("Elevation gain", "Ascenso acumulado") to (gain?.let { String.format(locale, "+%.0f m", it) } ?: "\u2014"),
        ),
        extra = listOf(energyCell(track.energyEstimate(), spanish, completeProfile)),
    )
}
