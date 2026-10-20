package dev.trainingplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JournalSmokeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun offlineDashboardCanOpenLibrary() {
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasText("Make room for progress.")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Local only").assertIsDisplayed()
        compose.onNodeWithText("Make room for progress.").assertIsDisplayed()
        compose.onNodeWithText("Library").performClick()
        compose.onNodeWithText("Your training library").assertIsDisplayed()
        compose.onNodeWithText("Everyday foundation").performScrollTo().assertIsDisplayed()
    }
}
