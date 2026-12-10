package dev.trainingplus.feature.workouts

import dev.trainingplus.core.designsystem.BackdropPreset
import dev.trainingplus.core.designsystem.OpenTrainingPalette
import dev.trainingplus.core.designsystem.OpenTrainingTextScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPreferencesTest {
    @Test
    fun freshDefaultsMatchTheNewApp() {
        val preferences = AppPreferences()
        assertEquals("kg", preferences.unit)
        assertEquals("dark", preferences.theme)
        assertEquals("en", preferences.locale)
        assertFalse(preferences.appGuideSeen)
        assertFalse(preferences.workoutGuideSeen)
    }

    @Test
    fun guidesAreIndependentDurableSettingsAndAppearanceResetDoesNotReplayThem() {
        val original = AppPreferences.decode("""{"locale":"it","future":42}""")
        val appSeen = original.update(AppPreferences.APP_GUIDE, "seen")
        assertTrue(appSeen.appGuideSeen)
        assertFalse(appSeen.workoutGuideSeen)
        val bothSeen = appSeen.update(AppPreferences.WORKOUT_GUIDE, "seen").update("theme", "light")
        val restored = AppPreferences.decode(bothSeen.resetAppearance().values.toString())
        assertTrue(restored.appGuideSeen)
        assertTrue(restored.workoutGuideSeen)
        assertEquals("it", restored.locale)
        assertEquals("42", restored.values.getValue("future").toString())
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidGuideCompletionDoesNotSilentlySuppressHelp() {
        AppPreferences.decode("""{"appGuide":"maybe"}""")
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

    @Test
    fun existingSettingsWithoutAppearanceKeysDecodeToRefreshDefaults() {
        val preferences = AppPreferences.decode("""{"unit":"lb","theme":"light","shareStudioGps":{"layout":"ROUTE"}}""")
        assertEquals(OpenTrainingPalette.SIGNAL_ORANGE, preferences.paletteChoice)
        assertEquals(OpenTrainingTextScale.STANDARD, preferences.textScale)
        assertNull(preferences.backdrop)
        assertEquals("signal", preferences.palette)
        assertEquals("standard", preferences.textSize)
        assertEquals(BackdropPreset.NONE_KEY, preferences.background)
    }

    @Test
    fun appearanceEditsMapToDesignSystemChoices() {
        val preferences =
            AppPreferences()
                .update("palette", "ultraviolet")
                .update("textSize", "large")
                .update("background", "prism")
        assertEquals(OpenTrainingPalette.ULTRAVIOLET, preferences.paletteChoice)
        assertEquals(OpenTrainingTextScale.LARGE, preferences.textScale)
        assertEquals(BackdropPreset.PRISM_GRID, preferences.backdrop)
        assertNull(preferences.update("background", "none").backdrop)
        for (palette in OpenTrainingPalette.entries) {
            assertEquals(palette, AppPreferences().update("palette", palette.key).paletteChoice)
        }
        for (scale in OpenTrainingTextScale.entries) {
            assertEquals(scale, AppPreferences().update("textSize", scale.key).textScale)
        }
        for (preset in BackdropPreset.entries) {
            assertEquals(preset, AppPreferences().update("background", preset.key).backdrop)
        }
    }

    @Test
    fun resetAppearanceKeepsUnitLanguageShareStudioAndUnknownKeys() {
        val stored =
            AppPreferences.decode(
                """{"unit":"lb","locale":"es","theme":"light","palette":"volt","textSize":"compact",""" +
                    """"background":"none","shareStudioWod":{"layout":"SCORE_HERO"},"future":42}""",
            )
        val reset = stored.resetAppearance()
        assertEquals("lb", reset.unit)
        assertEquals("es", reset.locale)
        assertEquals("dark", reset.theme)
        assertEquals(OpenTrainingPalette.Default, reset.paletteChoice)
        assertEquals(OpenTrainingTextScale.Default, reset.textScale)
        assertNull(reset.backdrop)
        assertEquals(stored.values.getValue("shareStudioWod"), reset.values.getValue("shareStudioWod"))
        assertEquals("42", reset.values.getValue("future").toString())
        for (key in AppPreferences.APPEARANCE_KEYS) assertFalse(key in reset.values)
        assertEquals(reset, AppPreferences.decode(reset.values.toString()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedPaletteEditsAreRejected() {
        AppPreferences().update("palette", "rainbow")
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedStoredTextSizeFails() {
        AppPreferences.decode("""{"textSize":"huge"}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedBackgroundEditsAreRejected() {
        AppPreferences().update("background", "aurora")
    }
}
