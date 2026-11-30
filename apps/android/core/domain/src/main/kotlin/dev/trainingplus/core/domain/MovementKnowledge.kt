package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LocalizedMovementDetail
import dev.trainingplus.core.model.MovementContentProvenance
import dev.trainingplus.core.model.MovementDetail
import dev.trainingplus.core.model.MovementDetailLocalizations
import dev.trainingplus.core.model.MovementMusclesDetail
import dev.trainingplus.core.model.MovementReviewStatus
import java.util.concurrent.ConcurrentHashMap

data class MovementKnowledgeAudit(
    val movementCount: Int,
    val uniqueKeyCount: Int,
    val completeCount: Int,
    val invalid: Map<String, List<String>>,
) {
    val complete: Boolean get() = invalid.isEmpty() && movementCount == uniqueKeyCount
}

private data class Four(
    val en: String,
    val es: String,
    val ca: String,
    val it: String,
) {
    fun value(language: AppLanguage): String =
        when (language) {
            AppLanguage.ENGLISH -> en
            AppLanguage.SPANISH -> es
            AppLanguage.CATALAN -> ca
            AppLanguage.ITALIAN -> it
        }
}

private data class DetailTemplate(
    val description: Four,
    val setup: Four,
    val steps: List<Four>,
    val cues: List<Four>,
    val mistakes: List<Four>,
    val breathing: Four,
    val prerequisites: List<Four>,
)

private fun four(
    en: String,
    es: String,
    ca: String,
    it: String,
): Four = Four(en, es, ca, it)

/**
 * Original, deterministic movement education for the stable local catalogue.
 *
 * The prose is generated on-device from reviewed movement mechanics. It does not
 * fetch exercise media and does not copy instructions from a third-party database.
 */
object MovementKnowledge {
    const val CONTENT_VERSION = 1
    const val SOURCE = "Training+ original offline movement knowledge"

    private val generated = ConcurrentHashMap<String, MovementDetail>()
    private val expansionPatterns by lazy { ExpansionMovements.all.associate { it.movement.key to it.pattern } }

    fun forMovement(movement: CatalogMovement): MovementDetail =
        movement.detail?.also { require(it.problems().isEmpty()) { "${movement.key}: ${it.problems()}" } }
            ?: generated.computeIfAbsent(movement.key) { generate(movement) }

    fun withLocalDetail(movement: CatalogMovement): CatalogMovement =
        if (movement.detail == null) movement.copy(detail = forMovement(movement)) else movement

    fun audit(movements: List<CatalogMovement>): MovementKnowledgeAudit {
        val invalid = mutableMapOf<String, List<String>>()
        movements.forEach { movement ->
            val problems =
                try {
                    val detail = forMovement(movement)
                    detail.problems() +
                        listOfNotNull(
                            "reviewStatus".takeIf { detail.reviewStatus != MovementReviewStatus.REVIEWED },
                            "contentVersion".takeIf { detail.contentVersion != CONTENT_VERSION },
                        )
                } catch (error: IllegalArgumentException) {
                    listOf(error.message ?: "Invalid detail")
                }
            if (problems.isNotEmpty()) invalid[movement.key] = problems
        }
        return MovementKnowledgeAudit(
            movementCount = movements.size,
            uniqueKeyCount = movements.map { it.key }.distinct().size,
            completeCount = movements.size - invalid.size,
            invalid = invalid,
        )
    }

    fun validate(movements: List<CatalogMovement>): MovementKnowledgeAudit =
        audit(movements).also {
            require(it.movementCount == it.uniqueKeyCount) { "Duplicate movement IDs in knowledge catalogue." }
            require(it.complete) { "Incomplete movement knowledge: ${it.invalid}" }
        }

    private fun generate(movement: CatalogMovement): MovementDetail {
        val pattern = patternFor(movement)
        val equipment = equipmentFor(movement, pattern)
        val muscles = musclesFor(movement, pattern)
        return MovementDetail(
            contentVersion = CONTENT_VERSION,
            reviewStatus = MovementReviewStatus.REVIEWED,
            provenance =
                MovementContentProvenance(
                    source = SOURCE,
                    method = "Deterministic local editorial templates from stable movement ID, mechanics, muscles and equipment.",
                    original = true,
                    copiedText = false,
                    copiedMedia = false,
                    notes = "General technique education, not medical advice. No network access or exercise media is required.",
                ),
            muscles =
                MovementMusclesDetail(
                    muscles.first.map { it.name }.ifEmpty { listOf("NONE") },
                    muscles.second.map { it.name },
                ),
            equipment = equipment,
            localized =
                MovementDetailLocalizations(
                    en = localized(movement, pattern, equipment, AppLanguage.ENGLISH),
                    es = localized(movement, pattern, equipment, AppLanguage.SPANISH),
                    ca = localized(movement, pattern, equipment, AppLanguage.CATALAN),
                    it = localized(movement, pattern, equipment, AppLanguage.ITALIAN),
                ),
        ).also { require(it.problems().isEmpty()) { "${movement.key}: ${it.problems()}" } }
    }

    private fun localized(
        movement: CatalogMovement,
        pattern: MovementPattern,
        equipment: List<String>,
        language: AppLanguage,
    ): LocalizedMovementDetail {
        val template = templateFor(movement.key, pattern)
        val name = movement.name(language)

        fun Four.text(): String = value(language).replace("{name}", name)
        return LocalizedMovementDetail(
            description = template.description.text(),
            setup = "${template.setup.text()} ${equipmentNote(equipment, language)}",
            steps = template.steps.map { it.text() },
            cues = template.cues.map { it.text() } + variantCues(movement.key, language),
            mistakes = template.mistakes.map { it.text() },
            breathing = template.breathing.text(),
            prerequisites = template.prerequisites.map { it.text() },
            aliases = aliases(movement, language),
        )
    }

    private fun aliases(
        movement: CatalogMovement,
        language: AppLanguage,
    ): List<String> =
        buildList {
            add(movement.name(language))
            add(movement.key.replace('_', ' ').replace('-', ' '))
            movement.key
                .split('_', '-')
                .filter { it.length > 1 }
                .flatMap { abbreviationAliases[it].orEmpty() }
                .forEach(::add)
            if (movement.key == "hspu") add("handstand push-up")
            if (movement.key == "ghd_sit_up") add("GHD sit up")
            if (movement.key == "t2b") add("toes to bar")
            if (movement.key == "kte") add("knees to elbows")
        }.map(String::trim).filter(String::isNotBlank).distinct()

    private val abbreviationAliases =
        mapOf(
            "db" to listOf("db", "dumbbell"),
            "kb" to listOf("kb", "kettlebell"),
            "bb" to listOf("bb", "barbell"),
            "hspu" to listOf("hspu", "handstand push up"),
            "ghd" to listOf("ghd", "glute ham developer"),
            "t2b" to listOf("t2b", "toes to bar"),
            "kte" to listOf("kte", "knees to elbows"),
            "rdl" to listOf("rdl", "Romanian deadlift"),
            "sdhp" to listOf("sdhp", "sumo deadlift high pull"),
            "c2b" to listOf("c2b", "chest to bar"),
        )

    private fun patternFor(movement: CatalogMovement): MovementPattern =
        expansionPatterns[movement.key] ?: seedPattern(movement.key) ?: inferPattern(movement)

    @Suppress("CyclomaticComplexMethod")
    private fun seedPattern(key: String): MovementPattern? =
        when (key) {
            "pull_up", "strict_pull_up", "c2b_pull_up", "l_pull_up", "jumping_pull_up" -> MovementPattern.VERTICAL_PULL
            "burpee_pull_up", "muscle_up", "db_burpee_deadlift", "burpee", "burpee_broad_jump", "burpee_box_jump" ->
                MovementPattern.FULL_BODY
            "clean_and_jerk", "power_clean_and_jerk", "snatch", "squat_snatch", "power_snatch",
            "squat_clean", "power_clean", "hang_power_clean", "db_squat_clean", "db_split_clean",
            -> MovementPattern.OLYMPIC
            "deadlift", "kb_swing", "sdhp", "back_extension" -> MovementPattern.HINGE
            "hspu", "ring_hspu", "strict_press", "push_press", "push_jerk" -> MovementPattern.VERTICAL_PUSH
            "ring_dip", "ring_push_up", "push_up", "bench_press" -> MovementPattern.HORIZONTAL_PUSH
            "thruster", "wall_ball" -> MovementPattern.FULL_BODY
            "run", "run_backwards", "plate_run" -> MovementPattern.RUN
            "double_under", "box_jump" -> MovementPattern.JUMP
            "sit_up", "ghd_sit_up", "kte", "t2b" -> MovementPattern.CORE
            "air_squat", "overhead_squat", "back_squat", "front_squat" -> MovementPattern.SQUAT
            "pistol", "walking_lunge", "plate_oh_lunge", "box_step_up", "sandbag_lunge" -> MovementPattern.LUNGE
            "row", "row_cal" -> MovementPattern.ROW
            "ski", "ski_cal" -> MovementPattern.SKI
            "bike_cal" -> MovementPattern.BIKE
            "bar_facing_burpee" -> MovementPattern.FULL_BODY
            "rope_climb" -> MovementPattern.VERTICAL_PULL
            "jumping_jack" -> MovementPattern.JUMP
            "sled_push", "sled_pull" -> MovementPattern.SLED
            "farmers_carry" -> MovementPattern.CARRY
            "rest" -> MovementPattern.MOBILITY
            else -> null
        }

    private fun inferPattern(movement: CatalogMovement): MovementPattern {
        val key = movement.key.lowercase()
        return when {
            key == "rest" -> MovementPattern.MOBILITY
            "swim" in key || movement.category == "SWIMMING" -> MovementPattern.SWIM
            "ski" in key -> MovementPattern.SKI
            "bike" in key || "cycling" in key -> MovementPattern.BIKE
            "row" in key && movement.category == "MONOSTRUCTURAL" -> MovementPattern.ROW
            key.contains("run") || key.contains("walk") || key.contains("hike") || movement.category == "ENDURANCE" -> MovementPattern.RUN
            "carry" in key -> MovementPattern.CARRY
            "sled" in key -> MovementPattern.SLED
            "jump" in key || "hop" in key -> MovementPattern.JUMP
            "stretch" in key || "mobility" in key || "rotation" in key && movement.category == "GYMNASTICS" ->
                MovementPattern.MOBILITY
            "lunge" in key || "split_squat" in key || "step_up" in key || "pistol" in key -> MovementPattern.LUNGE
            "squat" in key || "leg_press" in key -> MovementPattern.SQUAT
            "deadlift" in key || "hinge" in key || "swing" in key || "good_morning" in key -> MovementPattern.HINGE
            "clean" in key || "snatch" in key || "jerk" in key -> MovementPattern.OLYMPIC
            "pull_up" in key || "pulldown" in key || "chin_up" in key || "climb" in key -> MovementPattern.VERTICAL_PULL
            "row" in key || "pull" in key -> MovementPattern.HORIZONTAL_PULL
            "press" in key || "push" in key -> MovementPattern.HORIZONTAL_PUSH
            "sit_up" in key || "crunch" in key || "plank" in key || "to_bar" in key -> MovementPattern.CORE
            movement.category == "MONOSTRUCTURAL" -> MovementPattern.RUN
            movement.category == "WEIGHTLIFTING" -> MovementPattern.FULL_BODY
            else -> MovementPattern.FULL_BODY
        }
    }

    private fun equipmentFor(
        movement: CatalogMovement,
        pattern: MovementPattern,
    ): List<String> {
        val reviewed = MovementEquipment.forMovement(movement.key).required.map { it.name }.toSet()
        if (reviewed.isNotEmpty()) return reviewed.sorted()
        val inferred =
            buildSet {
                val text = "${movement.key} ${movement.nameEn}".lowercase()
                when {
                    movement.key == "rest" -> add("NONE")
                    "dumbbell" in text || Regex("(^|[^a-z])db").containsMatchIn(text) -> add(TrainingEquipment.DUMBBELL.name)
                    "kettlebell" in text || Regex("(^|[^a-z])kb").containsMatchIn(text) -> add(TrainingEquipment.KETTLEBELL.name)
                    "cable" in text -> add(TrainingEquipment.CABLE.name)
                    "machine" in text || "smith" in text -> add(TrainingEquipment.MACHINE.name)
                    "barbell" in text -> add(TrainingEquipment.BARBELL.name)
                    "pull-up" in text || "pull_up" in text || "chin-up" in text -> add(TrainingEquipment.PULL_UP_BAR.name)
                    "ring" in text -> add(TrainingEquipment.RINGS.name)
                    "sled" in text -> add(TrainingEquipment.SLED.name)
                    "sandbag" in text -> add(TrainingEquipment.SANDBAG.name)
                    "rope" in text -> add(TrainingEquipment.ROPE.name)
                    "medicine ball" in text || "wall ball" in text -> add(TrainingEquipment.MEDICINE_BALL.name)
                    "bike" in text || "cycling" in text -> add(TrainingEquipment.STATIONARY_BIKE.name)
                    "row" in text && pattern == MovementPattern.ROW -> add(TrainingEquipment.ROWER.name)
                    "ski" in text -> add(TrainingEquipment.SKI_ERG.name)
                    "swim" in text -> add(TrainingEquipment.POOL.name)
                    movement.category in setOf("MONOSTRUCTURAL", "ENDURANCE") && pattern == MovementPattern.RUN ->
                        add("RUNNING_SPACE")
                    else -> add("BODYWEIGHT")
                }
            }
        return inferred.sorted()
    }

    private fun musclesFor(
        movement: CatalogMovement,
        pattern: MovementPattern,
    ): Pair<Set<MuscleGroup>, Set<MuscleGroup>> {
        if (movement.key == "rest") {
            return emptySet<MuscleGroup>() to emptySet<MuscleGroup>()
        }
        val reviewed = MovementMuscles.forMovement(movement.key)
        if (reviewed.primary.isNotEmpty()) return reviewed.primary to reviewed.secondary
        return when (pattern) {
            MovementPattern.SQUAT, MovementPattern.LUNGE ->
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES) to setOf(MuscleGroup.CORE)
            MovementPattern.HINGE ->
                setOf(MuscleGroup.GLUTES, MuscleGroup.HAMSTRINGS) to setOf(MuscleGroup.LOWER_BACK, MuscleGroup.CORE)
            MovementPattern.HORIZONTAL_PUSH, MovementPattern.VERTICAL_PUSH ->
                setOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS) to setOf(MuscleGroup.CORE)
            MovementPattern.HORIZONTAL_PULL, MovementPattern.VERTICAL_PULL ->
                setOf(MuscleGroup.LATS, MuscleGroup.UPPER_BACK) to setOf(MuscleGroup.BICEPS, MuscleGroup.FOREARMS)
            MovementPattern.CARRY ->
                setOf(MuscleGroup.FOREARMS, MuscleGroup.CORE) to setOf(MuscleGroup.UPPER_BACK, MuscleGroup.GLUTES)
            MovementPattern.RUN, MovementPattern.BIKE, MovementPattern.JUMP ->
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES) to
                    setOf(MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.CORE)
            MovementPattern.ROW, MovementPattern.SKI, MovementPattern.SWIM, MovementPattern.OLYMPIC, MovementPattern.FULL_BODY,
            ->
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.UPPER_BACK) to
                    setOf(MuscleGroup.CORE, MuscleGroup.SHOULDERS)
            MovementPattern.CORE, MovementPattern.MOBILITY ->
                setOf(MuscleGroup.CORE) to setOf(MuscleGroup.OBLIQUES)
            MovementPattern.BICEPS -> setOf(MuscleGroup.BICEPS) to setOf(MuscleGroup.FOREARMS)
            MovementPattern.TRICEPS -> setOf(MuscleGroup.TRICEPS) to setOf(MuscleGroup.SHOULDERS)
            MovementPattern.CALVES -> setOf(MuscleGroup.CALVES) to emptySet()
            MovementPattern.SHOULDER_ISOLATION ->
                setOf(MuscleGroup.SHOULDERS) to setOf(MuscleGroup.UPPER_BACK)
            MovementPattern.CHEST_ISOLATION -> setOf(MuscleGroup.CHEST) to setOf(MuscleGroup.SHOULDERS)
            MovementPattern.LEG_ISOLATION -> setOf(MuscleGroup.QUADRICEPS) to setOf(MuscleGroup.CORE)
            MovementPattern.SLED ->
                setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES) to setOf(MuscleGroup.CALVES, MuscleGroup.CORE)
        }
    }

    private fun equipmentNote(
        equipment: List<String>,
        language: AppLanguage,
    ): String =
        if (equipment == listOf("NONE")) {
            four(
                "Use the interval to recover; no implement is required.",
                "Usa el intervalo para recuperar; no necesitas material.",
                "Fes servir l'interval per recuperar; no cal material.",
                "Usa l'intervallo per recuperare; non serve attrezzatura.",
            ).value(language)
        } else if (equipment == listOf("BODYWEIGHT")) {
            four(
                "No external load is required; use stable, clear floor space.",
                "No se necesita carga externa; usa una superficie estable y despejada.",
                "No cal càrrega externa; usa una superfície estable i lliure.",
                "Non serve un carico esterno; usa uno spazio stabile e libero.",
            ).value(language)
        } else {
            four(
                "Check that the required equipment is stable, adjusted correctly and able to move through the full planned path.",
                "Comprueba que el material está estable, bien ajustado y libre de obstáculos en todo el recorrido.",
                "Comprova que el material sigui estable, ben ajustat i sense obstacles en tot el recorregut.",
                "Controlla che l'attrezzatura sia stabile, regolata e libera lungo l'intero percorso.",
            ).value(language)
        }

    @Suppress("CyclomaticComplexMethod")
    private fun variantCues(
        key: String,
        language: AppLanguage,
    ): List<String> =
        buildList {
            fun cue(
                en: String,
                es: String,
                ca: String,
                it: String,
            ) {
                add(four(en, es, ca, it).value(language))
            }
            if ("single_" in key || "unilateral" in key || "_single_" in key) {
                cue(
                    "Match the same range and repetitions on both sides; do not rotate away from the working side.",
                    "Iguala el rango y las repeticiones en ambos lados; no gires fuera del lado activo.",
                    "Iguala el rang i les repeticions als dos costats; no giris fora del costat actiu.",
                    "Esegui lo stesso numero di ripetizioni con la stessa ampiezza per lato; non ruotare dal lato attivo.",
                )
            }
            if ("pause" in key || "paused" in key) {
                cue(
                    "Keep position and tension during the pause; the pause is not a relaxed rest.",
                    "Mantén posición y tensión durante la pausa; no la conviertas en descanso.",
                    "Mantén la posició i la tensió durant la pausa; no la converteixis en descans.",
                    "Mantieni posizione e tensione durante la pausa; non trasformarla in riposo.",
                )
            }
            if ("tempo" in key) {
                cue(
                    "Follow the written tempo on every phase, including the lowering and stop.",
                    "Respeta el tempo escrito en cada fase, incluida la bajada y la parada.",
                    "Respecta el tempo indicat en cada fase, incloses la baixada i l'aturada.",
                    "Rispetta il tempo prescritto in ogni fase, discesa e arresto compresi.",
                )
            }
            if ("deficit" in key) {
                cue(
                    "Use a stable, low platform and stop at the range you can control without losing position.",
                    "Usa una plataforma baja y estable; no superes el rango que puedes controlar.",
                    "Fes servir una plataforma baixa i estable; no superis el rang que puguis controlar.",
                    "Usa una piattaforma bassa e stabile; fermati al limite che riesci a controllare.",
                )
            }
            if ("elevated" in key || "rear_foot" in key) {
                cue(
                    "Place the elevated foot on a stable support and keep most of the work through the lead leg.",
                    "Apoya el pie elevado en una base estable y concentra el trabajo en la pierna adelantada.",
                    "Recolza el peu elevat sobre una base estable i concentra el treball a la cama davantera.",
                    "Appoggia il piede rialzato su un supporto stabile e lavora soprattutto con la gamba anteriore.",
                )
            }
            if ("overhead" in key || key == "plate_oh_lunge") {
                cue(
                    "Stack the load over the middle of the foot and keep ribs aligned over the pelvis.",
                    "Coloca la carga sobre la mitad del pie y alinea costillas y pelvis.",
                    "Col·loca la càrrega sobre la meitat del peu i alinea costelles i pelvis.",
                    "Porta il carico sopra il centro del piede e allinea costole e bacino.",
                )
            }
            if ("hang" in key) {
                cue(
                    "Begin from the prescribed hang position and control the implement before the next repetition.",
                    "Empieza desde la posición colgante indicada y controla el implemento antes de la siguiente repetición.",
                    "Comença des de la posició penjant indicada i controla l'implement abans de la següent repetició.",
                    "Parti dalla posizione sospesa prescritta e controlla l'attrezzo prima della ripetizione successiva.",
                )
            }
            if ("strict" in key) {
                cue(
                    "Remove momentum so the target muscles produce the full movement.",
                    "Elimina el impulso para que los músculos objetivo realicen todo el movimiento.",
                    "Elimina l'impuls perquè els músculs objectiu facin tot el moviment.",
                    "Elimina lo slancio: i muscoli bersaglio devono produrre tutto il movimento.",
                )
            }
            if ("assisted" in key || "band_assisted" in key || "negative" in key) {
                cue(
                    "Use only enough assistance to preserve a smooth, full repetition.",
                    "Usa solo la ayuda necesaria para mantener una repetición fluida y completa.",
                    "Fes servir només l'ajuda necessària per mantenir una repetició fluida i completa.",
                    "Usa solo l'assistenza necessaria per mantenere una ripetizione fluida e completa.",
                )
            }
            if ("jump" in key || "jumping" in key) {
                cue(
                    "Land softly with control; stop the jumping variation when landings become noisy or off-balance.",
                    "Aterriza suave y con control; detén la variación al perder estabilidad o hacer aterrizajes ruidosos.",
                    "Aterra suaument i amb control; atura la variació si perds estabilitat o els aterrages fan soroll.",
                    "Atterra in modo morbido e controllato; fermati se gli atterraggi diventano rumorosi o instabili.",
                )
            }
            if ("handstand" in key || key == "hspu" || "inverted" in key) {
                cue(
                    "Keep a clear exit, use a wall or coach when needed, and stop before balance breaks down.",
                    "Deja una salida libre, usa pared o apoyo técnico si hace falta y para antes de perder el control.",
                    "Deixa una sortida lliure, usa la paret o suport si cal i para abans de perdre el control.",
                    "Mantieni una via d'uscita libera, usa un muro o assistenza e fermati prima di perdere il controllo.",
                )
            }
            if ("ring" in key) {
                cue(
                    "Turn the rings only as far as the shoulders can support smoothly and keep the straps secure.",
                    "Gira las anillas solo hasta donde los hombros puedan sostenerlas y comprueba las cintas.",
                    "Gira les anelles només fins on les espatlles les puguin sostenir i comprova les cintes.",
                    "Ruota gli anelli solo fino a dove le spalle riescono a sostenerli e verifica le cinghie.",
                )
            }
            if ("broad_jump" in key || "box_jump" in key) {
                cue(
                    "Take a stable landing before the next task; do not add an uncontrolled rebound.",
                    "Estabiliza el aterrizaje antes de la siguiente tarea; no añadas rebotes sin control.",
                    "Estabilitza l'aterratge abans de la tasca següent; no hi afegeixis rebots sense control.",
                    "Stabilizza l'atterraggio prima dell'azione successiva; evita rimbalzi incontrollati.",
                )
            }
            if ("burpee" in key) {
                cue(
                    "Choose a step or jump transition that preserves the required standard and a controlled landing.",
                    "Elige un paso o salto que preserve el estándar y permita aterrizar con control.",
                    "Tria un pas o salt que conservi l'estàndard i permeti aterrar amb control.",
                    "Scegli il passaggio o il salto che conserva lo standard e consente un atterraggio controllato.",
                )
            }
        }

    private fun templateFor(
        key: String,
        pattern: MovementPattern,
    ): DetailTemplate =
        if (key == "rest") {
            REST
        } else {
            when (pattern) {
                MovementPattern.SQUAT -> SQUAT
                MovementPattern.LUNGE -> LUNGE
                MovementPattern.HINGE -> HINGE
                MovementPattern.HORIZONTAL_PUSH -> HORIZONTAL_PUSH
                MovementPattern.VERTICAL_PUSH -> VERTICAL_PUSH
                MovementPattern.HORIZONTAL_PULL -> HORIZONTAL_PULL
                MovementPattern.VERTICAL_PULL -> VERTICAL_PULL
                MovementPattern.OLYMPIC -> OLYMPIC
                MovementPattern.CORE -> CORE
                MovementPattern.BICEPS, MovementPattern.TRICEPS, MovementPattern.CALVES,
                MovementPattern.SHOULDER_ISOLATION, MovementPattern.CHEST_ISOLATION, MovementPattern.LEG_ISOLATION,
                -> ISOLATION
                MovementPattern.JUMP -> JUMP
                MovementPattern.CARRY -> CARRY
                MovementPattern.SLED -> SLED
                MovementPattern.RUN -> RUN
                MovementPattern.ROW -> ROW
                MovementPattern.BIKE -> BIKE
                MovementPattern.SKI -> SKI
                MovementPattern.SWIM -> SWIM
                MovementPattern.MOBILITY -> MOBILITY
                MovementPattern.FULL_BODY -> FULL_BODY
            }
        }

    private val SQUAT =
        DetailTemplate(
            four(
                "{name} is a controlled squat pattern: the hips and knees flex together before the athlete drives back to standing.",
                "{name} es un patrón controlado de sentadilla: caderas y rodillas se flexionan juntas antes de volver a ponerse de pie.",
                "{name} és un patró controlat d'esquat: els malucs i els genolls es flexionen junts abans de tornar a posar-se dempeus.",
                "{name} è uno schema di squat controllato: anche e ginocchia si flettono insieme prima di tornare in piedi.",
            ),
            four(
                "Set a stance that allows the knees to track in the direction of the toes. Secure the load in its prescribed position.",
                "Adopta una postura que permita alinear las rodillas con los pies. Fija la carga en la posición indicada.",
                "Adopta una postura que permeti alinear els genolls amb els peus. Fixa la càrrega a la posició indicada.",
                "Scegli una postura che permetta alle ginocchia di seguire la direzione delle punte. " +
                    "Sistema il carico nella posizione prescritta.",
            ),
            listOf(
                four(
                    "Brace the trunk and begin by letting the knees and hips bend together.",
                    "Activa el tronco y empieza flexionando rodillas y caderas a la vez.",
                    "Activa el tronc i comença flexionant genolls i malucs a la vegada.",
                    "Attiva il tronco e inizia piegando insieme ginocchia e anche.",
                ),
                four(
                    "Descend only to a balanced depth; keep the whole foot in contact with the floor.",
                    "Desciende hasta una profundidad estable; mantén todo el pie en contacto con el suelo.",
                    "Baixa fins a una profunditat estable; mantén tot el peu en contacte amb el terra.",
                    "Scendi fino a una profondità controllata, mantenendo tutto il piede a terra.",
                ),
                four(
                    "Drive the floor away and stand fully without snapping the knees backward.",
                    "Empuja el suelo y sube sin bloquear las rodillas con brusquedad.",
                    "Empeny el terra i puja sense bloquejar els genolls de cop.",
                    "Spingi il pavimento e rialzati senza estendere bruscamente le ginocchia.",
                ),
                four(
                    "Reset the brace and position before the next repetition.",
                    "Recupera la activación y la posición antes de la siguiente repetición.",
                    "Recupera l'activació i la posició abans de la repetició següent.",
                    "Ripristina tensione e posizione prima della ripetizione successiva.",
                ),
            ),
            listOf(
                four(
                    "Keep knees moving in the same direction as the toes.",
                    "Mantén las rodillas en la dirección de los pies.",
                    "Mantén els genolls en la direcció dels peus.",
                    "Mantieni le ginocchia nella direzione delle punte.",
                ),
                four(
                    "Stay tall through the trunk and use a range you can own.",
                    "Mantén el tronco firme y usa un rango que controles.",
                    "Mantén el tronc ferm i usa un rang que controlis.",
                    "Mantieni il tronco stabile e usa un'ampiezza controllabile.",
                ),
            ),
            listOf(
                four(
                    "Do not let the heels lift or the knees collapse inward.",
                    "No levantes los talones ni dejes que las rodillas caigan hacia dentro.",
                    "No aixequis els talons ni deixis que els genolls caiguin cap endins.",
                    "Non sollevare i talloni e non lasciare cadere le ginocchia verso l'interno.",
                ),
                four(
                    "Do not chase depth by losing balance or trunk position.",
                    "No fuerces profundidad a costa del equilibrio o de la postura.",
                    "No forcis profunditat a costa de l'equilibri o la postura.",
                    "Non forzare la profondità a scapito di equilibrio o postura.",
                ),
            ),
            four(
                "Breathe and brace before the descent; exhale through the most controlled part of standing or at the top.",
                "Respira y estabiliza antes de bajar; espira durante la subida controlada o al terminar.",
                "Respira i estabilitza abans de baixar; expira durant la pujada controlada o al final.",
                "Inspira e stabilizza prima della discesa; espira durante la risalita controllata o in alto.",
            ),
            listOf(
                four(
                    "Ability to hold a stable brace and squat through a pain-free range.",
                    "Capacidad para estabilizar el tronco y sentarse sin dolor.",
                    "Capacitat per estabilitzar el tronc i fer l'esquat sense dolor.",
                    "Capacità di stabilizzare il tronco ed eseguire uno squat senza dolore.",
                ),
            ),
        )

    private val LUNGE =
        DetailTemplate(
            four(
                "{name} trains knee and hip control while one leg leads through a split stance.",
                "{name} entrena el control de rodilla y cadera mientras una pierna guía desde una posición dividida.",
                "{name} entrena el control de genoll i maluc mentre una cama guia des d'una posició dividida.",
                "{name} allena il controllo di ginocchio e anca mentre una gamba guida da una posizione divisa.",
            ),
            four(
                "Stand in a narrow, balanced line and secure the load or support without restricting the stepping path.",
                "Colócate sobre una línea estrecha y equilibrada; asegura la carga o el apoyo sin bloquear el paso.",
                "Situa't sobre una línia estreta i equilibrada; assegura la càrrega o el suport sense bloquejar el pas.",
                "Posizionati lungo una linea stretta e stabile; fissa carico o supporto lasciando libero il passo.",
            ),
            listOf(
                four(
                    "Brace, then step to the prescribed direction with the intended foot.",
                    "Activa el tronco y da el paso en la dirección indicada con el pie previsto.",
                    "Activa el tronc i fes el pas en la direcció indicada amb el peu previst.",
                    "Stabilizza il tronco e passa nella direzione prescritta con il piede indicato.",
                ),
                four(
                    "Lower vertically until the front and rear joints reach controlled positions.",
                    "Desciende en vertical hasta que ambas articulaciones lleguen a posiciones controladas.",
                    "Baixa en vertical fins que les dues articulacions arribin a posicions controlades.",
                    "Scendi verticalmente finché le articolazioni anteriori e posteriori sono controllate.",
                ),
                four(
                    "Drive through the lead foot and return to the required stance.",
                    "Empuja con el pie adelantado y vuelve a la postura indicada.",
                    "Empeny amb el peu davanter i torna a la postura indicada.",
                    "Spingi con il piede anteriore e torna nella posizione richiesta.",
                ),
            ),
            listOf(
                four(
                    "Track the front knee over the foot rather than forcing a wide or crossed stance.",
                    "Alinea la rodilla adelantada con el pie en vez de cruzar la postura.",
                    "Alinea el genoll davanter amb el peu en comptes d'encreuar la postura.",
                    "Allinea il ginocchio anteriore al piede invece di incrociare la posizione.",
                ),
                four(
                    "Keep the same step length and tempo from side to side.",
                    "Mantén la misma longitud de paso y tempo en ambos lados.",
                    "Mantén la mateixa longitud de pas i tempo als dos costats.",
                    "Mantieni la stessa lunghezza del passo e lo stesso tempo da entrambi i lati.",
                ),
            ),
            listOf(
                four(
                    "Do not let the front knee collapse inward.",
                    "No dejes caer la rodilla hacia dentro.",
                    "No deixis caure el genoll cap endins.",
                    "Non lasciare cadere il ginocchio verso l'interno.",
                ),
                four(
                    "Do not turn the step into a narrow balancing act or push with the rear foot.",
                    "No conviertas el paso en una prueba de equilibrio ni empujes con el pie trasero.",
                    "No converteixis el pas en una prova d'equilibri ni empenyis amb el peu posterior.",
                    "Non trasformare il passo in una prova di equilibrio e non spingere col piede posteriore.",
                ),
            ),
            four(
                "Breathe through the step; exhale as you rise or at the end of the rep.",
                "Respira durante el paso; espira al subir o al terminar la repetición.",
                "Respira durant el pas; expira en pujar o al final de la repetició.",
                "Respira durante il passo; espira mentre ti rialzi o alla fine.",
            ),
            listOf(
                four(
                    "Comfortable split stance, balance and a pain-free step-back or supported lunge.",
                    "Posición dividida cómoda, equilibrio y zancada segura con o sin apoyo.",
                    "Posició dividida còmoda, equilibri i gambada segura amb o sense suport.",
                    "Posizione divisa comoda, equilibrio e affondo indolore con eventuale supporto.",
                ),
            ),
        )

    private val HINGE =
        DetailTemplate(
            four(
                "{name} is a hip-hinge pattern that moves the torso and implement together while the hips travel back and forward.",
                "{name} es un patrón de bisagra de cadera que coordina el tronco y el implemento " +
                    "mientras las caderas van atrás y delante.",
                "{name} és un patró de frontissa de maluc que coordina el tronc i l'implement mentre els malucs van enrere i endavant.",
                "{name} è uno schema di cerniera d'anca che coordina tronco e attrezzo mentre le anche si muovono indietro e avanti.",
            ),
            four(
                "Set the load close enough to keep it within reach of the feet; soften the knees and brace the trunk.",
                "Coloca la carga cerca de los pies; desbloquea las rodillas y activa el tronco.",
                "Col·loca la càrrega prop dels peus; desbloqueja els genolls i activa el tronc.",
                "Sistema il carico vicino ai piedi, ammorbidisci le ginocchia e stabilizza il tronco.",
            ),
            listOf(
                four(
                    "Lock the spine into a neutral brace.",
                    "Activa una posición neutra de la columna.",
                    "Activa una posició neutra de la columna.",
                    "Attiva una posizione neutra della colonna.",
                ),
                four(
                    "Send the hips back while keeping the load close.",
                    "Lleva las caderas atrás manteniendo la carga cerca.",
                    "Porta els malucs enrere mantenint la càrrega a prop.",
                    "Porta le anche indietro mantenendo vicino il carico.",
                ),
                four(
                    "Stop before position is lost, then extend the hips to finish tall.",
                    "Para antes de perder la posición y extiende las caderas para terminar de pie.",
                    "Para abans de perdre la posició i estén els malucs per acabar dempeus.",
                    "Fermati prima di perdere la posizione, poi estendi le anche fino alla verticalità.",
                ),
            ),
            listOf(
                four(
                    "Move from the hips; knees bend only enough to keep the pattern smooth.",
                    "Muévete desde las caderas; flexiona las rodillas solo lo necesario.",
                    "Mou-te des dels malucs; flexiona els genolls només el necessari.",
                    "Muoviti dalle anche; piega le ginocchia solo quanto serve.",
                ),
                four(
                    "Keep the load near the body throughout.",
                    "Mantén la carga cerca del cuerpo.",
                    "Mantén la càrrega prop del cos.",
                    "Mantieni il carico vicino al corpo.",
                ),
            ),
            listOf(
                four(
                    "Do not turn the movement into a squat by lowering straight down.",
                    "No conviertas el ejercicio en una sentadilla bajando en vertical.",
                    "No converteixis l'exercici en un esquat baixant en vertical.",
                    "Non trasformarlo in uno squat scendendo solo in verticale.",
                ),
                four(
                    "Do not round or overextend the back to gain range.",
                    "No redondees ni hiperextiendas la espalda para ganar rango.",
                    "No arrodoneixis ni hiperestenguis l'esquena per guanyar rang.",
                    "Non arrotondare né iperestendere la schiena per aumentare l'ampiezza.",
                ),
            ),
            four(
                "Brace before moving back; exhale as the hips finish extending.",
                "Activa antes de llevar las caderas atrás; espira al terminar la extensión.",
                "Activa abans de portar els malucs enrere; expira en completar l'extensió.",
                "Stabilizza prima di portare indietro le anche; espira al completamento dell'estensione.",
            ),
            listOf(
                four(
                    "Pain-free unloaded hinge and the ability to keep a load close while bracing.",
                    "Bisagra sin carga ni dolor y capacidad de mantener la carga cerca.",
                    "Frontissa sense càrrega ni dolor i capacitat de mantenir la càrrega a prop.",
                    "Cerniera senza carico e indolore, con capacità di tenere vicino il carico.",
                ),
            ),
        )

    private val HORIZONTAL_PUSH =
        DetailTemplate(
            four(
                "{name} is a horizontal pressing movement: the implement moves away from the body along a controlled pushing path.",
                "{name} es un empuje horizontal: el implemento se aleja del cuerpo por una trayectoria controlada.",
                "{name} és una empenta horitzontal: l'implement s'allunya del cos per una trajectòria controlada.",
                "{name} è una spinta orizzontale: l'attrezzo si allontana dal corpo lungo un percorso controllato.",
            ),
            four(
                "Adjust the support and set the shoulder blades into a stable position. Clear the full pressing path.",
                "Ajusta el apoyo y estabiliza las escápulas. Deja libre todo el recorrido.",
                "Ajusta el suport i estabilitza les escapules. Deixa lliure tot el recorregut.",
                "Regola il supporto e stabilizza le scapole. Libera l'intero percorso della spinta.",
            ),
            listOf(
                four(
                    "Brace and lower the load with control to the prescribed range.",
                    "Activa el tronco y baja la carga con control al rango indicado.",
                    "Activa el tronc i baixa la càrrega amb control fins al rang indicat.",
                    "Stabilizza e abbassa il carico con controllo fino all'ampiezza prescritta.",
                ),
                four(
                    "Keep wrists, elbows and shoulders aligned under the load.",
                    "Alinea muñecas, codos y hombros bajo la carga.",
                    "Alinea canells, colzes i espatlles sota la càrrega.",
                    "Allinea polsi, gomiti e spalle sotto il carico.",
                ),
                four(
                    "Press away smoothly and stop at the planned finish.",
                    "Empuja de forma fluida y termina en la posición prevista.",
                    "Empeny de manera fluida i acaba a la posició prevista.",
                    "Spingi in modo fluido e fermati alla posizione prevista.",
                ),
            ),
            listOf(
                four(
                    "Use a repeatable elbow path rather than chasing the widest grip.",
                    "Usa una trayectoria de codos repetible en vez de buscar el agarre más ancho.",
                    "Fes servir una trajectòria de colzes repetible en comptes del màxim agafador.",
                    "Usa un percorso ripetibile dei gomiti invece di cercare la presa più larga.",
                ),
                four(
                    "Keep contact points stable against the bench, floor or machine.",
                    "Mantén estables los puntos de apoyo.",
                    "Mantén estables els punts de suport.",
                    "Mantieni stabili i punti di appoggio.",
                ),
            ),
            listOf(
                four(
                    "Do not bounce the load or lose shoulder position.",
                    "No rebotes la carga ni pierdas la posición de hombro.",
                    "No rebotis la càrrega ni perdis la posició d'espatlla.",
                    "Non far rimbalzare il carico e non perdere la posizione della spalla.",
                ),
                four(
                    "Do not use a range that forces the wrist or elbow out of line.",
                    "No uses un rango que desvíe muñeca o codo.",
                    "No facis servir un rang que desviï canell o colze.",
                    "Non usare un'ampiezza che sposti polso o gomito dalla linea.",
                ),
            ),
            four(
                "Inhale during the controlled lowering and exhale as the load is pressed away.",
                "Inspira al bajar y espira al empujar.",
                "Inspira en baixar i expira en empènyer.",
                "Inspira nella discesa controllata ed espira nella spinta.",
            ),
            listOf(
                four(
                    "Stable shoulder control and a pain-free supported push.",
                    "Control estable de hombro y empuje sin dolor.",
                    "Control estable d'espatlla i empenta sense dolor.",
                    "Controllo stabile della spalla e spinta indolore.",
                ),
            ),
        )

    private val VERTICAL_PUSH =
        DetailTemplate(
            four(
                "{name} presses a load or the body upward while the trunk and shoulder position remain controlled.",
                "{name} desplaza una carga o el cuerpo hacia arriba con el tronco y los hombros controlados.",
                "{name} mou una càrrega o el cos cap amunt amb el tronc i les espatlles controlades.",
                "{name} spinge un carico o il corpo verso l'alto mantenendo controllati tronco e spalle.",
            ),
            four(
                "Set the implement or start support securely; stack the ribs over the pelvis and clear the overhead space.",
                "Fija el implemento o el apoyo inicial; alinea costillas y pelvis y despeja el espacio superior.",
                "Fixa l'implement o el suport inicial; alinea costelles i pelvis i deixa lliure l'espai superior.",
                "Sistema attrezzo o supporto iniziale, allinea costole e bacino e libera lo spazio sopra la testa.",
            ),
            listOf(
                four(
                    "Brace and set the load in the prescribed start position.",
                    "Activa el tronco y coloca la carga en la posición inicial.",
                    "Activa el tronc i col·loca la càrrega a la posició inicial.",
                    "Stabilizza e porta il carico alla posizione iniziale.",
                ),
                four(
                    "Press upward while keeping the load centred over the support base.",
                    "Empuja hacia arriba manteniendo la carga centrada sobre la base.",
                    "Empeny cap amunt mantenint la càrrega centrada sobre la base.",
                    "Spingi verso l'alto mantenendo il carico sopra la base d'appoggio.",
                ),
                four(
                    "Finish under control, then lower through the same clear path.",
                    "Termina con control y baja por el mismo recorrido.",
                    "Acaba amb control i baixa pel mateix recorregut.",
                    "Completa con controllo e abbassa lungo lo stesso percorso.",
                ),
            ),
            listOf(
                four(
                    "Keep the ribs quiet rather than arching to finish the rep.",
                    "Mantén las costillas alineadas en vez de arquearte para terminar.",
                    "Mantén les costelles alineades en comptes d'arquejar-te per acabar.",
                    "Mantieni ferme le costole invece di inarcare la schiena.",
                ),
                four(
                    "Make the shortest clear path to the finish.",
                    "Busca el recorrido más corto y despejado hasta el final.",
                    "Busca el recorregut més curt i lliure fins al final.",
                    "Cerca il percorso più corto e libero fino al completamento.",
                ),
            ),
            listOf(
                four(
                    "Do not press through painful or unstable overhead range.",
                    "No fuerces un rango superior doloroso o inestable.",
                    "No forcis un rang superior dolorós o inestable.",
                    "Non forzare un arco sopra la testa doloroso o instabile.",
                ),
                four(
                    "Do not use the low back to substitute for shoulder movement.",
                    "No uses la zona lumbar como sustituto del hombro.",
                    "No usis la zona lumbar com a substitut de l'espatlla.",
                    "Non usare la zona lombare come sostituta del movimento della spalla.",
                ),
            ),
            four(
                "Exhale through the press and inhale while the load returns to the start.",
                "Espira al empujar e inspira mientras vuelve a la posición inicial.",
                "Expira en empènyer i inspira mentre torna a la posició inicial.",
                "Espira durante la spinta e inspira mentre il carico torna all'inizio.",
            ),
            listOf(
                four(
                    "Pain-free overhead reach and stable trunk support.",
                    "Rango superior sin dolor y tronco estable.",
                    "Rang superior sense dolor i tronc estable.",
                    "Ampiezza sopra la testa indolore e tronco stabile.",
                ),
            ),
        )

    private val HORIZONTAL_PULL =
        DetailTemplate(
            four(
                "{name} draws a load or the body toward the torso along a horizontal pulling path.",
                "{name} acerca una carga o el cuerpo al torso mediante una tracción horizontal.",
                "{name} acosta una càrrega o el cos al tronc mitjançant una tracció horitzontal.",
                "{name} avvicina un carico o il corpo al busto lungo un percorso di trazione orizzontale.",
            ),
            four(
                "Set the support and grip, keep a clear cable or movement path and establish a stable trunk.",
                "Ajusta apoyo y agarre, libera el recorrido y estabiliza el tronco.",
                "Ajusta suport i agafada, deixa lliure el recorregut i estabilitza el tronc.",
                "Regola appoggio e presa, libera il percorso e stabilizza il tronco.",
            ),
            listOf(
                four(
                    "Begin with shoulders active and the torso fixed to the required position.",
                    "Empieza con hombros activos y el torso fijo en la posición indicada.",
                    "Comença amb espatlles actives i el tors fix a la posició indicada.",
                    "Inizia con le spalle attive e il busto nella posizione richiesta.",
                ),
                four(
                    "Pull the elbows through their planned path without shrugging or twisting.",
                    "Tira de los codos por la trayectoria prevista sin encoger los hombros ni girar.",
                    "Estira els colzes per la trajectòria prevista sense encongir les espatlles ni girar.",
                    "Tira i gomiti lungo il percorso previsto senza alzare le spalle né ruotare.",
                ),
                four(
                    "Pause with the intended end position, then return slowly.",
                    "Para en la posición final prevista y vuelve despacio.",
                    "Atura't a la posició final prevista i torna a poc a poc.",
                    "Fermati nella posizione finale prevista, poi torna lentamente.",
                ),
            ),
            listOf(
                four(
                    "Lead with the elbows, not the hands or neck.",
                    "Guía con los codos, no con las manos o el cuello.",
                    "Guia amb els colzes, no amb les mans o el coll.",
                    "Guida con i gomiti, non con mani o collo.",
                ),
                four(
                    "Let the shoulder blades move fully without losing trunk position.",
                    "Permite que las escápulas se muevan sin perder la posición del tronco.",
                    "Permet que les escàpules es moguin sense perdre la posició del tronc.",
                    "Lascia muovere le scapole senza perdere la posizione del tronco.",
                ),
            ),
            listOf(
                four(
                    "Do not jerk the torso to create extra momentum.",
                    "No sacudas el tronco para ganar impulso.",
                    "No sacsegis el tronc per guanyar impuls.",
                    "Non scuotere il busto per creare slancio.",
                ),
                four(
                    "Do not shorten the return phase or roll the shoulders forward.",
                    "No recortes la fase de vuelta ni adelantes los hombros.",
                    "No retallis la fase de tornada ni avancis les espatlles.",
                    "Non abbreviare il ritorno e non portare avanti le spalle.",
                ),
            ),
            four(
                "Exhale during the pull and inhale on the controlled return.",
                "Espira al tirar e inspira al volver.",
                "Expira en estirar i inspira en tornar.",
                "Espira nella trazione e inspira nel ritorno controllato.",
            ),
            listOf(
                four(
                    "Pain-free shoulder movement and a stable grip.",
                    "Movimiento de hombro sin dolor y agarre estable.",
                    "Moviment d'espatlla sense dolor i agafada estable.",
                    "Movimento indolore della spalla e presa stabile.",
                ),
            ),
        )

    private val VERTICAL_PULL =
        DetailTemplate(
            four(
                "{name} pulls the body or a load downward along a vertical path using shoulder-blade control and elbow flexion.",
                "{name} tracciona el cuerpo o una carga por un eje vertical mediante control escapular y flexión del codo.",
                "{name} tracciona el cos o una càrrega per un eix vertical amb control escapular i flexió del colze.",
                "{name} tira il corpo o un carico lungo un asse verticale usando controllo scapolare e flessione del gomito.",
            ),
            four(
                "Choose a secure grip and a safe hanging or seated position; establish the planned range before starting.",
                "Elige un agarre seguro y una posición estable; establece el rango antes de empezar.",
                "Tria una agafada segura i una posició estable; estableix el rang abans de començar.",
                "Scegli una presa sicura e una posizione stabile; stabilisci l'ampiezza prima di iniziare.",
            ),
            listOf(
                four(
                    "Set the shoulders away from the ears and brace the trunk.",
                    "Separa los hombros de las orejas y activa el tronco.",
                    "Separa les espatlles de les orelles i activa el tronc.",
                    "Allontana le spalle dalle orecchie e attiva il tronco.",
                ),
                four(
                    "Begin the pull by drawing the shoulder blades and elbows in the planned direction.",
                    "Inicia la tracción llevando escápulas y codos en la dirección prevista.",
                    "Inicia la tracció portant escàpules i colzes en la direcció prevista.",
                    "Inizia la trazione portando scapole e gomiti nella direzione prevista.",
                ),
                four(
                    "Reach the prescribed contact point or top position, then lower with control.",
                    "Alcanza el punto de contacto o la altura prescrita y baja con control.",
                    "Arriba al punt de contacte o l'altura prescrita i baixa amb control.",
                    "Raggiungi il punto di contatto o la posizione prescritta, poi scendi con controllo.",
                ),
            ),
            listOf(
                four(
                    "Start every repetition from active shoulders, not a relaxed end range.",
                    "Empieza cada repetición con hombros activos, no colgados sin control.",
                    "Comença cada repetició amb espatlles actives, no penjades sense control.",
                    "Inizia ogni ripetizione con le spalle attive, non in sospensione passiva.",
                ),
                four(
                    "Keep the neck long and use the full controlled return.",
                    "Mantén el cuello largo y completa el retorno.",
                    "Mantén el coll llarg i completa el retorn.",
                    "Mantieni il collo lungo e completa il ritorno.",
                ),
            ),
            listOf(
                four(
                    "Do not kick, swing or crane the neck unless the workout explicitly requires that technique.",
                    "No impulses con patadas, balanceo o cuello salvo que la técnica lo indique.",
                    "No facis impuls amb cames, balanceig o coll tret que la tècnica ho indiqui.",
                    "Non slanciare gambe o collo salvo che la tecnica lo richieda.",
                ),
                four(
                    "Do not release the grip or shoulders at the bottom without control.",
                    "No relajes agarre u hombros al final sin control.",
                    "No relaxis agafada o espatlles al final sense control.",
                    "Non rilasciare presa o spalle in basso senza controllo.",
                ),
            ),
            four(
                "Exhale through the strongest part of the pull; inhale on the lowering.",
                "Espira durante la tracción más intensa; inspira al bajar.",
                "Expira durant la tracció més intensa; inspira en baixar.",
                "Espira nella fase più intensa della trazione; inspira durante la discesa.",
            ),
            listOf(
                four(
                    "Secure overhead grip or an appropriately assisted/scaled pulling option.",
                    "Agarre superior seguro o una tracción asistida adecuada.",
                    "Agafada superior segura o una tracció assistida adequada.",
                    "Presa sicura sopra la testa o un'opzione assistita adeguata.",
                ),
            ),
        )

    private val OLYMPIC =
        DetailTemplate(
            four(
                "{name} is a multi-phase lift that links a controlled start, fast extension and a stable receiving position.",
                "{name} es un levantamiento por fases que une un inicio controlado, una extensión rápida y una recepción estable.",
                "{name} és un aixecament per fases que uneix un inici controlat, una extensió ràpida i una recepció estable.",
                "{name} è un sollevamento a fasi che unisce partenza controllata, estensione rapida e posizione di ricezione stabile.",
            ),
            four(
                "Use a light, suitable implement, clear lifting space and a stable receiving area. Practice each phase before adding load.",
                "Usa una carga ligera y adecuada, despeja el espacio y practica las fases antes de cargar.",
                "Fes servir una càrrega lleugera i adequada, deixa espai lliure i practica les fases abans de carregar.",
                "Usa un carico leggero e adatto, libera lo spazio e prova le fasi prima di aumentare il carico.",
            ),
            listOf(
                four(
                    "Set the start grip and back position without pulling the bar away from the planned path.",
                    "Fija agarre y espalda inicial sin separar la barra de la trayectoria.",
                    "Fixa agafada i esquena inicial sense allunyar la barra de la trajectòria.",
                    "Imposta presa e schiena senza allontanare il bilanciere dal percorso.",
                ),
                four(
                    "Lift smoothly through the first positions, then accelerate at the prescribed extension.",
                    "Levanta con suavidad por las primeras posiciones y acelera en la extensión indicada.",
                    "Aixeca amb suavitat per les primeres posicions i accelera a l'extensió indicada.",
                    "Solleva con fluidità nelle prime posizioni, poi accelera nell'estensione prescritta.",
                ),
                four(
                    "Move under or around the implement and receive it in the named position.",
                    "Pasa debajo o alrededor del implemento y recíbelo en la posición indicada.",
                    "Passa sota o al voltant de l'implement i rep-lo a la posició indicada.",
                    "Muoviti sotto o intorno all'attrezzo e ricevilo nella posizione prevista.",
                ),
                four(
                    "Stand or complete the overhead phase with balance before lowering safely.",
                    "Ponte de pie o completa la fase superior con equilibrio antes de bajar con seguridad.",
                    "Posa't dempeus o completa la fase superior amb equilibri abans de baixar amb seguretat.",
                    "Alzati o completa la fase sopra la testa in equilibrio prima di abbassare in sicurezza.",
                ),
            ),
            listOf(
                four(
                    "Keep the load close and finish the lower-body extension before the arm action.",
                    "Mantén la carga cerca y completa la extensión de piernas antes de la acción de brazos.",
                    "Mantén la càrrega a prop i completa l'extensió de cames abans de l'acció de braços.",
                    "Mantieni il carico vicino e completa l'estensione delle gambe prima dell'azione delle braccia.",
                ),
                four(
                    "Choose consistency and position quality over speed.",
                    "Prioriza consistencia y posición a la velocidad.",
                    "Prioritza consistència i posició per sobre de la velocitat.",
                    "Dai priorità a costanza e posizione rispetto alla velocità.",
                ),
            ),
            listOf(
                four(
                    "Do not turn the pull into an arm-only lift or chase the implement forward.",
                    "No conviertas el tirón en un trabajo solo de brazos ni persigas el implemento hacia delante.",
                    "No converteixis l'estirada en un treball només de braços ni persegueixis l'implement cap endavant.",
                    "Non trasformare la tirata in un lavoro solo di braccia e non inseguire l'attrezzo in avanti.",
                ),
                four(
                    "Do not add load until the receive and safe lowering are repeatable.",
                    "No añadas carga hasta repetir la recepción y la bajada segura.",
                    "No afegeixis càrrega fins a repetir la recepció i la baixada segura.",
                    "Non aggiungere carico finché ricezione e discesa sicura non sono ripetibili.",
                ),
            ),
            four(
                "Breathe and brace for the pull, then reset and breathe before the next fast rep.",
                "Respira y estabiliza antes del tirón; recupera la respiración antes de la siguiente repetición.",
                "Respira i estabilitza abans de l'estirada; recupera la respiració abans de la repetició següent.",
                "Inspira e stabilizza prima della tirata; recupera il respiro prima della ripetizione successiva.",
            ),
            listOf(
                four(
                    "Coach-led practice with an unloaded or light implement and controlled front, back and overhead positions.",
                    "Práctica guiada con implemento descargado o ligero y posiciones controladas.",
                    "Pràctica guiada amb implement descarregat o lleuger i posicions controlades.",
                    "Pratica guidata con attrezzo scarico o leggero e posizioni controllate.",
                ),
            ),
        )

    private val CORE =
        DetailTemplate(
            four(
                "{name} challenges trunk position through controlled flexion, extension, anti-rotation or resisted limb movement.",
                "{name} desafía la posición del tronco mediante flexión, extensión, antirrotación " +
                    "o movimiento de extremidades resistido.",
                "{name} desafia la posició del tronc mitjançant flexió, extensió, antirrotació o moviment resistit d'extremitats.",
                "{name} mette alla prova la posizione del tronco con flessione, estensione, antirotazione " +
                    "o movimento degli arti contro resistenza.",
            ),
            four(
                "Position the spine, pelvis and limb start points in a stable, pain-free range.",
                "Coloca columna, pelvis y extremidades en un rango estable y sin dolor.",
                "Col·loca columna, pelvis i extremitats en un rang estable i sense dolor.",
                "Posiziona colonna, bacino e arti in un'ampiezza stabile e indolore.",
            ),
            listOf(
                four(
                    "Brace the trunk while keeping normal contact points stable.",
                    "Activa el tronco manteniendo estables los puntos de apoyo.",
                    "Activa el tronc mantenint estables els punts de suport.",
                    "Stabilizza il tronco mantenendo fermi i punti d'appoggio.",
                ),
                four(
                    "Perform the intended trunk or limb action without losing alignment.",
                    "Realiza la acción prevista sin perder la alineación.",
                    "Realitza l'acció prevista sense perdre l'alineació.",
                    "Esegui l'azione prevista senza perdere l'allineamento.",
                ),
                four(
                    "Return slowly to the start and breathe before the next rep.",
                    "Vuelve despacio al inicio y respira antes de repetir.",
                    "Torna a poc a poc a l'inici i respira abans de repetir.",
                    "Torna lentamente all'inizio e respira prima di ripetere.",
                ),
            ),
            listOf(
                four(
                    "Move the smallest segment needed for the target action.",
                    "Mueve el segmento mínimo necesario para la acción objetivo.",
                    "Mou el segment mínim necessari per a l'acció objectiu.",
                    "Muovi il segmento minimo necessario per l'azione bersaglio.",
                ),
                four(
                    "Keep the pelvis quiet unless the movement explicitly requires hip motion.",
                    "Mantén la pelvis quieta salvo que el movimiento requiera mover la cadera.",
                    "Mantén la pelvis quieta tret que el moviment requereixi moure el maluc.",
                    "Mantieni fermo il bacino salvo che il movimento richieda l'azione dell'anca.",
                ),
            ),
            listOf(
                four(
                    "Do not pull with the neck or hold the breath to force range.",
                    "No tires del cuello ni aguantes la respiración para ganar rango.",
                    "No estiris del coll ni aguantis la respiració per guanyar rang.",
                    "Non tirare il collo né trattenere il respiro per aumentare l'ampiezza.",
                ),
                four(
                    "Do not turn shaking or losing position into extra repetitions.",
                    "No cuentes repeticiones cuando pierdes la posición.",
                    "No comptis repeticions quan perds la posició.",
                    "Non contare ripetizioni se perdi la posizione.",
                ),
            ),
            four(
                "Keep breathing behind the brace; exhale on the hardest part or at the controlled finish.",
                "Respira manteniendo la activación; espira en la parte más difícil o al terminar.",
                "Respira mantenint l'activació; expira a la part més difícil o en acabar.",
                "Respira mantenendo la stabilità; espira nella parte più difficile o alla fine.",
            ),
            listOf(
                four(
                    "Pain-free trunk control with a supported plank, bridge or dead-bug variation.",
                    "Control de tronco sin dolor con una variante apoyada.",
                    "Control de tronc sense dolor amb una variant recolzada.",
                    "Controllo del tronco indolore con una variante supportata.",
                ),
            ),
        )

    private val ISOLATION =
        DetailTemplate(
            four(
                "{name} isolates a chosen joint action while the surrounding body stays stable.",
                "{name} aísla una acción articular concreta mientras el resto del cuerpo se mantiene estable.",
                "{name} aïlla una acció articular concreta mentre la resta del cos es manté estable.",
                "{name} isola una specifica azione articolare mentre il resto del corpo resta stabile.",
            ),
            four(
                "Adjust the machine, support or grip so the working joint can move freely without loading an extreme range.",
                "Ajusta máquina, apoyo o agarre para mover la articulación sin forzar rangos extremos.",
                "Ajusta màquina, suport o agafada perquè l'articulació es mogui sense forçar rangs extrems.",
                "Regola macchina, supporto o presa affinché l'articolazione si muova senza estremi.",
            ),
            listOf(
                four(
                    "Lock the non-working joints into a stable start.",
                    "Fija las articulaciones que no trabajan en una posición estable.",
                    "Fixa les articulacions que no treballen en una posició estable.",
                    "Blocca in una posizione stabile le articolazioni che non lavorano.",
                ),
                four(
                    "Move the target joint through its controlled working range.",
                    "Mueve la articulación objetivo por su rango controlado.",
                    "Mou l'articulació objectiu pel seu rang controlat.",
                    "Muovi l'articolazione bersaglio nell'ampiezza controllata.",
                ),
                four(
                    "Pause when the target muscle is loaded, then lower without momentum.",
                    "Para cuando el músculo objetivo esté cargado y baja sin impulso.",
                    "Atura't quan el múscul objectiu estigui carregat i baixa sense impuls.",
                    "Fermati con il muscolo bersaglio caricato, poi abbassa senza slancio.",
                ),
            ),
            listOf(
                four(
                    "Choose a load that lets the target joint move, not the whole body.",
                    "Elige una carga que mueva la articulación objetivo, no todo el cuerpo.",
                    "Tria una càrrega que mogui l'articulació objectiu, no tot el cos.",
                    "Scegli un carico che muova l'articolazione bersaglio, non tutto il corpo.",
                ),
                four(
                    "Match both sides for range and tempo.",
                    "Iguala ambos lados en rango y tempo.",
                    "Iguala els dos costats en rang i tempo.",
                    "Esegui entrambi i lati con stessa ampiezza e tempo.",
                ),
            ),
            listOf(
                four(
                    "Do not swing or use a larger joint to replace the target action.",
                    "No balancees ni uses una articulación mayor para sustituir la acción objetivo.",
                    "No balancegis ni usis una articulació major per substituir l'acció objectiu.",
                    "Non oscillare né usare un'articolazione più grande per sostituire l'azione bersaglio.",
                ),
                four(
                    "Do not force lockout or end range when the joint is uncomfortable.",
                    "No fuerces bloqueo o rango final si la articulación está incómoda.",
                    "No forcis bloqueig o rang final si l'articulació està incòmoda.",
                    "Non forzare blocco o fine corsa se l'articolazione è in fastidio.",
                ),
            ),
            four(
                "Exhale through the loaded contraction and inhale during the return.",
                "Espira durante la contracción e inspira en la vuelta.",
                "Expira durant la contracció i inspira en el retorn.",
                "Espira nella contrazione e inspira nel ritorno.",
            ),
            listOf(
                four(
                    "Pain-free joint motion and a stable supported setup.",
                    "Movimiento articular sin dolor y una posición estable.",
                    "Moviment articular sense dolor i una posició estable.",
                    "Movimento articolare indolore e posizione stabile.",
                ),
            ),
        )

    private val JUMP =
        DetailTemplate(
            four(
                "{name} combines a controlled take-off, airborne phase and deliberate landing or rope timing.",
                "{name} combina un despegue controlado, una fase aérea y un aterrizaje o cadencia deliberados.",
                "{name} combina un enlairament controlat, una fase aèria i un aterratge o cadència deliberats.",
                "{name} combina stacco controllato, fase aerea e atterraggio o ritmo deliberato.",
            ),
            four(
                "Use clear, non-slip space and select a height or pace that allows a quiet landing.",
                "Usa espacio despejado y antideslizante; elige altura o ritmo que permita aterrizar suave.",
                "Fes servir espai lliure i antilliscant; tria alçada o ritme que permeti aterrar suau.",
                "Usa spazio libero e antiscivolo; scegli altezza o ritmo che consentano un atterraggio morbido.",
            ),
            listOf(
                four(
                    "Set a balanced athletic position and load the feet.",
                    "Colócate en una posición atlética equilibrada y carga los pies.",
                    "Situa't en una posició atlètica equilibrada i carrega els peus.",
                    "Assumi una posizione atletica stabile e carica i piedi.",
                ),
                four(
                    "Create the intended upward or rhythmic impulse without rushing the start.",
                    "Genera el impulso previsto sin precipitar el inicio.",
                    "Genera l'impuls previst sense precipitar l'inici.",
                    "Crea l'impulso previsto senza affrettare la partenza.",
                ),
                four(
                    "Land softly, absorb the force and re-establish balance before continuing.",
                    "Aterriza suave, absorbe la fuerza y recupera el equilibrio antes de continuar.",
                    "Aterra suau, absorbeix la força i recupera l'equilibri abans de continuar.",
                    "Atterra morbido, assorbi la forza e ristabilisci l'equilibrio prima di continuare.",
                ),
            ),
            listOf(
                four(
                    "Let the knees and hips share the landing demand.",
                    "Reparte la carga del aterrizaje entre rodillas y caderas.",
                    "Reparteix la càrrega de l'aterratge entre genolls i malucs.",
                    "Distribuisci il carico dell'atterraggio fra ginocchia e anche.",
                ),
                four(
                    "Keep the landing quiet and the next take-off intentional.",
                    "Aterriza en silencio y decide cada nuevo despegue.",
                    "Aterra en silenci i decideix cada nou enlairament.",
                    "Atterra in silenzio e programma ogni nuovo stacco.",
                ),
            ),
            listOf(
                four(
                    "Do not jump onto an obstacle you cannot step down from safely.",
                    "No saltes a un obstáculo del que no puedas bajar con seguridad.",
                    "No saltis a un obstacle del qual no puguis baixar amb seguretat.",
                    "Non saltare su un ostacolo da cui non sai scendere in sicurezza.",
                ),
                four(
                    "Do not continue when landings become noisy, collapsed or off-balance.",
                    "No continúes si los aterrizajes son ruidosos, hundidos o inestables.",
                    "No continuïs si els aterratges són sorollosos, enfonsats o inestables.",
                    "Non continuare se gli atterraggi diventano rumorosi, collassati o instabili.",
                ),
            ),
            four(
                "Breathe rhythmically; exhale around the take-off or every few repetitions.",
                "Respira con ritmo; espira alrededor del despegue o cada pocas repeticiones.",
                "Respira amb ritme; expira al voltant de l'enlairament o cada poques repeticions.",
                "Respira con ritmo; espira intorno allo stacco o ogni poche ripetizioni.",
            ),
            listOf(
                four(
                    "Controlled bodyweight jump, landing mechanics and clear floor space.",
                    "Salto sin carga controlado, aterrizaje y espacio libre.",
                    "Salt sense càrrega controlat, aterratge i espai lliure.",
                    "Salto a corpo libero controllato, atterraggio e spazio libero.",
                ),
            ),
        )

    private val CARRY =
        DetailTemplate(
            four(
                "{name} moves a load over distance while posture, grip and stride remain consistent.",
                "{name} desplaza una carga mientras se conserva la postura, el agarre y la zancada.",
                "{name} desplaça una càrrega mentre es conserva la postura, l'agafada i la gambada.",
                "{name} sposta un carico mantenendo coerenti postura, presa e passo.",
            ),
            four(
                "Lift the implement into the intended carry position and clear the route.",
                "Coloca el implemento en la posición de transporte indicada y despeja el recorrido.",
                "Col·loca l'implement a la posició de transport indicada i deixa lliure el recorregut.",
                "Porta l'attrezzo nella posizione di trasporto prescritta e libera il percorso.",
            ),
            listOf(
                four(
                    "Brace and establish a tall, balanced stance before walking.",
                    "Activa el tronco y adopta una postura alta y estable antes de caminar.",
                    "Activa el tronc i adopta una postura alta i estable abans de caminar.",
                    "Stabilizza il tronco e assumi una posizione eretta prima di camminare.",
                ),
                four(
                    "Use short, controlled steps and keep the load away from obstacles.",
                    "Da pasos cortos y controlados manteniendo la carga lejos de obstáculos.",
                    "Fes passos curts i controlats mantenint la càrrega lluny d'obstacles.",
                    "Usa passi corti e controllati tenendo il carico lontano dagli ostacoli.",
                ),
                four(
                    "Stop at the planned distance and lower the implement with the same control used to pick it up.",
                    "Para en la distancia prevista y baja el implemento con control.",
                    "Para a la distància prevista i baixa l'implement amb control.",
                    "Fermati alla distanza prevista e abbassa l'attrezzo con controllo.",
                ),
            ),
            listOf(
                four(
                    "Walk tall and make each step repeatable.",
                    "Camina erguido y repite el mismo patrón de paso.",
                    "Camina dret i repeteix el mateix patró de pas.",
                    "Cammina eretto e ripeti lo stesso schema di passo.",
                ),
                four(
                    "Turn only in clear space; keep the load from swinging.",
                    "Gira solo en espacio libre; evita que la carga oscile.",
                    "Gira només en espai lliure; evita que la càrrega oscil·li.",
                    "Gira solo nello spazio libero; evita che il carico oscilli.",
                ),
            ),
            listOf(
                four(
                    "Do not lean to compensate for an uneven load.",
                    "No te inclines para compensar una carga desigual.",
                    "No t'inclinis per compensar una càrrega desigual.",
                    "Non inclinarti per compensare un carico asimmetrico.",
                ),
                four(
                    "Do not carry through people, equipment or an unsafe turn.",
                    "No transportes entre personas o material ni gires en un punto inseguro.",
                    "No transportis entre persones o material ni giris en un punt insegur.",
                    "Non trasportare tra persone o attrezzi né girare in un punto insicuro.",
                ),
            ),
            four(
                "Breathe in short cycles without losing trunk pressure; reset if grip or posture fails.",
                "Respira en ciclos cortos sin perder estabilidad; reinicia si falla agarre o postura.",
                "Respira en cicles curts sense perdre estabilitat; reinicia si falla l'agafada o la postura.",
                "Respira con cicli brevi senza perdere stabilità; riparti se cedono presa o postura.",
            ),
            listOf(
                four(
                    "Safe loaded lift, short controlled carry and enough space to turn.",
                    "Levantamiento cargado seguro, transporte corto y espacio para girar.",
                    "Aixecament carregat segur, transport curt i espai per girar.",
                    "Sollevamento caricato sicuro, trasporto breve e spazio per girare.",
                ),
            ),
        )

    private val SLED =
        DetailTemplate(
            four(
                "{name} drives or draws a sled along a defined path with repeated force applied through the floor or rope.",
                "{name} impulsa o arrastra un trineo por un recorrido definido con fuerza repetida contra el suelo o la cuerda.",
                "{name} empeny o arrossega un trineu per un recorregut definit amb força repetida contra el terra o la corda.",
                "{name} spinge o trascina una slitta lungo un percorso definito applicando forza ripetuta al suolo o alla corda.",
            ),
            four(
                "Check that the sled path, rope and load are clear; match the handle or rope height to the variation.",
                "Comprueba recorrido, cuerda y carga; ajusta la altura del agarre.",
                "Comprova recorregut, corda i càrrega; ajusta l'altura de l'agafada.",
                "Controlla percorso, fune e carico; adatta l'altezza della presa.",
            ),
            listOf(
                four(
                    "Adopt a strong lean with the feet planted and the trunk braced.",
                    "Adopta una inclinación estable con los pies plantados y el tronco activo.",
                    "Adopta una inclinació estable amb els peus plantats i el tronc actiu.",
                    "Assumi una inclinazione stabile con i piedi piantati e il tronco attivo.",
                ),
                four(
                    "Drive each step or hand pull through a stable contact point.",
                    "Empuja cada paso o tiro de mano desde un punto de apoyo estable.",
                    "Empeny cada pas o estirada de mà des d'un punt de suport estable.",
                    "Spingi ogni passo o trazione della mano da un punto di contatto stabile.",
                ),
                four(
                    "Keep the route and rope organized until the prescribed distance is complete.",
                    "Mantén ordenados el recorrido y la cuerda hasta completar la distancia.",
                    "Mantén ordenats el recorregut i la corda fins a completar la distància.",
                    "Mantieni ordinati percorso e fune fino al completamento della distanza.",
                ),
            ),
            listOf(
                four(
                    "Use small repeatable steps and keep pressure moving forward.",
                    "Usa pasos cortos y repetibles y mantén la presión hacia delante.",
                    "Fes passos curts i repetibles i mantén la pressió cap endavant.",
                    "Usa passi brevi e ripetibili mantenendo la pressione in avanti.",
                ),
                four(
                    "Keep the trunk braced rather than letting the hips hang.",
                    "Mantén el tronco estable en vez de dejar caer las caderas.",
                    "Mantén el tronc estable en lloc de deixar caure els malucs.",
                    "Tieni il tronco stabile invece di lasciare cadere le anche.",
                ),
            ),
            listOf(
                four(
                    "Do not stop the sled by placing body parts in its path.",
                    "No detengas el trineo poniendo partes del cuerpo en su trayectoria.",
                    "No aturis el trineu posant parts del cos a la trajectòria.",
                    "Non fermare la slitta mettendo il corpo sul percorso.",
                ),
                four(
                    "Do not let the rope cross feet or become tangled.",
                    "No dejes que la cuerda cruce los pies ni se enrede.",
                    "No deixis que la corda creui els peus ni s'emboliqui.",
                    "Non lasciare che la fune incroci i piedi o si annodi.",
                ),
            ),
            four(
                "Breathe in short, controlled cycles and recover fully at the finish.",
                "Respira en ciclos cortos y recupera al finalizar.",
                "Respira en cicles curts i recupera en acabar.",
                "Respira con cicli brevi e recupera al traguardo.",
            ),
            listOf(
                four(
                    "Stable leaning steps or pulling mechanics and clear safe access to the sled.",
                    "Pasos inclinados o tirones estables y acceso seguro al trineo.",
                    "Passos inclinats o estirades estables i accés segur al trineu.",
                    "Passi inclinati o trazioni stabili e accesso sicuro alla slitta.",
                ),
            ),
        )

    private val RUN =
        DetailTemplate(
            four(
                "{name} is a paced running, walking or movement drill measured by distance, time or prescribed effort.",
                "{name} es una carrera, caminata o drill medido por distancia, tiempo o esfuerzo indicado.",
                "{name} és una cursa, caminada o exercici mesurat per distància, temps o esforç indicat.",
                "{name} è una corsa, camminata o esercizio misurato tramite distanza, tempo o sforzo prescritto.",
            ),
            four(
                "Choose safe terrain and footwear, warm up gradually and set the device or interval target before starting.",
                "Elige terreno y calzado seguros, calienta progresivamente y configura el objetivo.",
                "Tria terreny i calçat segurs, escalfa progressivament i configura l'objectiu.",
                "Scegli terreno e calzature sicure, riscaldati gradualmente e imposta l'obiettivo.",
            ),
            listOf(
                four(
                    "Start at an easy rhythm and settle into relaxed posture.",
                    "Empieza con ritmo suave y adopta una postura relajada.",
                    "Comença amb ritme suau i adopta una postura relaxada.",
                    "Parti con un ritmo facile e una postura rilassata.",
                ),
                four(
                    "Build toward the prescribed pace, cadence or drill focus without sudden surges.",
                    "Ajusta el ritmo, cadencia o foco técnico sin aceleraciones bruscas.",
                    "Ajusta el ritme, la cadència o el focus tècnic sense acceleracions brusques.",
                    "Raggiungi ritmo, cadenza o focus tecnico prescritti senza scatti improvvisi.",
                ),
                four(
                    "Hold the line, finish at the target and reduce speed gradually.",
                    "Mantén la trayectoria, termina en el objetivo y reduce la velocidad poco a poco.",
                    "Mantén la trajectòria, acaba a l'objectiu i redueix la velocitat a poc a poc.",
                    "Mantieni la traiettoria, completa l'obiettivo e rallenta gradualmente.",
                ),
            ),
            listOf(
                four(
                    "Run tall without forcing stride length; land under the body.",
                    "Corre erguido sin forzar la zancada; aterriza bajo el cuerpo.",
                    "Corre dret sense forçar la gambada; aterra sota el cos.",
                    "Corri eretto senza forzare il passo; atterra sotto il corpo.",
                ),
                four(
                    "Use effort cues when pace is affected by heat, hills or fatigue.",
                    "Usa la percepción de esfuerzo si clima, cuestas o fatiga alteran el ritmo.",
                    "Fes servir la percepció d'esforç si clima, pujades o fatiga alteren el ritme.",
                    "Usa la percezione dello sforzo se clima, salite o fatica cambiano il passo.",
                ),
            ),
            listOf(
                four(
                    "Do not start a hard interval without a progressive warm-up.",
                    "No empieces un intervalo fuerte sin calentar.",
                    "No comencis un interval intens sense escalfar.",
                    "Non iniziare un intervallo intenso senza riscaldamento.",
                ),
                four(
                    "Do not chase pace at the cost of form or safe footing.",
                    "No busques ritmo a costa de técnica o suelo seguro.",
                    "No busquis ritme a costa de tècnica o terra segur.",
                    "Non inseguire il passo a scapito della tecnica o del terreno sicuro.",
                ),
            ),
            four(
                "Use steady, conversational breathing at easy intensity and shorten cycles only for harder efforts.",
                "Respira de forma estable y conversacional en suave; acorta los ciclos solo en esfuerzos fuertes.",
                "Respira de manera estable i conversacional en intensitat suau; escurça cicles només en esforços forts.",
                "Respira in modo stabile e conversazionale facile; accorcia i cicli solo negli sforzi intensi.",
            ),
            listOf(
                four(
                    "Ability to walk comfortably, use the chosen terrain safely and stop if symptoms appear.",
                    "Capacidad para caminar con comodidad y usar el terreno de forma segura.",
                    "Capacitat per caminar còmodament i usar el terreny de manera segura.",
                    "Capacità di camminare comodamente e usare il terreno in sicurezza.",
                ),
            ),
        )

    private val BIKE =
        DetailTemplate(
            four(
                "{name} uses a bicycle or stationary ergometer for controlled cadence, power or endurance work.",
                "{name} usa bicicleta o ergómetro para trabajar cadencia, potencia o resistencia.",
                "{name} fa servir bicicleta o ergòmetre per treballar cadència, potència o resistència.",
                "{name} usa una bicicletta o un ergometro per lavorare su cadenza, potenza o resistenza.",
            ),
            four(
                "Adjust saddle and controls, secure the feet and set resistance at the prescribed starting effort.",
                "Ajusta sillín y controles, fija los pies y selecciona la resistencia inicial.",
                "Ajusta seient i controls, fixa els peus i selecciona la resistència inicial.",
                "Regola sella e comandi, fissa i piedi e imposta la resistenza iniziale.",
            ),
            listOf(
                four(
                    "Begin with easy, smooth pedal circles.",
                    "Empieza con pedaladas suaves y circulares.",
                    "Comença amb pedalades suaus i circulars.",
                    "Inizia con pedalate facili e rotonde.",
                ),
                four(
                    "Build to the written cadence, resistance or interval effort.",
                    "Aumenta hasta la cadencia, resistencia o esfuerzo indicados.",
                    "Augmenta fins a la cadència, resistència o esforç indicats.",
                    "Raggiungi cadenza, resistenza o sforzo indicati.",
                ),
                four(
                    "Maintain posture through the effort and spin down before stopping.",
                    "Mantén la postura y baja la cadencia antes de parar.",
                    "Mantén la postura i baixa la cadència abans d'aturar-te.",
                    "Mantieni la postura e riduci la cadenza prima di fermarti.",
                ),
            ),
            listOf(
                four(
                    "Keep the knees tracking forward and pressure distributed through the pedal cycle.",
                    "Alinea las rodillas hacia delante y distribuye la presión en el ciclo.",
                    "Alinea els genolls cap endavant i distribueix la pressió en el cicle.",
                    "Allinea le ginocchia in avanti e distribuisci la pressione nel ciclo.",
                ),
                four(
                    "Change standing and seated positions deliberately, not because posture collapses.",
                    "Cambia de sentado a de pie de forma deliberada, no por perder la postura.",
                    "Canvia de seient a dempeus de manera deliberada, no per perdre postura.",
                    "Cambia seduto-in piedi in modo deliberato, non per un cedimento posturale.",
                ),
            ),
            listOf(
                four(
                    "Do not bounce in the saddle or grind in a resistance that stops cadence.",
                    "No rebotes en el sillín ni uses una resistencia que corte la cadencia.",
                    "No rebotes al seient ni usis una resistència que talli la cadència.",
                    "Non rimbalzare sulla sella né usare una resistenza che blocchi la cadenza.",
                ),
                four(
                    "Do not stop suddenly while the flywheel or bicycle is moving fast.",
                    "No pares de golpe con el volante o la bicicleta a velocidad.",
                    "No paris de cop amb el volant o la bicicleta en velocitat.",
                    "Non fermarti bruscamente mentre volano o bicicletta sono in moto.",
                ),
            ),
            four(
                "Keep an even breathing pattern at steady work and slow it during easy recovery.",
                "Respira de forma regular en trabajo estable y ralentiza en la recuperación.",
                "Respira de manera regular en treball estable i alenteix en la recuperació.",
                "Respira in modo regolare nel lavoro stabile e rallenta nel recupero.",
            ),
            listOf(
                four(
                    "Comfortable cycling posture and control of cadence, resistance and braking.",
                    "Postura cómoda, cadencia, resistencia y frenado controlados.",
                    "Postura còmoda, cadència, resistència i frenat controlats.",
                    "Postura ciclistica comoda e controllo di cadenza, resistenza e frenata.",
                ),
            ),
        )

    private val ROW =
        DetailTemplate(
            four(
                "{name} coordinates a rowing stroke or technical rowing drill through legs, trunk and arms.",
                "{name} coordina una palada de remo o drill técnico con piernas, tronco y brazos.",
                "{name} coordina una palada de rem o exercici tècnic amb cames, tronc i braços.",
                "{name} coordina una vogata o un esercizio tecnico attraverso gambe, tronco e braccia.",
            ),
            four(
                "Set the monitor, straps and handle, then check that the seat travels freely.",
                "Configura monitor y correas, sujeta el asa y comprueba que el asiento se mueve libremente.",
                "Configura monitor i corretges, agafa l'agafador i comprova que el seient es mou lliurement.",
                "Imposta monitor e cinghie, afferra l'impugnatura e controlla che il sedile scorra libero.",
            ),
            listOf(
                four(
                    "Catch with the shins near vertical and the arms long.",
                    "Llega al agarre con las tibias casi verticales y brazos largos.",
                    "Arriba a l'agafada amb les tíbies gairebé verticals i braços llargs.",
                    "Raggiungi l'attacco con tibie quasi verticali e braccia lunghe.",
                ),
                four(
                    "Drive through the legs before the torso and arms finish the stroke.",
                    "Empuja con las piernas antes de completar con tronco y brazos.",
                    "Empeny amb les cames abans de completar amb tronc i braços.",
                    "Spingi con le gambe prima di completare con tronco e braccia.",
                ),
                four(
                    "Recover by extending the arms, leaning the torso, then sliding the seat toward the catch.",
                    "Recupera extendiendo brazos, inclinando el torso y acercando el asiento al agarre.",
                    "Recupera estenent braços, inclinant el tors i acostant el seient a l'agafada.",
                    "Recupera estendendo le braccia, inclinando il torso e facendo scorrere il sedile verso l'attacco.",
                ),
            ),
            listOf(
                four(
                    "Think legs, body, arms on the drive and reverse that order on recovery.",
                    "Piensa piernas-cuerpo-brazos al empujar y en orden inverso al recuperar.",
                    "Pensa cames-cos-braços en empènyer i a l'inrevés en recuperar.",
                    "Pensa gambe-corpo-braccia nella spinta e nell'ordine inverso nel recupero.",
                ),
                four(
                    "Keep the chain level and the grip relaxed.",
                    "Mantén la cadena nivelada y el agarre relajado.",
                    "Mantén la cadena nivelada i l'agafada relaxada.",
                    "Mantieni la catena allineata e la presa rilassata.",
                ),
            ),
            listOf(
                four(
                    "Do not open the body before the legs drive.",
                    "No abras el tronco antes de empujar con las piernas.",
                    "No obris el tronc abans d'empènyer amb les cames.",
                    "Non aprire il tronco prima della spinta delle gambe.",
                ),
                four(
                    "Do not shoot the seat back without moving the handle and body together.",
                    "No lances el asiento atrás sin mover el asa y el cuerpo.",
                    "No llancis el seient enrere sense moure agafador i cos.",
                    "Non far scivolare il sedile senza muovere insieme impugnatura e corpo.",
                ),
            ),
            four(
                "Exhale on the drive and inhale during the return; lengthen the breathing at low rates.",
                "Espira en el empuje e inspira al volver; alarga la respiración a baja frecuencia.",
                "Expira en l'empenta i inspira en tornar; allarga la respiració a baixa freqüència.",
                "Espira nella spinta e inspira nel recupero; allunga il respiro alle cadenze basse.",
            ),
            listOf(
                four(
                    "Comfortable seat travel, foot setting and a coached sequence of the stroke.",
                    "Desplazamiento del asiento cómodo, pies fijados y secuencia guiada.",
                    "Desplaçament del seient còmode, peus fixats i seqüència guiada.",
                    "Scorrimento comodo del sedile, piedi fissati e sequenza guidata della vogata.",
                ),
            ),
        )

    private val SKI =
        DetailTemplate(
            four(
                "{name} uses the ski ergometer or handles for repeated diagonal or double-pole force transfer.",
                "{name} usa el ergómetro de esquí o asas para repetir una transferencia de fuerza diagonal o de doble bastón.",
                "{name} usa l'ergòmetre d'esquí o nanses per repetir una transferència de força diagonal o de doble bastó.",
                "{name} usa lo sci-ergometro o le maniglie per ripetere la trasmissione di forza diagonale o a doppio bastone.",
            ),
            four(
                "Check the monitor and handles, clear the floor and choose a stance with a stable foot base.",
                "Comprueba monitor y asas, despeja el suelo y adopta una base estable.",
                "Comprova monitor i nanses, deixa lliure el terra i adopta una base estable.",
                "Controlla monitor e maniglie, libera il pavimento e scegli una base stabile.",
            ),
            listOf(
                four(
                    "Reach tall with long arms without shrugging.",
                    "Alcanza arriba con brazos largos sin encoger los hombros.",
                    "Arriba a dalt amb braços llargs sense encongir les espatlles.",
                    "Raggiungi in alto con braccia lunghe senza alzare le spalle.",
                ),
                four(
                    "Drive the handles downward with hips and trunk before bending the arms.",
                    "Tira de las asas hacia abajo con caderas y tronco antes de flexionar los brazos.",
                    "Estira les nanses cap avall amb malucs i tronc abans de flexionar els braços.",
                    "Tira le maniglie verso il basso con anche e tronco prima di piegare le braccia.",
                ),
                four(
                    "Recover upward under control and reset the stance.",
                    "Recupera hacia arriba con control y restablece la postura.",
                    "Recupera cap amunt amb control i restableix la postura.",
                    "Recupera verso l'alto con controllo e ripristina la postura.",
                ),
            ),
            listOf(
                four(
                    "Use the trunk to connect the pull, not only the arms.",
                    "Conecta el tirón con el tronco, no solo con los brazos.",
                    "Connecta l'estirada amb el tronc, no només amb els braços.",
                    "Collega la trazione al tronco, non solo alle braccia.",
                ),
                four(
                    "Keep the return long and relaxed.",
                    "Mantén la vuelta larga y relajada.",
                    "Mantén el retorn llarg i relaxat.",
                    "Mantieni il ritorno lungo e rilassato.",
                ),
            ),
            listOf(
                four(
                    "Do not pull the handles so far back that balance or the next reach is lost.",
                    "No tires de las asas tan atrás que pierdas equilibrio o alcance.",
                    "No estiris les nanses tan enrere que perdis equilibri o abast.",
                    "Non tirare tanto indietro da perdere equilibrio o recupero.",
                ),
                four(
                    "Do not round over to force more power.",
                    "No te encorves para forzar más potencia.",
                    "No t'encorbis per forçar més potència.",
                    "Non curvarti per forzare più potenza.",
                ),
            ),
            four(
                "Exhale through the pull and inhale during the upward recovery.",
                "Espira al tirar e inspira al recuperar hacia arriba.",
                "Expira en estirar i inspira en recuperar cap amunt.",
                "Espira nella trazione e inspira nel recupero verso l'alto.",
            ),
            listOf(
                four(
                    "Comfortable overhead reach and controlled hinge-to-tall sequence.",
                    "Alcance superior cómodo y secuencia de bisagra controlada.",
                    "Abast superior còmode i seqüència de frontissa controlada.",
                    "Portata sopra la testa comoda e sequenza di cerniera controllata.",
                ),
            ),
        )

    private val SWIM =
        DetailTemplate(
            four(
                "{name} is a controlled swimming stroke or pool drill, performed for the stated distance or time.",
                "{name} es una brazada o ejercicio de piscina controlado para la distancia o tiempo indicados.",
                "{name} és una braçada o exercici de piscina controlat per a la distància o temps indicats.",
                "{name} è una bracciata o un esercizio in piscina controllato per distanza o tempo prescritti.",
            ),
            four(
                "Use supervised pool space, choose suitable equipment and confirm the lane is clear.",
                "Usa una piscina supervisada, el material adecuado y un carril libre.",
                "Fes servir una piscina supervisada, el material adequat i un carril lliure.",
                "Usa una piscina sorvegliata, attrezzatura adatta e una corsia libera.",
            ),
            listOf(
                four(
                    "Start with a relaxed, streamlined position.",
                    "Empieza con una posición relajada e hidrodinámica.",
                    "Comença amb una posició relaxada i hidrodinàmica.",
                    "Inizia con una posizione rilassata e idrodinamica.",
                ),
                four(
                    "Apply the stroke or drill in a repeatable rhythm.",
                    "Realiza la brazada o drill con ritmo repetible.",
                    "Realitza la braçada o exercici amb un ritme repetible.",
                    "Esegui la nuotata o l'esercizio con ritmo ripetibile.",
                ),
                four(
                    "Finish at the wall or distance mark and leave the lane clear.",
                    "Termina en la pared o marca de distancia y libera el carril.",
                    "Acaba a la paret o marca de distància i deixa lliure el carril.",
                    "Termina al bordo o al segnale di distanza e libera la corsia.",
                ),
            ),
            listOf(
                four(
                    "Keep the head and hips close to the water line prescribed by the stroke.",
                    "Mantén cabeza y caderas cerca de la línea de agua indicada.",
                    "Mantén cap i malucs prop de la línia d'aigua indicada.",
                    "Mantieni testa e anche vicino alla linea d'acqua prescritta.",
                ),
                four(
                    "Use long, controlled strokes rather than fighting the water.",
                    "Usa brazadas largas y controladas en vez de luchar contra el agua.",
                    "Fes braçades llargues i controlades en comptes de lluitar amb l'aigua.",
                    "Usa bracciate lunghe e controllate invece di lottare con l'acqua.",
                ),
            ),
            listOf(
                four(
                    "Do not cross the lane or push off into another swimmer.",
                    "No cruces el carril ni salgas contra otro nadador.",
                    "No creuis el carril ni surtis contra una altra persona.",
                    "Non attraversare la corsia né partire verso un altro nuotatore.",
                ),
                four(
                    "Do not continue a drill past comfortable breathing control.",
                    "No mantengas el drill si pierdes el control de la respiración.",
                    "No mantinguis l'exercici si perds el control de la respiració.",
                    "Non continuare l'esercizio oltre il controllo confortevole del respiro.",
                ),
            ),
            four(
                "Breathe to the side or in the pattern of the stroke; never force breath-holding beyond comfort.",
                "Respira lateralmente o según la brazada; no aguantes el aire más de lo cómodo.",
                "Respira lateralment o segons la braçada; no aguantis l'aire més del que sigui còmode.",
                "Respira lateralmente o secondo la nuotata; non trattenere il respiro oltre il comfort.",
            ),
            listOf(
                four(
                    "Basic water confidence, safe pool behavior and an appropriate flotation option when needed.",
                    "Confianza básica en el agua, normas de piscina y apoyo de flotación si hace falta.",
                    "Confiança bàsica a l'aigua, normes de piscina i suport de flotació si cal.",
                    "Confidenza di base in acqua, comportamento sicuro in piscina ed eventuale galleggiante.",
                ),
            ),
        )

    private val MOBILITY =
        DetailTemplate(
            four(
                "{name} uses a controlled mobility, activation or stretch pattern to prepare or cool down the relevant joints.",
                "{name} usa un patrón controlado de movilidad, activación o estiramiento para preparar o recuperar las articulaciones.",
                "{name} usa un patró controlat de mobilitat, activació o estirament per preparar o recuperar les articulacions.",
                "{name} usa uno schema controllato di mobilità, attivazione o allungamento per preparare o recuperare le articolazioni.",
            ),
            four(
                "Choose a stable floor position and a range that feels smooth, supported and pain-free.",
                "Elige una posición estable y un rango suave, apoyado y sin dolor.",
                "Tria una posició estable i un rang suau, recolzat i sense dolor.",
                "Scegli una posizione stabile e un'ampiezza fluida, supportata e indolore.",
            ),
            listOf(
                four(
                    "Move slowly into the named position.",
                    "Entra despacio en la posición indicada.",
                    "Entra a poc a poc a la posició indicada.",
                    "Entra lentamente nella posizione indicata.",
                ),
                four(
                    "Explore the joint range with relaxed breathing and no bouncing.",
                    "Explora el rango con respiración relajada y sin rebotes.",
                    "Explora el rang amb respiració relaxada i sense rebots.",
                    "Esplora l'ampiezza con respiro rilassato e senza rimbalzi.",
                ),
                four(
                    "Return to neutral and repeat only if the movement stays comfortable.",
                    "Vuelve a neutro y repite solo si sigue siendo cómodo.",
                    "Torna a neutre i repeteix només si continua sent còmode.",
                    "Torna in posizione neutra e ripeti solo se il movimento resta confortevole.",
                ),
            ),
            listOf(
                four(
                    "Let ease and control determine range, not depth targets.",
                    "Que la comodidad y el control determinen el rango.",
                    "Que la comoditat i el control determinin el rang.",
                    "Lascia che comfort e controllo determino l'ampiezza.",
                ),
                four(
                    "Use support when balance is the limiting factor.",
                    "Usa apoyo si el equilibrio limita el ejercicio.",
                    "Fes servir suport si l'equilibri limita l'exercici.",
                    "Usa un supporto se l'equilibrio limita l'esercizio.",
                ),
            ),
            listOf(
                four(
                    "Do not bounce, force or hold into sharp pain.",
                    "No rebotes, fuerces ni mantengas si aparece dolor agudo.",
                    "No rebotis, forcis ni mantinguis si apareix dolor agut.",
                    "Non rimbalzare, forzare o mantenere in caso di dolore acuto.",
                ),
                four(
                    "Do not treat mobility work as a maximum-range test.",
                    "No conviertas la movilidad en una prueba de rango máximo.",
                    "No converteixis la mobilitat en una prova de rang màxim.",
                    "Non trasformare la mobilità in un test di ampiezza massima.",
                ),
            ),
            four(
                "Breathe slowly and continuously; lengthen the exhale while entering or holding the position.",
                "Respira lento y continuo; alarga la espiración al entrar o mantener.",
                "Respira lent i continu; allarga l'expiració en entrar o mantenir.",
                "Respira lentamente e senza interruzioni; allunga l'espirazione entrando o mantenendo la posizione.",
            ),
            listOf(
                four(
                    "Stable support and a pain-free range for the involved joint.",
                    "Apoyo estable y rango sin dolor para la articulación implicada.",
                    "Suport estable i rang sense dolor per a l'articulació implicada.",
                    "Supporto stabile e ampiezza indolore per l'articolazione coinvolta.",
                ),
            ),
        )

    private val FULL_BODY =
        DetailTemplate(
            four(
                "{name} combines several movement phases into one repeatable sequence for the legs, trunk and upper body.",
                "{name} combina varias fases en una secuencia repetible para piernas, tronco y parte superior.",
                "{name} combina diverses fases en una seqüència repetible per a cames, tronc i part superior.",
                "{name} combina diverse fasi in una sequenza ripetibile per gambe, tronco e parte superiore.",
            ),
            four(
                "Break the sequence into clear phases, set the implement or floor space and rehearse the transitions at low speed.",
                "Divide la secuencia en fases, prepara el material o suelo y practica las transiciones despacio.",
                "Divideix la seqüència en fases, prepara el material o terra i practica les transicions a poc a poc.",
                "Scomponi la sequenza in fasi, prepara attrezzo o spazio e prova le transizioni a bassa velocità.",
            ),
            listOf(
                four(
                    "Start each repetition from the written stable position.",
                    "Empieza cada repetición desde la posición estable indicada.",
                    "Comença cada repetició des de la posició estable indicada.",
                    "Inizia ogni ripetizione dalla posizione stabile prescritta.",
                ),
                four(
                    "Move through the linked phases in order without skipping the transition.",
                    "Completa las fases enlazadas en orden sin saltar la transición.",
                    "Completa les fases encadenades en ordre sense saltar la transició.",
                    "Completa le fasi collegate in ordine senza saltare la transizione.",
                ),
                four(
                    "Finish in balance and reset before starting the next repetition.",
                    "Termina en equilibrio y reinicia antes de repetir.",
                    "Acaba en equilibri i reinicia abans de repetir.",
                    "Termina in equilibrio e riparti prima di ripetere.",
                ),
            ),
            listOf(
                four(
                    "Treat accuracy and sequence as the first intensity controls.",
                    "Usa precisión y secuencia como primeros controles de intensidad.",
                    "Fes servir precisió i seqüència com a primers controls d'intensitat.",
                    "Usa precisione e sequenza come primi controlli dell'intensità.",
                ),
                four(
                    "Keep the implement close and the transition path clear.",
                    "Mantén el implemento cerca y el recorrido despejado.",
                    "Mantén l'implement a prop i el recorregut lliure.",
                    "Mantieni l'attrezzo vicino e il percorso libero.",
                ),
            ),
            listOf(
                four(
                    "Do not rush one phase so much that the next position breaks down.",
                    "No aceleres una fase hasta romper la siguiente posición.",
                    "No acceleris una fase fins a trencar la posició següent.",
                    "Non accelerare una fase al punto da compromettere la successiva.",
                ),
                four(
                    "Do not continue when control, breathing or landing quality falls away.",
                    "No sigas si se pierden control, respiración o calidad de aterrizaje.",
                    "No continuïs si es perden control, respiració o qualitat d'aterratge.",
                    "Non continuare se peggiorano controllo, respiro o atterraggio.",
                ),
            ),
            four(
                "Use small breaths between phases when possible and exhale through the demanding finish.",
                "Respira brevemente entre fases cuando sea posible y espira al terminar el esfuerzo.",
                "Respira breument entre fases quan sigui possible i expira en acabar l'esforç.",
                "Respira brevemente tra le fasi quando possibile ed espira nel finale impegnativo.",
            ),
            listOf(
                four(
                    "Each individual phase can be performed with control at the intended load and range.",
                    "Cada fase individual se puede realizar con control en la carga y rango previstos.",
                    "Cada fase individual es pot fer amb control a la càrrega i rang previstos.",
                    "Ogni fase può essere eseguita con controllo al carico e all'ampiezza previsti.",
                ),
            ),
        )

    private val REST =
        DetailTemplate(
            four(
                "{name} is a planned recovery interval between efforts; it does not prescribe an exercise repetition.",
                "{name} es un intervalo de recuperación planificado entre esfuerzos; no prescribe una repetición.",
                "{name} és un interval de recuperació planificat entre esforços; no prescriu una repetició.",
                "{name} è un intervallo di recupero pianificato fra gli sforzi; non prescrive una ripetizione.",
            ),
            four(
                "Move to a clear safe position and note the remaining interval before the next effort.",
                "Ve a una zona segura y mira el tiempo restante antes del siguiente esfuerzo.",
                "Ves a una zona segura i comprova el temps restant abans de l'esforç següent.",
                "Spostati in una zona sicura e controlla il tempo restante prima dello sforzo successivo.",
            ),
            listOf(
                four(
                    "Reduce movement and allow breathing to settle.",
                    "Reduce el movimiento y deja que se calme la respiración.",
                    "Redueix el moviment i deixa que es calmi la respiració.",
                    "Riduci il movimento e lascia calmare il respiro.",
                ),
                four(
                    "Prepare any equipment needed for the next interval.",
                    "Prepara el material necesario para el siguiente intervalo.",
                    "Prepara el material necessari per al següent interval.",
                    "Prepara l'attrezzatura necessaria per l'intervallo successivo.",
                ),
                four(
                    "Restart only when the timer and workout standard are ready.",
                    "Reinicia solo cuando estén listos el tiempo y el estándar.",
                    "Reinicia només quan el temps i l'estàndard estiguin preparats.",
                    "Riparti solo quando timer e standard dell'allenamento sono pronti.",
                ),
            ),
            listOf(
                four(
                    "Use the interval for recovery, not as another hidden working set.",
                    "Usa el intervalo para recuperar, no como otra serie oculta.",
                    "Fes servir l'interval per recuperar, no com una altra sèrie oculta.",
                    "Usa l'intervallo per recuperare, non come un'altra serie nascosta.",
                ),
                four(
                    "Keep the next setup simple and safe.",
                    "Mantén la siguiente preparación sencilla y segura.",
                    "Mantén la preparació següent simple i segura.",
                    "Mantieni semplice e sicura la preparazione successiva.",
                ),
            ),
            listOf(
                four(
                    "Do not block a path or sit where moving athletes or equipment can reach you.",
                    "No bloquees el paso ni te sientes donde pueda llegar material o gente en movimiento.",
                    "No bloquegis el pas ni et seguis on pugui arribar material o gent en moviment.",
                    "Non bloccare il passaggio né sederti dove passano persone o attrezzi in movimento.",
                ),
                four(
                    "Do not shorten the prescribed rest when technique or breathing has not recovered.",
                    "No acortes la recuperación prescrita si no se han recuperado técnica o respiración.",
                    "No escurcis la recuperació prescrita si no s'han recuperat tècnica o respiració.",
                    "Non accorciare il recupero prescritto se tecnica o respiro non si sono ripresi.",
                ),
            ),
            four(
                "Use slow, relaxed breathing without forcing a large breath or breath hold.",
                "Respira lento y relajado, sin forzar respiraciones grandes ni pausas.",
                "Respira lent i relaxat, sense forçar respiracions grans ni pauses.",
                "Respira lento e rilassato, senza forzare grandi respiri o apnee.",
            ),
            listOf(
                four(
                    "No special physical prerequisite; remain able to return to the next safe setup.",
                    "Sin prerrequisito físico especial; debes poder volver al siguiente punto seguro.",
                    "Sense requisit físic especial; cal poder tornar al punt segur següent.",
                    "Nessun prerequisito fisico speciale; sii in grado di tornare alla posizione successiva in sicurezza.",
                ),
            ),
        )
}
