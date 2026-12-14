package dev.trainingplus

import android.graphics.Color
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import dev.trainingplus.core.database.AppSettingsRow
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.feature.workouts.LibraryViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class EdgeToEdgeUiTest {
    @get:Rule(order = 0)
    val fixture = object : ExternalResource() {
        override fun before() {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            context.deleteDatabase("journal.db")
            val database = JournalDatabase.open(context)
            try {
                database.training().saveProfile(LocalProfileRow(payload = """{"name":"Insets test"}"""))
                database.settings().write(
                    AppSettingsRow(payload = """{"theme":"light","appGuide":"seen","workoutGuide":"seen"}"""),
                )
            } finally {
                database.close()
            }
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForHome() {
        compose.waitUntil(25_000) {
            compose.onAllNodes(hasTestTag("home-feed")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    private fun assertSafe(bounds: Rect, keyboard: Boolean = false) {
        compose.runOnIdle {
            val decor = compose.activity.window.decorView
            val insets = requireNotNull(ViewCompat.getRootWindowInsets(decor))
            val types = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or
                if (keyboard) WindowInsetsCompat.Type.ime() else 0
            val safe = insets.getInsets(types)
            assertTrue("left $bounds / $safe", bounds.left >= safe.left - 1f)
            assertTrue("top $bounds / $safe", bounds.top >= safe.top - 1f)
            assertTrue("right $bounds / $safe", bounds.right <= decor.width - safe.right + 1f)
            assertTrue("bottom $bounds / $safe", bounds.bottom <= decor.height - safe.bottom + 1f)
        }
    }

    private fun assertChrome() {
        waitForHome()
        compose.runOnIdle {
            val content = compose.activity.findViewById<View>(android.R.id.content)
            val decor = compose.activity.window.decorView
            val location = IntArray(2)
            content.getLocationInWindow(location)
            assertEquals("content must extend to window top", 0, location[1])
            assertEquals("content must extend to window bottom", decor.height, content.height)
            assertEquals("content must extend to both window sides", decor.width, content.width)
            if (Build.VERSION.SDK_INT < 35) {
                assertEquals(Color.TRANSPARENT, compose.activity.window.statusBarColor)
                assertEquals(Color.TRANSPARENT, compose.activity.window.navigationBarColor)
            }
            if (Build.VERSION.SDK_INT >= 29) assertTrue(!compose.activity.window.isNavigationBarContrastEnforced)
            if (Build.VERSION.SDK_INT >= 28) {
                assertEquals(
                    if (Build.VERSION.SDK_INT >= 30) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    },
                    compose.activity.window.attributes.layoutInDisplayCutoutMode,
                )
            }
        }
        assertSafe(compose.onNodeWithContentDescription("OpenTraining+").fetchSemanticsNode().boundsInRoot)
        assertSafe(compose.onNodeWithTag("header-health").fetchSemanticsNode().boundsInRoot)
        assertSafe(compose.onNodeWithTag("nav-home").fetchSemanticsNode().boundsInRoot)
        assertSafe(compose.onNodeWithTag("home-feed").fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun mainChromeAvoidsInsetsInPortraitLandscapeAndBothAppThemes() {
        assertChrome()
        compose.runOnIdle {
            val window = compose.activity.window
            assertTrue(WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars)
            ViewModelProvider(compose.activity)[LibraryViewModel::class.java].updatePreference("theme", "dark")
        }
        compose.waitUntil(5000) {
            val window = compose.activity.window
            !WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars
        }
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        try {
            device.setOrientationLeft()
            compose.waitUntil(10_000) { compose.activity.resources.configuration.orientation == 2 }
            assertChrome()
            if (InstrumentationRegistry.getArguments().getString("edgeExpectCutout") == "true") {
                compose.runOnIdle {
                    val cutout = requireNotNull(ViewCompat.getRootWindowInsets(compose.activity.window.decorView))
                        .getInsets(WindowInsetsCompat.Type.displayCutout())
                    assertTrue("landscape test must exercise a real side cutout", cutout.left > 0 || cutout.right > 0)
                }
            }
        } finally {
            device.setOrientationNatural()
            compose.waitUntil(10_000) { compose.activity.resources.configuration.orientation == 1 }
            compose.waitForIdle()
            device.unfreezeRotation()
        }
    }

    @Test
    fun keyboardSaveActionAndMovementSheetStayInsideSafeBounds() {
        waitForHome()
        // New workout lives in More tools, after Quick Journal took its place in the action row.
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        compose.onNodeWithTag("home-create").performScrollTo().performClick()
        compose.onNodeWithTag("builder-name").performScrollTo().performClick().performTextInput("Insets workout")
        compose.waitUntil(10_000) {
            ViewCompat.getRootWindowInsets(compose.activity.window.decorView)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        }
        compose.onNodeWithTag("builder-save").performScrollTo().assertIsDisplayed()
        assertSafe(compose.onNodeWithTag("builder-save").fetchSemanticsNode().boundsInRoot, keyboard = true)
        Espresso.closeSoftKeyboard()
        compose.onNodeWithText("Browse movements").performScrollTo().performClick()
        compose.onNodeWithTag("movement-picker-search").assertIsDisplayed()
        assertSafe(compose.onNodeWithTag("movement-picker-search").fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithTag("movement-picker").assertDoesNotExist()
    }
}
