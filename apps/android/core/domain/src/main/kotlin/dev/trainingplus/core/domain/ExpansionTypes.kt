package dev.trainingplus.core.domain

import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutLibrary

/** Movement mechanics used to compose sessions and to look up conservative muscle roles. */
enum class MovementPattern {
    SQUAT,
    LUNGE,
    HINGE,
    HORIZONTAL_PUSH,
    VERTICAL_PUSH,
    HORIZONTAL_PULL,
    VERTICAL_PULL,
    OLYMPIC,
    CORE,
    BICEPS,
    TRICEPS,
    CALVES,
    SHOULDER_ISOLATION,
    CHEST_ISOLATION,
    LEG_ISOLATION,
    JUMP,
    CARRY,
    SLED,
    RUN,
    ROW,
    BIKE,
    SKI,
    SWIM,
    MOBILITY,
    FULL_BODY,
}

/** Disciplines a movement is typically programmed in; a movement may belong to several. */
enum class Discipline { FUNCTIONAL, HYROX, BODYBUILDING, CALISTHENICS, RUNNING, CYCLING, ROWING, WARMUP }

data class ExpansionMovement(
    val movement: CatalogMovement,
    val pattern: MovementPattern,
    val disciplines: Set<Discipline>,
    /** Suggested Rx working load for conditioning pieces, male / female, kg. Null for bodyweight or monostructural. */
    val rxLoadKg: RxLoad? = null,
)

internal fun move(
    key: String,
    nameEn: String,
    nameEs: String,
    measure: Measure,
    category: String,
    pattern: MovementPattern,
    disciplines: Set<Discipline>,
    rxMaleKg: Double? = null,
    rxFemaleKg: Double? = null,
): ExpansionMovement =
    ExpansionMovement(
        CatalogMovement(key, nameEn, nameEs, measure, category),
        pattern,
        disciplines,
        if (rxMaleKg != null && rxFemaleKg != null) RxLoad(rxMaleKg, rxFemaleKg) else null,
    )

/** Additive catalogue imported next to the canonical seed, which stays unchanged (ADR 0008/0010). */
object ExpansionLibrary {
    const val MARKER = "expansion"
    const val VERSION = 6

    val movements: List<CatalogMovement> get() = ExpansionMovements.all.map { it.movement }
    val workouts: List<LibraryWorkout>
        get() = ExpansionWorkouts.all + BenchmarkStyleWorkouts.all + ClassicBenchmarks.all + RoutineCatalog.workouts

    /** Validates the expansion against the canonical movements it may reference. */
    fun validated(base: List<CatalogMovement>): WorkoutLibrary =
        WorkoutLibrary(
            schemaVersion = 1,
            units = mapOf("load" to "kg", "distance" to "m", "duration" to "s", "box" to "cm"),
            notes = "",
            scoreTypes = ScoreType.entries,
            movements = base + movements.filter { added -> base.none { it.key == added.key } },
            workouts = workouts,
        ).also {
            LibraryRules.validate(it)
            MovementKnowledge.validate(it.movements)
        }
}
