package dev.trainingplus.feature.workouts

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.domain.LocalizedText
import dev.trainingplus.core.domain.ScoreRules
import dev.trainingplus.feature.share.ClubIdentity
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

@Composable
internal fun ClubStatusNotice(
    status: ClubStatusState,
    spanish: Boolean,
    retry: () -> Unit,
    buttonModifier: Modifier = Modifier,
) {
    if (status.checking) CircularProgressIndicator(Modifier.testTag("clubs-status-loading"))
    if (status.failure || status.disabled) {
        Text(
            if (status.disabled) {
                wording(spanish, "Clubs are disabled by the service.", "El servicio ha desactivado los clubes.")
            } else {
                wording(
                    spanish,
                    "Club service offline or unavailable. Local workouts still work.",
                    "Servicio de clubes sin conexión o no disponible. Los entrenamientos locales siguen funcionando.",
                )
            },
            modifier = Modifier.testTag("clubs-status-error"),
            color = MaterialTheme.colorScheme.error,
        )
    }
    if (!status.checking) {
        OpenTrainingOutlinedButton(onClick = retry, modifier = buttonModifier.testTag("clubs-status-retry")) {
            Text(wording(spanish, "Check club service / Retry", "Comprobar servicio de clubes / Reintentar"))
        }
    }
}

@Composable
internal fun ClubLogo(
    club: PublicClub,
    state: ClubsState,
    spanish: Boolean,
    retry: (PublicClub) -> Unit,
) {
    val logo = state.logos[ClubsViewModel.logoKey(club)]
    if (!club.hasLogo || logo?.snapshot != null) {
        ClubIdentity(club.name, logo?.snapshot?.takeIf { club.hasLogo }, spanish)
    } else {
        Text(club.name, style = MaterialTheme.typography.titleLarge)
        if (logo?.loading == true) {
            CircularProgressIndicator()
        } else {
            Text(
                wording(spanish, "Club logo unavailable: ", "Logo del club no disponible: ") + logo?.error.orEmpty(),
                color = MaterialTheme.colorScheme.error,
            )
            OpenTrainingOutlinedButton(onClick = { retry(club) }) { Text(wording(spanish, "Retry logo", "Reintentar logo")) }
        }
    }
}

@Composable
internal fun ClubWodCard(
    wod: ClubWod,
    club: PublicClub,
    state: ClubsState,
    spanish: Boolean,
    log: (ClubWod, PublicClub) -> Unit,
    library: LibraryState,
) {
    var expanded by rememberSaveable(wod.id, wod.version) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("club-wod-${wod.id}")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(wod.title, style = MaterialTheme.typography.titleLarge)
            Text("${club.name} · ${wod.date}")
            if (wod.notes.isNotBlank()) Text(wod.notes)
            Text(wod.workout.name)
            OpenTrainingOutlinedButton(onClick = { expanded = !expanded }) {
                Text(wording(spanish, "Workout details", "Detalle del entrenamiento"))
            }
            if (expanded) {
                wod.workout.description?.let { Text(LocalizedText.pick(it, spanish)) }
                wod.workout.blocks.forEach { block ->
                    Text(block.label ?: block.format.name, style = MaterialTheme.typography.titleMedium)
                    Text(block.effectiveScoreType.name.replace('_', ' '))
                    block.rounds?.let { Text("$it " + wording(spanish, "rounds", "rondas")) }
                    block.repScheme?.let { Text(it.joinToString("-")) }
                    block.timeCapSec?.let { Text(wording(spanish, "Time cap: ", "Límite: ") + ScoreRules.clock(it.toLong())) }
                    block.durationSec?.let { Text(wording(spanish, "Duration: ", "Duración: ") + ScoreRules.clock(it.toLong())) }
                    block.intervalSec?.let { Text(wording(spanish, "Interval: ", "Intervalo: ") + ScoreRules.clock(it.toLong())) }
                    block.restBetweenRoundsSec?.let { Text(wording(spanish, "Rest: ", "Descanso: ") + ScoreRules.clock(it.toLong())) }
                    block.items.forEach { item ->
                        Text(library.movements[item.movement]?.name(spanish) ?: item.movement)
                        PrescriptionQuantities(
                            item,
                            library.profile?.rxSex == dev.trainingplus.core.model.RxSex.FEMALE,
                            library.preferences.unit == "lb",
                            spanish,
                        )
                    }
                    block.note?.let { Text(LocalizedText.pick(it, spanish)) }
                }
            }
            val logoReady = !club.hasLogo || state.logos[ClubsViewModel.logoKey(club)]?.snapshot != null
            if (!logoReady) {
                Text(
                    wording(spanish, "Download the club logo above before logging.", "Descarga el logo del club antes de registrar."),
                )
            }
            OpenTrainingOutlinedButton(
                onClick = { log(wod, club) },
                enabled = logoReady && !library.saving,
                modifier = Modifier.testTag("log-club-wod-${wod.id}"),
            ) { Text(wording(spanish, "Log this club WOD locally", "Registrar este WOD del club localmente")) }
        }
    }
}

internal fun membershipFailureText(
    failure: MembershipFailure,
    spanish: Boolean,
    retryAfterSeconds: Long? = null,
): String =
    when (failure) {
        MembershipFailure.VALIDATION ->
            wording(
                spanish,
                "Use a club handle of 3-20 letters, numbers, dots, dashes or underscores, and a message of up to 1000 characters.",
                "Usa un alias de 3 a 20 letras, números, puntos, guiones o guiones bajos y un mensaje de hasta 1000 caracteres.",
            )
        MembershipFailure.SIGN_IN_REQUIRED ->
            wording(
                spanish,
                "Sign in to your online account to see or request membership.",
                "Inicia sesión en tu cuenta en línea para ver o solicitar la membresía.",
            )
        MembershipFailure.HANDLE_TAKEN ->
            wording(
                spanish,
                "That handle is already used in this club, or you already have an active request. Choose another handle or refresh.",
                "Ese alias ya se usa en este club o ya tienes una solicitud activa. Elige otro alias o actualiza.",
            )
        MembershipFailure.COOLDOWN_ACTIVE ->
            wording(
                spanish,
                "You cannot request this club again yet. Wait until the retry date.",
                "Aún no puedes volver a solicitar este club. Espera hasta la fecha indicada.",
            )
        MembershipFailure.CLUB_ARCHIVED ->
            wording(
                spanish,
                "This club is archived and no longer accepts members.",
                "Este club está archivado y ya no acepta miembros.",
            )
        MembershipFailure.RATE_LIMITED ->
            wording(
                spanish, "Too many membership requests. Try again later.",
                "Demasiadas solicitudes de membresía. Inténtalo más tarde.",
            ) +
                (retryAfterSeconds?.let { " (${it}s)" } ?: "")
        MembershipFailure.FORBIDDEN ->
            wording(
                spanish,
                "Only approved club members can choose this club as favourite.",
                "Solo los miembros aprobados pueden elegir este club como favorito.",
            )
        MembershipFailure.NOT_FOUND -> wording(spanish, "This club is no longer available.", "Este club ya no está disponible.")
        MembershipFailure.VERSION_CONFLICT ->
            wording(
                spanish,
                "Your account changed on another device. Membership was refreshed; please try again.",
                "Tu cuenta cambió en otro dispositivo. Se actualizó la membresía; inténtalo de nuevo.",
            )
        MembershipFailure.INVALID_RESPONSE ->
            wording(
                spanish,
                "The club service returned an invalid membership response. Please retry.",
                "El servicio de clubes devolvió una respuesta de membresía no válida. Reinténtalo.",
            )
        MembershipFailure.UNAVAILABLE ->
            wording(
                spanish,
                "Cannot reach the club service. Check your connection and retry.",
                "No se puede conectar con el servicio de clubes. Comprueba tu conexión y reinténtalo.",
            )
    }

internal fun clubAccessLabel(
    access: ClubAccess,
    spanish: Boolean,
): String? =
    when (access) {
        ClubAccess.Unknown, ClubAccess.None -> null
        is ClubAccess.Approved -> wording(spanish, "Member", "Miembro")
        is ClubAccess.Manager -> wording(spanish, "Club manager", "Gestor del club")
        is ClubAccess.Pending -> wording(spanish, "Request pending", "Solicitud pendiente")
        is ClubAccess.Cooldown -> wording(spanish, "Request declined · retry later", "Solicitud rechazada · reintenta más tarde")
        is ClubAccess.Rejected -> wording(spanish, "Request declined", "Solicitud rechazada")
        is ClubAccess.Ended -> wording(spanish, "Former member", "Ex miembro")
    }

@Composable
internal fun ClubMembershipCard(
    club: PublicClub,
    state: ClubsState,
    spanish: Boolean,
    onlineUsername: String?,
    account: () -> Unit,
    requestJoin: (String, String) -> Unit,
    refresh: () -> Unit,
    setFavourite: (String?) -> Unit,
) {
    val load = state.membership
    val access = state.access(club.id)
    Card(Modifier.fillMaxWidth().testTag("club-membership")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(wording(spanish, "Membership", "Membresía"), style = MaterialTheme.typography.titleMedium)
            if (onlineUsername == null || load.failure == MembershipFailure.SIGN_IN_REQUIRED) {
                Text(membershipFailureText(MembershipFailure.SIGN_IN_REQUIRED, spanish), Modifier.testTag("club-membership-sign-in"))
                OpenTrainingOutlinedButton(onClick = account, modifier = Modifier.testTag("club-membership-account")) {
                    Text(wording(spanish, "Online account", "Cuenta en línea"))
                }
                return@Column
            }
            if (load.loading) CircularProgressIndicator(Modifier.testTag("club-membership-loading"))
            load.failure?.let {
                Text(
                    membershipFailureText(it, spanish),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("club-membership-error"),
                )
                OpenTrainingOutlinedButton(
                    onClick = refresh,
                    enabled = !load.loading,
                    modifier = Modifier.testTag("club-membership-retry"),
                ) {
                    Text(wording(spanish, "Retry", "Reintentar"))
                }
            }
            val format =
                java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT)
                    .withZone(java.time.ZoneId.systemDefault())
            when (access) {
                ClubAccess.Unknown ->
                    if (!load.loading && load.failure == null) {
                        Text(wording(spanish, "Membership status not loaded yet.", "Estado de membresía aún no cargado."))
                    }
                is ClubAccess.Approved ->
                    Text(
                        wording(spanish, "Approved member as @", "Miembro aprobado como @") + access.membership.handle,
                        Modifier.testTag("club-membership-approved"),
                    )
                is ClubAccess.Manager ->
                    Text(
                        wording(spanish, "You manage this club.", "Gestionas este club."),
                        Modifier.testTag("club-membership-manager"),
                    )
                is ClubAccess.Pending ->
                    Text(
                        wording(spanish, "Request pending as @", "Solicitud pendiente como @") + access.membership.handle +
                            wording(
                                spanish, ". Club WODs appear after the club approves you.",
                                ". Los WODs del club aparecen cuando el club te apruebe.",
                            ),
                        Modifier.testTag("club-membership-pending"),
                    )
                is ClubAccess.Cooldown ->
                    Text(
                        wording(
                            spanish, "Your request was declined. You can request again after ",
                            "Tu solicitud fue rechazada. Podrás volver a solicitar después del ",
                        ) + format.format(access.retryAt) + ".",
                        Modifier.testTag("club-membership-cooldown"),
                    )
                is ClubAccess.Rejected ->
                    Text(
                        wording(
                            spanish,
                            "Your previous request was declined. You may request again.",
                            "Tu solicitud anterior fue rechazada. Puedes volver a solicitar.",
                        ),
                        Modifier.testTag("club-membership-rejected"),
                    )
                is ClubAccess.Ended ->
                    Text(
                        wording(
                            spanish,
                            "Your membership ended. You may request to join again.",
                            "Tu membresía terminó. Puedes volver a solicitar unirte.",
                        ),
                        Modifier.testTag("club-membership-ended"),
                    )
                ClubAccess.None ->
                    Text(
                        wording(spanish, "Membership requires club approval.", "La membresía requiere la aprobación del club."),
                        Modifier.testTag("club-membership-none"),
                    )
            }
            if (access is ClubAccess.Pending || access is ClubAccess.Cooldown) {
                OpenTrainingOutlinedButton(
                    onClick = refresh,
                    enabled = !load.loading,
                    modifier = Modifier.testTag("club-membership-refresh"),
                ) {
                    Text(wording(spanish, "Refresh status", "Actualizar estado"))
                }
            }
            if (access.canRequest) {
                val suggested = onlineUsername.takeIf(ClubMembershipCodec::validHandle).orEmpty()
                var handle by rememberSaveable(club.id) { mutableStateOf(suggested) }
                var message by rememberSaveable(club.id) { mutableStateOf("") }
                OutlinedTextField(
                    handle,
                    { handle = it.take(100) },
                    label = { Text(wording(spanish, "Club handle", "Alias en el club")) },
                    singleLine = true,
                    isError = handle.isNotEmpty() && !ClubMembershipCodec.validHandle(handle),
                    modifier = Modifier.fillMaxWidth().testTag("club-join-handle"),
                )
                OutlinedTextField(
                    message,
                    { message = it.take(ClubMembershipCodec.MESSAGE_LIMIT) },
                    label = { Text(wording(spanish, "Message to the club (optional)", "Mensaje al club (opcional)")) },
                    modifier = Modifier.fillMaxWidth().testTag("club-join-message"),
                )
                OpenTrainingOutlinedButton(
                    onClick = { requestJoin(handle, message) },
                    enabled = !load.requesting && !load.loading && ClubMembershipCodec.validHandle(handle),
                    modifier = Modifier.testTag("club-request-join"),
                ) { Text(wording(spanish, "Request to join", "Solicitar unirme")) }
                if (load.requesting) CircularProgressIndicator(Modifier.testTag("club-join-loading"))
            }
            load.requestFailure?.let {
                Text(
                    membershipFailureText(it, spanish, load.retryAfterSeconds),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("club-join-error"),
                )
            }
            load.snapshot?.let { snapshot ->
                val favourite = snapshot.profile.favouriteClubId == club.id
                if (access.canFavourite || favourite) {
                    OpenTrainingOutlinedButton(
                        onClick = { setFavourite(if (favourite) null else club.id) },
                        enabled = !load.savingFavourite,
                        modifier = Modifier.testTag("club-favourite"),
                    ) {
                        Text(
                            if (favourite) {
                                wording(spanish, "Favourite club ✓ · Remove", "Club favorito ✓ · Quitar")
                            } else {
                                wording(spanish, "Set as favourite club", "Marcar como club favorito")
                            },
                        )
                    }
                }
            }
            load.favouriteFailure?.let {
                Text(
                    membershipFailureText(it, spanish),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("club-favourite-error"),
                )
            }
        }
    }
}
