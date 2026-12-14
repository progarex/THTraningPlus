package dev.trainingplus

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import dev.trainingplus.core.database.JournalDatabase
import dev.trainingplus.core.database.LocalProfileRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource

class HomeHubUiTest {
    @get:Rule(order = 0)
    val fresh =
        object : ExternalResource() {
            override fun before() {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                context.deleteDatabase("journal.db")
                val database = JournalDatabase.open(context)
                try {
                    database.training().saveProfile(LocalProfileRow(payload = """{"name":"Home athlete"}"""))
                } finally {
                    database.close()
                }
            }
        }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun waitForHome() {
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag("home-feed")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
    }

    @Test fun heroPrecedesThreeHorizontalTilesAndMoreHidesSecondaryFeatures() {
        waitForHome()
        val tiles =
            listOf("home-journal", "home-find", "home-more").map {
                compose.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot
            }
        tiles.forEach {
            assertEquals(tiles.first().top, it.top, 1f)
            assertEquals(tiles.first().width, it.width, 1f)
        }
        org.junit.Assert.assertTrue(compose.onNodeWithTag("home-track-live").fetchSemanticsNode().boundsInRoot.bottom <= tiles.first().top)
        compose.onNodeWithTag("home-create").assertDoesNotExist()
        compose.onNodeWithTag("home-scan").assertDoesNotExist()
        compose.onNodeWithTag("home-competition").assertDoesNotExist()
        compose.onNodeWithTag("home-clock").assertDoesNotExist()
        compose.onNodeWithTag("home-posture").assertDoesNotExist()
        compose.onNodeWithTag("home-velocity").assertDoesNotExist()
        compose.onNodeWithTag("home-rm").assertDoesNotExist()
        compose.onNodeWithTag("home-routine-suggestion").assertDoesNotExist()
        compose.onNodeWithTag("live-activity-search").assertDoesNotExist()
        compose.onNodeWithTag("home-more").performClick()
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("home-scan"))
        compose.onNodeWithTag("home-create").assertExists()
        compose.onNodeWithTag("home-scan").assertExists()
        compose.onNodeWithTag("home-competition").assertExists()
        compose.onNodeWithTag("home-clock").assertExists()
        // New workout is the first tool, followed by the timer and the scanner on the same row.
        val tools =
            listOf("home-create", "home-clock", "home-scan").map {
                compose.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot
            }
        tools.forEach {
            assertEquals(tools.first().top, it.top, 1f)
            assertEquals(tiles.first().width, it.width, 1f)
            assertEquals(tools.first().height, it.height, 1f)
        }
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("home-rm"))
        compose.onNodeWithTag("home-posture").assertDoesNotExist()
        compose.onNodeWithTag("home-velocity").assertDoesNotExist()
        val localTools =
            listOf("home-rm", "home-routine-suggestion").map {
                compose.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot
            }
        localTools.forEach {
            assertEquals(localTools.first().top, it.top, 1f)
            assertEquals(tiles.first().width, it.width, 1f)
            assertEquals(localTools.first().height, it.height, 1f)
        }
        assertTrue(localTools.zipWithNext().all { (left, right) -> left.right < right.left })
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("home-more"))
        compose.onNodeWithTag("home-more").performClick()
        compose.onNodeWithTag("home-scan").assertDoesNotExist()
        compose.onNodeWithTag("home-posture").assertDoesNotExist()
        compose.onNodeWithTag("home-velocity").assertDoesNotExist()
        compose.onNodeWithTag("home-rm").assertDoesNotExist()
    }

    @Test fun eachNewToolOpensItsOwnScreenAndBackReturnsHome() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        for ((tile, screen) in
            listOf(
                "home-rm" to "rm-calculator",
                "home-routine-suggestion" to "routine-suggestion",
                "home-strength-sets" to "strength-tool",
                "home-weekly-goals" to "goals-tool",
                "home-body-measurements" to "body-tool",
                "home-material-profiles" to "material-tool",
            )
        ) {
            waitForHome()
            compose.onNodeWithTag("home-more").performScrollTo().performClick()
            compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag(tile))
            compose.onNodeWithTag(tile).performClick()
            compose.waitUntil(20_000) {
                compose.onAllNodes(hasTestTag(screen)).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            compose.onNodeWithTag("nav-home").assertDoesNotExist()
            device.pressBack()
            waitForHome()
        }
    }

    @Test fun calculatorDestinationSurvivesActivityRecreation() {
        waitForHome()
        compose.onNodeWithTag("home-more").performScrollTo().performClick()
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("home-rm"))
        compose.onNodeWithTag("home-rm").performClick()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(20_000) {
            compose.onAllNodes(hasTestTag("rm-calculator")).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        compose.onNodeWithTag("nav-home").assertDoesNotExist()
    }

    @Test fun liveActivitiesAreInTheirOwnHub() {
        waitForHome()
        compose.onNodeWithTag("home-track-live").performClick()
        compose.onNodeWithTag("live-activity-search").assertExists()
        compose.onNodeWithTag("live-tracking").performScrollToNode(hasTestTag("live-activity-live-free-run"))
        compose.onNodeWithTag("live-activity-live-free-run").performClick()
        compose.onNodeWithText("Choose another activity").performScrollTo().performClick()
        compose.onNodeWithTag("live-activity-search").assertExists()
    }

    @Test fun rollingPeriodSelectionSurvivesRecreation() {
        waitForHome()
        for (days in listOf(30, 90, 7, 90)) {
            compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("dashboard-period-$days"))
            compose.onNodeWithTag("dashboard-period-$days").performClick().assertIsSelected()
            compose.onNodeWithTag("dashboard-stats", useUnmergedTree = true).assertExists()
        }
        compose.activityRule.scenario.recreate()
        waitForHome()
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("dashboard-period-90"))
        compose.onNodeWithTag("dashboard-period-90").assertIsSelected()
        compose.onNodeWithTag("home-feed").performScrollToNode(hasTestTag("home-metrics-grid"))
        compose.onNodeWithText("Compared with the previous 90 days").assertDoesNotExist()
        compose.onNodeWithText("—", useUnmergedTree = true).assertExists()
    }
}
