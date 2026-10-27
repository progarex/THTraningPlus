package dev.trainingplus.feature.gps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.SummaryCell
import dev.trainingplus.core.model.EnergyEstimate
import dev.trainingplus.core.model.EnergyStatus
import java.util.Locale
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

@Composable
fun EnergyEstimateCard(
    estimate: EnergyEstimate,
    spanish: Boolean,
    modifier: Modifier = Modifier,
    completeProfile: (() -> Unit)? = null,
) {
    fun text(
        en: String,
        es: String,
    ) = if (spanish) es else en

    Card(modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(text("Calories", "Calor\u00edas"), style = MaterialTheme.typography.labelLarge)
                Text(energyAmount(estimate, spanish), Modifier.testTag("energy-amount"), style = MaterialTheme.typography.titleMedium)
            }
            EnergyInfoButton(estimate, spanish, completeProfile)
        }
    }
}

/** Calories as a cell of the shared summary grid, so it aligns with the other metrics. */
fun energyCell(
    estimate: EnergyEstimate,
    spanish: Boolean,
    completeProfile: (() -> Unit)? = null,
): SummaryCell =
    SummaryCell(
        label = if (spanish) "Calor\u00edas" else "Calories",
        value = energyAmount(estimate, spanish),
        valueTag = "energy-amount",
        trailing = { EnergyInfoButton(estimate, spanish, completeProfile) },
    )

private fun energyAmount(
    estimate: EnergyEstimate,
    spanish: Boolean,
): String {
    val available =
        estimate.status in setOf(EnergyStatus.ESTIMATE, EnergyStatus.REFERENCE) &&
            estimate.activeKcal?.let { it.isFinite() && it >= 0 } == true
    return if (available) {
        String.format(if (spanish) Locale.forLanguageTag("es") else Locale.US, "%.0f kcal", estimate.activeKcal)
    } else {
        "\u2014 kcal"
    }
}

@Composable
private fun EnergyInfoButton(
    estimate: EnergyEstimate,
    spanish: Boolean,
    completeProfile: (() -> Unit)?,
) {
    fun text(
        en: String,
        es: String,
    ) = if (spanish) es else en

    var details by rememberSaveable { mutableStateOf(false) }
    val warning = estimate.missing.isNotEmpty() || estimate.status != EnergyStatus.ESTIMATE
    IconButton(onClick = { details = true }, modifier = Modifier.testTag("energy-information")) {
        Icon(
            if (warning) Icons.Default.Warning else Icons.Default.Info,
            contentDescription = text("Calorie estimate information", "Informaci\u00f3n de calor\u00edas estimadas"),
        )
    }
    if (details) {
        val explanation =
            when (estimate.status) {
                EnergyStatus.LINKED_ACTIVITY ->
                    text(
                        "See calories in the linked GPS activity; they are not counted twice.",
                        "Consulta las calor\u00edas de la actividad GPS vinculada; no se cuentan dos veces.",
                    )
                EnergyStatus.UNAVAILABLE ->
                    text(
                        "An estimate needs a recorded duration and supported activity.",
                        "La estimaci\u00f3n necesita una duraci\u00f3n registrada y una actividad compatible.",
                    )
                EnergyStatus.UNSUPPORTED_AGE ->
                    text(
                        "The adult calorie model does not support the recorded age.",
                        "El modelo de calor\u00edas adulto no admite la edad registrada.",
                    )
                EnergyStatus.REFERENCE ->
                    text(
                        "Approximate active calories, not a measurement. Uses a 70 kg reference; complete your local account.",
                        "Calor\u00edas activas aproximadas, no una medici\u00f3n. Usa una referencia de 70 kg; completa tu cuenta local.",
                    )
                EnergyStatus.ESTIMATE ->
                    if (estimate.missing.isNotEmpty()) {
                        text(
                            "Approximate active calories, not a measurement. Some details are missing; complete your local account.",
                            "Calor\u00edas activas aproximadas, no una medici\u00f3n. Faltan datos; completa tu cuenta local.",
                        )
                    } else {
                        text(
                            "Approximate active calories, not a measurement. Method and limitations are in Local account.",
                            "Calor\u00edas activas aproximadas, no una medici\u00f3n. M\u00e9todo y l\u00edmites en Cuenta local.",
                        )
                    }
            }
        AlertDialog(
            onDismissRequest = { details = false },
            title = { Text(text("Calorie estimate", "Calor\u00edas estimadas")) },
            text = { Text(explanation, Modifier.testTag("energy-short-explanation")) },
            confirmButton = { TextButton(onClick = { details = false }) { Text(text("Close", "Cerrar")) } },
            dismissButton =
                completeProfile?.let { openProfile ->
                    {
                        TextButton(
                            onClick = {
                                details = false
                                openProfile()
                            },
                            modifier = Modifier.testTag("energy-complete-profile"),
                        ) {
                            Text(text("Local account", "Cuenta local"))
                        }
                    }
                },
        )
    }
}
