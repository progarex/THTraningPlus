package dev.trainingplus.feature.workouts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceOptionsTest {
    private val groups =
        mapOf(
            "theme" to AppearanceOptions::modes,
            "palette" to AppearanceOptions::palettes,
            "textSize" to AppearanceOptions::textSizes,
            "background" to AppearanceOptions::backgrounds,
        )

    @Test
    fun everyOptionIsAcceptedByStoredPreferences() {
        for ((key, options) in groups) {
            for (option in options(false)) {
                assertEquals(option.key, AppPreferences().update(key, option.key).values.getValue(key).toString().trim('"'))
            }
        }
        assertEquals(AppPreferences.APPEARANCE_KEYS, groups.keys)
    }

    @Test
    fun optionsCoverEveryChoiceInBothLanguagesWithDistinctLabels() {
        assertEquals(listOf("dark", "light", "system"), AppearanceOptions.modes(false).map { it.key })
        assertEquals(
            listOf("signal", "cyan", "volt", "ultraviolet", "rose", "mint", "sky", "amber"),
            AppearanceOptions.palettes(false).map { it.key },
        )
        assertEquals(listOf("compact", "standard", "large"), AppearanceOptions.textSizes(false).map { it.key })
        assertEquals(
            listOf("none", "contour", "velocity", "topographic", "prism"),
            AppearanceOptions.backgrounds(false).map { it.key },
        )
        for (options in groups.values) {
            val english = options(false)
            val spanish = options(true)
            assertEquals(english.map { it.key }, spanish.map { it.key })
            assertEquals(english.size, english.map { it.label }.toSet().size)
            assertEquals(spanish.size, spanish.map { it.label }.toSet().size)
            assertTrue(english.zip(spanish).any { (en, es) -> en.label != es.label })
        }
        assertEquals("Signal Orange", AppearanceOptions.palettes(false).first().label)
        assertEquals("Naranja Se\u00f1al", AppearanceOptions.palettes(true).first().label)
        assertNotEquals(AppearanceOptions.reset(false), AppearanceOptions.reset(true))
        assertEquals("Apariencia", AppearanceOptions.title(true))
    }
}
