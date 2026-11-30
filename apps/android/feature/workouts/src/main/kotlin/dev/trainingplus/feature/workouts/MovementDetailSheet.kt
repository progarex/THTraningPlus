package dev.trainingplus.feature.workouts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.domain.MovementKnowledge
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.CatalogMovement

@Composable
internal fun MovementDetailLink(
    movement: CatalogMovement,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
) {
    var open by remember(movement.key) { mutableStateOf(false) }
    OpenTrainingTextButton(
        onClick = { open = true },
        modifier = modifier.testTag("movement-detail-link-${movement.key}"),
    ) {
        Text(movement.name(currentAppLanguage()), style = style)
    }
    if (open) MovementDetailSheet(movement) { open = false }
}

@Composable
internal fun MovementDetailButton(
    movement: CatalogMovement,
    modifier: Modifier = Modifier,
) {
    var open by remember(movement.key) { mutableStateOf(false) }
    IconButton(
        onClick = { open = true },
        modifier = modifier.testTag("movement-detail-button-${movement.key}"),
    ) {
        Icon(
            Icons.Default.Info,
            contentDescription =
                appText(
                    currentAppLanguage(),
                    "More details",
                    "Más detalles",
                    "Més detalls",
                    "Maggiori dettagli",
                ),
        )
    }
    if (open) MovementDetailSheet(movement) { open = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MovementDetailSheet(
    movement: CatalogMovement,
    close: () -> Unit,
) {
    val language = currentAppLanguage()
    val detail = MovementKnowledge.forMovement(movement)
    val localized = detail.localized.forLanguage(language)
    LocalizedBottomSheet(
        title = movement.name(language),
        onDismissRequest = close,
        tag = "movement-detail-${movement.key}",
    ) {
        Column(
            Modifier.fillMaxWidth().padding(bottom = 24.dp).testTag("movement-detail-sheet-${movement.key}"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                appText(language, "More details", "Más detalles", "Més detalls", "Maggiori dettagli"),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                localized.description,
                style = MaterialTheme.typography.bodyLarge,
            )
            DetailFacts(
                appText(language, "Equipment", "Material", "Material", "Attrezzatura"),
                detail.equipment.map { humanize(it, language) },
            )
            DetailFacts(
                appText(language, "Primary muscles", "Músculos principales", "Músculs principals", "Muscoli principali"),
                detail.muscles.primary.map { muscleLabel(it, language) },
            )
            if (detail.muscles.secondary.isNotEmpty()) {
                DetailFacts(
                    appText(language, "Supporting muscles", "Músculos de apoyo", "Músculs de suport", "Muscoli di supporto"),
                    detail.muscles.secondary.map { muscleLabel(it, language) },
                )
            }
            DetailSection(
                appText(language, "Setup", "Preparación", "Preparació", "Preparazione"),
                listOf(localized.setup),
            )
            DetailSection(
                appText(language, "Steps", "Pasos", "Passos", "Passaggi"),
                localized.steps,
                numbered = true,
            )
            DetailSection(
                appText(language, "Technique cues", "Claves técnicas", "Claus tècniques", "Indicazioni tecniche"),
                localized.cues,
            )
            DetailSection(
                appText(language, "Common mistakes", "Errores frecuentes", "Errors freqüents", "Errori comuni"),
                localized.mistakes,
            )
            DetailSection(
                appText(language, "Breathing", "Respiración", "Respiració", "Respirazione"),
                listOf(localized.breathing),
            )
            DetailSection(
                appText(language, "Prerequisites", "Prerrequisitos", "Prerrequisits", "Prerequisiti"),
                localized.prerequisites,
            )
            DetailFacts(
                appText(language, "Also known as", "También conocido como", "També conegut com", "Conosciuto anche come"),
                localized.aliases,
            )
            Text(
                appText(
                    language,
                    "Original technique guidance is stored in the app and does not require a network connection.",
                    "La guía técnica original se guarda en la app y no necesita conexión.",
                    "La guia tècnica original es desa a l'app i no necessita connexió.",
                    "La guida tecnica originale è salvata nell'app e non richiede una connessione.",
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailFacts(
    title: String,
    values: List<String>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            values.distinct().forEach { AssistChip(onClick = {}, enabled = false, label = { Text(it) }) }
        }
    }
}

@Composable
private fun DetailSection(
    title: String,
    lines: List<String>,
    numbered: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        lines.forEachIndexed { index, line ->
            Text(if (numbered) "${index + 1}. $line" else "• $line")
        }
    }
}

private fun muscleLabel(
    id: String,
    language: AppLanguage,
): String =
    when (id) {
        "CHEST" -> appText(language, "Chest", "Pecho", "Pit", "Petto")
        "UPPER_BACK" -> appText(language, "Upper back", "Espalda alta", "Esquena alta", "Dorso alto")
        "LATS" -> appText(language, "Lats", "Dorsales", "Dorsals", "Gran dorsale")
        "SHOULDERS" -> appText(language, "Shoulders", "Hombros", "Espatlles", "Spalle")
        "BICEPS" -> appText(language, "Biceps", "Bíceps", "Bíceps", "Bicipiti")
        "TRICEPS" -> appText(language, "Triceps", "Tríceps", "Tríceps", "Tricipiti")
        "FOREARMS" -> appText(language, "Forearms / grip", "Antebrazos / agarre", "Avantbraços / agafada", "Avambracci / presa")
        "CORE" -> appText(language, "Core", "Zona abdominal", "Zona abdominal", "Core")
        "OBLIQUES" -> appText(language, "Obliques", "Oblicuos", "Oblics", "Obliqui")
        "LOWER_BACK" -> appText(language, "Lower back", "Zona lumbar", "Zona lumbar", "Zona lombare")
        "GLUTES" -> appText(language, "Glutes", "Glúteos", "Glutis", "Glutei")
        "QUADRICEPS" -> appText(language, "Quadriceps", "Cuádriceps", "Quàdriceps", "Quadricipiti")
        "HAMSTRINGS" -> appText(language, "Hamstrings", "Isquiotibiales", "Isquiotibials", "Posteriori della coscia")
        "ADDUCTORS" -> appText(language, "Adductors", "Aductores", "Adductors", "Adduttori")
        "CALVES" -> appText(language, "Calves", "Pantorrillas", "Bessons", "Polpacci")
        "HIP_FLEXORS" -> appText(language, "Hip flexors", "Flexores de cadera", "Flexors del maluc", "Flessori dell'anca")
        "NONE" -> appText(language, "No target muscle", "Sin músculo objetivo", "Sense múscul objectiu", "Nessun muscolo bersaglio")
        else -> humanize(id, language)
    }

private fun humanize(
    value: String,
    language: AppLanguage,
): String =
    when (value) {
        "NONE" -> appText(language, "None", "Ninguno", "Cap", "Nessuna")
        "BODYWEIGHT" -> appText(language, "Bodyweight", "Peso corporal", "Pes corporal", "Peso corporeo")
        "RUNNING_SPACE" -> appText(language, "Clear running space", "Espacio para correr", "Espai per córrer", "Spazio per correre")
        "DUMBBELL" -> appText(language, "Dumbbell", "Mancuerna", "Manuella", "Manubrio")
        "BARBELL" -> appText(language, "Barbell", "Barra", "Barra", "Bilanciere")
        "KETTLEBELL" -> appText(language, "Kettlebell", "Pesa rusa", "Pesa russa", "Kettlebell")
        "MACHINE" -> appText(language, "Machine", "Máquina", "Màquina", "Macchina")
        "CABLE" -> appText(language, "Cable station", "Polea", "Politja", "Cavo")
        "BENCH" -> appText(language, "Bench", "Banco", "Banc", "Panca")
        "RACK" -> appText(language, "Rack", "Soporte", "Suport", "Rack")
        "BOX" -> appText(language, "Box", "Cajón", "Caixó", "Box")
        "PULL_UP_BAR" -> appText(language, "Pull-up bar", "Barra de dominadas", "Barra de dominades", "Sbarra")
        "RINGS" -> appText(language, "Gymnastic rings", "Anillas", "Anelles", "Anelli")
        "WALL" -> appText(language, "Wall", "Pared", "Paret", "Muro")
        "BAND" -> appText(language, "Resistance band", "Banda elástica", "Banda elàstica", "Elastico")
        "ROPE" -> appText(language, "Rope", "Cuerda", "Corda", "Corda")
        "JUMP_ROPE" -> appText(language, "Jump rope", "Cuerda de saltar", "Corda de saltar", "Corda per saltare")
        "MEDICINE_BALL" -> appText(language, "Medicine ball", "Balón medicinal", "Pilota medicinal", "Palla medica")
        "PLATE" -> appText(language, "Weight plate", "Disco", "Disc", "Disco")
        "GHD" -> appText(language, "GHD", "Banco GHD", "Banc GHD", "GHD")
        "BACK_EXTENSION_BENCH" -> appText(language, "Back extension bench", "Banco lumbar", "Banc lumbar", "Panca per lombari")
        "SLED" -> appText(language, "Sled", "Trineo", "Trineu", "Slitta")
        "SANDBAG" -> appText(language, "Sandbag", "Saco de arena", "Sac de sorra", "Sacco di sabbia")
        "LANDMINE" -> appText(language, "Landmine attachment", "Anclaje de barra", "Ancoratge de barra", "Landmine")
        "TRAP_BAR" -> appText(language, "Trap bar", "Barra hexagonal", "Barra hexagonal", "Trap bar")
        "AB_WHEEL" -> appText(language, "Ab wheel", "Rueda abdominal", "Roda abdominal", "Rotella addominale")
        "PARALLETTES" -> appText(language, "Parallettes", "Paralelas bajas", "Paral·leles baixes", "Parallelette")
        "PARALLEL_BARS" -> appText(language, "Parallel bars", "Barras paralelas", "Barres paral·leles", "Parallele")
        "ANCHOR" -> appText(language, "Fixed anchor", "Anclaje fijo", "Ancoratge fix", "Ancoraggio fisso")
        "DOWEL" -> appText(language, "Dowel", "Bastón", "Bastó", "Bastone")
        "YOKE" -> appText(language, "Yoke", "Yugo", "Jou", "Yoke")
        "TIRE" -> appText(language, "Tire", "Neumático", "Pneumàtic", "Pneumatico")
        "BICYCLE" -> appText(language, "Bicycle", "Bicicleta", "Bicicleta", "Bicicletta")
        "STATIONARY_BIKE" -> appText(language, "Stationary bike", "Bicicleta estática", "Bicicleta estàtica", "Cyclette")
        "ROWER" -> appText(language, "Rowing machine", "Máquina de remo", "Màquina de rem", "Vogatore")
        "SKI_ERG" -> appText(language, "Ski ergometer", "Ergómetro de esquí", "Ergòmetre d'esquí", "SkiErg")
        "TREADMILL" -> appText(language, "Treadmill", "Cinta de correr", "Cinta de córrer", "Tapis roulant")
        "STAIRS" -> appText(language, "Stairs", "Escaleras", "Escales", "Scale")
        "POOL" -> appText(language, "Pool", "Piscina", "Piscina", "Piscina")
        "KICKBOARD" -> appText(language, "Kickboard", "Tabla de patada", "Taula de patada", "Tavoletta")
        "PULL_BUOY" -> appText(language, "Pull buoy", "Flotador entre piernas", "Flotador entre cames", "Pull buoy")
        "ADDED_LOAD" -> appText(language, "Added load", "Carga adicional", "Càrrega addicional", "Carico aggiunto")
        "TOWEL" -> appText(language, "Towel", "Toalla", "Tovallola", "Asciugamano")
        "EZ_BAR" -> appText(language, "EZ bar", "Barra EZ", "Barra EZ", "Bilanciere EZ")
        else -> value.lowercase().replace('_', ' ').replaceFirstChar { it.uppercaseChar() }
    }
