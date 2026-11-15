package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.ProgramSource

data class RoutineCatalogEntry(val id: String, val answers: RoutineAnswers, val variant: Int)

/** Original sessions with declared recommendation metadata, independent of names or estimated past performance. */
object RoutineCatalog {
    private class Spec(
        val focus: RoutineFocus?,
        val equipment: RoutineEquipment,
        val minutes: Int,
        val intensity: RoutineIntensity,
        val variant: Int,
    )

    private fun spec(
        focus: RoutineFocus?,
        equipment: RoutineEquipment,
        minutes: Int,
        intensity: RoutineIntensity,
        variant: Int,
    ) = Spec(focus, equipment, minutes, intensity, variant)

    private val easy = RoutineIntensity.EASY
    private val moderate = RoutineIntensity.MODERATE
    private val hard = RoutineIntensity.CHALLENGING
    private val upper = RoutineFocus.UPPER
    private val lower = RoutineFocus.LOWER
    private val full = RoutineFocus.FULL

    // Six sessions per group: aerobic base, fartlek, threshold and intervals for cardio; % 1RM and RPE work for strength.
    private val groups: List<Triple<String, Pair<RoutineGoal, RoutinePlace>, List<Spec>>> =
        listOf(
            Triple(
                "cardio-indoor",
                RoutineGoal.CARDIO to RoutinePlace.INDOOR,
                listOf(
                    spec(null, RoutineEquipment.TREADMILL, 30, easy, 0),
                    spec(null, RoutineEquipment.STATIONARY_BIKE, 45, moderate, 0),
                    spec(null, RoutineEquipment.ROWER, 30, hard, 0),
                    spec(null, RoutineEquipment.NONE, 20, easy, 1),
                    spec(null, RoutineEquipment.TREADMILL, 45, moderate, 1),
                    spec(null, RoutineEquipment.STATIONARY_BIKE, 30, hard, 1),
                ),
            ),
            Triple(
                "cardio-outdoor",
                RoutineGoal.CARDIO to RoutinePlace.OUTDOOR,
                listOf(
                    spec(null, RoutineEquipment.NONE, 30, easy, 0),
                    spec(null, RoutineEquipment.NONE, 30, moderate, 1),
                    spec(null, RoutineEquipment.NONE, 45, moderate, 0),
                    spec(null, RoutineEquipment.BICYCLE, 60, easy, 0),
                    spec(null, RoutineEquipment.NONE, 30, hard, 0),
                    spec(null, RoutineEquipment.NONE, 30, hard, 1),
                ),
            ),
            Triple(
                "strength-indoor",
                RoutineGoal.STRENGTH to RoutinePlace.INDOOR,
                listOf(
                    spec(upper, RoutineEquipment.DUMBBELLS, 45, moderate, 0),
                    spec(lower, RoutineEquipment.BARBELL, 45, moderate, 0),
                    spec(full, RoutineEquipment.BARBELL, 60, moderate, 1),
                    spec(upper, RoutineEquipment.GYM_MACHINES, 45, easy, 0),
                    spec(full, RoutineEquipment.BARBELL, 60, hard, 0),
                    spec(lower, RoutineEquipment.DUMBBELLS, 30, easy, 1),
                ),
            ),
            Triple(
                "strength-outdoor",
                RoutineGoal.STRENGTH to RoutinePlace.OUTDOOR,
                listOf(
                    spec(upper, RoutineEquipment.PULL_UP_BAR, 30, easy, 0),
                    spec(lower, RoutineEquipment.NONE, 30, moderate, 0),
                    spec(full, RoutineEquipment.NONE, 45, moderate, 1),
                    spec(upper, RoutineEquipment.NONE, 30, moderate, 1),
                    spec(full, RoutineEquipment.PULL_UP_BAR, 45, hard, 0),
                    spec(lower, RoutineEquipment.NONE, 45, hard, 1),
                ),
            ),
            Triple(
                "mixed-indoor",
                RoutineGoal.MIXED to RoutinePlace.INDOOR,
                listOf(
                    spec(upper, RoutineEquipment.DUMBBELLS, 30, moderate, 0),
                    spec(lower, RoutineEquipment.BARBELL, 45, moderate, 0),
                    spec(full, RoutineEquipment.DUMBBELLS, 45, easy, 1),
                    spec(full, RoutineEquipment.GYM_MACHINES, 60, moderate, 1),
                    spec(upper, RoutineEquipment.BARBELL, 45, hard, 0),
                    spec(lower, RoutineEquipment.DUMBBELLS, 30, hard, 1),
                ),
            ),
            Triple(
                "mixed-outdoor",
                RoutineGoal.MIXED to RoutinePlace.OUTDOOR,
                listOf(
                    spec(upper, RoutineEquipment.PULL_UP_BAR, 30, easy, 0),
                    spec(lower, RoutineEquipment.NONE, 30, moderate, 0),
                    spec(full, RoutineEquipment.NONE, 45, moderate, 1),
                    spec(full, RoutineEquipment.PULL_UP_BAR, 45, moderate, 0),
                    spec(upper, RoutineEquipment.NONE, 30, hard, 1),
                    spec(full, RoutineEquipment.NONE, 60, hard, 0),
                ),
            ),
        )

    val entries: List<RoutineCatalogEntry> =
        groups.flatMap { (group, kind, specs) ->
            specs.mapIndexed { i, s ->
                RoutineCatalogEntry(
                    "rs2-$group-${i + 1}",
                    RoutineAnswers(kind.first, s.focus, kind.second, s.equipment, s.minutes, s.intensity),
                    s.variant,
                )
            }
        }

    fun suggestion(
        entry: RoutineCatalogEntry,
        language: AppLanguage,
    ): RoutineSuggestion {
        val generated = RoutineSuggestions.compose(entry.answers, language)[entry.variant]
        val category =
            when {
                entry.answers.goal == RoutineGoal.MIXED -> "FUNCTIONAL"
                entry.answers.goal == RoutineGoal.STRENGTH && entry.answers.place == RoutinePlace.OUTDOOR -> "CALISTHENICS"
                entry.answers.goal == RoutineGoal.STRENGTH -> "BODYBUILDING"
                entry.answers.equipment == RoutineEquipment.BICYCLE || entry.answers.equipment == RoutineEquipment.STATIONARY_BIKE ->
                    "CYCLING"
                entry.answers.equipment == RoutineEquipment.ROWER -> "ROWING"
                entry.answers.equipment == RoutineEquipment.NONE && entry.answers.place == RoutinePlace.INDOOR -> "ENGINE"
                else -> "RUNNING"
            }
        return generated.copy(
            workout =
                generated.workout.copy(
                    id = entry.id,
                    category = category,
                    tags = generated.workout.tags + "routine-catalog",
                ),
        )
    }

    val workouts: List<LibraryWorkout> by lazy { entries.map { suggestion(it, AppLanguage.ENGLISH).workout } }

    private val translations by lazy {
        fun fields(workout: LibraryWorkout): List<String> =
            listOf(workout.name, workout.description.orEmpty()) +
                workout.blocks.flatMap { listOf(it.label.orEmpty(), it.note.orEmpty()) }
        AppLanguage.entries.associateWith { language ->
            buildMap {
                RoutineCatalog.entries.forEachIndexed { index, entry ->
                    fields(workouts[index]).zip(fields(suggestion(entry, language).workout)).forEach { (source, target) ->
                        if (source.isNotBlank()) put(source, target)
                    }
                }
                programs(AppLanguage.ENGLISH).zip(programs(language)).forEach { (source, target) ->
                    put(source.name, target.name)
                    put(source.description, target.description)
                }
            }
        }
    }

    fun translate(
        source: String,
        language: AppLanguage,
    ): String? = translations.getValue(language)[source]

    fun recommendations(
        answers: RoutineAnswers,
        available: Set<String>,
        language: AppLanguage,
    ): List<RoutineSuggestion> =
        entries.filter { e ->
            val a = e.answers
            e.id in available && a.goal == answers.goal && a.focus == answers.focus && a.place == answers.place &&
                a.equipment == answers.equipment && a.minutes!! <= answers.minutes!! && a.intensity == answers.intensity &&
                (!answers.avoidImpact || a.avoidImpact)
        }.sortedByDescending { it.answers.minutes }.take(2).map { suggestion(it, language) }

    fun programs(language: AppLanguage): List<Program> =
        groups.mapIndexed { i, (group, _, _) ->
            val names =
                listOf(
                    words(
                        language,
                        "Indoor cardio: base, fartlek, threshold and intervals",
                        "Cardio en interior: base, fartlek, umbral e intervalos",
                        "Cardio a interior: base, fartlek, llindar i intervals",
                        "Cardio al chiuso: base, fartlek, soglia e intervalli",
                    ),
                    words(
                        language,
                        "Outdoor running: easy runs, fartlek, threshold and intervals",
                        "Carrera exterior: rodajes, fartlek, umbral e intervalos",
                        "Cursa exterior: rodatges, fartlek, llindar i intervals",
                        "Corsa all'aperto: corse facili, fartlek, soglia e intervalli",
                    ),
                    words(
                        language,
                        "Gym strength by % 1RM and RPE",
                        "Fuerza de gimnasio por % del 1RM y RPE",
                        "Força de gimnàs per % de l'1RM i RPE",
                        "Forza in palestra per % dell'1RM e RPE",
                    ),
                    words(
                        language,
                        "Outdoor calisthenics by RPE",
                        "Calistenia exterior por RPE",
                        "Cal·listènia exterior per RPE",
                        "Calistenia all'aperto per RPE",
                    ),
                    words(
                        language,
                        "Indoor strength plus conditioning",
                        "Fuerza más acondicionamiento en interior",
                        "Força més condicionament a interior",
                        "Forza più condizionamento al chiuso",
                    ),
                    words(
                        language,
                        "Outdoor strength plus running",
                        "Fuerza más carrera en exterior",
                        "Força més cursa a exterior",
                        "Forza più corsa all'aperto",
                    ),
                )
            Program(
                id = "prog-rs-$group", name = names[i],
                description =
                    words(
                        language,
                        "Original 4-week practice, 3 sessions/week. Cardio is guided by effort (RPE and the talk " +
                            "test), strength by % of your 1RM or RPE. Check equipment for every session: this " +
                            "variety plan may use several machines or implements. Leave a rest day between " +
                            "sessions, scale effort and skip unsuitable exercises. Not personalized or " +
                            "professionally reviewed; does not by itself guarantee weekly activity targets.",
                        "Práctica original de 4 semanas y 3 sesiones por semana. El cardio se guía por esfuerzo " +
                            "(RPE y prueba del habla) y la fuerza por % de tu 1RM o RPE. Revisa el material de cada " +
                            "sesión: este plan variado puede usar varios aparatos. Deja un día de descanso entre " +
                            "sesiones, adapta el esfuerzo y omite ejercicios inadecuados. Sin personalización ni " +
                            "revisión profesional; no garantiza cubrir por sí solo las recomendaciones semanales.",
                        "Pràctica original de 4 setmanes i 3 sessions setmanals. El cardio es guia per esforç " +
                            "(RPE i prova de la parla) i la força per % del teu 1RM o RPE. Revisa el material de " +
                            "cada sessió: el pla pot usar diversos aparells. Deixa un dia de descans, adapta " +
                            "l'esforç i omet exercicis inadequats. Sense personalització ni revisió professional; " +
                            "no garanteix cobrir les recomanacions setmanals.",
                        "Pratica originale di 4 settimane, 3 sessioni/settimana. Il cardio segue lo sforzo (RPE e " +
                            "test del parlato), la forza il % del tuo 1RM o RPE. Controlla l'attrezzatura di ogni " +
                            "sessione: il piano può usare vari attrezzi. Lascia un giorno di riposo, adatta lo " +
                            "sforzo e salta esercizi inadatti. Non personalizzato né revisionato " +
                            "professionalmente; non garantisce da solo gli obiettivi settimanali.",
                    ),
                discipline =
                    if (i < 2) {
                        ProgramDiscipline.OTHER
                    } else if (i < 4) {
                        ProgramDiscipline.STRENGTH
                    } else {
                        ProgramDiscipline.HYBRID
                    },
                level = ProgramLevel.INTERMEDIATE, weeks = 4, sessionsPerWeek = 3, source = ProgramSource.BUILT_IN, reviewed = false,
                sessions =
                    (1..4).flatMap { week ->
                        (1..3).map { index ->
                            ProgramSession(
                                id = "rs-$group-w$week-s$index",
                                week = week,
                                index = index,
                                workoutId = "rs2-$group-${((week - 1) * 3 + index - 1) % 6 + 1}",
                                suggestedDay = listOf(1, 3, 5)[index - 1],
                            )
                        }
                    },
            )
        }

    private fun words(
        language: AppLanguage,
        en: String,
        es: String,
        ca: String,
        it: String,
    ): String = LocalizedText.pick(LocalizedText.multilingual(en, es, ca, it), language)
}
