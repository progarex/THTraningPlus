package dev.trainingplus.core.domain

import dev.trainingplus.core.model.CatalogMovement
import dev.trainingplus.core.model.Measure
import dev.trainingplus.core.model.ScanMovement
import dev.trainingplus.core.model.WorkoutFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WorkoutTextParserTest {
    private val parser =
        WorkoutTextParser(
            listOf(
                CatalogMovement("thruster", "Thruster", "Thruster", Measure.REPS, "WEIGHTLIFTING"),
                CatalogMovement("pull_up", "Pull-up", "Dominada", Measure.REPS, "GYMNASTICS"),
                CatalogMovement("burpee", "Burpee", "Burpee", Measure.REPS, "GYMNASTICS"),
                CatalogMovement("run", "Run", "Carrera", Measure.DISTANCE, "ENDURANCE"),
                CatalogMovement("wall_ball", "Wall ball", "Balón a la pared", Measure.REPS, "WEIGHTLIFTING"),
                CatalogMovement("row_cal", "Row calories", "Remo calorías", Measure.CALORIES, "ENDURANCE"),
            ),
        )

    @Test
    fun `explicit amrap maps local movements quantities and distance`() {
        val draft = parser.parse("Lunch\nAMRAP 12 min\n10 wall balls\n8 burpees\n200 m run")
        val workout = parser.workout(draft, "custom-test")
        assertEquals("Lunch", workout.name)
        assertEquals(WorkoutFormat.AMRAP, workout.blocks.single().format)
        assertEquals(720, workout.blocks.single().durationSec)
        assertEquals(listOf("wall_ball", "burpee", "run"), workout.blocks.single().items.map { it.movement })
        assertEquals(200.0, workout.blocks.single().items.last().distanceM)
        assertEquals(dev.trainingplus.core.model.ScoreType.ROUNDS, workout.blocks.single().scoreType)
    }

    @Test
    fun `descending schemes keep weights and cap`() {
        val draft = parser.parse("Fran\nFor time\n21-15-9\nThrusters 43/30 kg\nPull ups\nTime cap 15:00")
        val workout = parser.workout(draft, "custom-test")
        assertEquals(listOf(21, 15, 9), workout.blocks.single().repScheme)
        assertEquals(900, workout.blocks.single().timeCapSec)
        assertEquals(43.0, workout.blocks.single().items.first().rxLoadKg?.male)
        assertEquals(30.0, workout.blocks.single().items.first().rxLoadKg?.female)
    }

    @Test
    fun `same movement appears independently and blocks stay ordered`() {
        val draft = parser.parse("Lunch\nFor time\n10 burpees\n20 burpees\nAMRAP 5 min\n8 pull ups")
        val workout = parser.workout(draft, "custom-test")
        assertEquals(2, workout.blocks.size)
        assertEquals(listOf(10, 20), workout.blocks.first().items.map { it.reps })
        assertEquals(300, workout.blocks.last().durationSec)
    }

    @Test
    fun `unclear units and movements never silently save`() {
        val draft = parser.parse("Test\nFor time\n10 burpees\n12 mystery lift 95/65")
        assertEquals("", draft.blocks.single().items.last().movement)
        assertTrue(draft.blocks.single().items.last().needsReview)
        assertThrows(IllegalArgumentException::class.java) { parser.workout(draft, "custom-test") }
    }

    @Test
    fun `typo offers a local candidate but does not choose it`() {
        val item = parser.resolve("12 thrustr")
        assertEquals("", item.movement)
        assertTrue("thruster" in item.candidates)
        assertTrue(item.needsReview)
    }

    @Test
    fun `format and duration must not be invented`() {
        val noFormat = parser.parse("Test\n21-15-9\nThrusters\nPull ups")
        assertEquals("", noFormat.blocks.single().format)
        assertThrows(IllegalArgumentException::class.java) { parser.workout(noFormat, "custom-test") }
        val noUnit = parser.parse("Test\nAMRAP 12\n10 burpees")
        assertEquals("", noUnit.blocks.single().durationSec)
        assertThrows(IllegalArgumentException::class.java) { parser.workout(noUnit, "custom-test") }
    }

    @Test
    fun `Spanish and explicit pounds are normalized locally`() {
        val draft = parser.parse("Entreno\n3 rondas por tiempo\n10 dominadas\n10 thrusters 95 lb\nDescanso 30 segundos")
        val workout = parser.workout(draft, "custom-test")
        assertEquals(3, workout.blocks.single().rounds)
        assertEquals(30, workout.blocks.single().restBetweenRoundsSec)
        assertEquals(95 * ScoreRules.POUNDS_TO_KG, workout.blocks.single().items.last().rxLoadKg!!.male, 0.00001)
    }

    @Test
    fun `machine calories are not expenditure and kilometres become metres`() {
        val item = parser.resolve("40 cal row calories")
        assertEquals("row_cal", item.movement)
        assertFalse(item.needsReview)
        val distance = parser.resolve("1.5km run")
        assertEquals("1500.0", distance.quantity)
    }

    @Test
    fun `column headings survive as unresolved text`() {
        val draft = parser.parse("Test\nFor time\nRx / Scaled\n10 burpees")
        assertTrue(draft.blocks.single().unresolved.contains("Rx / Scaled"))
        assertThrows(IllegalArgumentException::class.java) { parser.workout(draft, "custom-test") }
    }

    @Test
    fun `correcting an unknown row produces a normal saved prescription`() {
        val draft = parser.parse("Test\nFor time\n10 burpees\n15 unknown")
        val corrected =
            draft.copy(
                blocks =
                    draft.blocks.map {
                        it.copy(items = it.items.dropLast(1) + ScanMovement(movement = "pull_up", quantity = "15"))
                    },
            )
        assertEquals(15, parser.workout(corrected, "custom-test").blocks.single().items.last().reps)
    }

    @Test
    fun `invalid quantities and infinity are rejected`() {
        val draft = parser.parse("Test\nFor time\n0 burpees")
        assertThrows(IllegalArgumentException::class.java) { parser.workout(draft, "custom-test") }
        val distance = parser.parse("Test\nFor time\n1 run")
        val invalid = distance.copy(blocks = distance.blocks.map { it.copy(items = it.items.map { row -> row.copy(quantity = "NaN") }) })
        assertThrows(IllegalArgumentException::class.java) { parser.workout(invalid, "custom-test") }
    }

    @Test
    fun `time parsing is bounded and does not treat arbitrary numbers as seconds`() {
        assertEquals(90, WorkoutTextParser.timeInSeconds("1:30"))
        assertEquals(90, WorkoutTextParser.timeInSeconds("1 min 30 sec"))
        assertEquals(null, WorkoutTextParser.timeInSeconds("95"))
        assertEquals(null, WorkoutTextParser.timeInSeconds("1:99"))
    }

    @Test
    fun `suffix distance and every minute intervals do not lose prescriptions`() {
        val draft = parser.parse("Test\nEvery 2 minutes for 6 rounds\nRun 500 m")
        assertEquals("120", draft.blocks.single().intervalSec)
        assertEquals("6", draft.blocks.single().rounds)
        assertEquals(500.0, parser.workout(draft, "custom-test").blocks.single().items.single().distanceM)
    }

    @Test
    fun `actual local catalogue recognises aliases but unitless distance needs review`() {
        val library =
            dev.trainingplus.core.model.LibraryJson.decodeFromString<dev.trainingplus.core.model.WorkoutLibrary>(
                java.io.File(System.getProperty("library.seed")).readText(),
            )
        val engine = WorkoutTextParser(library.movements)
        assertEquals("row_cal", engine.resolve("40 cal row").movement)
        assertEquals("row", engine.resolve("500m row").movement)
        assertEquals("row_cal", engine.resolve("Row (calories) 40 cal").movement)
        assertEquals("double_under", engine.resolve("50 DU").movement)
        assertTrue(engine.resolve("500 run").needsReview)
        assertEquals("", engine.resolve("12 magic muscle").movement)
    }
}
