package dev.trainingplus.feature.support

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.designsystem.OpenTrainingCard
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingTextButton

/** Settings › Support the developer: voluntary, repeatable tips through Google Play. */
@Composable
fun TipJarScreen(
    spanish: Boolean,
    back: () -> Unit,
    viewModel: TipJarViewModel = viewModel(factory = TipJarViewModel.factory(LocalContext.current)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val snackbar = remember { SnackbarHostState() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        snackbar.showSnackbar(noticeText(notice, spanish))
        viewModel.noticeShown()
    }
    Box(Modifier.fillMaxSize().testTag("support-screen")) {
        TipJarContent(
            state = state,
            spanish = spanish,
            back = back,
            onBuy = { productId -> activity?.let { viewModel.buy(it, productId) } },
            onRetry = viewModel::retry,
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
    state.thanks?.let { ThankYouDialog(it, spanish, viewModel::dismissThanks) }
}

@Composable
internal fun TipJarContent(
    state: TipJarUiState,
    spanish: Boolean,
    back: () -> Unit,
    onBuy: (String) -> Unit,
    onRetry: () -> Unit,
) {
    fun t(
        en: String,
        es: String,
    ) = if (spanish) es else en
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("Support the developer", "Apoya al desarrollador"),
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
            )
            TextButton(onClick = back, modifier = Modifier.testTag("support-back")) { Text(t("Back", "Volver")) }
        }
        OpenTrainingCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Favorite, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    t(
                        "OpenTraining+ is free, with no ads and no subscriptions. If it helps your training, you can leave " +
                            "a tip to support its development.",
                        "OpenTraining+ es gratis, sin anuncios ni suscripciones. Si te ayuda a entrenar, puedes dejar " +
                            "una propina para apoyar su desarrollo.",
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    t(
                        "Tips are optional, you can give as often as you like, and they don't unlock anything: every " +
                            "feature stays free for everyone.",
                        "Las propinas son opcionales, puedes darlas cuantas veces quieras y no desbloquean nada: todas " +
                            "las funciones siguen siendo gratis para todos.",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        val failure = state.offersError ?: TipFailure.BILLING_UNAVAILABLE.takeIf { state.connection == TipConnection.UNAVAILABLE }
        when {
            failure != null -> UnavailableCard(failure, spanish, onRetry)
            state.busy || state.offers.isEmpty() -> {
                Row(
                    Modifier.testTag("support-loading").semantics { liveRegion = LiveRegionMode.Polite },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(t("Connecting to Google Play\u2026", "Conectando con Google Play\u2026"))
                }
                // Disabled placeholders keep the layout stable until the live prices arrive.
                TipTier.entries.forEach { tier ->
                    TipCard(
                        emoji = tier.emoji,
                        label = "\u2014 \u00b7 ${tier.label(spanish)}",
                        enabled = false,
                        inProgress = false,
                        tag = tier.productId,
                    ) {}
                }
            }
            else ->
                state.offers.forEach { offer ->
                    TipCard(
                        emoji = offer.tier?.emoji ?: "\uD83D\uDC9B",
                        label = offer.buttonLabel(spanish),
                        enabled = state.canBuy,
                        inProgress = state.purchasing == offer.productId,
                        tag = offer.productId,
                    ) { onBuy(offer.productId) }
                }
        }

        if (state.pending) {
            Text(
                t(
                    "Your tip is waiting for payment confirmation. It completes automatically once Google Play confirms it.",
                    "Tu propina espera la confirmaci\u00f3n del pago. Se completar\u00e1 sola cuando Google Play la confirme.",
                ),
                Modifier.testTag("support-pending"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            t(
                "Payments are processed securely by Google Play in your local currency. OpenTraining+ never sees your " +
                    "payment details.",
                "Google Play procesa los pagos de forma segura en tu moneda local. OpenTraining+ nunca ve tus datos de pago.",
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TipCard(
    emoji: String,
    label: String,
    enabled: Boolean,
    inProgress: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    OpenTrainingCard(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().testTag("support-tip-$tag")) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Text(emoji, style = MaterialTheme.typography.titleLarge) }
            Text(
                label,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (inProgress) CircularProgressIndicator(Modifier.size(24.dp).testTag("support-purchasing"), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun UnavailableCard(
    failure: TipFailure,
    spanish: Boolean,
    onRetry: () -> Unit,
) {
    OpenTrainingCard(Modifier.fillMaxWidth().testTag("support-unavailable")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(failureText(failure, spanish), style = MaterialTheme.typography.bodyLarge)
            OpenTrainingOutlinedButton(onClick = onRetry, modifier = Modifier.fillMaxWidth().testTag("support-retry")) {
                Text(if (spanish) "Reintentar" else "Try again")
            }
        }
    }
}

@Composable
private fun ThankYouDialog(
    productId: String,
    spanish: Boolean,
    onDismiss: () -> Unit,
) {
    val tier = TipTier.fromProductId(productId)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("support-thanks"),
        icon = { Text(tier?.emoji ?: "\uD83D\uDC9B", style = MaterialTheme.typography.displaySmall) },
        title = { Text(if (spanish) "\u00a1Gracias!" else "Thank you!", textAlign = TextAlign.Center) },
        text = {
            Text(
                if (spanish) {
                    "Tu apoyo significa much\u00edsimo y ayuda a que OpenTraining+ siga siendo gratis e independiente " +
                        "para todos. \uD83D\uDC9B"
                } else {
                    "Your support means a lot and keeps OpenTraining+ free and independent for everyone. \uD83D\uDC9B"
                },
                textAlign = TextAlign.Center,
            )
        },
        confirmButton = {
            OpenTrainingTextButton(onClick = onDismiss, modifier = Modifier.testTag("support-thanks-close")) {
                Text(if (spanish) "Cerrar" else "Close")
            }
        },
    )
}

internal fun failureText(
    failure: TipFailure,
    spanish: Boolean,
): String =
    when (failure) {
        TipFailure.BILLING_UNAVAILABLE ->
            if (spanish) {
                "Las propinas necesitan Google Play Store. Comprueba que est\u00e1 instalada y que has iniciado sesi\u00f3n."
            } else {
                "Tips need the Google Play Store. Check that it is installed and that you are signed in."
            }
        TipFailure.NETWORK ->
            if (spanish) {
                "No se pudo conectar con Google Play. Revisa tu conexi\u00f3n e int\u00e9ntalo de nuevo."
            } else {
                "Couldn't reach Google Play. Check your connection and try again."
            }
        TipFailure.PAYMENT_DECLINED ->
            if (spanish) {
                "El pago fue rechazado. No se ha cobrado nada."
            } else {
                "The payment was declined. You have not been charged."
            }
        TipFailure.PRODUCT_UNAVAILABLE ->
            if (spanish) {
                "Las propinas a\u00fan no est\u00e1n disponibles en tu pa\u00eds. \u00a1Gracias por querer apoyar!"
            } else {
                "Tips aren't available in your country yet. Thanks for wanting to help!"
            }
        TipFailure.NOT_FINISHED ->
            if (spanish) {
                "Hemos recibido tu propina, pero Google Play a\u00fan no la ha confirmado. Se completar\u00e1 sola; " +
                    "no hace falta pagar otra vez."
            } else {
                "We received your tip, but Google Play hasn't confirmed it yet. It will finish on its own; " +
                    "there's no need to pay again."
            }
        TipFailure.GENERIC ->
            if (spanish) {
                "Algo sali\u00f3 mal con Google Play. Int\u00e9ntalo de nuevo m\u00e1s tarde."
            } else {
                "Something went wrong with Google Play. Please try again later."
            }
    }

internal fun noticeText(
    notice: TipEvent,
    spanish: Boolean,
): String =
    when (notice) {
        TipEvent.Cancelled -> if (spanish) "Propina cancelada. No se ha cobrado nada." else "Tip cancelled. You have not been charged."
        is TipEvent.Pending ->
            if (spanish) {
                "Pago pendiente. Se completar\u00e1 cuando Google Play lo confirme."
            } else {
                "Payment pending. It completes once Google Play confirms it."
            }
        is TipEvent.Failed -> failureText(notice.reason, spanish)
        is TipEvent.Thanks -> if (spanish) "\u00a1Gracias!" else "Thank you!"
    }
