package dev.trainingplus.feature.workouts

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class OnlineAccountState(
    val username: String? = null,
    val expiresAt: Long? = null,
    val busy: Boolean = false,
    val failure: AccountFailure? = null,
    val retryAfterSeconds: Long? = null,
    val userId: String? = null,
    val onlineEnabled: Boolean = true,
)

class OnlineAccountViewModel(application: android.app.Application) : androidx.lifecycle.AndroidViewModel(application) {
    private val client = OnlineAccounts.client(application)
    private val mutableState =
        MutableStateFlow(
            OnlineAccountState(
                username = client.account?.username,
                userId = client.account?.userId,
                onlineEnabled = OnlineApiConfig.configured().enabled,
            ),
        )
    val state = mutableState.asStateFlow()
    private var generation = 0L

    fun authenticate(
        username: String,
        password: CharArray,
        displayName: String?,
    ) {
        if (state.value.busy) {
            password.fill('\u0000')
            return
        }
        val operation = ++generation
        mutableState.value = OnlineAccountState(busy = true, onlineEnabled = OnlineApiConfig.configured().enabled)
        viewModelScope.launch {
            val outcome =
                try {
                    withContext(Dispatchers.IO) { client.authenticate(username, password, displayName) }
                } finally {
                    password.fill('\u0000')
                }
            if (operation != generation) return@launch
            publish(outcome)
        }
    }

    fun verify() {
        if (state.value.busy || state.value.username == null) return
        val operation = ++generation
        mutableState.value = state.value.copy(busy = true, failure = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { client.verify() }
            if (operation == generation) publish(result)
        }
    }

    fun deleteAccount() {
        if (state.value.busy) return
        mutableState.value = state.value.copy(busy = true)
        viewModelScope.launch {
            publish(withContext(Dispatchers.IO) { client.deleteAccount() })
        }
    }

    fun logout() {
        if (state.value.busy) return
        val operation = ++generation
        // Remove the account from the UI immediately, regardless of remote availability.
        mutableState.value = OnlineAccountState(busy = true, onlineEnabled = OnlineApiConfig.configured().enabled)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { client.logout() }
            if (operation == generation) publish(result)
        }
    }

    private fun publish(outcome: AccountOutcome) {
        val account = client.account
        mutableState.value =
            OnlineAccountState(
                account?.username, account?.expiresAt, false, outcome.failure, outcome.retryAfterSeconds, account?.userId,
                onlineEnabled = OnlineApiConfig.configured().enabled,
            )
    }
}

@Composable
fun OnlineAccountScreen(
    state: OnlineAccountState,
    spanish: Boolean,
    back: () -> Unit,
    authenticate: (String, CharArray, String?) -> Unit,
    logout: () -> Unit,
    verify: () -> Unit,
    deleteAccount: () -> Unit = {},
) {
    // Credentials deliberately do not use rememberSaveable or a ViewModel/SavedStateHandle.
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var registration by remember { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(view) {
        val previous = view.importantForAutofill
        view.importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        onDispose { view.importantForAutofill = previous }
    }
    BackHandler {
        password = ""
        back()
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).testTag("online-account"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OpenTrainingOutlinedButton(onClick = {
            password = ""
            back()
        }, modifier = Modifier.testTag("account-back")) {
            Text(wording(spanish, "Back", "Volver"))
        }
        Text(wording(spanish, "Online account", "Cuenta en línea"), style = MaterialTheme.typography.headlineMedium)
        Text(
            wording(
                spanish,
                "Separate from your local profile. Training, results and GPS stay on this device.",
                "Independiente de tu perfil local. Los entrenamientos, resultados y GPS permanecen en este dispositivo.",
            ),
        )
        if (!state.onlineEnabled) {
            Text(androidx.compose.ui.res.stringResource(R.string.online_disabled))
            return@Column
        }
        if (confirmDelete) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(androidx.compose.ui.res.stringResource(R.string.delete_online)) },
                text = { Text(androidx.compose.ui.res.stringResource(R.string.delete_online_confirm)) },
                confirmButton = {
                    OpenTrainingOutlinedButton(onClick = {
                        confirmDelete = false
                        deleteAccount()
                    }) {
                        Text(androidx.compose.ui.res.stringResource(R.string.delete_online))
                    }
                },
                dismissButton = {
                    OpenTrainingOutlinedButton(onClick = { confirmDelete = false }) {
                        Text(androidx.compose.ui.res.stringResource(R.string.data_cancel))
                    }
                },
            )
        }
        if (state.busy) CircularProgressIndicator(Modifier.testTag("account-loading"))
        state.failure?.let {
            Text(
                accountError(it, spanish, state.retryAfterSeconds),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("account-error"),
            )
        }
        if (state.username != null) {
            Text(
                wording(spanish, "Signed in as ", "Sesión iniciada como ") + state.username,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.testTag("account-signed-in"),
            )
            Text(androidx.compose.ui.res.stringResource(R.string.secure_session))
            OpenTrainingOutlinedButton(onClick = { confirmDelete = true }, enabled = !state.busy) {
                Text(androidx.compose.ui.res.stringResource(R.string.delete_online))
            }
            OpenTrainingOutlinedButton(onClick = verify, enabled = !state.busy, modifier = Modifier.testTag("account-verify")) {
                Text(wording(spanish, "Check session", "Comprobar sesión"))
            }
            OpenTrainingOutlinedButton(onClick = logout, enabled = !state.busy, modifier = Modifier.testTag("account-logout")) {
                Text(wording(spanish, "Sign out", "Cerrar sesión"))
            }
        } else {
            Text(
                wording(
                    spanish,
                    if (registration) "Create an account" else "Sign in",
                    if (registration) "Crear una cuenta" else "Iniciar sesión",
                ),
                style = MaterialTheme.typography.titleLarge,
            )
            OutlinedTextField(
                username,
                { username = it.take(30) },
                label = { Text(wording(spanish, "Username", "Nombre de usuario")) },
                singleLine = true,
                enabled = !state.busy,
                colors = trainingFieldColors(),
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth().testTag("account-username"),
            )
            if (registration) {
                OutlinedTextField(
                    displayName,
                    { displayName = it.take(120) },
                    label = { Text(wording(spanish, "Display name", "Nombre visible")) },
                    singleLine = true,
                    enabled = !state.busy,
                    colors = trainingFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("account-display-name"),
                )
            }
            OutlinedTextField(
                password, { password = it.take(128) }, label = { Text(wording(spanish, "Password", "Contraseña")) },
                singleLine = true, enabled = !state.busy, colors = trainingFieldColors(),
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth().testTag("account-password"),
            )
            Text(
                wording(
                    spanish,
                    "Username: 3–32 ASCII letters, digits, _, . or -; New passwords: 12–128 characters, without composition rules.",
                    "Usuario: 3–32 letras ASCII, números, _, . o -; empieza con letra o número. Contraseñas " +
                        "nuevas: 12–128 caracteres, sin reglas de composición.",
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            OpenTrainingOutlinedButton(
                onClick = {
                    val submitted = password.toCharArray()
                    password = ""
                    authenticate(username, submitted, if (registration) displayName else null)
                },
                enabled = !state.busy && username.isNotBlank() && password.isNotEmpty() && (!registration || displayName.isNotBlank()),
                modifier = Modifier.testTag("account-submit"),
            ) {
                Text(
                    wording(
                        spanish,
                        if (registration) "Create account" else "Sign in",
                        if (registration) "Crear cuenta" else "Iniciar sesión",
                    ),
                )
            }
            OpenTrainingOutlinedButton(
                onClick = {
                    password = ""
                    registration = !registration
                },
                enabled = !state.busy,
                modifier = Modifier.testTag("account-mode"),
            ) {
                Text(
                    wording(
                        spanish,
                        if (registration) "Already have an account? Sign in" else "New here? Create an account",
                        if (registration) "¿Ya tienes cuenta? Inicia sesión" else "¿Eres nuevo? Crea una cuenta",
                    ),
                )
            }
            Text(
                wording(
                    spanish,
                    "Passwords are not saved on this device. Password recovery is not available yet.",
                    "Las contraseñas no se guardan en este dispositivo. La recuperación de contraseña aún no está disponible.",
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun accountError(
    failure: AccountFailure,
    spanish: Boolean,
    retryAfter: Long?,
) = when (failure) {
    AccountFailure.VALIDATION ->
        wording(
            spanish,
            "Check the username, password length and display name.",
            "Comprueba el usuario, la longitud de contraseña y el nombre visible.",
        )
    AccountFailure.INVALID_CREDENTIALS ->
        wording(
            spanish,
            "Unable to sign in. Check your credentials.",
            "No se pudo iniciar sesión. Comprueba tus credenciales.",
        )
    AccountFailure.USERNAME_TAKEN ->
        wording(
            spanish,
            "That username is unavailable. Choose another.",
            "Ese nombre de usuario no está disponible. Elige otro.",
        )
    AccountFailure.RATE_LIMITED ->
        wording(spanish, "Too many attempts. Try again later.", "Demasiados intentos. Inténtalo más tarde.") +
            (retryAfter?.let { wording(spanish, " Wait at least $it seconds.", " Espera al menos $it segundos.") } ?: "")
    AccountFailure.UNAVAILABLE ->
        wording(
            spanish,
            "Account service unavailable. Check your connection and retry.",
            "Servicio de cuentas no disponible. Comprueba tu conexión y reinténtalo.",
        )
    AccountFailure.INVALID_RESPONSE ->
        wording(
            spanish,
            "The account service returned an invalid response. Please retry.",
            "El servicio de cuentas devolvió una respuesta no válida. Reinténtalo.",
        )
    AccountFailure.SESSION_EXPIRED ->
        wording(
            spanish,
            "Your session ended. Please sign in again.",
            "Tu sesión ha finalizado. Inicia sesión de nuevo.",
        )
    AccountFailure.LOGOUT_UNCONFIRMED ->
        wording(
            spanish,
            "Signed out on this device. Server sign-out could not be confirmed.",
            "Sesión cerrada en este dispositivo. No se pudo confirmar el cierre de sesión en el servidor.",
        )
}
