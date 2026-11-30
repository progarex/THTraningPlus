package dev.trainingplus.core.domain

import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramScheduleMode
import dev.trainingplus.core.model.ProgramSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class BuiltInProgramsTest {
    private val seed = LibraryRules.decode(File(requireNotNull(System.getProperty("library.seed"))).readText())
    private val library = ExpansionLibrary.validated(seed.movements)
    private val converter = ExchangeConverter(library.movements)
    private val libraryWorkouts = seed.workouts + library.workouts
    private val libraryWorkoutIds = libraryWorkouts.map { it.id }.toSet()

    private fun programFiles(): List<File> =
        File(requireNotNull(System.getProperty("programs.dir")))
            .listFiles { file -> file.isFile && file.extension == "json" }
            ?.sortedBy { it.name }
            ?: error("Could not list built-in program seed files.")

    @Test
    fun everySeedFileParsesAndConvertsWithoutFallbackOrEmptySlots() {
        val files = programFiles()
        assertTrue(files.isNotEmpty(), "No program seed files found")
        assertEquals(27, files.size, "Bundled program inventory changed unexpectedly")
        files.forEach { file ->
            val envelope = ExchangeText.parse(file.readText())
            assertEquals(false, envelope.metadata?.reviewed, file.name)
            val source = envelope.contents.programs.single()
            val programId = file.nameWithoutExtension
            assertEquals(programId, source.id)
            assertEquals(false, source.reviewed, file.name)
            assertEquals(ProgramScheduleMode.CALENDAR, source.scheduleMode, "${file.name}: missing calendar migration")
            val fileWorkoutIds = envelope.contents.workouts.map { it.id }.toSet()

            envelope.contents.workouts.forEach { workout ->
                val converted = converter.workout(workout, workout.id, "FUNCTIONAL", listOf("program:$programId"))
                assertTrue(converted.warnings.isEmpty(), "${file.name}: ${converted.warnings}")
                assertTrue("program:$programId" in converted.workout.tags, "${file.name}: missing program tag")
            }

            val program =
                converter.program(
                    source,
                    source.id,
                    ProgramSource.BUILT_IN,
                    false,
                    0,
                    { it.id!! },
                    { ref -> ref.takeIf { it in fileWorkoutIds || it in libraryWorkoutIds } },
                )
            assertTrue(ProgramSchedule.emptySlots(program).isEmpty(), "${file.name}: empty slots")
            assertTrue(
                program.description.contains(
                    "Warm up before every session, stop if you feel pain, and consult a qualified professional if you are unsure.",
                ),
                "${file.name}: safety note missing",
            )
            assertEquals(program.weeks * program.sessionsPerWeek, program.sessions.size, file.name)
            assertTrue(program.sessions.count { !it.rest } > program.sessions.size / 2, "${file.name}: too few workout sessions")
        }
    }

    @Test
    fun seedsIncludeRequiredProgramsAndUseUniqueNonConflictingWorkoutContent() {
        val files = programFiles()
        val envelopes = files.map { ExchangeText.parse(it.readText()) }
        val programs = envelopes.flatMap { it.contents.programs }
        val workouts = envelopes.flatMap { it.contents.workouts }
        assertTrue(programs.size >= 27, "Found ${programs.size} programs")
        assertEquals(programs.size, programs.map { it.id }.distinct().size, "Duplicate program ids")
        assertEquals(workouts.size, workouts.map { it.id }.distinct().size, "Duplicate new workout ids")
        assertEquals(workouts.size, workouts.map { it.name }.distinct().size, "Duplicate new workout names")
        assertTrue(workouts.none { it.id in libraryWorkoutIds }, "A new workout id conflicts with the library")
        assertTrue(
            workouts.none {
                    candidate ->
                libraryWorkouts.any { it.name == candidate.name }
            },
            "A new workout name conflicts with the library",
        )

        val requiredNames =
            setOf(
                "Your first 5K",
                "Your first 10K",
                "Your first marathon",
                "Your first muscle-up (bar)",
                "Your first ring muscle-up",
                "Prepare your first HYROX",
                "Improve your HYROX time",
            )
        assertTrue(requiredNames.all { required -> programs.any { it.name == required } }, "Missing required program names")
        val requiredDisciplines = setOf(ProgramDiscipline.RUNNING, ProgramDiscipline.GYMNASTICS, ProgramDiscipline.HYROX)
        assertTrue(requiredDisciplines.all { required -> programs.any { it.discipline == required } }, "Missing required disciplines")
        assertTrue(programs.any { it.discipline == ProgramDiscipline.STRENGTH }, "Missing strength programs")
    }

    @Test
    fun seedTextHasNoMojibakeEscapesOrSlugWorkoutNames() {
        val mojibake = listOf("\u00C3", "\u00C2", "\u00E2\u20AC", "\u00C6", "\u0192", "\\u00")
        val slugName = Regex("^[a-z0-9-]+ - ")
        programFiles().forEach { file ->
            val text = file.readText(Charsets.UTF_8)
            mojibake.forEach { bad -> assertTrue(bad !in text, "${file.name}: contains suspicious text '$bad'") }
            ExchangeText.parse(text).contents.workouts.forEach { workout ->
                assertTrue(!slugName.containsMatchIn(workout.name), "${file.name}: slug-like workout name '${workout.name}'")
            }
        }
    }
}
