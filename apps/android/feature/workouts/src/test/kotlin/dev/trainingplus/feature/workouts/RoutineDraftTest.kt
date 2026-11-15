package dev.trainingplus.feature.workouts

import androidx.lifecycle.SavedStateHandle
import dev.trainingplus.core.domain.RoutineEquipment
import dev.trainingplus.core.domain.RoutineFocus
import dev.trainingplus.core.domain.RoutineGoal
import dev.trainingplus.core.domain.RoutinePlace
import dev.trainingplus.core.domain.RoutineProblem
import dev.trainingplus.core.domain.RoutineStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(JUnit4::class)
class RoutineDraftTest {
    @Test
    fun cannotAdvanceUnansweredAndChangingGoalRestoresTheCorrectBranch() {
        val saved = SavedStateHandle()
        val model = RoutineSuggestionViewModel(saved)
        model.next()
        assertEquals(RoutineProblem.INCOMPLETE, model.state.value.error)
        model.edit { it.withGoal(RoutineGoal.CARDIO) }
        model.next()
        assertEquals(RoutineStep.PLACE, model.state.value.step)
        model.edit { it.withPlace(RoutinePlace.OUTDOOR).copy(equipment = RoutineEquipment.BICYCLE) }
        model.back()
        model.edit { it.withGoal(RoutineGoal.STRENGTH) }
        model.next()
        assertEquals(RoutineStep.FOCUS, model.state.value.step)
        assertNull(model.state.value.answers.equipment)
        model.edit { it.withFocus(RoutineFocus.UPPER) }
        val restored = RoutineSuggestionViewModel(saved)
        assertEquals(model.state.value.answers, restored.state.value.answers)
        assertEquals(RoutineStep.FOCUS, restored.state.value.step)
        restored.restart()
        assertNull(restored.state.value.answers.goal)
        assertFalse(restored.back())
    }

    @Test
    fun corruptDraftHasAnExplicitWarningAndDoesNotInventAnswers() {
        val model = RoutineSuggestionViewModel(SavedStateHandle(mapOf("routine-answers" to "{invalid")))
        assertEquals(RoutineProblem.INVALID_DRAFT, model.state.value.error)
        assertNull(model.state.value.answers.goal)
        model.edit { it.withGoal(RoutineGoal.MIXED) }
        assertNull(model.state.value.error)
    }

    @Test
    fun everyRoutineStringHasFourTranslationsAndMatchingArguments() {
        fun strings(locale: String): Map<String, String> {
            val nodes =
                DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(File("src/main/res/$locale/routine_strings.xml")).getElementsByTagName("string")
            return (0 until nodes.length).associate { index ->
                val node = nodes.item(index) as Element
                node.getAttribute("name") to node.textContent
            }
        }
        val base = strings("values")
        for (locale in listOf("values-es", "values-ca", "values-it")) {
            val translated = strings(locale)
            assertEquals(locale, base.keys, translated.keys)
            base.forEach { (key, value) ->
                val pattern = Regex("%\\d+\\$[dsf]")
                assertEquals(
                    key,
                    pattern.findAll(value).map { it.value }.toList(),
                    pattern.findAll(translated.getValue(key)).map { it.value }.toList(),
                )
            }
        }
    }
}
