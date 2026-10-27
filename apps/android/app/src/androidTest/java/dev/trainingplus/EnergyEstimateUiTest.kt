package dev.trainingplus

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.trainingplus.core.model.EnergyEstimate
import dev.trainingplus.core.model.EnergyStatus
import dev.trainingplus.feature.gps.EnergyEstimateCard
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class EnergyEstimateUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun completeEstimateShowsOnlyActiveAmountAndShortInformation() {
        compose.setContent {
            MaterialTheme {
                EnergyEstimateCard(
                    EnergyEstimate(
                        status = EnergyStatus.ESTIMATE,
                        activeKcal = 123.4,
                        grossKcal = 150.0,
                        restingKcalPerDay = 1800.0,
                    ),
                    spanish = false,
                )
            }
        }
        compose.onNodeWithTag("energy-amount").assertTextEquals("123 kcal")
        compose.onNodeWithText("Calories").assertIsDisplayed()
        compose.onNodeWithText("Estimated energy").assertDoesNotExist()
        compose.onNodeWithText("1800", substring = true).assertDoesNotExist()
        compose.onNodeWithText("150", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("energy-information").performClick()
        compose.onNodeWithTag("energy-short-explanation").assertTextEquals(
            "Approximate active calories, not a measurement. Method and limitations are in Local account.",
        )
        compose.onNodeWithText("Active = (MET", substring = true).assertDoesNotExist()
    }

    @Test
    fun referenceExplanationIsShortLocalizedAndOpensLocalAccount() {
        var accountOpened = false
        compose.setContent {
            MaterialTheme {
                EnergyEstimateCard(
                    EnergyEstimate(status = EnergyStatus.REFERENCE, activeKcal = 70.0, missing = listOf("bodyweight")),
                    spanish = true,
                    completeProfile = { accountOpened = true },
                )
            }
        }
        compose.onNodeWithTag("energy-amount").assertTextEquals("70 kcal")
        compose.onNodeWithText("Calor\u00edas").assertIsDisplayed()
        compose.onNodeWithTag("energy-short-explanation").assertDoesNotExist()
        compose.onNodeWithTag("energy-information").performClick()
        compose.onNodeWithTag("energy-short-explanation").assertTextEquals(
            "Calor\u00edas activas aproximadas, no una medici\u00f3n. Usa una referencia de 70 kg; completa tu cuenta local.",
        )
        compose.onNodeWithTag("energy-complete-profile").performClick()
        compose.runOnIdle { assertTrue(accountOpened) }
    }

    @Test
    fun unavailableDoesNotFabricateZeroCalories() {
        compose.setContent {
            MaterialTheme {
                EnergyEstimateCard(EnergyEstimate(status = EnergyStatus.UNAVAILABLE), spanish = false)
            }
        }
        compose.onNodeWithTag("energy-amount").assertTextEquals("\u2014 kcal")
        compose.onNodeWithTag("energy-information").performClick()
        compose.onNodeWithText("An estimate needs a recorded duration and supported activity.").assertIsDisplayed()
    }

    @Test
    fun linkedActivityDoesNotDisplayOrDoubleCountAnAmount() {
        compose.setContent {
            MaterialTheme {
                EnergyEstimateCard(
                    EnergyEstimate(status = EnergyStatus.LINKED_ACTIVITY, activeKcal = 999.0),
                    spanish = false,
                )
            }
        }
        compose.onNodeWithTag("energy-amount").assertTextEquals("\u2014 kcal")
        compose.onNodeWithTag("energy-information").performClick()
        compose.onNodeWithText("See calories in the linked GPS activity; they are not counted twice.").assertIsDisplayed()
    }
}
