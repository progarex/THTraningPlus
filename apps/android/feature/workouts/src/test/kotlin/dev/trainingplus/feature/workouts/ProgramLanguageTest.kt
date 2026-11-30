package dev.trainingplus.feature.workouts

import dev.trainingplus.core.domain.TodayPlan
import dev.trainingplus.core.model.AppLanguage
import dev.trainingplus.core.model.Program
import dev.trainingplus.core.model.ProgramDiscipline
import dev.trainingplus.core.model.ProgramLevel
import dev.trainingplus.core.model.ProgramSession
import dev.trainingplus.core.model.ProgramSource
import dev.trainingplus.core.model.ProgramTarget
import dev.trainingplus.core.model.ProgramTargetComparison
import dev.trainingplus.core.model.ProgramTargetMetric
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

    @Test
    fun structuredTargetsHaveLocalizedUnitsWithoutChangingFreeformLabels() {
        assertEquals(
            "≥ 5000 m",
            targetLabel(
                ProgramTarget(ProgramTargetMetric.DISTANCE_M, 5000.0),
                AppLanguage.ENGLISH,
            ),
        )
        assertEquals(
            "8 sesiones",
            targetLabel(
                ProgramTarget(ProgramTargetMetric.SESSIONS, 8.0, label = "8 sesiones"),
                AppLanguage.SPANISH,
            ),
        )
    }

    @Test
    fun editingAProgramTargetPreservesComparisonUpperBoundAndLabelUnlessChanged() {
        val original =
            ProgramTarget(
                metric = ProgramTargetMetric.LOAD_KG,
                value = 60.0,
                comparison = ProgramTargetComparison.BETWEEN,
                upperValue = 70.0,
                label = "Working range",
            )

        assertEquals(
            original.copy(value = 62.5),
            editedProgramTarget(original, original.metric, 62.5, original.label.orEmpty()),
        )
        assertEquals(
            ProgramTarget(ProgramTargetMetric.REPETITIONS, 8.0, label = "Working range"),
            editedProgramTarget(original, ProgramTargetMetric.REPETITIONS, 8.0, "Working range"),
        )
    }
}
