package dev.trainingplus.core.domain

import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.Measure

/** Movements created on the fly by the athlete (e.g. from the Quick Journal picker); keys always start with [PREFIX]. */
object UserMovements {
    const val PREFIX = "user-"
    const val NAME_LIMIT = 60
    private const val FALLBACK_SLUG = "movement"

    enum class Kind { WEIGHT, BODYWEIGHT, CALORIES, DISTANCE, TIME }

    fun create(
        name: String,
        kind: Kind,
        existingKeys: Set<String>,
    ): CatalogMovement {
        val trimmed = name.trim()
        require(trimmed.length in 1..NAME_LIMIT) { "Enter a movement name (1-$NAME_LIMIT characters)." }
        val (category, measure) =
            when (kind) {
                Kind.WEIGHT -> "WEIGHTLIFTING" to Measure.REPS
                Kind.BODYWEIGHT -> "GYMNASTICS" to Measure.REPS
                Kind.CALORIES -> "MONOSTRUCTURAL" to Measure.CALORIES
                Kind.DISTANCE -> "MONOSTRUCTURAL" to Measure.DISTANCE
                Kind.TIME -> "MONOSTRUCTURAL" to Measure.TIME
            }
        return CatalogMovement(
            key = key(trimmed, existingKeys),
            nameEn = trimmed,
            nameEs = trimmed,
            measure = measure,
            category = category,
            nameCa = trimmed,
            nameIt = trimmed,
        )
    }

    /** ASCII slug key, e.g. "Pistola Búlgara" -> "user-pistola_bulgara"; a numeric suffix avoids [existingKeys]. */
    fun key(
        name: String,
        existingKeys: Set<String>,
    ): String {
        val slug =
            LibraryRules.searchable(name.trim())
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifEmpty { FALLBACK_SLUG }
        val base = PREFIX + slug
        if (base !in existingKeys) return base
        return generateSequence(2) { it + 1 }.map { "${base}_$it" }.first { it !in existingKeys }
    }

    /** A movement whose name matches [name] in any language, ignoring case, accents and surrounding spaces. */
    fun findExisting(
        name: String,
        movements: Collection<CatalogMovement>,
    ): CatalogMovement? {
        val wanted = normalized(name)
        if (wanted.isEmpty()) return null
        return movements.firstOrNull { movement ->
            listOfNotNull(movement.nameEn, movement.nameEs, movement.nameCa, movement.nameIt).any { normalized(it) == wanted }
        }
    }

    fun isUserMovement(key: String): Boolean = key.startsWith(PREFIX)

    private fun normalized(value: String): String = LibraryRules.searchable(value.trim()).trim()
}
