package dev.trainingplus.feature.gps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.model.EnergyEstimate
import dev.trainingplus.core.model.EnergyStatus
import java.util.Locale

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

    fun kcal(value: Double) = String.format(if (spanish) Locale.forLanguageTag("es") else Locale.US, "%.0f", value)
    var details by rememberSaveable { mutableStateOf(false) }
    val warning = estimate.missing.isNotEmpty() || estimate.status != EnergyStatus.ESTIMATE
    val disclaimer =
        text(
            "All values are estimates, not accurate measurements. Not a medical assessment or food target.",
            "Todos los valores son estimaciones, no mediciones precisas. No son una evaluación médica ni un objetivo alimentario.",
        )
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text("Estimated energy", "Energía estimada"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { details = true }, modifier = Modifier.testTag("energy-information")) {
                    Icon(
                        if (warning) Icons.Default.Warning else Icons.Default.Info,
                        contentDescription =
                            text(
                                "Energy estimate information and assumptions",
                                "Información y supuestos de la energía estimada",
                            ),
                    )
                }
            }
            when (estimate.status) {
                EnergyStatus.LINKED_ACTIVITY ->
                    Text(
                        text(
                            "See the linked GPS activity estimate; it is not counted again here.",
                            "Consulta la estimación de la actividad GPS vinculada; no se cuenta de nuevo aquí.",
                        ),
                    )
                EnergyStatus.UNAVAILABLE ->
                    Text(
                        text(
                            "Exercise estimate unavailable: record an actual duration and use a supported activity.",
                            "Estimación de ejercicio no disponible: registra una duración real y usa una actividad compatible.",
                        ),
                    )
                EnergyStatus.UNSUPPORTED_AGE ->
                    Text(
                        text(
                            "Adult energy model unsupported for the recorded age. No personalized exercise or resting estimate is shown.",
                            "El modelo energético adulto no admite la edad registrada. " +
                                "No se muestra una estimación personalizada de ejercicio ni reposo.",
                        ),
                    )
                else -> {
                    if (estimate.status == EnergyStatus.REFERENCE) {
                        Text(
                            text(
                                "70 kg reference example — not personalized",
                                "Ejemplo de referencia de 70 kg — no personalizado",
                            ),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    estimate.activeKcal?.let { Text("${text("Active", "Activas")}: ~${kcal(it)} kcal") }
                    estimate.grossKcal?.let {
                        val grossLabel =
                            text(
                                "Gross (includes resting energy during exercise)",
                                "Brutas (incluyen reposo durante el ejercicio)",
                            )
                        Text("$grossLabel: ~${kcal(it)} kcal")
                    }
                }
            }
            estimate.restingKcalPerDay?.let {
                val restingLabel = text("Resting metabolism (separate)", "Metabolismo en reposo (por separado)")
                val dayLabel = text("day", "día")
                Text("$restingLabel: ~${kcal(it)} kcal/$dayLabel")
            }
            if (estimate.missing.any { it in setOf("bodyweight", "metabolic_sex", "age", "age_as_of", "height", "intensity") }) {
                Text(
                    text(
                        "Incomplete local account: complete optional details to improve context. Available estimates are still shown.",
                        "Cuenta local incompleta: completa los datos opcionales para mejorar el contexto. " +
                            "Se muestran las estimaciones disponibles.",
                    ),
                )
            }
            Text(disclaimer, style = MaterialTheme.typography.bodySmall)
            if (completeProfile != null) {
                TextButton(onClick = completeProfile, modifier = Modifier.testTag("energy-complete-profile")) {
                    Text(text("Complete local account", "Completar cuenta local"))
                }
            }
        }
    }
    if (details) {
        AlertDialog(
            onDismissRequest = { details = false },
            title = { Text(text("How this estimate works", "Cómo funciona esta estimación")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(disclaimer)
                    Text(
                        text(
                            "Active = (MET − 1) × kg × hours. Gross = MET × kg × hours. " +
                                "Resting metabolism is separate; never add the daily resting estimate to active calories.",
                            "Activas = (MET − 1) × kg × horas. Brutas = MET × kg × horas. " +
                                "El reposo se muestra aparte; no sumes el reposo diario a las calorías activas.",
                        ),
                    )
                    Text(
                        text(
                            "Adult resting estimate: Mifflin–St Jeor " +
                                "(10 × kg + 6.25 × cm − 5 × age, +5 male / −161 female). " +
                                "Requires all demographics and their recorded age date. Rx prescription is independent.",
                            "Reposo adulto: Mifflin–St Jeor " +
                                "(10 × kg + 6,25 × cm − 5 × edad, +5 masculino / −161 femenino). " +
                                "Requiere todos los datos y la fecha de edad registrada. La prescripción Rx es independiente.",
                        ),
                    )
                    Text(
                        text(
                            "Adult Compendium METs cover ages 19–59; age 18 uses the adult model as an approximation. " +
                                "Unknown age assumes an adult; recorded ages under 18 or over 59 are unsupported. " +
                                "Lifted load, repetitions and RPE are context, not a load × reps calorie formula. " +
                                "No heart-rate, terrain, fitness or efficiency correction.",
                            "Los MET del Compendio adulto cubren edades 19–59; a los 18 se usa como aproximación. " +
                                "Sin edad se supone una persona adulta; menores de 18 o mayores de 59 no se admiten. " +
                                "Carga, repeticiones y RPE son contexto, no una fórmula carga × repeticiones. " +
                                "No se corrige por pulso, terreno, condición física ni eficiencia.",
                        ),
                    )
                    Text("${text("Method", "Método")}: ${estimate.methodVersion}")
                    estimate.inputs.let {
                        Text(
                            "${text("Recorded inputs", "Datos registrados")}: " +
                                "${it.bodyweightKg ?: it.referenceWeightKg} kg; ${it.durationSec ?: "—"} s; MET ${it.met ?: "—"}; " +
                                "${text("source code", "código fuente")} ${it.activityCode ?: "—"}",
                        )
                        it.ageAsOf?.let { date -> Text("${text("Age as of", "Edad a fecha de")}: $date") }
                    }
                    if (estimate.missing.isNotEmpty()) {
                        Text(
                            "${text("Missing", "Falta")}: " +
                                estimate.missing.joinToString { energyTerm(it, spanish) },
                        )
                    }
                    if (estimate.assumptions.isNotEmpty()) {
                        Text(
                            "${text("Assumptions", "Supuestos")}: " +
                                estimate.assumptions.joinToString { energyTerm(it, spanish) },
                        )
                    }
                    estimate.sources.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { details = false }) { Text(text("Close", "Cerrar")) } },
            dismissButton =
                if (completeProfile != null) {
                    (
                        {
                            TextButton(onClick = {
                                details = false
                                completeProfile()
                            }) {
                                Text(text("Complete local account", "Completar cuenta local"))
                            }
                        }
                    )
                } else {
                    null
                },
        )
    }
}

private fun energyTerm(
    key: String,
    spanish: Boolean,
): String {
    val labels =
        mapOf(
            "bodyweight" to ("bodyweight" to "peso corporal"),
            "metabolic_sex" to ("metabolic sex" to "sexo metabólico"),
            "age" to ("age" to "edad"),
            "age_as_of" to ("age reference date" to "fecha de referencia de edad"),
            "height" to ("height" to "altura"),
            "intensity" to ("intensity (general effort assumed)" to "intensidad (esfuerzo general supuesto)"),
            "recorded_duration" to ("actual recorded duration" to "duración real registrada"),
            "supported_activity" to ("supported activity" to "actividad compatible"),
            "resistance_met" to ("general or selected vigorous resistance MET" to "MET de fuerza general o vigoroso seleccionado"),
            "circuit_met" to ("moderate circuit MET" to "MET de circuito moderado"),
            "recorded_score_duration_only" to (
                "performed timed scores only, no prescribed time or timestamps" to
                    "solo tiempos realizados, no tiempo prescrito ni marcas horarias"
            ),
            "recorded_session_duration" to ("user-recorded session duration" to "duración de sesión registrada por el usuario"),
            "lifted_load_not_calorie_formula" to ("lifted load is context only" to "la carga es solo contexto"),
            "general_effort_no_speed_inference" to ("general effort, no speed inference" to "esfuerzo general, sin inferir por velocidad"),
            "moving_duration_only" to ("recorded moving time only" to "solo tiempo en movimiento registrado"),
            "no_historical_profile" to ("no historical profile: 70 kg reference" to "sin perfil histórico: referencia de 70 kg"),
            "linked_gps" to ("linked GPS owns this estimate" to "la estimación pertenece al GPS vinculado"),
        )
    return labels[key]?.let { if (spanish) it.second else it.first } ?: key
}
