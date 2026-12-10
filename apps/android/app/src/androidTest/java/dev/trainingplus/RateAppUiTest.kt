package dev.trainingplus

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import dev.trainingplus.feature.workouts.RateAppButton
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class RateAppUiTest {
    @get:Rule val compose = createComposeRule()
    private val listing = "https://play.google.com/store/apps/details?id=dev.trainingplus.journal"

    private fun show(start: (Intent) -> Unit) {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val context = object : ContextWrapper(base) {
            override fun startActivity(intent: Intent) = start(intent)
        }
        compose.setContent {
            CompositionLocalProvider(LocalContext provides context) {
                MaterialTheme { RateAppButton() }
            }
        }
    }

    @Test
    fun rateButtonPrefersTheProductionListingInGooglePlayWithoutSubmittingARating() {
        val intents = mutableListOf<Intent>()
        show { intents += it }
        compose.onNodeWithTag("settings-rate").performClick()
        compose.runOnIdle {
            assertEquals(1, intents.size)
            assertEquals(Intent.ACTION_VIEW, intents.single().action)
            assertEquals("com.android.vending", intents.single().`package`)
            assertEquals(listing, intents.single().dataString)
        }
    }

    @Test
    fun missingPlayStoreFallsBackToBrowserAndDoesNotUseThePreviewPackage() {
        val intents = mutableListOf<Intent>()
        show {
            intents += it
            if (it.`package` == "com.android.vending") throw ActivityNotFoundException()
        }
        compose.onNodeWithTag("settings-rate").performClick()
        compose.runOnIdle {
            assertEquals(2, intents.size)
            assertEquals(null, intents.last().`package`)
            assertEquals(listing, intents.last().dataString)
        }
        compose.onNodeWithTag("settings-rate-error").assertDoesNotExist()
    }

    @Test
    fun unavailableStoreAndBrowserShowAnActionableErrorAndAllowRetry() {
        var available = false
        val intents = mutableListOf<Intent>()
        show {
            if (!available) throw ActivityNotFoundException()
            intents += it
        }
        compose.onNodeWithTag("settings-rate").performClick()
        compose.onNodeWithTag("settings-rate-error").assertIsDisplayed()
        compose.onNodeWithText(listing, substring = true).assertIsDisplayed()
        compose.runOnIdle { available = true }
        compose.onNodeWithTag("settings-rate").performClick()
        compose.onNodeWithTag("settings-rate-error").assertDoesNotExist()
        compose.runOnIdle { assertTrue(intents.isNotEmpty()) }
    }
}
