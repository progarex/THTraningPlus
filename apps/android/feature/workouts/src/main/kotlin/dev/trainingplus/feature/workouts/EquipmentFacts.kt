package dev.trainingplus.feature.workouts

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import dev.trainingplus.core.domain.MovementEquipment
import dev.trainingplus.core.domain.TrainingEquipment
import dev.trainingplus.core.model.LibraryWorkout

@Composable
internal fun EquipmentFacts(workout: LibraryWorkout) {
    val profile = remember(workout) { MovementEquipment.forWorkout(workout) }
    val language = currentAppLanguage()
    Text(stringResource(R.string.routine_required), style = MaterialTheme.typography.titleSmall)
    if (profile.complete && profile.required.isEmpty()) {
        Text(stringResource(R.string.routine_none))
    } else if (profile.required.isNotEmpty()) {
        Text(profile.required.sortedBy { it.ordinal }.joinToString(" · ") { it.label(language) })
    }
    if (!profile.complete) {
        Text(
            stringResource(R.string.routine_equipment_partial, profile.unresolved.size),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

internal fun TrainingEquipment.label(language: dev.trainingplus.core.model.AppLanguage): String =
    when (this) {
        TrainingEquipment.DUMBBELL -> appText(language, "Dumbbells", "Mancuernas", "Manuelles", "Manubri")
        TrainingEquipment.BARBELL -> appText(language, "Barbell", "Barra y discos", "Barra i discos", "Bilanciere e dischi")
        TrainingEquipment.KETTLEBELL -> appText(language, "Kettlebell", "Pesa rusa", "Pesa russa", "Kettlebell")
        TrainingEquipment.MACHINE ->
            appText(
                language,
                "Exercise-specific machines",
                "Máquinas específicas",
                "Màquines específiques",
                "Macchine specifiche",
            )
        TrainingEquipment.CABLE -> appText(language, "Cable station", "Estación de poleas", "Estació de politges", "Stazione ai cavi")
        TrainingEquipment.BENCH -> appText(language, "Suitable bench", "Banco adecuado", "Banc adequat", "Panca adatta")
        TrainingEquipment.RACK ->
            appText(
                language,
                "Rack / safety supports",
                "Rack / soportes de seguridad",
                "Rack / suports de seguretat",
                "Rack / supporti di sicurezza",
            )
        TrainingEquipment.BOX ->
            appText(
                language,
                "Stable box / platform",
                "Cajón / plataforma estable",
                "Calaix / plataforma estable",
                "Box / piattaforma stabile",
            )
        TrainingEquipment.PULL_UP_BAR ->
            appText(
                language,
                "Suitable pull-up bar",
                "Barra de dominadas adecuada",
                "Barra de dominades adequada",
                "Sbarra per trazioni adatta",
            )
        TrainingEquipment.RINGS -> appText(language, "Gymnastic rings", "Anillas", "Anelles", "Anelli")
        TrainingEquipment.WALL ->
            appText(
                language,
                "Suitable wall / doorway",
                "Pared / marco adecuado",
                "Paret / marc adequat",
                "Parete / porta adatta",
            )
        TrainingEquipment.BAND -> appText(language, "Resistance band", "Banda elástica", "Banda elàstica", "Elastico")
        TrainingEquipment.ROPE ->
            appText(
                language,
                "Suitable rope / anchor",
                "Cuerda / anclaje adecuado",
                "Corda / ancoratge adequat",
                "Corda / ancoraggio adatto",
            )
        TrainingEquipment.JUMP_ROPE -> appText(language, "Jump rope", "Comba", "Corda de saltar", "Corda per saltare")
        TrainingEquipment.MEDICINE_BALL -> appText(language, "Medicine ball", "Balón medicinal", "Pilota medicinal", "Palla medica")
        TrainingEquipment.PLATE -> appText(language, "Weight plate", "Disco de carga", "Disc de càrrega", "Disco")
        TrainingEquipment.GHD -> "GHD"
        TrainingEquipment.BACK_EXTENSION_BENCH ->
            appText(
                language,
                "Back extension bench",
                "Banco de extensiones",
                "Banc d'extensions",
                "Panca per estensioni",
            )
        TrainingEquipment.SLED ->
            appText(
                language,
                "Sled and suitable surface",
                "Trineo y superficie apta",
                "Trineu i superfície apta",
                "Slitta e superficie adatta",
            )
        TrainingEquipment.SANDBAG -> appText(language, "Sandbag", "Saco de arena", "Sac de sorra", "Sacco di sabbia")
        TrainingEquipment.LANDMINE -> appText(language, "Landmine anchor", "Anclaje landmine", "Ancoratge landmine", "Ancoraggio landmine")
        TrainingEquipment.TRAP_BAR -> appText(language, "Trap bar", "Barra hexagonal", "Barra hexagonal", "Bilanciere esagonale")
        TrainingEquipment.AB_WHEEL -> appText(language, "Ab wheel", "Rueda abdominal", "Roda abdominal", "Ruota addominale")
        TrainingEquipment.PARALLETTES -> appText(language, "Parallettes", "Paralelas bajas", "Paral·leles baixes", "Parallele basse")
        TrainingEquipment.PARALLEL_BARS -> appText(language, "Parallel bars", "Barras paralelas", "Barres paral·leles", "Parallele")
        TrainingEquipment.ANCHOR ->
            appText(
                language,
                "Suitable support / anchor",
                "Apoyo / anclaje adecuado",
                "Suport / ancoratge adequat",
                "Supporto / ancoraggio adatto",
            )
        TrainingEquipment.DOWEL ->
            appText(
                language,
                "Dowel / mobility stick",
                "Palo de movilidad",
                "Pal de mobilitat",
                "Bastone per mobilità",
            )
        TrainingEquipment.YOKE -> appText(language, "Yoke", "Yugo", "Jou", "Yoke")
        TrainingEquipment.TIRE ->
            appText(
                language,
                "Training tire",
                "Neumático de entrenamiento",
                "Pneumàtic d'entrenament",
                "Pneumatico da allenamento",
            )
        TrainingEquipment.BICYCLE -> appText(language, "Bicycle", "Bicicleta", "Bicicleta", "Bicicletta")
        TrainingEquipment.STATIONARY_BIKE -> appText(language, "Stationary bike", "Bicicleta estática", "Bicicleta estàtica", "Cyclette")
        TrainingEquipment.ROWER -> appText(language, "Rowing machine", "Máquina de remo", "Màquina de rem", "Vogatore")
        TrainingEquipment.SKI_ERG -> appText(language, "Ski ergometer", "Ergómetro de esquí", "Ergòmetre d'esquí", "Ergometro da sci")
        TrainingEquipment.TREADMILL -> appText(language, "Treadmill", "Cinta de correr", "Cinta de córrer", "Tapis roulant")
        TrainingEquipment.STAIRS -> appText(language, "Safe stairs", "Escaleras seguras", "Escales segures", "Scale sicure")
        TrainingEquipment.POOL ->
            appText(
                language,
                "Suitable supervised water",
                "Agua apta y supervisada",
                "Aigua apta i supervisada",
                "Acqua adatta e sorvegliata",
            )
        TrainingEquipment.KICKBOARD -> appText(language, "Kickboard", "Tabla de natación", "Taula de natació", "Tavoletta da nuoto")
        TrainingEquipment.PULL_BUOY -> appText(language, "Pull buoy", "Pull buoy", "Pull buoy", "Pull buoy")
        TrainingEquipment.ADDED_LOAD ->
            appText(
                language,
                "Added load and secure attachment",
                "Lastre y fijación segura",
                "Llast i fixació segura",
                "Zavorra e fissaggio sicuro",
            )
        TrainingEquipment.TOWEL ->
            appText(
                language,
                "Suitable grip towel",
                "Toalla de agarre adecuada",
                "Tovallola d'adherència adequada",
                "Asciugamano da presa adatto",
            )
        TrainingEquipment.EZ_BAR -> appText(language, "EZ bar", "Barra EZ", "Barra EZ", "Bilanciere EZ")
    }
