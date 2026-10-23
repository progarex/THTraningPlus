package dev.trainingplus.feature.workouts

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.designsystem.OpenTrainingLogo
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingTheme
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.feature.gps.LiveTrackingScreen
import dev.trainingplus.feature.gps.TrackingViewModel
import kotlinx.serialization.encodeToString

@Composable
private fun OnboardingSurface(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenTrainingApp(viewModel: LibraryViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val preferences = state.preferences
    val spanish = preferences.locale == "es"
    val search: SearchViewModel = viewModel()
    val dashboardViewModel: DashboardViewModel = viewModel()
    val clubsViewModel: ClubsViewModel = viewModel()
    val clubStatus by clubsViewModel.status.collectAsStateWithLifecycle()
    val onlineAccountViewModel: OnlineAccountViewModel = viewModel()
    val onlineAccount by onlineAccountViewModel.state.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        onlineAccountViewModel.verify()
        clubsViewModel.refreshStatus()
    }
    LaunchedEffect(onlineAccount.username) { clubsViewModel.sessionChanged() }
    val dashboard by dashboardViewModel.state.collectAsStateWithLifecycle()
    val dashboardError by dashboardViewModel.error.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        dashboardViewModel.refreshClock()
    }
    LaunchedEffect(dashboardViewModel) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            dashboardViewModel.refreshClock()
        }
    }
    val dark =
        when (preferences.theme) {
            "dark" -> true
            "light" -> false
            else -> isSystemInDarkTheme()
        }
    val activity = LocalActivity.current
    SideEffect {
        activity?.window?.let { window ->
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val tracking: TrackingViewModel = viewModel()
    val tracks by tracking.tracks.collectAsStateWithLifecycle()
    val trackingError by tracking.error.collectAsStateWithLifecycle()
    var route by rememberSaveable { mutableStateOf("home") }
    var clubsReturnRoute by rememberSaveable { mutableStateOf("home") }
    var accountReturnRoute by rememberSaveable { mutableStateOf("settings") }
    LaunchedEffect(clubStatus.visible) {
        if (!clubStatus.visible && route == "clubs") route = "home"
    }
    val trackingNavigation by tracking.navigation.collectAsStateWithLifecycle()
    LaunchedEffect(trackingNavigation) {
        if (trackingNavigation > 0) {
            route = "live"
            tracking.consumeNavigation()
        }
    }
    val linkRequest by search.linkRequest.collectAsStateWithLifecycle()
    LaunchedEffect(linkRequest) { if (linkRequest > 0) route = "library" }
    var livePayload by rememberSaveable { mutableStateOf<String?>(null) }
    val openLive: (LibraryWorkout?) -> Unit = {
        tracking.summary(null)
        livePayload = it?.let { workout -> LibraryJson.encodeToString(workout) }
        route = "live"
    }
    var editProfile by rememberSaveable { mutableStateOf(false) }
    var qaConfirm by rememberSaveable { mutableStateOf(false) }
    BackHandler(route in listOf("library", "create", "live") && state.activeDraft == null && !state.saving) { route = "home" }
    BackHandler(editProfile && !state.saving) { editProfile = false }
    LaunchedEffect(state.lastSavedId) {
        if (state.lastSavedId != null) route = "history"
    }
    val largeText = LocalDensity.current.fontScale >= 1.5f
    OpenTrainingTheme(darkTheme = dark) {
        val originalContext = LocalContext.current
        val originalConfig = LocalConfiguration.current
        val localized =
            remember(originalContext, originalConfig, spanish) {
                val device = originalConfig.locales[0]
                val locale =
                    if (spanish) {
                        java.util.Locale.forLanguageTag("es-ES")
                    } else if (device.language == "en") {
                        device
                    } else {
                        java.util.Locale.forLanguageTag("en-US")
                    }
                android.view.ContextThemeWrapper(originalContext, originalContext.theme).apply {
                    applyOverrideConfiguration(android.content.res.Configuration(originalConfig).apply { setLocale(locale) })
                }
            }
        CompositionLocalProvider(
            LocalContext provides localized,
            LocalConfiguration provides localized.resources.configuration,
        ) {
            if (qaConfirm && BuildConfig.DEBUG) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { qaConfirm = false },
                    title = { Text(localized.resources.getString(R.string.qa_confirm)) },
                    text = { Text(localized.resources.getString(R.string.qa_body)) },
                    confirmButton = {
                        OpenTrainingOutlinedButton(onClick = {
                            qaConfirm = false
                            viewModel.loadQaFixtures()
                        }) { Text(localized.resources.getString(R.string.qa_load)) }
                    },
                    dismissButton = {
                        OpenTrainingOutlinedButton(
                            onClick = { qaConfirm = false },
                        ) { Text(localized.resources.getString(R.string.history_cancel)) }
                    },
                )
            }
            if (state.loading || (state.profile == null && state.error != null)) {
                OnboardingSurface { WelcomeScreen(state.error, spanish, viewModel::load) }
                return@CompositionLocalProvider
            }
            if (state.profile == null || editProfile) {
                OnboardingSurface {
                    ProfileScreen(
                        state.profile,
                        spanish,
                        preferences.unit == "lb",
                        state.saving,
                        state.error,
                        viewModel::saveProfile,
                        dataActions = { LocalDataActions(viewModel) },
                        back =
                            if (state.profile == null) {
                                null
                            } else {
                                { editProfile = false }
                            },
                    )
                }
                return@CompositionLocalProvider
            }

            val draft = state.activeDraft
            if (draft != null) {
                Scaffold(topBar = { TopAppBar(title = { OpenTrainingLogo() }) }) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        LoggingScreen(
                            state,
                            draft,
                            viewModel::updateDraft,
                            viewModel::saveResult,
                            {
                                viewModel.closeLog()
                                route = "home"
                            },
                            { viewModel.discardDraft(draft.workout.id) },
                        )
                    }
                }
                return@CompositionLocalProvider
            }
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { OpenTrainingLogo() },
                        actions = {
                            Text(
                                if (route in setOf("clubs", "online-account")) {
                                    wording(spanish, "Clubs · Online", "Clubes · En línea")
                                } else {
                                    if (spanish) "Solo local" else "Local only"
                                },
                                Modifier.padding(end = 16.dp),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                    )
                },
                bottomBar = {
                    NavigationBar {
                        clubNavigationTargets(clubStatus).forEach { target ->
                            val label =
                                when (target) {
                                    "settings" -> if (spanish) "Ajustes" else "Settings"
                                    "history" -> if (spanish) "Resultados" else "Results"
                                    "home" -> if (spanish) "Inicio" else "Home"
                                    "clubs" -> if (spanish) "Clubes" else "Clubs"
                                    else -> if (spanish) "Biblioteca" else "Library"
                                }
                            NavigationBarItem(
                                selected = route == target,
                                onClick = {
                                    if (target == "clubs") {
                                        clubsReturnRoute = route
                                        clubsViewModel.closeDetail()
                                    }
                                    route = target
                                },
                                modifier = Modifier.testTag("nav-$target"),
                                icon = {
                                    Icon(
                                        when (target) {
                                            "settings" -> Icons.Default.Settings
                                            "history" -> Icons.Default.DateRange
                                            "home" -> Icons.Default.Home
                                            else -> Icons.AutoMirrored.Filled.List
                                        },
                                        contentDescription = if (largeText) label else null,
                                    )
                                },
                                label =
                                    if (largeText) {
                                        null
                                    } else {
                                        { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    },
                            )
                        }
                    }
                },
            ) { padding ->
                Column(Modifier.fillMaxSize().padding(padding)) {
                    if (route == "settings") {
                        Column(
                            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(if (spanish) "Ajustes" else "Settings", style = MaterialTheme.typography.headlineMedium)
                            Text(state.profile?.name.orEmpty(), style = MaterialTheme.typography.titleLarge)
                            OpenTrainingOutlinedButton(onClick = { editProfile = true }) {
                                Text(wording(spanish, "Local account", "Cuenta local"))
                            }
                            if (clubStatus.configured) {
                                ClubStatusNotice(clubStatus, spanish, clubsViewModel::refreshStatus)
                            }
                            OpenTrainingOutlinedButton(
                                onClick = {
                                    accountReturnRoute = "settings"
                                    route = "online-account"
                                },
                                modifier = Modifier.testTag("settings-online-account"),
                            ) { Text(wording(spanish, "Online account", "Cuenta en línea")) }
                            onlineAccount.username?.let {
                                Text(
                                    wording(spanish, "Signed in as ", "Sesión iniciada como ") + it,
                                    Modifier.testTag("settings-online-username"),
                                )
                            }
                            if (clubStatus.visible) OpenTrainingOutlinedButton(
                                onClick = {
                                    clubsReturnRoute = "settings"
                                    clubsViewModel.closeDetail()
                                    route = "clubs"
                                },
                                modifier = Modifier.testTag("settings-clubs"),
                            ) { Text(wording(spanish, "Discover clubs", "Descubrir clubes")) }
                            if (state.loading) CircularProgressIndicator()
                            state.error?.let {
                                Text(it, color = MaterialTheme.colorScheme.error)
                                OpenTrainingOutlinedButton(onClick = viewModel::load) {
                                    Text(if (spanish) "Reintentar" else "Retry")
                                }
                            }
                            if (!state.loading && state.error == null) {
                                if (BuildConfig.DEBUG) {
                                    OpenTrainingOutlinedButton(onClick = { qaConfirm = true }, enabled = !state.saving) {
                                        Text(androidx.compose.ui.res.stringResource(R.string.qa_load))
                                    }
                                }
                                OpenTrainingOutlinedButton(
                                    onClick = { viewModel.updatePreference("unit", if (preferences.unit == "kg") "lb" else "kg") },
                                ) {
                                    Text("${if (spanish) "Unidad" else "Unit"}: ${preferences.unit}")
                                }
                                OpenTrainingOutlinedButton(
                                    onClick = { viewModel.updatePreference("locale", if (spanish) "en" else "es") },
                                ) {
                                    Text(if (spanish) "Idioma: Espa\u00f1ol" else "Language: English")
                                }
                                OpenTrainingOutlinedButton(
                                    onClick = { viewModel.updatePreference("theme", if (dark) "light" else "dark") },
                                ) {
                                    Text(
                                        if (spanish) {
                                            if (dark) "Tema: Oscuro" else "Tema: Claro"
                                        } else {
                                            if (dark) "Theme: Dark" else "Theme: Light"
                                        },
                                    )
                                }
                            }
                        }
                    } else if (route == "clubs") {
                        ClubsScreen(
                            clubsViewModel,
                            spanish,
                            { route = clubsReturnRoute },
                            onlineAccount.username,
                            {
                                accountReturnRoute = "clubs"
                                route = "online-account"
                            },
                            log = viewModel::beginLog,
                            status = clubStatus,
                            retryStatus = clubsViewModel::refreshStatus,
                            libraryState = state,
                        )
                    } else if (route == "online-account") {
                        OnlineAccountScreen(
                            onlineAccount,
                            spanish,
                            { route = accountReturnRoute },
                            onlineAccountViewModel::authenticate,
                            onlineAccountViewModel::logout,
                            onlineAccountViewModel::verify,
                            onlineAccountViewModel::deleteAccount,
                        )
                    } else if (route == "history") {
                        HistoryScreen(
                            state,
                            dashboardViewModel,
                            viewModel::deleteResult,
                            viewModel::beginLog,
                            completeProfile = { editProfile = true },
                        )
                    } else if (route == "home") {
                        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        dashboardError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        HomeScreen(
                            state,
                            { route = "library" },
                            { route = "create" },
                            openLive,
                            viewModel::beginLog,
                            tracks.any { it.status in setOf("ACTIVE", "PAUSED", "AUTO_PAUSED") },
                            dashboard,
                            dashboardViewModel,
                            {
                                dashboardViewModel.detail(it)
                                route = "history"
                            },
                            {
                                dashboardViewModel.currentCalendar()
                                route = "history"
                            },
                            {
                                clubsReturnRoute = "home"
                                clubsViewModel.closeDetail()
                                route = "clubs"
                            },
                        )
                    } else if (route == "create") {
                        WorkoutBuilderScreen(state, viewModel::saveCustom) { route = "home" }
                    } else if (route == "live") {
                        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        LiveTrackingScreen(
                            livePayload?.let { LibraryJson.decodeFromString<LibraryWorkout>(it) },
                            tracks,
                            spanish,
                            trackingError,
                            viewModel::beginLog,
                            viewModel::logTrack,
                            completeProfile = { editProfile = true },
                        )
                    } else {
                        WorkoutLibraryScreen(
                            state = state,
                            spanish = spanish,
                            pounds = preferences.unit == "lb",
                            retry = viewModel::load,
                            search = search,
                            log = viewModel::beginLog,
                            live = { openLive(it) },
                        )
                    }
                }
            }
        }
    }
}
