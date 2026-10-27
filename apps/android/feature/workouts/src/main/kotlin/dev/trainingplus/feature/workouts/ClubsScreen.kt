package dev.trainingplus.feature.workouts

// Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. See docs/online-feature.md.

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.model.LibraryWorkout
import java.text.DateFormat
import java.util.Date
import dev.trainingplus.core.designsystem.OpenTrainingCard as Card

@Composable
fun ClubsScreen(
    viewModel: ClubsViewModel,
    spanish: Boolean,
    back: () -> Unit,
    onlineUsername: String? = null,
    account: () -> Unit = {},
    log: (LibraryWorkout) -> Unit = {},
    status: ClubStatusState? = null,
    retryStatus: () -> Unit = {},
    libraryState: LibraryState = LibraryState(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, onlineUsername) { viewModel.start() }
    ClubsContent(
        state, spanish, back, viewModel::search, viewModel::more, viewModel::select,
        viewModel::closeDetail, onlineUsername, account,
        status, retryStatus, viewModel::loadLogo, viewModel::today, viewModel::loadWods,
        { wod, club -> viewModel.log(wod, club, log) }, libraryState,
        viewModel::requestJoin, viewModel::refreshMembership, viewModel::setFavourite,
    )
}

@Composable
fun ClubsContent(
    state: ClubsState,
    spanish: Boolean,
    back: () -> Unit,
    search: (String) -> Unit,
    more: () -> Unit,
    select: (String) -> Unit,
    closeDetail: () -> Unit,
    onlineUsername: String? = null,
    account: () -> Unit = {},
    status: ClubStatusState? = null,
    retryStatus: () -> Unit = {},
    retryLogo: (PublicClub) -> Unit = {},
    today: () -> Unit = {},
    loadWods: (String, String, Boolean) -> Unit = { _, _, _ -> },
    log: (ClubWod, PublicClub) -> Unit = { _, _ -> },
    libraryState: LibraryState = LibraryState(),
    requestJoin: (String, String) -> Unit = { _, _ -> },
    refreshMembership: () -> Unit = {},
    setFavourite: (String?) -> Unit = {},
) {
    var query by rememberSaveable(state.query) { mutableStateOf(state.query) }
    val detail = state.selectedId != null
    BackHandler { if (detail) closeDetail() else back() }
    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 20.dp).testTag(if (detail) "club-detail" else "clubs-directory"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OpenTrainingOutlinedButton(
                onClick = { if (detail) closeDetail() else back() },
                modifier = Modifier.testTag("clubs-back"),
            ) { Text(wording(spanish, "Back", "Volver")) }
            Text(
                wording(spanish, if (detail) "Club profile" else "Discover clubs", if (detail) "Perfil del club" else "Descubrir clubes"),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(wording(spanish, "Club directory · Online account required", "Directorio de clubes · Requiere cuenta en línea"))
            status?.let { ClubStatusNotice(it, spanish, retryStatus) }
            state.actionError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (onlineUsername == null || state.failure == ClubFailure.SIGN_IN_REQUIRED) {
                OpenTrainingOutlinedButton(onClick = account, modifier = Modifier.testTag("clubs-sign-in")) {
                    Text(wording(spanish, "Sign in to online account", "Iniciar sesión en cuenta en línea"))
                }
            }
        }
        if (!detail) {
            item {
                Text(wording(spanish, "Today's club WODs", "WODs del club de hoy"), style = MaterialTheme.typography.titleLarge)
                OpenTrainingOutlinedButton(onClick = today, enabled = !state.todayLoading) {
                    Text(wording(spanish, "Refresh today's WODs", "Actualizar WODs de hoy"))
                }
                if (state.todayLoading) CircularProgressIndicator()
                state.todayError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                state.today?.let { result ->
                    val club = result.club
                    if (club == null) {
                        Text(
                            wording(
                                spanish,
                                "Open an approved club below and set it as your favourite to see today's WODs.",
                                "Abre abajo un club aprobado y márcalo como favorito para ver los WODs de hoy.",
                            ),
                        )
                    } else {
                        ClubLogo(club, state, spanish, retryLogo)
                        Text(result.date.orEmpty())
                        OpenTrainingOutlinedButton(onClick = { select(club.id) }) {
                            Text(wording(spanish, "Open club / WOD feed", "Abrir club / Lista de WODs"))
                        }
                        if (result.items.isEmpty()) Text(wording(spanish, "No published WODs today.", "No hay WODs publicados hoy."))
                        result.items.forEach { wod -> ClubWodCard(wod, club, state, spanish, log, libraryState) }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(100) },
                    label = { Text(wording(spanish, "Search clubs", "Buscar clubes")) },
                    singleLine = true,
                    colors = trainingFieldColors(),
                    modifier = Modifier.fillMaxWidth().testTag("clubs-search"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OpenTrainingOutlinedButton(
                        onClick = { search(query) },
                        enabled = !state.loading,
                        modifier = Modifier.testTag("clubs-search-submit"),
                    ) { Text(wording(spanish, "Search", "Buscar")) }
                    OpenTrainingOutlinedButton(
                        onClick = {
                            query = ""
                            search("")
                        },
                        enabled = !state.loading,
                        modifier = Modifier.testTag("clubs-refresh"),
                    ) { Text(wording(spanish, "Show all", "Ver todos")) }
                }
            }
            if (state.loading) item { CircularProgressIndicator(Modifier.testTag("clubs-loading")) }
            state.failure?.let { failure ->
                item {
                    ClubError(failure, spanish)
                    OpenTrainingOutlinedButton(
                        onClick = { search(state.query) },
                        enabled = !state.loading,
                        modifier = Modifier.testTag("clubs-retry"),
                    ) { Text(wording(spanish, "Refresh results", "Actualizar resultados")) }
                }
            }
            state.cachedAt?.let { item { CachedClubNotice(it, spanish) } }
            if (state.loaded && !state.loading && state.failure == null && state.items.isEmpty()) {
                item {
                    Text(
                        wording(spanish, "No clubs found. Try another search.", "No se encontraron clubes. Prueba otra búsqueda."),
                        Modifier.testTag("clubs-empty"),
                    )
                }
            }
            items(state.items, key = { it.id }) { club ->
                Card(onClick = { select(club.id) }, modifier = Modifier.fillMaxWidth().testTag("club-${club.id}")) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ClubLogo(club, state, spanish, retryLogo)
                        Text(listOf(club.city, club.country).filter { it.isNotBlank() }.joinToString(", "))
                        Text(clubKind(club.kind, spanish), style = MaterialTheme.typography.labelLarge)
                        clubAccessLabel(state.access(club.id), spanish)?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("club-access-${club.id}"))
                        }
                    }
                }
            }
            if (state.nextCursor != null && state.cachedAt == null && state.failure == null) {
                item {
                    OpenTrainingOutlinedButton(onClick = more, enabled = !state.loading, modifier = Modifier.testTag("clubs-more")) {
                        Text(wording(spanish, "Load more clubs", "Cargar más clubes"))
                    }
                }
            }
        } else {
            if (state.detailLoading) item { CircularProgressIndicator(Modifier.testTag("club-detail-loading")) }
            state.detail?.let { result ->
                result.failure?.let { failure ->
                    item {
                        ClubError(failure, spanish)
                        OpenTrainingOutlinedButton(
                            onClick = { select(requireNotNull(state.selectedId)) },
                            modifier = Modifier.testTag("club-detail-retry"),
                        ) { Text(wording(spanish, "Retry", "Reintentar")) }
                    }
                }
                result.cachedAt?.let { item { CachedClubNotice(it, spanish) } }
                result.value?.let { club ->
                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(Modifier.testTag("club-detail-name")) { ClubLogo(club, state, spanish, retryLogo) }
                                Text(listOf(club.city, club.country).filter { it.isNotBlank() }.joinToString(", "))
                                Text(clubKind(club.kind, spanish))
                                if (club.description.isNotBlank()) Text(club.description)
                                Text("${wording(spanish, "Time zone", "Zona horaria")}: ${club.timeZone}")
                            }
                        }
                    }
                    item {
                        ClubMembershipCard(club, state, spanish, onlineUsername, account, requestJoin, refreshMembership, setFavourite)
                    }
                    if (!state.access(club.id).canViewFeed) {
                        item {
                            Text(
                                wording(
                                    spanish,
                                    "Published club WODs are visible after the club approves your membership.",
                                    "Los WODs publicados del club se muestran cuando el club aprueba tu membresía.",
                                ),
                                Modifier.testTag("club-feed-locked"),
                            )
                        }
                    } else {
                        item {
                            Text(
                                wording(spanish, "Published club WODs", "WODs publicados del club"),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            var from by rememberSaveable(club.id, state.wods.from) { mutableStateOf(state.wods.from) }
                            var to by rememberSaveable(club.id, state.wods.to) { mutableStateOf(state.wods.to) }
                            OutlinedTextField(
                                from,
                                { from = it.take(10) },
                                label = { Text(wording(spanish, "From (YYYY-MM-DD)", "Desde (AAAA-MM-DD)")) },
                            )
                            OutlinedTextField(
                                to,
                                { to = it.take(10) },
                                label = { Text(wording(spanish, "To (maximum 31 days)", "Hasta (máximo 31 días)")) },
                            )
                            OpenTrainingOutlinedButton(onClick = { loadWods(from, to, false) }, enabled = !state.wods.loading) {
                                Text(wording(spanish, "Load WODs / Retry", "Cargar WODs / Reintentar"))
                            }
                            if (state.wods.loading) CircularProgressIndicator()
                            state.wods.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            if (state.wods.loaded && state.wods.error == null && state.wods.items.isEmpty()) {
                                Text(wording(spanish, "No published WODs in this date range.", "No hay WODs publicados en estas fechas."))
                            }
                            state.wods.items.forEach { wod -> ClubWodCard(wod, club, state, spanish, log, libraryState) }
                            if (state.wods.nextCursor != null) {
                                OpenTrainingOutlinedButton(
                                    onClick = { loadWods(state.wods.from, state.wods.to, true) },
                                    enabled = !state.wods.loading,
                                ) { Text(wording(spanish, "More WODs", "Más WODs")) }
                            }
                        }
                    }
                    item {
                        Card(Modifier.fillMaxWidth().testTag("clubs-sign-in-required")) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (onlineUsername == null) {
                                        wording(spanish, "Sign in to your online account", "Inicia sesión en tu cuenta en línea")
                                    } else {
                                        wording(spanish, "Signed in as ", "Sesión iniciada como ") + onlineUsername
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    wording(
                                        spanish,
                                        "Club membership, join requests and your favourite club use this online account. " +
                                            "Local results remain on this device.",
                                        "La membresía, las solicitudes y tu club favorito usan esta cuenta en línea. " +
                                            "Los resultados locales permanecen en este dispositivo.",
                                    ),
                                )
                                OpenTrainingOutlinedButton(onClick = account, modifier = Modifier.testTag("club-online-account")) {
                                    Text(wording(spanish, "Online account", "Cuenta en línea"))
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(
                wording(
                    spanish,
                    "Your workouts, results and GPS routes stay on this device.",
                    "Tus entrenamientos, resultados y rutas GPS permanecen en este dispositivo.",
                ),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 20.dp),
            )
        }
    }
}

@Composable
private fun ClubError(
    failure: ClubFailure,
    spanish: Boolean,
) {
    val text =
        when (failure) {
            ClubFailure.DISABLED -> androidx.compose.ui.res.stringResource(R.string.online_disabled)
            ClubFailure.NOT_FOUND ->
                wording(
                    spanish,
                    "This club is no longer publicly available.",
                    "Este club ya no está disponible públicamente.",
                )
            ClubFailure.SIGN_IN_REQUIRED ->
                wording(
                    spanish,
                    "Sign-in required. Open Online account to sign in with your username and password.",
                    "Se requiere iniciar sesión. Abre Cuenta en línea para acceder con tu usuario y contraseña.",
                )
            ClubFailure.CURSOR_EXPIRED ->
                wording(
                    spanish,
                    "These results have expired. Refresh to start again.",
                    "Estos resultados han caducado. Actualiza para empezar de nuevo.",
                )
            ClubFailure.INVALID_RESPONSE ->
                wording(
                    spanish,
                    "The club service returned an invalid response. Please retry.",
                    "El servicio de clubes devolvió una respuesta no válida. Reinténtalo.",
                )
            ClubFailure.UNAVAILABLE ->
                wording(
                    spanish,
                    "Cannot reach the club service. Check your connection and retry.",
                    "No se puede conectar con el servicio de clubes. Comprueba tu conexión y reinténtalo.",
                )
        }
    Text(text, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("clubs-error"))
}

@Composable
private fun CachedClubNotice(
    timestamp: Long,
    spanish: Boolean,
) {
    Text(
        wording(spanish, "Saved public information · ", "Información pública guardada · ") +
            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp)) +
            wording(spanish, ". May be out of date.", ". Puede estar desactualizada."),
        modifier = Modifier.testTag("clubs-cached"),
        style = MaterialTheme.typography.bodySmall,
    )
}

private fun clubKind(
    kind: String,
    spanish: Boolean,
) = when (kind) {
    "ORGANIZATION" -> wording(spanish, "Organization", "Organización")
    "BOX" -> "Box"
    "GYM" -> wording(spanish, "Gym", "Gimnasio")
    else -> "Club"
}
