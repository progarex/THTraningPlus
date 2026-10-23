package dev.trainingplus

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import dev.trainingplus.core.designsystem.OpenTrainingTheme
import dev.trainingplus.feature.workouts.AccountFailure
import dev.trainingplus.feature.workouts.OnlineAccountScreen
import dev.trainingplus.feature.workouts.OnlineAccountState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class OnlineAccountUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun loginClearsPasswordImmediatelyAndKeepsLocalProfileDistinct() {
        var submitted = false
        compose.setContent {
            OpenTrainingTheme(darkTheme = false) {
                OnlineAccountScreen(OnlineAccountState(), false, {}, { username, password, displayName ->
                    assertEquals("athlete", username)
                    assertEquals("test-password", String(password))
                    assertNull(displayName)
                    password.fill('\u0000')
                    submitted = true
                }, {}, {})
            }
        }
        compose.onNodeWithText("Separate from your local profile. Training, results and GPS stay on this device.").assertIsDisplayed()
        compose.onNodeWithTag("account-username").performScrollTo().performTextInput("athlete")
        compose.onNodeWithTag("account-password").performScrollTo().performTextInput("test-password")
        compose.onNodeWithTag("account-submit").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(submitted) }
        assertEquals("", compose.onNodeWithTag("account-password").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test fun spanishRegistrationSubmitsDisplayNameAndClearsPassword() {
        var submitted = false
        compose.setContent {
            OpenTrainingTheme(darkTheme = false) {
                OnlineAccountScreen(OnlineAccountState(), true, {}, { _, password, displayName ->
                    assertEquals("Atleta", displayName)
                    assertEquals("test-password-long", String(password))
                    password.fill('\u0000')
                    submitted = true
                }, {}, {})
            }
        }
        compose.onNodeWithTag("account-mode").performScrollTo().performClick()
        compose.onNodeWithTag("account-username").performScrollTo().performTextInput("athlete")
        compose.onNodeWithTag("account-display-name").performScrollTo().performTextInput("Atleta")
        compose.onNodeWithTag("account-password").performScrollTo().performTextInput("test-password-long")
        compose.onNodeWithTag("account-submit").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(submitted) }
        assertEquals("", compose.onNodeWithTag("account-password").fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    @Test fun signedInUsernameAndLogoutUseLiveAccountState() {
        var loggedOut = false
        compose.setContent {
            OpenTrainingTheme(darkTheme = false) {
                OnlineAccountScreen(OnlineAccountState(username = "athlete"), false, {}, { _, password, _ -> password.fill('\u0000') }, { loggedOut = true }, {})
            }
        }
        compose.onNodeWithText("Signed in as athlete").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("account-logout").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(loggedOut) }
    }

    @Test fun rateLimitIsExplicitWithoutFakeSuccess() {
        compose.setContent {
            OpenTrainingTheme(darkTheme = false) {
                OnlineAccountScreen(OnlineAccountState(failure = AccountFailure.RATE_LIMITED, retryAfterSeconds = 60), false, {}, { _, password, _ -> password.fill('\u0000') }, {}, {})
            }
        }
        compose.onNodeWithTag("account-error").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Too many attempts. Try again later. Wait at least 60 seconds.").assertIsDisplayed()
        compose.onNodeWithTag("account-signed-in").assertDoesNotExist()
    }
}
