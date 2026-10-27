package dev.trainingplus

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dev.trainingplus.core.designsystem.ResultDescriptionButton
import org.junit.Rule
import org.junit.Test

class ResultDescriptionUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun englishDescriptionOpensAndClosesTheSharedSheet() {
        compose.setContent {
            MaterialTheme { ResultDescriptionButton("Strength day", "Three sets, resting between rounds.", false) }
        }
        compose.onNodeWithTag("result-description-button").assertContentDescriptionEquals("Workout description").performClick()
        compose.onNodeWithTag("result-description-sheet").assertIsDisplayed()
        compose.onNodeWithText("Three sets, resting between rounds.").assertIsDisplayed()
        compose.onNodeWithTag("result-description-sheet-close").performClick()
        compose.onNodeWithTag("result-description-sheet").assertDoesNotExist()
    }

    @Test
    fun spanishDescriptionUsesOnlySpanishControls() {
        compose.setContent {
            MaterialTheme { ResultDescriptionButton("Fuerza", "Tres series con descanso.", true) }
        }
        compose.onNodeWithTag("result-description-button").assertContentDescriptionEquals("Descripción del entrenamiento").performClick()
        compose.onNodeWithText("Tres series con descanso.").assertIsDisplayed()
        compose.onNodeWithTag("result-description-sheet-close").assertContentDescriptionEquals("Cerrar")
        compose.onNodeWithText("Workout description").assertDoesNotExist()
    }

    @Test
    fun blankDescriptionHasNoAffordance() {
        compose.setContent {
            MaterialTheme { ResultDescriptionButton("No description", "   ", false) }
        }
        compose.onNodeWithTag("result-description-button").assertDoesNotExist()
        compose.onNodeWithTag("result-description-sheet").assertDoesNotExist()
    }
}
