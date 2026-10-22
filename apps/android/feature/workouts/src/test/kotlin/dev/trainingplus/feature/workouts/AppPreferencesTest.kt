package dev.trainingplus.feature.workouts

import org.junit.Assert.assertEquals
import org.junit.Test

class AppPreferencesTest {
    @Test
    fun freshDefaultsMatchTheNewApp() {
        val preferences = AppPreferences()
        assertEquals("kg", preferences.unit)
        assertEquals("dark", preferences.theme)
        assertEquals("en", preferences.locale)
    }

    @Test
    fun settingsEditsPreserveOtherValuesAndUnknownKeys() {
        val preferences =
            AppPreferences.decode("""{"unit":"lb","theme":"system","locale":"es","variant":"scaled","future":42}""")
                .update("theme", "light")
        assertEquals("lb", preferences.unit)
        assertEquals("es", preferences.locale)
        assertEquals("light", preferences.theme)
        assertEquals("42", preferences.values.getValue("future").toString())
        assertEquals("\"scaled\"", preferences.values.getValue("variant").toString())
        assertEquals(preferences, AppPreferences.decode(preferences.values.toString()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun impossibleSettingsFailInsteadOfBeingSilentlyReplaced() {
        AppPreferences.decode("""{"unit":"stones"}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonStringSettingsFailInsteadOfBeingCoerced() {
        AppPreferences.decode("""{"locale":42}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownSettingEditsAreRejected() {
        AppPreferences().update("workouts", "[]")
    }
}
