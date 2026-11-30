package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.ProgramSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.time.Duration

class ContentLocalizationTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())
    private val library = ExpansionLibrary.validated(seed.movements)
    private val converter = ExchangeConverter(library.movements)
    private val envelopes =
        File(requireNotNull(System.getProperty("programs.dir")))
            .listFiles { file -> file.extension == "json" }!!.sortedBy { it.name }.map { ExchangeText.parse(it.readText()) }
    private val programWorkouts =
        envelopes.flatMap { it.contents.workouts }.map {
            converter.workout(it, it.id, "FUNCTIONAL", emptyList()).workout
        }
    private val workouts = seed.workouts + library.workouts + programWorkouts
    private val programs =
        envelopes.flatMap { it.contents.programs }.map {
            converter.program(it, it.id!!, ProgramSource.BUILT_IN, false, 0, { session -> session.id!! }, { id -> id })
        }

    @Test
    fun unknownShortPhrasesDoNotCauseExponentialRecursiveSearch() {
        val unknown = List(23) { "zx" }.joinToString(" ")
        assertTimeoutPreemptively(Duration.ofSeconds(2)) {
            for (language in listOf(AppLanguage.CATALAN, AppLanguage.ITALIAN)) {
                assertNull(BuiltInText.translate(unknown, language))
            }
        }
    }

    @Test
    fun allBundledInstructionsNamesAndProgramSessionsHaveBothNewLanguages() {
        val texts =
            buildSet {
                workouts.forEach { workout ->
                    if (workout.category !in setOf("GIRL", "GIRLS", "HERO") && workout.benchmarkKey == null) add(workout.name)
                    workout.description?.let(::add)
                    workout.blocks.forEach { block ->
                        block.label?.let(::add)
                        block.note?.let(::add)
                        block.items.forEach { item -> item.note?.let(::add) }
                    }
                }
                programs.forEach { program ->
                    add(program.name)
                    add(program.description)
                    program.sessions.forEach { session ->
                        session.title?.let(::add)
                        session.notes?.let(::add)
                    }
                }
            }.map { LocalizedText.pick(it, false) }.filter { it.isNotBlank() }.distinct()
        val missing =
            listOf(AppLanguage.CATALAN, AppLanguage.ITALIAN).flatMap { language ->
                texts.filter { BuiltInText.translate(it, language) == null }.map { "${language.tag}: $it" }
            }
        assertTrue(missing.isEmpty(), "Missing ${missing.size} bundled translations:\n${missing.joinToString("\n")}")
    }

    @Test
    fun displayOverlaysPreserveIdsScoresPrescriptionsAndUserEdits() {
        AppLanguage.entries.forEach { language ->
            workouts.forEach { original ->
                val localized = ContentLocalization.workout(original, language)
                assertEquals(original, stripDisplay(localized, original), "${language.tag}: ${original.id}")
                if (language in listOf(AppLanguage.CATALAN, AppLanguage.ITALIAN)) {
                    fun translated(text: String?): String? = text?.let { BuiltInText.translate(LocalizedText.pick(it, false), language) }
                    val benchmark = original.category in setOf("GIRL", "GIRLS", "HERO") || original.benchmarkKey != null
                    assertEquals(if (benchmark) original.name else translated(original.name), localized.name, "${original.id}: name")
                    assertEquals(translated(original.description), localized.description, "${original.id}: description")
                    original.blocks.forEachIndexed { i, block ->
                        assertEquals(translated(block.label), localized.blocks[i].label, "${original.id}: block $i label")
                        assertEquals(translated(block.note), localized.blocks[i].note, "${original.id}: block $i note")
                        block.items.forEachIndexed { j, item ->
                            assertEquals(translated(item.note), localized.blocks[i].items[j].note, "${original.id}: item $i/$j note")
                        }
                    }
                }
                val edited = original.copy(name = "My edited name", description = "My own instructions")
                val projected = ContentLocalization.workout(edited, language)
                assertEquals(edited.name, projected.name)
                assertEquals(edited.description, projected.description)
            }
            programs.forEach { original ->
                val localized = ContentLocalization.program(original, language)
                if (language in listOf(AppLanguage.CATALAN, AppLanguage.ITALIAN)) {
                    fun translated(text: String?): String? = text?.let { BuiltInText.translate(LocalizedText.pick(it, false), language) }
                    assertEquals(translated(original.name), localized.name, "${original.id}: name")
                    assertEquals(translated(original.description), localized.description, "${original.id}: description")
                    original.sessions.forEachIndexed { i, session ->
                        assertEquals(translated(session.title), localized.sessions[i].title, "${original.id}: session $i title")
                        assertEquals(translated(session.notes), localized.sessions[i].notes, "${original.id}: session $i notes")
                    }
                }
                assertEquals(
                    original,
                    localized.copy(
                        name = original.name,
                        description = original.description,
                        sessions =
                            localized.sessions.mapIndexed { i, session ->
                                session.copy(title = original.sessions[i].title, notes = original.sessions[i].notes)
                            },
                    ),
                )
                val user = original.copy(source = ProgramSource.USER)
                assertEquals(user, ContentLocalization.program(user, language))
            }
        }
        val running = programs.first { it.name == "Your first 5K" }
        assertNotEquals(running.name, ContentLocalization.program(running, AppLanguage.CATALAN).name)
        assertNotEquals(running.name, ContentLocalization.program(running, AppLanguage.ITALIAN).name)
    }

    @Test
    fun localizedSearchCoversEveryLanguageWithoutRewritingCanonicalWorkouts() {
        val movements = library.movements.associateBy { it.key }
        val original = workouts.first { it.name == "Amber Circuit" }
        val search = ContentLocalization.searchText(original, movements)
        assertTrue(LibraryRules.searchable("Circuit d'ambre") in search)
        assertTrue(LibraryRules.searchable("Circuito d'ambra") in search)
        val withHandstand =
            workouts.first {
                it.blocks.any { block ->
                    block.items.any { item -> item.movement == "hspu" }
                }
            }
        assertTrue(
            LibraryRules.searchable("handstand push up") in
                ContentLocalization.searchText(withHandstand, movements),
        )
        assertEquals("Amber Circuit", original.name)
    }

    @Test
    fun everyMovementHasOfflineAliasesAndUserRenamesArePreserved() {
        (seed.movements + library.movements).distinctBy { it.key }.forEach { movement ->
            for (language in listOf(AppLanguage.CATALAN, AppLanguage.ITALIAN)) {
                assertTrue(
                    !dev.trainingplus.core.model.MovementTranslations.name(movement, language).isNullOrBlank(),
                    "${movement.key}: ${language.tag}",
                )
                val renamed = movement.copy(nameEn = "My custom movement")
                assertEquals("My custom movement", renamed.name(language))
            }
        }
    }

    private fun stripDisplay(
        localized: LibraryWorkout,
        original: LibraryWorkout,
    ): LibraryWorkout =
        localized.copy(
            name = original.name,
            description = original.description,
            blocks =
                localized.blocks.mapIndexed { i, block ->
                    block.copy(
                        label = original.blocks[i].label,
                        note = original.blocks[i].note,
                        items = block.items.mapIndexed { j, item -> item.copy(note = original.blocks[i].items[j].note) },
                    )
                },
        )
}
