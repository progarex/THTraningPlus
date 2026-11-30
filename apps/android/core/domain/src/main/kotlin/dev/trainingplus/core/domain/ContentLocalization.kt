package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramSource
import kotlinx.serialization.Serializable

/**
 * Versioned, offline display overlays. Never persist these projections over library rows or log
 * snapshots. Each field must still equal its bundled original: user edits are not translated.
 */
object ContentLocalization {
    const val VERSION = 1
    const val SEARCH_VERSION = 2

    @Serializable
    private data class Originals(
        val version: Int,
        val workouts: Map<String, Map<String, String>>,
        val programs: Map<String, Map<String, String>>,
    )

    private val originals by lazy {
        LibraryJson.decodeFromString<Originals>(resource("originals.json")).also { require(it.version == VERSION) }
    }

    private fun workoutFields(workout: LibraryWorkout): Map<String, String> =
        buildMap {
            put("name", workout.name)
            workout.description?.let { put("description", it) }
            workout.blocks.forEachIndexed { i, block ->
                block.label?.let { put("blocks.$i.label", it) }
                block.note?.let { put("blocks.$i.note", it) }
                block.items.forEachIndexed { j, item -> item.note?.let { put("blocks.$i.items.$j.note", it) } }
            }
        }

    private val expansionOriginals by lazy { ExpansionLibrary.workouts.associate { it.id to workoutFields(it) } }

    fun workout(
        workout: LibraryWorkout,
        language: AppLanguage,
    ): LibraryWorkout {
        val source = originals.workouts[workout.id] ?: expansionOriginals[workout.id] ?: return workout

        fun text(
            path: String,
            value: String?,
        ): String? = if (value == null || value != source[path]) value else display(value, language)
        return workout.copy(
            // Benchmark names are identities, including the canonical Girls/Hero names.
            name =
                if (workout.category in setOf("GIRL", "GIRLS", "HERO") || workout.benchmarkKey != null) {
                    workout.name
                } else {
                    requireNotNull(text("name", workout.name))
                },
            description = text("description", workout.description),
            blocks =
                workout.blocks.mapIndexed { i, block ->
                    block.copy(
                        label = text("blocks.$i.label", block.label),
                        note = text("blocks.$i.note", block.note),
                        items = block.items.mapIndexed { j, item -> item.copy(note = text("blocks.$i.items.$j.note", item.note)) },
                    )
                },
        )
    }

    fun program(
        program: Program,
        language: AppLanguage,
    ): Program {
        if (program.source != ProgramSource.BUILT_IN) return program
        val routineOriginal = RoutineCatalog.programs(AppLanguage.ENGLISH).firstOrNull { it.id == program.id }
        if (routineOriginal != null) {
            val translated = RoutineCatalog.programs(language).first { it.id == program.id }
            return program.copy(
                name = if (program.name == routineOriginal.name) translated.name else program.name,
                description = if (program.description == routineOriginal.description) translated.description else program.description,
            )
        }
        val source = originals.programs[program.id] ?: return program

        fun text(
            path: String,
            value: String?,
        ): String? = if (value == null || value != source[path]) value else display(value, language)
        return program.copy(
            name = requireNotNull(text("name", program.name)),
            description = requireNotNull(text("description", program.description)),
            sessions =
                program.sessions.map { session ->
                    session.copy(
                        title = text("sessions.${session.id}.title", session.title),
                        notes = text("sessions.${session.id}.notes", session.notes),
                    )
                },
        )
    }

    fun searchText(
        workout: LibraryWorkout,
        movements: Map<String, CatalogMovement>,
    ): String =
        LibraryRules.searchable(
            buildList {
                AppLanguage.entries.forEach { language ->
                    val localized = workout(workout, language)
                    add(localized.name)
                    add(localized.description.orEmpty())
                    localized.blocks.forEach { block ->
                        add(block.label.orEmpty())
                        add(block.note.orEmpty())
                        block.items.forEach { item ->
                            add(item.note.orEmpty())
                            movements[item.movement]?.let { movement ->
                                add(movement.name(language))
                                addAll(MovementKnowledge.forMovement(movement).localized.forLanguage(language).aliases)
                            }
                        }
                    }
                }
                add(workout.category)
            }.joinToString(" "),
        )

    private fun display(
        value: String,
        language: AppLanguage,
    ): String =
        RoutineCatalog.translate(value, language) ?: when (language) {
            AppLanguage.ENGLISH -> LocalizedText.pick(value, false)
            AppLanguage.SPANISH -> LocalizedText.pick(value, true)
            else -> BuiltInText.translate(LocalizedText.pick(value, false), language) ?: value
        }

    internal fun resource(name: String): String =
        requireNotNull(ContentLocalization::class.java.getResourceAsStream("/content/$name")) {
            "Missing bundled content catalog: $name"
        }.bufferedReader(Charsets.UTF_8).use { it.readText() }
}

/** Closed built-in phrase inventory. Not a general-purpose translator and never used on user text. */
internal object BuiltInText {
    private fun entries(file: String): List<List<String>> =
        ContentLocalization.resource(file).lineSequence().filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split('|').also { columns -> require(columns.size == 3) { "Invalid translation: $it" } } }.toList()

    private val phrases by lazy { entries("phrases.tsv").associate { it[0] to (it[1] to it[2]) } }
    private val templates by lazy {
        entries("templates.tsv").map { columns ->
            val parts = Regex("\\{\\d+\\}").split(columns[0])
            val pattern = parts.joinToString("(\\d+(?:\\.\\d+)?)", "^", "$") { Regex.escape(it) }.toRegex()
            Triple(pattern, columns[1], columns[2])
        }
    }

    fun translate(
        source: String,
        language: AppLanguage,
    ): String? = translate(source, language, mutableMapOf())

    private fun translate(
        source: String,
        language: AppLanguage,
        cache: MutableMap<String, String?>,
    ): String? {
        // Cache misses too, so recursive phrase splits do not repeat the same failed searches.
        if (cache.containsKey(source)) return cache[source]
        val result = translateUncached(source, language, cache)
        cache[source] = result
        return result
    }

    private fun translateUncached(
        source: String,
        language: AppLanguage,
        cache: MutableMap<String, String?>,
    ): String? {
        RoutineCatalog.translate(source, language)?.let { return it }
        val italian = language == AppLanguage.ITALIAN
        phrases[source]?.let { return if (italian) it.second else it.first }
        templates.forEach { (pattern, ca, it) ->
            val match = pattern.matchEntire(source)
            if (match != null) {
                return Regex("\\{(\\d+)\\}").replace(if (italian) it else ca) { placeholder ->
                    match.groupValues[placeholder.groupValues[1].toInt() + 1]
                }
            }
        }
        // Only compose complete, individually translated clauses. Unknown clauses stay visibly
        // untranslated and are rejected by the exhaustive catalog test.
        for (separator in listOf(" · ", ". ", "⁣")) {
            if (!source.contains(separator)) continue
            val parts = source.split(separator)
            val translated =
                parts.map { part ->
                    translate(part, language, cache)
                        ?: if (separator == ". ") translate("$part.", language, cache)?.removeSuffix(".") else null
                }
            if (translated.all { it != null }) return translated.joinToString(separator)
        }
        val week = Regex("^(.+) · Week (\\d+)$").matchEntire(source)
        if (week != null) {
            val title = translate(week.groupValues[1], language, cache) ?: return null
            return "$title · ${if (italian) "Settimana" else "Setmana"} ${week.groupValues[2]}"
        }
        if (source.length < 70 && source.none { it in ".;," }) {
            source.indices.filter { source[it] == ' ' }.forEach { index ->
                val prefix = translate(source.substring(0, index), language, cache)
                if (prefix != null) {
                    val suffix = translate(source.substring(index + 1), language, cache)
                    if (suffix != null) return "$prefix $suffix"
                }
            }
        }
        return null
    }
}
