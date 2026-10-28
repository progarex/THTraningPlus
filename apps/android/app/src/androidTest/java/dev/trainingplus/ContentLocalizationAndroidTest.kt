package dev.trainingplus

import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.domain.ContentLocalization
import dev.trainingplus.core.domain.ExpansionLibrary
import dev.trainingplus.core.domain.LibraryRules
import dev.trainingplus.core.model.AppLanguage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentLocalizationAndroidTest {
    @Test
    fun packagedCatalogsAndNumericTemplatesWorkWithAndroidRegex() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val seed = context.assets.open("opentraining_workout_library.json").bufferedReader().use { LibraryRules.decode(it.readText()) }
        val workouts = seed.workouts + ExpansionLibrary.validated(seed.movements).workouts
        for (language in listOf(AppLanguage.CATALAN, AppLanguage.ITALIAN)) {
            workouts.forEach { workout ->
                val localized = ContentLocalization.workout(workout, language)
                assertTrue(localized.name.isNotBlank())
                assertFalse("${workout.id}: raw bilingual description", localized.description.orEmpty().contains("\u2063"))
            }
            val amber = ContentLocalization.workout(workouts.first { it.name == "Amber Circuit" }, language)
            assertTrue(amber.name in listOf("Circuit d'ambre", "Circuito d'ambra"))
            val running = ContentLocalization.workout(workouts.first { it.name == "Easy 3K" }, language)
            assertTrue(running.name in listOf("Cursa suau de 3 km", "Corsa facile di 3 km"))
            assertFalse(running.description.orEmpty().contains("warm-up"))
        }
        val movements = seed.movements.associateBy { it.key }
        val started = SystemClock.elapsedRealtime()
        workouts.forEach { workout ->
            assertTrue(ContentLocalization.searchText(workout, movements).isNotBlank())
        }
        val elapsed = SystemClock.elapsedRealtime() - started
        assertTrue("Multilingual search indexing took $elapsed ms", elapsed < 10_000)
    }
}
