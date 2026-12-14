package dev.trainingplus.feature.workouts

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.trainingplus.core.designsystem.LocalOpenTrainingHeaderAction
import dev.trainingplus.core.designsystem.OpenTrainingBackground
import dev.trainingplus.core.designsystem.OpenTrainingHeader
import dev.trainingplus.core.designsystem.OpenTrainingOutlinedButton
import dev.trainingplus.core.designsystem.OpenTrainingTheme
import dev.trainingplus.core.domain.ContentLocalization
import dev.trainingplus.core.featureflags.FeatureFlags
import dev.trainingplus.core.model.LibraryJson
import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.WorkoutFormat
import dev.trainingplus.feature.competition.CompetitionScreen
import dev.trainingplus.feature.competition.CompetitionTimerKind
import dev.trainingplus.feature.competition.CompetitionWorkoutSnapshot
import dev.trainingplus.feature.gps.LiveTrackingScreen
import dev.trainingplus.feature.gps.TrackingViewModel
import dev.trainingplus.feature.health.HealthConnectHeaderAction
import dev.trainingplus.feature.health.HealthConnectScreen
import dev.trainingplus.feature.health.HealthConnectViewModel
import dev.trainingplus.feature.health.HealthManualResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import dev.trainingplus.core.designsystem.R as BrandR

@Composable
private fun OnboardingSurface(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) { content() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenTrainingApp(
    viewModel: LibraryViewModel,
    healthHeaderAction: (@Composable (onOpen: () -> Unit) -> Unit)? = null,
    healthScreen: (@Composable (onBack: () -> Unit) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val preferences = state.preferences
    val language = preferences.language
    val spanish = preferences.locale == "es"
    val health: HealthConnectViewModel = viewModel()
    val healthState by health.state.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { health.onForeground() }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { health.onBackground() }
    val search: SearchViewModel = viewModel()
    val dashboardViewModel: DashboardViewModel = viewModel()
    val healthPeriodDays by dashboardViewModel.periodDays.collectAsStateWithLifecycle()
    LaunchedEffect(healthPeriodDays) { health.setSummaryPeriod(healthPeriodDays) }
    // Online feature — disabled unless FeatureFlags.ONLINE_ENABLED. When off, the club/account ViewModels are never created.
    val clubsViewModel: ClubsViewModel? = if (FeatureFlags.ONLINE_ENABLED) viewModel() else null
    val clubStatus by (clubsViewModel?.status ?: remember { MutableStateFlow(ClubStatusState(configured = false)) })
        .collectAsStateWithLifecycle()
    val onlineAccountViewModel: OnlineAccountViewModel? = if (FeatureFlags.ONLINE_ENABLED) viewModel() else null
    val onlineAccount by (onlineAccountViewModel?.state ?: remember { MutableStateFlow(OnlineAccountState(onlineEnabled = false)) })
        .collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        onlineAccountViewModel?.verify()
        clubsViewModel?.refreshStatus()
    }
    LaunchedEffect(onlineAccount.username) { clubsViewModel?.sessionChanged() }
    val dashboard by dashboardViewModel.state.collectAsStateWithLifecycle()
    val dashboardError by dashboardViewModel.error.collectAsStateWithLifecycle()
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        dashboardViewModel.refreshClock()
        clubsViewModel?.refreshStatus()
    }
    LaunchedEffect(dashboardViewModel) {
        var healthDate = java.time.LocalDate.now()
        while (true) {
            kotlinx.coroutines.delay(60_000)
            dashboardViewModel.refreshClock()
            val date = java.time.LocalDate.now()
            if (date != healthDate) {
                healthDate = date
                health.refresh()
            }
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
    val scan: WorkoutScanViewModel = viewModel()
    val programsViewModel: ProgramsViewModel = viewModel()
    val programs by programsViewModel.state.collectAsStateWithLifecycle()
    val exchange: ExchangeViewModel = viewModel()
    val exchangeState by exchange.state.collectAsStateWithLifecycle()
    var aiReturnRoute by rememberSaveable { mutableStateOf("data") }
    val shareContext = androidx.compose.ui.platform.LocalContext.current
    val shareScope = androidx.compose.runtime.rememberCoroutineScope()
    val shareProgram: (dev.trainingplus.core.model.Program) -> Unit = { program ->
        shareScope.launch {
            runCatching {
                shareExchangeFile(
                    shareContext,
                    exchange.programJson(program.id),
                    program.name,
                    wording(spanish, "Share program", "Compartir programa"),
                )
            }.onFailure { programsViewModel.showError(it.message) }
        }
    }
    var openProgramId by rememberSaveable { mutableStateOf<String?>(null) }
    val startProgramSession: (LibraryWorkout, dev.trainingplus.core.model.ProgramContext) -> Unit = { workout, context ->
        runCatching { viewModel.beginLog(workout, context) }.onFailure { programsViewModel.showError(it.message) }
    }
    LaunchedEffect(state.loading, state.profile) {
        if (!state.loading && state.profile == null && state.error == null) scan.discard {}
    }
    val tracks by tracking.tracks.collectAsStateWithLifecycle()
    val trackingError by tracking.error.collectAsStateWithLifecycle()
    val toolsModel: TrainingToolsViewModel = viewModel()
    val toolsData by toolsModel.state.collectAsStateWithLifecycle()
    var route by rememberSaveable { mutableStateOf("home") }
    val goalSnapshot =
        remember(toolsData.data.goals, toolsData.readable, state.results, tracks, route) {
            if (route == "home" && toolsData.readable) {
                weeklyGoalSnapshot(toolsData.data.goals, goalActivities(state.results, tracks), java.time.LocalDate.now())
            } else {
                null
            }
        }
    LaunchedEffect(route) { if (route == "home") toolsModel.reload() }
    LaunchedEffect(route) {
        if (route in setOf("analysis-posture", "analysis-velocity")) route = "home"
    }
    var healthReturnRoute by rememberSaveable { mutableStateOf("settings") }
    val openHealth: () -> Unit = {
        if (route != "health") {
            healthReturnRoute = route
            route = "health"
        }
    }
    var competitionPayload by rememberSaveable { mutableStateOf<String?>(null) }
    var competitionError by rememberSaveable { mutableStateOf<String?>(null) }
    val openCompetition: (LibraryWorkout) -> Unit = {
        competitionPayload = LibraryJson.encodeToString(it)
        competitionError = null
        route = "competition"
    }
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
    var journalDate by rememberSaveable { mutableStateOf<String?>(null) }
    var journalReturnRoute by rememberSaveable { mutableStateOf("home") }
    val openJournal: (String?, String) -> Unit = { date, returnRoute ->
        journalDate = date
        journalReturnRoute = returnRoute
        route = "quick-journal"
    }
    val closeJournal: () -> Unit = {
        journalDate = null
        route = journalReturnRoute
    }
    var editProfile by rememberSaveable { mutableStateOf(false) }
    var qaConfirm by rememberSaveable { mutableStateOf(false) }
    var replayAppGuide by rememberSaveable { mutableStateOf(false) }
    var replayWorkoutGuide by rememberSaveable { mutableStateOf(false) }
    BackHandler(route in listOf("library", "create", "live", "scan", "programs") && state.activeDraft == null && !state.saving) {
        route = "home"
    }
    BackHandler(editProfile && !state.saving) { editProfile = false }
    BackHandler(
        route in setOf("rm-calculator", "routine-suggestion", "strength-sets", "weekly-goals", "body-measurements", "material-profiles") &&
            state.activeDraft == null,
    ) {
        route = "home"
    }
    BackHandler(route == "quick-journal" && state.activeDraft == null) { closeJournal() }
    BackHandler(route == "health") { route = healthReturnRoute }
    BackHandler(route == "vo2-assessment") { route = "home" }
    BackHandler(route == "help" && !editProfile && state.activeDraft == null) { route = "settings" }
    BackHandler(route == "support" && state.activeDraft == null) { route = "settings" }
    BackHandler(route == "privacy" && state.activeDraft == null) { route = "settings" }
    BackHandler(route == "data" && !editProfile && state.activeDraft == null) { route = "settings" }
    BackHandler(route == "ai" && state.activeDraft == null) { route = aiReturnRoute }
    BackHandler(route == "inbox" && state.activeDraft == null) { route = "ai" }
    BackHandler(route == "import" && state.activeDraft == null && !exchangeState.busy) {
        exchange.cancel()
        route = "data"
    }
    LaunchedEffect(exchangeState.pending != null) {
        if (exchangeState.pending != null) route = "import"
    }
    LaunchedEffect(exchangeState.incoming) {
        if (exchangeState.incoming > 0 && exchangeState.pending == null && exchangeState.error != null) route = "data"
    }
    val importDone: (dev.trainingplus.core.domain.ImportPlan) -> Unit = { plan ->
        viewModel.load()
        route =
            when {
                plan.newPrograms.isNotEmpty() || plan.replacedPrograms.isNotEmpty() -> "programs"
                plan.newWorkouts.isNotEmpty() || plan.replacedWorkouts.isNotEmpty() -> "library"
                plan.results.isNotEmpty() -> "history"
                else -> "data"
            }
    }
    LaunchedEffect(state.lastSavedId) {
        if (state.lastSavedId != null) route = "history"
    }
    val largeText = LocalDensity.current.fontScale >= 1.5f
    OpenTrainingTheme(
        darkTheme = dark,
        palette = preferences.paletteChoice,
        textScale = preferences.textScale,
    ) {
        OpenTrainingBackground(preferences.backdrop, Modifier.fillMaxSize()) {
            val originalContext = LocalContext.current
            val originalConfig = LocalConfiguration.current
            val localized =
                remember(originalContext, originalConfig, language) {
                    val device = originalConfig.locales[0]
                    val locale =
                        if (device.language == language.tag) {
                            device
                        } else {
                            java.util.Locale.forLanguageTag(language.tag)
                        }
                    android.view.ContextThemeWrapper(originalContext, originalContext.theme).apply {
                        applyOverrideConfiguration(android.content.res.Configuration(originalConfig).apply { setLocale(locale) })
                    }
                }
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration,
                LocalOpenTrainingHeaderAction provides {
                    if (healthHeaderAction != null) {
                        healthHeaderAction(openHealth)
                    } else {
                        HealthConnectHeaderAction(
                            state = healthState,
                            localeTag = preferences.locale,
                            onRefresh = health::refresh,
                            onOpen = openHealth,
                            modifier = Modifier.testTag("header-health"),
                        )
                    }
                },
            ) {
                if (!state.loading &&
                    (replayAppGuide || (route == "home" && state.profile == null && !preferences.appGuideSeen))
                ) {
                    AppGuideDialog(
                        onFinish = {
                            replayAppGuide = false
                            if (!preferences.appGuideSeen) viewModel.updatePreference(AppPreferences.APP_GUIDE, "seen")
                        },
                        error = state.error,
                    )
                }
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
                if (route == "vo2-assessment") {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        topBar = {
                            OpenTrainingHeader(
                                androidx.compose.ui.res.stringResource(R.string.app_on_device),
                                BrandR.drawable.ic_on_device,
                            )
                        },
                    ) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                            dev.trainingplus.feature.health.Vo2AssessmentScreen(
                                healthState = healthState,
                                localeTag = preferences.locale,
                                onBack = { route = "home" },
                                onOpenHealth = openHealth,
                                onChanged = { health.refresh() },
                            )
                        }
                    }
                    return@CompositionLocalProvider
                }
                if (route == "health") {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        topBar = {
                            OpenTrainingHeader(
                                androidx.compose.ui.res.stringResource(R.string.app_on_device),
                                BrandR.drawable.ic_on_device,
                            )
                        },
                    ) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                            if (healthScreen != null) {
                                healthScreen { route = healthReturnRoute }
                            } else {
                                HealthConnectScreen(
                                    health,
                                    preferences.locale,
                                    manualResults =
                                        state.results.filterNot { it.isHealthConnect }.map { result ->
                                            HealthManualResult(result.id, result.workout.name, result.savedAt)
                                        },
                                ) { route = healthReturnRoute }
                            }
                        }
                    }
                    return@CompositionLocalProvider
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
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        topBar = {
                            OpenTrainingHeader(
                                androidx.compose.ui.res.stringResource(R.string.app_on_device),
                                BrandR.drawable.ic_on_device,
                            )
                        },
                    ) { padding ->
                        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                            LoggingScreen(
                                state,
                                draft,
                                viewModel::updateDraft,
                                viewModel::saveResult,
                                {
                                    viewModel.closeLog()
                                    if (route !in setOf("routine-suggestion", "strength-sets")) route = "home"
                                },
                                { viewModel.discardDraft(draft.workout.id) },
                            )
                        }
                    }
                    return@CompositionLocalProvider
                }
                if (route == "clock") {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        topBar = {
                            OpenTrainingHeader(
                                androidx.compose.ui.res.stringResource(R.string.app_on_device),
                                BrandR.drawable.ic_on_device,
                            )
                        },
                    ) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                            WorkoutClockScreen(spanish, preferences.paletteChoice) { route = "home" }
                        }
                    }
                    return@CompositionLocalProvider
                }
                if (route in
                    setOf(
                        "rm-calculator", "routine-suggestion", "strength-sets", "weekly-goals", "body-measurements", "material-profiles",
                        "quick-journal",
                    )
                ) {
                    val tools = toolsModel
                    val toolsState = toolsData
                    LaunchedEffect(route) { tools.reload() }
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentWindowInsets = WindowInsets.safeDrawing,
                        topBar = {
                            OpenTrainingHeader(
                                androidx.compose.ui.res.stringResource(R.string.app_on_device),
                                BrandR.drawable.ic_on_device,
                            )
                        },
                    ) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                            when (route) {
                                "rm-calculator" -> RmCalculatorScreen(onBack = { route = "home" })
                                "quick-journal" ->
                                    QuickJournalScreen(
                                        library = state,
                                        createMovement = viewModel::createMovement,
                                        onClose = closeJournal,
                                        initialDate = journalDate,
                                    )
                                "routine-suggestion" ->
                                    RoutineSuggestionScreen(
                                        state,
                                        onSave = { workout -> viewModel.saveCustom(workout, log = false) },
                                        onLog = viewModel::beginLog,
                                        onPlans = { route = "programs" },
                                        onBack = { route = "home" },
                                        onMaterial = { route = "material-profiles" },
                                    )
                                "strength-sets" -> StrengthTrainingScreen(state, { viewModel.saveCustom(it) }, { route = "home" })
                                "weekly-goals" -> WeeklyGoalsScreen(state, tracks, tools, toolsState) { route = "home" }
                                "body-measurements" -> BodyMeasurementsScreen(state, tools, toolsState) { route = "home" }
                                "material-profiles" ->
                                    MaterialProfilesScreen(
                                        state,
                                        tools,
                                        toolsState,
                                        { viewModel.saveCustom(it, log = false) },
                                        { route = "routine-suggestion" },
                                        { route = "home" },
                                    )
                            }
                        }
                    }
                    return@CompositionLocalProvider
                }
                if (route == "competition") {
                    val workout = competitionPayload?.let { LibraryJson.decodeFromString<LibraryWorkout>(it) }
                    if (workout == null) {
                        OnboardingSurface {
                            Column(Modifier.fillMaxSize()) {
                                OpenTrainingHeader(
                                    androidx.compose.ui.res.stringResource(R.string.app_on_device),
                                    BrandR.drawable.ic_on_device,
                                )
                                CompetitionWorkoutPicker(state, openCompetition) { route = "home" }
                            }
                        }
                    } else {
                        val block = workout.blocks.singleOrNull()
                        val snapshot =
                            remember(workout, language) {
                                val phased =
                                    block != null && block.format in
                                        setOf(
                                            WorkoutFormat.EMOM, WorkoutFormat.INTERVALS, WorkoutFormat.TABATA,
                                        ) && block.intervalSec != null && block.rounds != null
                                CompetitionWorkoutSnapshot(
                                    id = workout.id,
                                    title = ContentLocalization.workout(workout, language).name,
                                    description =
                                        workout.blocks.joinToString("\n") { part ->
                                            part.format.name + ": " +
                                                part.items.joinToString(", ") { item ->
                                                    state.movements[item.movement]?.name(language) ?: item.movement
                                                }
                                        },
                                    timerKind =
                                        when {
                                            phased -> CompetitionTimerKind.COUNT_UP
                                            block?.format == WorkoutFormat.FOR_TIME -> CompetitionTimerKind.COUNT_UP
                                            block?.format == WorkoutFormat.AMRAP -> CompetitionTimerKind.COUNT_DOWN
                                            else -> CompetitionTimerKind.UNKNOWN
                                        },
                                    durationMillis = block?.durationSec?.toLong()?.times(1000),
                                    payload = if (workout.blocks.isNotEmpty()) LibraryJson.encodeToString(workout) else null,
                                    intervalMillis = if (phased) block?.intervalSec?.toLong()?.times(1000) else null,
                                    restMillis = if (phased) (block?.restBetweenRoundsSec ?: 0).toLong() * 1000 else null,
                                    rounds = if (phased) block?.rounds else null,
                                )
                            }
                        OnboardingSurface {
                            Column(Modifier.fillMaxSize()) {
                                (competitionError ?: state.error)?.let {
                                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(12.dp))
                                }
                                CompetitionScreen(
                                    modifier = Modifier.weight(1f),
                                    workout = snapshot,
                                    athleteName = state.profile?.name.orEmpty(),
                                    category = "",
                                    onAttemptSaved = {},
                                    onLinkResult = { attempt ->
                                        try {
                                            val payload =
                                                requireNotNull(attempt.workout.payload) {
                                                    "This recording has no complete workout snapshot. Open the workout and log it manually."
                                                }
                                            viewModel.beginCompetitionLog(LibraryJson.decodeFromString<LibraryWorkout>(payload), attempt)
                                        } catch (error: IllegalArgumentException) {
                                            competitionError = error.message ?: "Cannot open this recording's workout."
                                        }
                                    },
                                    onClose = {
                                        competitionPayload = null
                                        route = "home"
                                    },
                                )
                            }
                        }
                    }
                    return@CompositionLocalProvider
                }
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    topBar = {
                        val online = FeatureFlags.ONLINE_ENABLED && route in setOf("clubs", "online-account")
                        OpenTrainingHeader(
                            statusLabel =
                                if (online) {
                                    wording(spanish, "Clubs · Online", "Clubes · En línea")
                                } else {
                                    androidx.compose.ui.res.stringResource(R.string.app_on_device)
                                },
                            iconRes = if (online) null else BrandR.drawable.ic_on_device,
                        )
                    },
                    bottomBar = {
                        val colors = dev.trainingplus.core.designsystem.homeDesignColors
                        Column {
                            androidx.compose.material3.HorizontalDivider(color = colors.line)
                            NavigationBar(
                                containerColor = colors.navigation,
                                tonalElevation = 0.dp,
                                windowInsets =
                                    WindowInsets.navigationBars.union(WindowInsets.displayCutout)
                                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                            ) {
                                clubNavigationTargets(clubStatus).forEach { target ->
                                    val label =
                                        when (target) {
                                            "settings" -> androidx.compose.ui.res.stringResource(R.string.nav_settings)
                                            "history" -> androidx.compose.ui.res.stringResource(R.string.nav_results)
                                            "home" -> androidx.compose.ui.res.stringResource(R.string.nav_home)
                                            "programs" -> androidx.compose.ui.res.stringResource(R.string.nav_programs)
                                            "clubs" -> androidx.compose.ui.res.stringResource(R.string.nav_clubs)
                                            else -> androidx.compose.ui.res.stringResource(R.string.nav_library)
                                        }
                                    NavigationBarItem(
                                        selected = route == target || (route in SETTINGS_CHILD_ROUTES && target == "settings"),
                                        onClick = {
                                            if (target == "clubs") {
                                                clubsReturnRoute = route
                                                clubsViewModel?.closeDetail()
                                            }
                                            if (target == "programs") programsViewModel.refreshDay()
                                            route = target
                                        },
                                        modifier = Modifier.testTag("nav-$target"),
                                        colors =
                                            androidx.compose.material3.NavigationBarItemDefaults.colors(
                                                selectedIconColor = colors.emberInk,
                                                selectedTextColor = colors.ink,
                                                indicatorColor = colors.emberSoft,
                                                unselectedIconColor = colors.ink2,
                                                unselectedTextColor = colors.ink2,
                                            ),
                                        icon = {
                                            Icon(
                                                androidx.compose.ui.res.painterResource(
                                                    when (target) {
                                                        "settings" -> dev.trainingplus.core.designsystem.R.drawable.ic_nav_settings
                                                        "history" -> dev.trainingplus.core.designsystem.R.drawable.ic_nav_results
                                                        "home" -> dev.trainingplus.core.designsystem.R.drawable.ic_nav_home
                                                        "programs" -> dev.trainingplus.core.designsystem.R.drawable.ic_nav_programs
                                                        "clubs" -> dev.trainingplus.core.designsystem.R.drawable.ic_find_workout
                                                        else -> dev.trainingplus.core.designsystem.R.drawable.ic_nav_library
                                                    },
                                                ),
                                                contentDescription = if (largeText) label else null,
                                                modifier = Modifier.size(24.dp),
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
                        }
                    },
                ) { padding ->
                    Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                        state.competitionLinkError?.let {
                            Text(
                                wording(
                                    spanish,
                                    "Result saved; video link needs attention: ",
                                    "Resultado guardado; revisa el enlace del vídeo: ",
                                ) + it,
                                color = MaterialTheme.colorScheme.error,
                            )
                            OpenTrainingOutlinedButton(onClick = viewModel::syncCompetitionLinks) {
                                Text(wording(spanish, "Retry video link", "Reintentar enlace de vídeo"))
                            }
                        }
                        if (route == "settings") {
                            Column(
                                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    androidx.compose.ui.res.stringResource(R.string.nav_settings),
                                    style = MaterialTheme.typography.headlineMedium,
                                )
                                Text(state.profile?.name.orEmpty(), style = MaterialTheme.typography.titleLarge)
                                OpenTrainingOutlinedButton(
                                    onClick = { route = "support" },
                                    modifier = Modifier.fillMaxWidth().testTag("settings-support"),
                                ) {
                                    Icon(
                                        androidx.compose.material.icons.Icons.Filled.Favorite,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        androidx.compose.ui.res.stringResource(R.string.settings_support),
                                        Modifier.padding(start = 8.dp),
                                    )
                                }
                                OpenTrainingOutlinedButton(
                                    onClick = { editProfile = true },
                                    modifier = Modifier.fillMaxWidth().testTag("settings-account"),
                                ) {
                                    Text(androidx.compose.ui.res.stringResource(R.string.settings_account))
                                }
                                OpenTrainingOutlinedButton(
                                    onClick = { route = "data" },
                                    modifier = Modifier.fillMaxWidth().testTag("settings-data"),
                                ) { Text(androidx.compose.ui.res.stringResource(R.string.settings_data)) }
                                OpenTrainingOutlinedButton(
                                    onClick = { route = "help" },
                                    modifier = Modifier.fillMaxWidth().testTag("settings-help"),
                                ) { Text(androidx.compose.ui.res.stringResource(R.string.settings_help)) }
                                RateAppButton()
                                OpenTrainingOutlinedButton(
                                    onClick = { route = "privacy" },
                                    modifier = Modifier.fillMaxWidth().testTag("settings-privacy"),
                                ) { Text(androidx.compose.ui.res.stringResource(R.string.settings_privacy)) }
                                if (clubsViewModel != null && onlineAccountViewModel != null) {
                                    if (clubStatus.configured) {
                                        ClubStatusNotice(clubStatus, spanish, clubsViewModel::refreshStatus, Modifier.fillMaxWidth())
                                    }
                                    OpenTrainingOutlinedButton(
                                        onClick = {
                                            accountReturnRoute = "settings"
                                            route = "online-account"
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("settings-online-account"),
                                    ) { Text(wording(spanish, "Online account", "Cuenta en línea")) }
                                    onlineAccount.username?.let {
                                        Text(
                                            wording(spanish, "Signed in as ", "Sesión iniciada como ") + it,
                                            Modifier.testTag("settings-online-username"),
                                        )
                                    }
                                    if (clubStatus.visible) {
                                        OpenTrainingOutlinedButton(
                                            onClick = {
                                                clubsReturnRoute = "settings"
                                                clubsViewModel.closeDetail()
                                                route = "clubs"
                                            },
                                            modifier = Modifier.fillMaxWidth().testTag("settings-clubs"),
                                        ) { Text(wording(spanish, "Discover clubs", "Descubrir clubes")) }
                                    }
                                }
                                OpenTrainingOutlinedButton(
                                    onClick = openHealth,
                                    modifier = Modifier.fillMaxWidth().testTag("settings-health"),
                                ) { Text(androidx.compose.ui.res.stringResource(R.string.app_health)) }
                                if (state.loading) CircularProgressIndicator()
                                state.error?.let {
                                    Text(it, color = MaterialTheme.colorScheme.error)
                                    OpenTrainingOutlinedButton(onClick = viewModel::load, modifier = Modifier.fillMaxWidth()) {
                                        Text(if (spanish) "Reintentar" else "Retry")
                                    }
                                }
                                if (!state.loading && state.error == null) {
                                    if (BuildConfig.DEBUG) {
                                        OpenTrainingOutlinedButton(
                                            onClick = { qaConfirm = true },
                                            enabled = !state.saving,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(androidx.compose.ui.res.stringResource(R.string.qa_load))
                                        }
                                    }
                                    OpenTrainingOutlinedButton(
                                        onClick = { viewModel.updatePreference("unit", if (preferences.unit == "kg") "lb" else "kg") },
                                        modifier = Modifier.fillMaxWidth().testTag("settings-unit"),
                                    ) {
                                        Text(androidx.compose.ui.res.stringResource(R.string.settings_unit, preferences.unit))
                                    }
                                    LanguageSettings(language) { viewModel.updatePreference("locale", it.tag) }
                                    AppearanceSettings(
                                        preferences,
                                        spanish,
                                        onPreferenceChange = viewModel::updatePreference,
                                        onReset = viewModel::resetAppearance,
                                        enabled = !state.saving,
                                    )
                                }
                            }
                        } else if (route == "support") {
                            dev.trainingplus.feature.support.TipJarScreen(spanish, back = { route = "settings" })
                        } else if (route == "help") {
                            HelpScreen(
                                language,
                                onAppGuide = { replayAppGuide = true },
                                onWorkoutGuide = {
                                    replayWorkoutGuide = true
                                    route = "create"
                                },
                            ) { route = "settings" }
                        } else if (route == "privacy") {
                            PrivacyPolicyScreen(language) { route = "settings" }
                        } else if (route == "data") {
                            DataScreen(
                                spanish,
                                exchange,
                                exchangeState,
                                pounds = preferences.unit == "lb",
                                createWithAi = {
                                    aiReturnRoute = "data"
                                    route = "ai"
                                },
                                reload = viewModel::load,
                                back = { route = "settings" },
                            )
                        } else if (route == "import") {
                            ImportPreviewScreen(spanish, exchangeState, exchange, importDone) { route = "data" }
                        } else if (route == "ai") {
                            CreateWithAiScreen(
                                spanish,
                                state,
                                exchange,
                                exchangeState,
                                openInbox = { route = "inbox" },
                            ) { route = aiReturnRoute }
                        } else if (route == "inbox" && dev.trainingplus.core.featureflags.FeatureFlags.APP_FUNCTIONS_ENABLED) {
                            InboxScreen(spanish, exchangeState, exchange) { route = "ai" }
                        } else if (route == "clubs" && clubsViewModel != null) {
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
                        } else if (route == "online-account" && onlineAccountViewModel != null) {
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
                                saveEvent = { workout, log -> viewModel.saveCustom(workout, log) },
                                openJournal = { date -> openJournal(date, "history") },
                            )
                        } else if (route == "home") {
                            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            dashboardError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            programs.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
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
                                    clubsViewModel?.closeDetail()
                                    route = "clubs"
                                },
                                scan = { route = "scan" },
                                strengthSets = { route = "strength-sets" },
                                weeklyGoals = { route = "weekly-goals" },
                                bodyMeasurements = { route = "body-measurements" },
                                materialProfiles = { route = "material-profiles" },
                                competition = {
                                    competitionPayload = null
                                    route = "competition"
                                },
                                clubsLive = clubStatus.live && !clubStatus.failure,
                                clock = { route = "clock" },
                                rmCalculator = { route = "rm-calculator" },
                                routineSuggestion = { route = "routine-suggestion" },
                                history = {
                                    dashboardViewModel.detail(null)
                                    dashboardViewModel.calendar(false)
                                    route = "history"
                                },
                                today = programs.primary,
                                startProgramSession = startProgramSession,
                                openProgram = {
                                    openProgramId = it
                                    route = "programs"
                                },
                                goalSnapshot = goalSnapshot,
                                healthMetrics = {
                                    TrainingHealthSummary(healthState, preferences.locale) { route = "vo2-assessment" }
                                },
                                journal = { openJournal(null, "home") },
                                journalDay = { date -> openJournal(date, "home") },
                            )
                        } else if (route == "programs") {
                            ProgramsScreen(
                                state = programs,
                                library = state,
                                spanish = spanish,
                                viewModel = programsViewModel,
                                actions =
                                    ProgramActions(
                                        startSession = startProgramSession,
                                        share = shareProgram,
                                        createWithAi = {
                                            aiReturnRoute = "programs"
                                            route = "ai"
                                        },
                                    ),
                                openProgramId = openProgramId,
                                onOpened = { openProgramId = null },
                            )
                        } else if (route == "scan") {
                            WorkoutScanScreen(
                                scan,
                                state,
                                save = { workout -> viewModel.saveCustom(workout) { scan.discard {} } },
                                back = { route = "home" },
                            )
                        } else if (route == "create") {
                            WorkoutBuilderScreen(
                                state,
                                { workout ->
                                    viewModel.saveCustom(workout) {
                                        replayWorkoutGuide = false
                                        if (!preferences.workoutGuideSeen) {
                                            viewModel.updatePreference(AppPreferences.WORKOUT_GUIDE, "seen")
                                        }
                                    }
                                },
                                showGuide = !preferences.workoutGuideSeen || replayWorkoutGuide,
                                onGuideFinished = {
                                    replayWorkoutGuide = false
                                    if (!preferences.workoutGuideSeen) viewModel.updatePreference(AppPreferences.WORKOUT_GUIDE, "seen")
                                },
                            ) { route = "home" }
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
                                availableWorkouts = state.workouts,
                                chooseWorkout = openLive,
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
                                competition = openCompetition,
                                share = { workout ->
                                    shareScope.launch {
                                        runCatching {
                                            shareExchangeFile(
                                                shareContext,
                                                exchange.workoutJson(workout),
                                                workout.name,
                                                wording(spanish, "Share workout", "Compartir entrenamiento"),
                                            )
                                        }.onFailure {
                                            android.widget.Toast.makeText(
                                                shareContext,
                                                wording(spanish, "Could not share: ", "No se pudo compartir: ") +
                                                    (it.message ?: it.javaClass.simpleName),
                                                android.widget.Toast.LENGTH_LONG,
                                            ).show()
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Screens reached from Settings; the Settings tab stays highlighted while they are open. */
private val SETTINGS_CHILD_ROUTES = setOf("support", "help", "privacy", "data", "import", "ai", "inbox")
