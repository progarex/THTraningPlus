package dev.trainingplus.feature.workouts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.SummaryMetricsGrid
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.domain.StrengthMovementSession
import dev.trainingplus.core.domain.StrengthOneRepMaxStatus
import dev.trainingplus.core.domain.StrengthSets
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.TrainingResult
import java.util.Locale
import kotlin.math.abs

private fun weight(
    kilograms: Double?,
    pounds: Boolean,
): String =
    kilograms?.let {
        val value = if (pounds) it / ScoreRules.POUNDS_TO_KG else it
        "${String.format(Locale.getDefault(), "%.1f", value)} ${if (pounds) "lb" else "kg"}"
    }.orEmpty()

private fun delta(
    value: Double?,
    pounds: Boolean,
): String? =
    value?.let {
        val displayed = abs(it) / if (pounds) ScoreRules.POUNDS_TO_KG else 1.0
        val arrow =
            when {
                abs(it) < 0.000_001 -> "→"
                it > 0 -> "↑"
                else -> "↓"
            }
        "$arrow ${String.format(Locale.getDefault(), "%.1f", displayed)} ${if (pounds) "lb" else "kg"}"
    }

private fun strengthMetrics(
    session: StrengthMovementSession,
    pounds: Boolean,
    language: AppLanguage,
): List<Pair<String, String>> {
    fun text(
        en: String,
        es: String,
        ca: String,
        it: String,
    ) = appText(language, en, es, ca, it)
    val oneRepMax =
        when (session.oneRepMax.status) {
            StrengthOneRepMaxStatus.ESTIMATED ->
                "${weight(session.oneRepMax.kilograms, pounds)} · ${text("estimate", "estimado", "estimat", "stima")}"
            StrengthOneRepMaxStatus.SINGLE_REP_SET ->
                "${weight(session.oneRepMax.kilograms, pounds)} · ${
                    text(
                        "single-rep set",
                        "serie de 1 rep",
                        "sèrie d'1 rep",
                        "serie da 1 rep",
                    )
                }"
            StrengthOneRepMaxStatus.UNAVAILABLE -> text("Unavailable", "No disponible", "No disponible", "Non disponibile")
        }
    return listOfNotNull(
        text("Work volume", "Volumen de trabajo", "Volum de treball", "Volume di lavoro") to
            (
                weight(session.volumeKg, pounds).ifEmpty {
                    text("Needs actual reps", "Faltan reps reales", "Falten reps reals", "Servono rep reali")
                }
            ),
        text("Top set", "Serie más pesada", "Sèrie més pesada", "Serie più pesante") to
            (session.topSet?.let { set -> "${weight(set.loadKg, pounds)} × ${set.reps}" } ?: "—"),
        text("1RM estimate", "1RM estimado", "1RM estimat", "1RM stimato") to oneRepMax,
        session.bodyweightPercent?.let {
            text("% bodyweight", "% peso corporal", "% pes corporal", "% peso corporeo") to
                "${String.format(Locale.getDefault(), "%.0f", it)}%"
        },
    )
}

@Composable
internal fun StrengthBlockProgress(
    result: TrainingResult,
    blockIndex: Int,
    allResults: List<TrainingResult>,
    pounds: Boolean,
    movementName: String,
) {
    val language = currentAppLanguage()
    val movement = result.workout.blocks.getOrNull(blockIndex)?.items?.singleOrNull()?.movement ?: return
    val history =
        remember(allResults, movement, result.id) {
            StrengthSets.movementSessions(allResults, movement)
        }
    val current = history.firstOrNull { it.resultId == result.id } ?: return
    var expanded by rememberSaveable(result.id, blockIndex) { mutableStateOf(false) }
    val previous = history.getOrNull(history.indexOf(current) - 1)
    val trend = StrengthSets.trend(current, previous)
    SummaryMetricsGrid(
        strengthMetrics(current, pounds, language),
        modifier = Modifier.fillMaxWidth().testTag("strength-progress-metrics"),
    )
    if (previous != null) {
        Text(
            listOfNotNull(
                delta(trend.volumeDeltaKg, pounds)?.let {
                    "${appText(language, "Volume", "Volumen", "Volum", "Volume")} $it"
                },
                trend.repsDelta?.let {
                    val arrow =
                        when {
                            it == 0 -> "→"
                            it > 0 -> "↑"
                            else -> "↓"
                        }
                    "$arrow ${abs(it)} reps"
                },
            ).joinToString(" · ") + " " +
                appText(
                    language,
                    "vs prior session",
                    "vs sesión anterior",
                    "vs sessió anterior",
                    "vs sessione precedente",
                ),
            modifier = Modifier.testTag("strength-prior-trend"),
        )
    }
    TextButton(
        onClick = { expanded = !expanded },
        modifier = Modifier.testTag("strength-movement-history-toggle"),
    ) {
        Text(
            appText(
                language,
                if (expanded) "Hide $movementName history" else "View $movementName history",
                if (expanded) "Ocultar historial de $movementName" else "Ver historial de $movementName",
                if (expanded) "Amaga l'historial de $movementName" else "Veure historial de $movementName",
                if (expanded) "Nascondi storico $movementName" else "Mostra storico $movementName",
            ),
        )
    }
    if (expanded) {
        StrengthMovementHistory(allResults, movement, movementName, pounds, sessions = history)
    }
}

@Composable
internal fun StrengthMovementHistory(
    results: List<TrainingResult>,
    movement: String,
    movementName: String,
    pounds: Boolean,
    sessions: List<StrengthMovementSession>? = null,
) {
    val language = currentAppLanguage()
    val calculated = remember(results, movement) { StrengthSets.movementSessions(results, movement) }
    val history = sessions ?: calculated
    Column(
        Modifier.fillMaxWidth().padding(top = 4.dp).testTag("strength-movement-history-$movement"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(movementName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (history.isEmpty()) {
            Text(
                appText(
                    language,
                    "No confirmed work-set history yet.",
                    "Aún no hay historial de series de trabajo confirmadas.",
                    "Encara no hi ha historial de sèries de treball confirmades.",
                    "Nessuno storico di serie di lavoro confermate.",
                ),
                modifier = Modifier.testTag("strength-history-empty-$movement"),
            )
            return@Column
        }
        StrengthHistoryChart(history, movement, pounds)
        val records = StrengthSets.repRecords(results, movement)
        if (records.isNotEmpty()) {
            Text(
                records.joinToString(" · ") { "${it.reps} reps: ${weight(it.loadKg, pounds)}" },
                modifier = Modifier.testTag("strength-rep-records"),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        history.asReversed().take(8).forEachIndexed { index, session ->
            if (index > 0) HorizontalDivider()
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val originalIndex = history.indexOf(session)
                val trend = StrengthSets.trend(session, history.getOrNull(originalIndex - 1))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(session.date, style = MaterialTheme.typography.titleMedium)
                    delta(trend.oneRepMaxDeltaKg, pounds)?.let { Text("$it 1RM") }
                }
                SummaryMetricsGrid(strengthMetrics(session, pounds, language))
                PerformedSetsText(session.sets, pounds)
            }
        }
    }
}

@Composable
private fun StrengthHistoryChart(
    sessions: List<StrengthMovementSession>,
    movement: String,
    pounds: Boolean,
) {
    val language = currentAppLanguage()
    val points =
        sessions.mapNotNull { session ->
            (session.oneRepMax.kilograms ?: session.topLoadKg)?.let { it to session.date }
        }
    if (points.isEmpty()) {
        Text(
            appText(
                language,
                "No external-load values to chart yet.",
                "Aún no hay cargas externas para mostrar.",
                "Encara no hi ha càrregues externes per mostrar.",
                "Non ci sono ancora carichi esterni da mostrare.",
            ),
            modifier = Modifier.testTag("strength-history-chart-empty-$movement"),
        )
        return
    }
    val description =
        appText(
            language,
            "Strength progress chart for $movement, ${points.size} sessions",
            "Gráfica de progreso de fuerza para $movement, ${points.size} sesiones",
            "Gràfic de progrés de força per $movement, ${points.size} sessions",
            "Grafico dei progressi di forza per $movement, ${points.size} sessioni",
        )
    val color = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier.fillMaxWidth().height(120.dp).testTag("strength-history-chart-$movement").semantics {
            contentDescription = description
        },
    ) {
        val values = points.map { it.first }
        val minimum = values.minOrNull() ?: 0.0
        val maximum = values.maxOrNull() ?: 1.0
        val span = (maximum - minimum).takeIf { it > 0.000_001 } ?: 1.0
        val offsets =
            values.mapIndexed { index, value ->
                Offset(
                    if (values.size == 1) size.width / 2 else index * size.width / (values.size - 1),
                    size.height - ((value - minimum) / span).toFloat() * (size.height * 0.8f) - size.height * 0.1f,
                )
            }
        offsets.zipWithNext().forEach { (from, to) -> drawLine(color, from, to, strokeWidth = 4f) }
        offsets.forEach { drawCircle(color = color, radius = 6f, center = it) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(points.first().second, style = MaterialTheme.typography.labelSmall)
        Text(weight(points.last().first, pounds), style = MaterialTheme.typography.labelSmall)
    }
}
