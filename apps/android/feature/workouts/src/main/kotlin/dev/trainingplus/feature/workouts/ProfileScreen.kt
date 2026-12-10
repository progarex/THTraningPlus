package dev.trainingplus.feature.workouts

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingColors
import dev.trainingplus.core.designsystem.OpenTrainingHeader
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.core.model.LocalProfile
import dev.trainingplus.core.model.MetabolicSex
import dev.trainingplus.core.model.RxSex
import dev.trainingplus.core.model.TrainingIntensity
import dev.trainingplus.core.designsystem.R as BrandR

internal fun wording(
    spanish: Boolean,
    english: String,
    translated: String,
): String = if (spanish) translated else english

internal fun editableNumber(value: Double): String =
    if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e15) value.toLong().toString() else value.toString()

@Composable
internal fun WelcomeScreen(
    error: String?,
    spanish: Boolean,
    retry: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        OpenTrainingHeader(wording(spanish, "On device", "En el dispositivo"), BrandR.drawable.ic_on_device)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BrandWelcomeArt()
            Text(
                wording(spanish, "Welcome to OpenTraining+", "Bienvenido a OpenTraining+"),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(wording(spanish, "Your training. Your progress.", "Tu entrenamiento. Tu progreso."))
            if (error == null) {
                CircularProgressIndicator()
                Text(wording(spanish, "Opening your local training space...", "Abriendo tu espacio local..."))
            } else {
                Text(error, color = MaterialTheme.colorScheme.error)
                OpenTrainingOutlinedButton(onClick = retry) { Text(wording(spanish, "Retry", "Reintentar")) }
            }
        }
    }
}

@Composable
private fun BrandWelcomeArt() {
    Surface(color = OpenTrainingColors.Ink, shape = MaterialTheme.shapes.extraLarge) {
        Image(
            painterResource(BrandR.drawable.ic_splash_mark),
            contentDescription = null,
            modifier = Modifier.size(144.dp),
        )
    }
}

@Composable
internal fun ProfileScreen(
    profile: LocalProfile?,
    spanish: Boolean,
    pounds: Boolean,
    saving: Boolean,
    storageError: String?,
    save: (LocalProfile) -> Unit,
    back: (() -> Unit)? = null,
    dataActions: @Composable () -> Unit = {},
) {
    var name by rememberSaveable(profile) { mutableStateOf(profile?.name ?: "") }
    var female by rememberSaveable(profile) { mutableStateOf(profile?.rxSex == RxSex.FEMALE) }
    var weight by rememberSaveable(profile) {
        mutableStateOf(profile?.bodyweightKg?.let { editableNumber(if (pounds) it / ScoreRules.POUNDS_TO_KG else it) } ?: "")
    }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var metabolicSex by rememberSaveable(profile) { mutableStateOf(profile?.metabolicSex?.name) }
    var birthDate by rememberSaveable(profile) { mutableStateOf(profile?.birthDate) }
    var legacyAge by rememberSaveable(profile) { mutableStateOf(if (profile?.birthDate == null) profile?.ageYears else null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var height by rememberSaveable(profile) { mutableStateOf(profile?.heightCm?.let(::editableNumber) ?: "") }
    var intensity by rememberSaveable(profile) { mutableStateOf(profile?.trainingIntensity?.name) }
    var energyHelp by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().imePadding()) {
        OpenTrainingHeader(wording(spanish, "On device", "En el dispositivo"), BrandR.drawable.ic_on_device)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (back != null) {
                OpenTrainingOutlinedButton(onClick = back, enabled = !saving) { Text(wording(spanish, "Back", "Volver")) }
            } else {
                BrandWelcomeArt()
            }
            Text(
                wording(
                    spanish,
                    if (profile == null) "Create your local account" else "Local account",
                    if (profile == null) "Crea tu cuenta local" else "Cuenta local",
                ),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                wording(
                    spanish,
                    "No email, password or internet needed. Your profile and results stay on this device. This is not a cloud account.",
                    "Sin correo, contrase\u00f1a ni internet. Tu perfil y resultados se guardan en este dispositivo. " +
                        "No es una cuenta en la nube.",
                ),
            )
            if (profile != null) dataActions()
            OutlinedTextField(
                value = name,
                colors = trainingFieldColors(),
                onValueChange = {
                    name = it.take(80)
                    error = null
                },
                label = { Text(wording(spanish, "Your name", "Tu nombre")) },
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().testTag("profile-name"),
            )
            Text(wording(spanish, "Default Rx prescription", "Prescripci\u00f3n Rx predeterminada"))
            FilterChip(selected = !female, onClick = {
                female = false
            }, enabled = !saving, label = { Text(wording(spanish, "Male Rx", "Rx masculino")) })
            FilterChip(selected = female, onClick = {
                female = true
            }, enabled = !saving, label = { Text(wording(spanish, "Female Rx", "Rx femenino")) })
            OutlinedTextField(
                value = weight,
                colors = trainingFieldColors(),
                onValueChange = {
                    weight = it.take(12)
                    error = null
                },
                label = {
                    Text(
                        "${wording(spanish, "Bodyweight (optional)", "Peso corporal (opcional)")} (${if (pounds) "lb" else "kg"})",
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(wording(spanish, "Optional metabolic profile", "Perfil metabólico opcional"), style = MaterialTheme.typography.titleLarge)
            Text(
                wording(
                    spanish,
                    "Used only for approximate energy estimates, stored on this device. All fields may stay blank. " +
                        "Metabolic sex is independent of Rx. Estimates are not accurate measurements.",
                    "Solo para estimaciones aproximadas de energía, guardadas en este dispositivo. " +
                        "Todos los campos pueden quedar vacíos. " +
                        "El sexo metabólico es independiente de Rx. No son mediciones precisas.",
                ),
            )
            TextButton(onClick = { energyHelp = true }, modifier = Modifier.testTag("profile-energy-information")) {
                Text(wording(spanish, "About calorie estimates", "Sobre las calor\u00edas estimadas"))
            }
            Text(wording(spanish, "Sex used by the resting equation", "Sexo usado en la fórmula de reposo"))
            listOf(null, MetabolicSex.MALE.name, MetabolicSex.FEMALE.name).forEach { option ->
                FilterChip(
                    selected = metabolicSex == option,
                    onClick = { metabolicSex = option },
                    enabled = !saving,
                    modifier = Modifier.testTag("profile-metabolic-sex-${option ?: "unspecified"}"),
                    label = {
                        Text(
                            when (option) {
                                MetabolicSex.MALE.name -> wording(spanish, "Male (metabolic equation)", "Masculino (fórmula metabólica)")
                                MetabolicSex.FEMALE.name -> wording(spanish, "Female (metabolic equation)", "Femenino (fórmula metabólica)")
                                else -> wording(spanish, "Not specified", "Sin especificar")
                            },
                        )
                    },
                )
            }
            BirthdateField(
                birthDate,
                legacyAge,
                spanish,
                enabled = !saving,
                open = { picking = true },
                clear = {
                    birthDate = null
                    legacyAge = null
                },
            )
            if (picking) {
                BirthdatePicker(birthDate, spanish, dismiss = { picking = false }) {
                    birthDate = it
                    legacyAge = null
                    picking = false
                    error = null
                }
            }
            OutlinedTextField(
                height,
                {
                    height = it.take(8)
                    error = null
                },
                label = { Text(wording(spanish, "Height in cm (optional)", "Altura en cm (opcional)")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                colors = trainingFieldColors(),
                singleLine = true,
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().testTag("profile-height"),
            )
            Text(wording(spanish, "Usual resistance-training intensity (optional)", "Intensidad habitual de fuerza (opcional)"))
            listOf(null, TrainingIntensity.GENERAL.name, TrainingIntensity.VIGOROUS.name).forEach { option ->
                FilterChip(
                    selected = intensity == option,
                    onClick = { intensity = option },
                    enabled = !saving,
                    label = {
                        Text(
                            when (option) {
                                TrainingIntensity.GENERAL.name -> wording(spanish, "General resistance", "Fuerza general")
                                TrainingIntensity.VIGOROUS.name -> wording(spanish, "Vigorous resistance", "Fuerza vigorosa")
                                else -> wording(spanish, "Not specified (general assumption)", "Sin especificar (supuesto general)")
                            },
                        )
                    },
                )
            }
            (error ?: storageError)?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    try {
                        val kg =
                            if (weight.isBlank()) {
                                null
                            } else {
                                requireNotNull(weight.replace(',', '.').toDoubleOrNull()) { "Enter a valid bodyweight." } *
                                    if (pounds) ScoreRules.POUNDS_TO_KG else 1.0
                            }
                        val today = java.time.LocalDate.now()
                        val years = birthDate?.let { ageOn(it, today) } ?: legacyAge
                        val cm =
                            if (height.isBlank()) {
                                null
                            } else {
                                requireNotNull(height.replace(',', '.').toDoubleOrNull()) {
                                    "Enter a valid height in cm."
                                }
                            }
                        save(
                            LocalProfile(
                                name.trim(),
                                if (female) RxSex.FEMALE else RxSex.MALE,
                                kg,
                                metabolicSex?.let(MetabolicSex::valueOf),
                                years,
                                when {
                                    birthDate != null -> today.toString()
                                    years != null -> profile?.ageAsOf ?: today.toString()
                                    else -> null
                                },
                                cm,
                                intensity?.let(TrainingIntensity::valueOf),
                                birthDate,
                            ),
                        )
                    } catch (invalid: IllegalArgumentException) {
                        error = invalid.message
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().testTag("profile-save"),
            ) {
                Text(
                    wording(
                        spanish,
                        if (saving) "Saving..." else "Save local account",
                        if (saving) "Guardando..." else "Guardar cuenta local",
                    ),
                )
            }
        }
    }
    if (energyHelp) {
        ProfileEnergyExplanation(spanish) { energyHelp = false }
    }
}

@Composable
private fun ProfileEnergyExplanation(
    spanish: Boolean,
    close: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text(wording(spanish, "About calorie estimates", "Sobre las calor\u00edas estimadas")) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag("profile-energy-explanation"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    wording(
                        spanish,
                        "The amount shown is approximate active energy, not a measurement, medical assessment or food target. " +
                            "It excludes resting energy during exercise. Do not add daily resting metabolism to an activity's calories.",
                        "El valor es energ\u00eda activa aproximada, no una medici\u00f3n, " +
                            "evaluaci\u00f3n m\u00e9dica ni objetivo alimentario. " +
                            "Excluye el reposo durante el ejercicio. No sumes el metabolismo diario a las calor\u00edas de una actividad.",
                    ),
                )
                Text(
                    wording(
                        spanish,
                        "Running with a recorded distance uses average level-ground active cost: " +
                            "1 kcal \u00d7 bodyweight (kg) \u00d7 distance (km). Average speed sets the implied effort per hour, " +
                            "but running the same distance does not earn more calories just by taking longer. " +
                            "Terrain, wind, gait and individual efficiency are not measured, including on trails. " +
                            "Missing weight uses the disclosed 70 kg reference. Saved estimates retain their original method.",
                        "La carrera con distancia registrada usa un coste activo medio en llano: " +
                            "1 kcal \u00d7 peso (kg) \u00d7 distancia (km). La velocidad media determina el esfuerzo por hora, " +
                            "pero tardar m\u00e1s en la misma distancia no aumenta las calor\u00edas. " +
                            "No se miden terreno, viento, t\u00e9cnica ni eficiencia, tampoco en monta\u00f1a. " +
                            "Sin peso se usa la referencia indicada de 70 kg. Se conserva el m\u00e9todo de las estimaciones guardadas.",
                    ),
                )
                Text(
                    wording(
                        spanish,
                        "Active kcal = (MET \u2212 1) \u00d7 bodyweight in kg \u00d7 performed hours. Adult Compendium METs are " +
                            "general values. Missing weight uses a disclosed 70 kg reference, not a personalized value. " +
                            "Missing demographics still allow estimates; missing actual duration or unsupported activities do not. " +
                            "Linked GPS calories are not counted again in workout results.",
                        "kcal activas = (MET \u2212 1) \u00d7 peso en kg \u00d7 horas realizadas. Los MET del Compendio adulto son " +
                            "generales. Sin peso se usa una referencia de 70 kg, no un valor personal. Los datos incompletos " +
                            "permiten estimar; sin duraci\u00f3n real o actividad compatible no. " +
                            "Las calor\u00edas GPS vinculadas no se repiten.",
                    ),
                )
                Text(
                    wording(
                        spanish,
                        "Optional sex, age, its reference date and height support a separate adult resting estimate " +
                            "(Mifflin\u2013St Jeor: 10 \u00d7 kg + 6.25 \u00d7 cm \u2212 5 \u00d7 age, +5 male / \u2212161 female). " +
                            "They do not make exercise METs precise. Rx prescription is independent of metabolic sex.",
                        "Sexo, edad, su fecha y altura opcionales permiten estimar el reposo adulto por separado " +
                            "(Mifflin\u2013St Jeor: 10 \u00d7 kg + 6,25 \u00d7 cm \u2212 5 \u00d7 edad, " +
                            "+5 masculino / \u2212161 femenino). " +
                            "No hacen precisos los MET del ejercicio. " +
                            "La prescripci\u00f3n Rx es independiente del sexo metab\u00f3lico.",
                    ),
                )
                Text(
                    wording(
                        spanish,
                        "METs cover ages 19\u201359; age 18 is approximate. Unknown age assumes an adult; recorded ages below " +
                            "18 or above 59 are unsupported. Lifted load, repetitions and RPE are context, not a load \u00d7 reps " +
                            "calorie formula. Heart rate, terrain, fitness and efficiency are not calibrated. Saved results keep " +
                            "their original profile and assumptions; editing your account does not rewrite them. " +
                            "All inputs are optional and local.",
                        "Los MET cubren edades 19\u201359; a los 18 son aproximados. Sin edad se supone adulto; menores de 18 " +
                            "o mayores de 59 no se admiten. Carga, repeticiones y RPE son contexto, no una f\u00f3rmula carga " +
                            "\u00d7 repeticiones. No se calibra pulso, terreno, forma ni eficiencia. Los resultados conservan " +
                            "su perfil y supuestos originales; editar la cuenta no los cambia. Todos los datos son opcionales y locales.",
                    ),
                )
                Text(
                    "pacompendium.com \u00b7 Margaria et al. (1963) \u00b7 Mifflin\u2013St Jeor (1990)",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = close, modifier = Modifier.testTag("profile-energy-close")) {
                Text(wording(spanish, "Close", "Cerrar"))
            }
        },
    )
}
