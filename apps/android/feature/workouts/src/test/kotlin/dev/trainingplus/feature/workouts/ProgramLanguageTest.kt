package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.TodayPlan
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.ProgramSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProgramLanguageTest {
    @Test
    fun programLabelsAndDatesUseTheSelectedLanguage() {
        assertEquals("Cursa", disciplineLabel(ProgramDiscipline.RUNNING, false, AppLanguage.CATALAN))
        assertEquals("Forza", disciplineLabel(ProgramDiscipline.STRENGTH, false, AppLanguage.ITALIAN))
        assertEquals("Avançat", levelLabel(ProgramLevel.ADVANCED, false, AppLanguage.CATALAN))
        assertEquals("Intermedio", levelLabel(ProgramLevel.INTERMEDIATE, false, AppLanguage.ITALIAN))
        assertTrue(formatDay(LocalDate.of(2026, 10, 28), false, AppLanguage.ITALIAN).contains("ott"))
        assertEquals("Running", disciplineLabel(ProgramDiscipline.RUNNING, false))
        assertEquals("Fuerza", disciplineLabel(ProgramDiscipline.STRENGTH, true))
    }

    @Test
    fun todayUsesProjectedSessionTextButPreservesUserAuthoredTitles() {
        val canonical = ProgramSession(id = "s", week = 1, index = 1, title = "Easy run")
        val projected = canonical.copy(title = "Cursa suau")
        val program =
            Program(
                id = "p",
                name = "Plan",
                discipline = ProgramDiscipline.RUNNING,
                level = ProgramLevel.BEGINNER,
                weeks = 1,
                sessionsPerWeek = 1,
                source = ProgramSource.USER,
                sessions = listOf(projected),
            )
        val today = TodayPlan.Workout(canonical, 1, false)
        assertEquals("Avui: Cursa suau", todayLine(today, program, emptyMap(), false, AppLanguage.CATALAN))
        assertEquals(
            "My own title",
            sessionTitle(canonical.copy(title = "My own title"), emptyMap(), false, AppLanguage.ITALIAN),
        )
    }
}
