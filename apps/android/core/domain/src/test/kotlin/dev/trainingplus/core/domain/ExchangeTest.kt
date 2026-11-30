package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ProgramScheduleMode
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.ProgramSource
import dev.trainingplus.core.model.ProgramTarget
import dev.trainingplus.core.model.ProgramTargetMetric
import dev.trainingplus.core.model.ScoreType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.File

class ExchangeTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())
    private val library = ExpansionLibrary.validated(seed.movements)
    private val converter = ExchangeConverter(library.movements)

    private val fran =
        """
        {"id":"fran","name":"Fran","type":"FOR_TIME","timeCapSec":600,"repScheme":[21,15,9],
         "movements":[{"movement":"thruster","reps":21,"loadKg":43},{"name":"Dominadas","reps":21}]}
        """.trimIndent()

    @Test
    fun extractsJsonFromProseAndCodeFences() {
        val text = "Here is your workout:\n```json\n$fran\n```\nEnjoy {not json}"
        val envelope = ExchangeText.parse(text)
        assertEquals(EXCHANGE_FORMAT, envelope.format)
        assertEquals("Fran", envelope.contents.workouts.single().name)
    }

    @Test
    fun wrapsBareProgramsAndWorkoutLists() {
        val program = ExchangeText.parse("""{"id":"p","name":"P","weeks":1,"sessionsPerWeek":1,"sessions":[]}""")
        assertEquals("P", program.contents.programs.single().name)
        val list = ExchangeText.parse("""{"workouts":[$fran]}""")
        assertEquals(1, list.contents.workouts.size)
        val full = ExchangeText.parse("""noise {"a":1} {"format":"opentraining","schemaVersion":1,"contents":{"workouts":[$fran]}}""")
        assertEquals(1, full.contents.workouts.size)
    }

    @Test
    fun rejectsNewerSchemasForeignFormatsAndOversizedText() {
        val newer = assertThrows<ExchangeException> { ExchangeText.parse("""{"format":"opentraining","schemaVersion":5}""") }
        assertTrue(newer.message!!.contains("newer version"))
        assertThrows<ExchangeException> { ExchangeText.parse("""{"format":"other","contents":{}}""") }
        assertThrows<ExchangeException> { ExchangeText.parse("no json here") }
        assertThrows<ExchangeException> { ExchangeText.parse(" ".repeat(ExchangeLimits.MAX_BYTES + 1)) }
        assertThrows<ExchangeException> { ExchangeText.parse("""{"workouts":[{"id":"x","name":"X","type":"NOT_A_FORMAT"}]}""") }
    }

    @Test
    fun resolvesMovementNamesInEnglishAndSpanish() {
        val resolver = converter.resolver
        assertEquals("pull_up", resolver.resolve(null, "Pull-ups"))
        assertEquals("pull_up", resolver.resolve(null, "dominadas"))
        assertEquals("air_squat", resolver.resolve("Air Squats", null))
        assertEquals("thruster", resolver.resolve("thruster", null))
        assertEquals(null, resolver.resolve(null, "Flux capacitor"))
    }

    @Test
    fun convertsStructuredWorkoutsAndFallsBackToQuickLog() {
        val source = ExchangeText.parse(fran).contents.workouts.single()
        val converted = converter.workout(source, "custom-fran", "CUSTOM")
        assertTrue(converted.warnings.isEmpty(), converted.warnings.toString())
        val block = converted.workout.blocks.single()
        assertEquals(ScoreType.TIME, block.scoreType)
        assertEquals(listOf("thruster", "pull_up"), block.items.map { it.movement })
        assertEquals(43.0, block.items.first().rxLoadKg?.male)

        val unknown = source.copy(movements = source.movements + ExchangeMovement(name = "Flux capacitor", reps = 5))
        val fallback = converter.workout(unknown, "custom-fran", "CUSTOM")
        assertTrue(fallback.warnings.single().contains("Flux capacitor"))
        assertTrue(fallback.workout.blocks.single().freeform)
        assertTrue(FreeformWorkouts.TAG in fallback.workout.tags)
        assertTrue(fallback.workout.description!!.contains("Flux capacitor"))
        assertTrue(fallback.workout.description!!.contains("10:00"))
    }

    @Test
    fun stripsControlCharactersFromText() {
        assertEquals("Hi there", ExchangeText.clean("Hi\u0000 the\u202Ere", 100))
        assertEquals(null, ExchangeText.clean("\u0007", 10))
    }

    @Test
    fun exportRoundTripsWorkoutsAndPrograms() {
        val workout: LibraryWorkout = library.workouts.first { it.blocks.all { b -> !b.freeform } && it.blocks.size > 1 }
        val program =
            Program(
                id = "plan",
                name = "Plan",
                discipline = ProgramDiscipline.HYBRID,
                level = ProgramLevel.INTERMEDIATE,
                weeks = 1,
                sessionsPerWeek = 2,
                source = ProgramSource.USER,
                sessions = listOf(ProgramSession("a", 1, 1, workout.id, suggestedDay = 2), ProgramSession("b", 1, 2, notes = "Walk")),
                scheduleMode = ProgramScheduleMode.FLEXIBLE_WEEK,
                targets = listOf(ProgramTarget(ProgramTargetMetric.SESSIONS, 2.0, label = "Finish both sessions")),
            )
        val envelope =
            ExchangeEnvelope(
                contents = ExchangeContents(workouts = listOf(converter.export(workout)), programs = listOf(converter.export(program))),
            )
        val text = envelope.encode()
        assertTrue(text.contains("\"format\": \"opentraining\""))
        assertTrue(text.contains("\"schemaVersion\": 3"))
        val back = ExchangeText.parse(text)
        val again = converter.workout(back.contents.workouts.single(), workout.id, "X")
        assertTrue(again.warnings.isEmpty(), again.warnings.toString())
        assertEquals(workout, again.workout)
        val programBack =
            converter.program(back.contents.programs.single(), "plan", ProgramSource.USER, true, 0, { it.id!! }, { it })
        assertEquals(program, programBack)
    }

    @Test
    fun programConversionReportsDanglingWorkoutsAndBadDays() {
        val source =
            ExchangeProgram(
                id = "p",
                name = "P",
                weeks = 1,
                sessionsPerWeek = 1,
                sessions = listOf(ExchangeSession(week = 1, index = 1, workoutId = "missing")),
            )
        val dangling =
            assertThrows<ExchangeException> { converter.program(source, "p", ProgramSource.IMPORTED, false, 0, { "s" }, { null }) }
        assertTrue(dangling.message!!.contains("missing"))
        val badDay = source.copy(sessions = listOf(ExchangeSession(week = 1, index = 1, workoutId = "w", suggestedDayOfWeek = "Funday")))
        assertThrows<ExchangeException> { converter.program(badDay, "p", ProgramSource.IMPORTED, false, 0, { "s" }, { it }) }
        val tooBig = source.copy(weeks = 60)
        assertThrows<ExchangeException> { converter.program(tooBig, "p", ProgramSource.IMPORTED, false, 0, { "s" }, { it }) }
    }

    @Test
    fun structuredProgramDraftsRemainDraftsAcrossSharing() {
        val draft =
            Program(
                id = "draft",
                name = "Draft plan",
                discipline = ProgramDiscipline.OTHER,
                level = ProgramLevel.BEGINNER,
                weeks = 1,
                sessionsPerWeek = 2,
                source = ProgramSource.USER,
                sessions = emptyList(),
                draft = true,
            )
        val text = ExchangeEnvelope(contents = ExchangeContents(programs = listOf(converter.export(draft)))).encode()
        val source = ExchangeText.parse(text).contents.programs.single()
        val restored =
            converter.program(
                source,
                draft.id,
                ProgramSource.IMPORTED,
                true,
                0,
                { "unused" },
                { it },
            )

        assertTrue(restored.draft)
        assertTrue(text.contains("\"schemaVersion\": 3"))
    }
}
