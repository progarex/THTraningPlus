package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.WorkoutBlock
import kotlinx.serialization.Serializable

@Serializable
enum class RoutineGoal { CARDIO, STRENGTH, MIXED }

@Serializable
enum class RoutineFocus { UPPER, LOWER, FULL }

@Serializable
enum class RoutinePlace { INDOOR, OUTDOOR }

@Serializable
enum class RoutineEquipment { NONE, STATIONARY_BIKE, ROWER, TREADMILL, BICYCLE, DUMBBELLS, GYM_MACHINES, PULL_UP_BAR, BARBELL }

@Serializable
enum class RoutineIntensity { EASY, MODERATE, CHALLENGING }

enum class RoutineStep { GOAL, FOCUS, PLACE, EQUIPMENT, DURATION, INTENSITY, RESULTS }

/** Training method behind a suggestion; cardio methods are guided by effort (RPE), strength by % of 1RM or RPE. */
enum class RoutineKind { AEROBIC, FARTLEK, THRESHOLD, INTERVALS, STRENGTH, MIXED }

/** A barbell lift prescribed as a percentage of the user's one-repetition maximum. */
data class RoutineLift(val movement: String, val sets: Int, val reps: Int, val percent: Int)

@Serializable
data class RoutineAnswers(
    val goal: RoutineGoal? = null,
    val focus: RoutineFocus? = null,
    val place: RoutinePlace? = null,
    val equipment: RoutineEquipment? = null,
    val minutes: Int? = null,
    val intensity: RoutineIntensity? = null,
    val avoidImpact: Boolean = false,
) {
    fun withGoal(value: RoutineGoal): RoutineAnswers = if (goal == value) this else copy(goal = value, focus = null, equipment = null)

    fun withFocus(value: RoutineFocus): RoutineAnswers = if (focus == value) this else copy(focus = value, equipment = null)

    fun withPlace(value: RoutinePlace): RoutineAnswers = if (place == value) this else copy(place = value, equipment = null)

    fun answered(step: RoutineStep): Boolean =
        when (step) {
            RoutineStep.GOAL -> goal != null
            RoutineStep.FOCUS -> focus != null
            RoutineStep.PLACE -> place != null
            RoutineStep.EQUIPMENT -> equipment in RoutineSuggestions.equipmentOptions(this)
            RoutineStep.DURATION -> minutes in RoutineSuggestions.durations
            RoutineStep.INTENSITY -> intensity != null
            RoutineStep.RESULTS -> false
        }
}

enum class RoutineProblem { INCOMPLETE, INCOMPATIBLE, MISSING_MOVEMENTS, INVALID_DRAFT }

class RoutineSuggestionException(val problem: RoutineProblem) : IllegalArgumentException(problem.name)

data class RoutineSuggestion(
    val workout: LibraryWorkout,
    val variant: Int,
    val kind: RoutineKind,
    val summary: String,
    val warmUpMinutes: Int,
    val mainMinutes: Int,
    val coolDownMinutes: Int,
    val lifts: List<RoutineLift> = emptyList(),
)

private class Session(
    val blocks: List<WorkoutBlock>,
    val kind: RoutineKind,
    val summary: String,
    val minutes: Int,
    val lifts: List<RoutineLift> = emptyList(),
)

object RoutineSuggestions {
    const val VERSION = 2
    val durations = listOf(15, 20, 30, 45, 60)

    fun steps(goal: RoutineGoal?): List<RoutineStep> = RoutineStep.entries.filter { it != RoutineStep.FOCUS || goal != RoutineGoal.CARDIO }

    fun equipmentOptions(answers: RoutineAnswers): List<RoutineEquipment> =
        when {
            answers.goal == null || answers.place == null -> emptyList()
            answers.goal == RoutineGoal.CARDIO && answers.place == RoutinePlace.INDOOR ->
                listOf(RoutineEquipment.NONE, RoutineEquipment.STATIONARY_BIKE, RoutineEquipment.ROWER, RoutineEquipment.TREADMILL)
            answers.goal == RoutineGoal.CARDIO -> listOf(RoutineEquipment.NONE, RoutineEquipment.BICYCLE)
            answers.focus == null -> emptyList()
            answers.place == RoutinePlace.INDOOR ->
                listOf(RoutineEquipment.NONE, RoutineEquipment.DUMBBELLS, RoutineEquipment.BARBELL, RoutineEquipment.GYM_MACHINES)
            answers.focus == RoutineFocus.LOWER -> listOf(RoutineEquipment.NONE)
            else -> listOf(RoutineEquipment.NONE, RoutineEquipment.PULL_UP_BAR)
        }

    fun generate(
        answers: RoutineAnswers,
        movementKeys: Set<String>,
        language: AppLanguage,
    ): List<RoutineSuggestion> {
        val suggestions = compose(answers, language)
        if (suggestions.any { suggestion -> suggestion.workout.blocks.any { b -> b.items.any { it.movement !in movementKeys } } }) {
            throw RoutineSuggestionException(RoutineProblem.MISSING_MOVEMENTS)
        }
        suggestions.forEach { TrackingRules.validateCustom(it.workout, movementKeys) }
        return suggestions
    }

    /** Builds both variants without checking movement keys; the bundled catalogue is verified against the library by tests. */
    internal fun compose(
        answers: RoutineAnswers,
        language: AppLanguage,
    ): List<RoutineSuggestion> {
        val required = steps(answers.goal).filterNot { it == RoutineStep.RESULTS || it == RoutineStep.EQUIPMENT }
        if (required.any { !answers.answered(it) } || answers.equipment == null) {
            throw RoutineSuggestionException(RoutineProblem.INCOMPLETE)
        }
        if (answers.equipment !in equipmentOptions(answers) || answers.goal == RoutineGoal.CARDIO && answers.focus != null) {
            throw RoutineSuggestionException(RoutineProblem.INCOMPATIBLE)
        }
        return (0..1).map { create(answers, it, language) }
    }

    private fun session(
        a: RoutineAnswers,
        variant: Int,
        available: Int,
        t: RoutineText,
    ): Session {
        val intensity = requireNotNull(a.intensity)
        val place = requireNotNull(a.place)
        return when (a.goal) {
            RoutineGoal.CARDIO -> {
                val plan = RoutineCardio.build(RoutineCardio.modality(place, a.equipment, a.avoidImpact), intensity, variant, available, t)
                Session(listOf(plan.block), plan.kind, plan.summary, plan.minutes)
            }
            RoutineGoal.STRENGTH -> {
                val plan = RoutineStrength.build(a, variant, available, t)
                Session(plan.blocks, RoutineKind.STRENGTH, plan.summary, plan.minutes, plan.lifts)
            }
            RoutineGoal.MIXED -> {
                val cardioMinutes = ((available * 3 + 5) / 10).coerceIn(5, 15)
                val strength = RoutineStrength.build(a, variant, available - cardioMinutes, t)
                val cardio =
                    RoutineCardio.build(RoutineCardio.modality(place, null, a.avoidImpact), intensity, variant, cardioMinutes, t)
                Session(
                    strength.blocks + cardio.block,
                    RoutineKind.MIXED,
                    "${strength.summary} + ${cardio.summary}",
                    strength.minutes + cardio.minutes,
                    strength.lifts,
                )
            }
            null -> throw RoutineSuggestionException(RoutineProblem.INCOMPLETE)
        }
    }

    private fun create(
        a: RoutineAnswers,
        variant: Int,
        language: AppLanguage,
    ): RoutineSuggestion {
        val t = RoutineText(language)
        val goal = a.goal ?: throw RoutineSuggestionException(RoutineProblem.INCOMPLETE)
        val place = a.place ?: throw RoutineSuggestionException(RoutineProblem.INCOMPLETE)
        val minutes = requireNotNull(a.minutes)
        val intensity = requireNotNull(a.intensity)
        val session = session(a, variant, minutes - if (minutes <= 20) 5 else 10, t)
        val spare = (minutes - session.minutes).coerceAtLeast(3)
        val warm = ((spare * 3 + 4) / 5).coerceIn(2, 10).coerceAtMost(spare - 1)
        val cool = (spare - warm).coerceAtLeast(1)
        val modality = RoutineCardio.modality(place, if (goal == RoutineGoal.CARDIO) a.equipment else null, a.avoidImpact)
        val cardioOnly = goal == RoutineGoal.CARDIO
        val blocks =
            listOf(RoutineBlocks.warmUp(warm, if (cardioOnly) modality.warm else RoutineBlocks.strengthWarm, !cardioOnly, t)) +
                session.blocks +
                RoutineBlocks.coolDown(cool, if (cardioOnly) modality.cool else RoutineBlocks.strengthCool, t)
        val title =
            when (goal) {
                RoutineGoal.CARDIO -> t.title(session.kind)
                else -> "${t.title(session.kind)} ${if (variant == 0) "A" else "B"}"
            }
        val name =
            listOfNotNull(title, intensityName(intensity, t), "$minutes min", focusName(a.focus, t), placeName(place, t), kitName(a, t))
                .joinToString(" · ")
        val idParts =
            listOf(a.goal, a.focus, a.place, a.equipment, minutes, a.intensity, a.avoidImpact, variant).joinToString("-").lowercase()
        val workout =
            LibraryWorkout(
                id = "custom-suggestion-v$VERSION-$idParts",
                name = name,
                category = "CUSTOM",
                blocks = blocks,
                tags =
                    listOf(
                        if (minutes <= 25) {
                            "short"
                        } else if (minutes <= 45) {
                            "medium"
                        } else {
                            "long"
                        },
                        "suggestion-v$VERSION",
                        "planned-$minutes-min",
                        goal.name.lowercase(),
                        place.name.lowercase(),
                        session.kind.name.lowercase(),
                    ),
                description = "${session.summary}. ${description(t)}",
            )
        return RoutineSuggestion(workout, variant, session.kind, session.summary, warm, session.minutes, cool, session.lifts)
    }

    private fun description(t: RoutineText): String =
        t(
            "Original guided session. Planned time includes warm-up, rests and cool-down. Cardio is guided by effort (RPE 1-10) " +
                "and the talk test, never by invented paces. Strength uses % of your 1RM or RPE; no loads are assumed, so enter your " +
                "1RM or choose by feel.",
            "Sesión guiada original. El tiempo programado incluye calentamiento, descansos y vuelta a la calma. El cardio se guía " +
                "por esfuerzo (RPE 1-10) y la prueba del habla, nunca por ritmos inventados. La fuerza usa % de tu 1RM o RPE; no se " +
                "asumen cargas, así que introduce tu 1RM o elige por sensaciones.",
            "Sessió guiada original. El temps programat inclou escalfament, descansos i tornada a la calma. El cardio es guia per " +
                "esforç (RPE 1-10) i la prova de la parla, mai per ritmes inventats. La força usa % del teu 1RM o RPE; no s'assumeixen " +
                "càrregues, així que introdueix el teu 1RM o tria per sensacions.",
            "Sessione guidata originale. Il tempo previsto include riscaldamento, pause e defaticamento. Il cardio segue lo sforzo " +
                "(RPE 1-10) e il test del parlato, mai passi inventati. La forza usa % del tuo 1RM o RPE; non si presumono carichi, " +
                "quindi inserisci il tuo 1RM o scegli a sensazione.",
        )

    private fun intensityName(
        intensity: RoutineIntensity,
        t: RoutineText,
    ): String =
        when (intensity) {
            RoutineIntensity.EASY -> t("Easy", "Suave", "Suau", "Facile")
            RoutineIntensity.MODERATE -> t("Moderate", "Moderado", "Moderat", "Moderato")
            RoutineIntensity.CHALLENGING -> t("Challenging", "Exigente", "Exigent", "Impegnativo")
        }

    private fun focusName(
        focus: RoutineFocus?,
        t: RoutineText,
    ): String? =
        when (focus) {
            RoutineFocus.UPPER -> t("Upper body", "Superior", "Superior", "Superiore")
            RoutineFocus.LOWER -> t("Lower body", "Inferior", "Inferior", "Inferiore")
            RoutineFocus.FULL -> t("Full body", "Cuerpo completo", "Cos complet", "Corpo completo")
            null -> null
        }

    private fun placeName(
        place: RoutinePlace,
        t: RoutineText,
    ): String =
        if (place == RoutinePlace.INDOOR) {
            t("Indoors", "Interior", "Interior", "Interno")
        } else {
            t("Outdoors", "Exterior", "Exterior", "Esterno")
        }

    private fun kitName(
        a: RoutineAnswers,
        t: RoutineText,
    ): String =
        when (a.equipment) {
            RoutineEquipment.NONE ->
                when {
                    a.goal != RoutineGoal.CARDIO || a.place != RoutinePlace.OUTDOOR ->
                        t("Bodyweight", "Sin material", "Sense material", "Corpo libero")
                    a.avoidImpact -> t("Walking", "Caminata", "Caminada", "Camminata")
                    else -> t("Running", "Carrera", "Cursa", "Corsa")
                }
            RoutineEquipment.STATIONARY_BIKE -> t("Stationary bike", "Bici estática", "Bici estàtica", "Cyclette")
            RoutineEquipment.ROWER -> t("Rower", "Remo", "Rem", "Vogatore")
            RoutineEquipment.TREADMILL -> t("Treadmill", "Cinta", "Cinta", "Tapis roulant")
            RoutineEquipment.BICYCLE -> t("Bicycle", "Bicicleta", "Bicicleta", "Bicicletta")
            RoutineEquipment.DUMBBELLS -> t("Dumbbells", "Mancuernas", "Manuelles", "Manubri")
            RoutineEquipment.BARBELL -> t("Barbell", "Barra olímpica", "Barra olímpica", "Bilanciere")
            RoutineEquipment.GYM_MACHINES -> t("Machines", "Máquinas", "Màquines", "Macchine")
            RoutineEquipment.PULL_UP_BAR -> t("Pull-up bar", "Barra", "Barra", "Sbarra")
            null -> throw RoutineSuggestionException(RoutineProblem.INCOMPLETE)
        }
}
