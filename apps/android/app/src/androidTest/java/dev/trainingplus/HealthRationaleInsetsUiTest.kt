package dev.trainingplus

import android.graphics.Color
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import dev.trainingplus.feature.health.HealthPermissionsRationaleActivity
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HealthRationaleInsetsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<HealthPermissionsRationaleActivity>()

    @Test
    fun permissionRationaleTitleAndCloseActionAvoidSystemBarsAndCutouts() {
        compose.onNodeWithTag("health-rationale-title").performScrollTo().assertIsDisplayed()
        val title = compose.onNodeWithTag("health-rationale-title").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle {
            val window = compose.activity.window
            val insets = requireNotNull(ViewCompat.getRootWindowInsets(window.decorView))
                .getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            assertTrue(title.top >= insets.top)
            assertTrue(title.left >= insets.left)
            assertTrue(title.right <= window.decorView.width - insets.right)
            assertTrue(WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars)
            if (Build.VERSION.SDK_INT < 35) {
                assertEquals(Color.TRANSPARENT, window.statusBarColor)
                assertEquals(Color.TRANSPARENT, window.navigationBarColor)
            }
            if (Build.VERSION.SDK_INT >= 29) assertTrue(!window.isNavigationBarContrastEnforced)
        }
        compose.onNodeWithTag("health-rationale-close").performScrollTo().assertIsDisplayed()
        val close = compose.onNodeWithTag("health-rationale-close").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle {
            val decor = compose.activity.window.decorView
            val bottom = requireNotNull(ViewCompat.getRootWindowInsets(decor))
                .getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()).bottom
            assertTrue(close.bottom <= decor.height - bottom)
        }
    }
}
