package dev.trainingplus

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.designsystem.BarlowSemiCondensed
import dev.trainingplus.core.designsystem.HomeDesignColors
import dev.trainingplus.core.designsystem.Inter
import dev.trainingplus.core.designsystem.OpenTrainingLogo
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingTextButton
import dev.trainingplus.core.designsystem.OpenTrainingTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import dev.trainingplus.core.designsystem.R as BrandR

@RunWith(AndroidJUnit4::class)
class BrandingTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun lightThemeUsesOfficialLogoTypographyAndAccessibleBrandColors() {
        checkTheme(dark = false)
    }

    @Test
    fun darkThemeUsesOfficialLogoTypographyAndAccessibleBrandColors() {
        checkTheme(dark = true)
    }

    @Test
    fun launcherNameIconsAndBundledFontsUseNewBrandWithoutChangingApplicationId() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.applicationInfo
        assertEquals("dev.trainingplus.journal", context.packageName)
        assertEquals("OpenTraining+", context.packageManager.getApplicationLabel(info))
        assertTrue(info.icon != 0)
        assertNotNull(context.packageManager.getApplicationIcon(info))
        assertNotNull(ResourcesCompat.getFont(context, BrandR.font.archivo_extrabold))
        assertNotNull(ResourcesCompat.getFont(context, BrandR.font.inter_regular))
    }

    private fun checkTheme(dark: Boolean) {
        lateinit var colors: ColorScheme
        var textButtonColor = Color.Unspecified
        var outlinedButtonColor = Color.Unspecified
        compose.setContent {
            OpenTrainingTheme(darkTheme = dark) {
                colors = MaterialTheme.colorScheme
                assertEquals(Inter, MaterialTheme.typography.headlineMedium.fontFamily)
                assertEquals(BarlowSemiCondensed, MaterialTheme.typography.displayLarge.fontFamily)
                assertEquals(Inter, MaterialTheme.typography.bodyMedium.fontFamily)
                Column {
                    OpenTrainingLogo()
                    OpenTrainingTextButton(onClick = {}) {
                        textButtonColor = LocalContentColor.current
                        Text("Action")
                    }
                    OpenTrainingOutlinedButton(onClick = {}) {
                        outlinedButtonColor = LocalContentColor.current
                        Text("Secondary action")
                    }
                }
            }
        }
        compose.onNodeWithContentDescription("OpenTraining+").assertIsDisplayed()
        compose.runOnIdle {
            val expected = if (dark) HomeDesignColors.Dark else HomeDesignColors.Light
            assertEquals(expected.ember, colors.primary)
            assertEquals(expected.onEmber, colors.onPrimary)
            assertEquals(colors.onSurface, textButtonColor)
            assertEquals(colors.onSurface, outlinedButtonColor)
            assertEquals(expected.background, colors.background)
            assertTrue(ColorUtils.calculateContrast(colors.onPrimary.toArgb(), colors.primary.toArgb()) >= 4.5)
            assertTrue(ColorUtils.calculateContrast(colors.onSurface.toArgb(), colors.surface.toArgb()) >= 4.5)
            assertTrue(ColorUtils.calculateContrast(colors.onSurfaceVariant.toArgb(), colors.surface.toArgb()) >= 4.5)
            assertTrue(ColorUtils.calculateContrast(textButtonColor.toArgb(), colors.surface.toArgb()) >= 4.5)
            assertTrue(ColorUtils.calculateContrast(outlinedButtonColor.toArgb(), colors.surface.toArgb()) >= 4.5)
        }
    }
}
