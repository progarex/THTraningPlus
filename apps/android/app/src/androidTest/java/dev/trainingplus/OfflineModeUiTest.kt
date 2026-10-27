package dev.trainingplus

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import dev.trainingplus.core.featureflags.FeatureFlags
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class OfflineModeUiTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val fixture =
        object : ExternalResource() {
            override fun before() {
                assumeFalse("Only the default offline build hides online features", FeatureFlags.ONLINE_ENABLED)
                context.deleteDatabase("journal.db")
                val db = JournalDatabase.open(context)
                try {
                    db.training().saveProfile(LocalProfileRow(payload = """{"name":"Offline Athlete"}"""))
                } finally {
                    db.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun absent(tag: String) =
        compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()

    @Test
    fun clubsAndOnlineAccountAreNotOffered() {
        compose.waitUntil(20_000) { !absent("nav-settings") }
        assertTrue(absent("nav-clubs"))
        compose.onNodeWithText("On device").assertIsDisplayed()
        compose.onNodeWithTag("nav-settings").performClick()
        compose.waitUntil(10_000) { !absent("settings-help") }
        assertTrue(absent("settings-online-account"))
        assertTrue(absent("settings-clubs"))
        assertTrue(absent("settings-online-username"))
    }
}
