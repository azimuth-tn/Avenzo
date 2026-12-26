package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.domain.AppThemeMode
import com.example.domain.UserSettings
import com.example.timer.RestTimerNotifications
import com.example.ui.calendar.CalendarScreen
import com.example.ui.calendar.CalendarViewModel
import com.example.ui.components.AvenzoBrandBadge
import com.example.ui.components.AvenzoSplashOverlay
import com.example.ui.components.cadenceSystemBarAndCutoutInsets
import com.example.ui.editor.ProgramEditorScreen
import com.example.ui.editor.ProgramEditorViewModel
import com.example.ui.history.HistoryDetailScreen
import com.example.ui.history.HistoryViewModel
import com.example.ui.programs.SavedProgramsScreen
import com.example.ui.programs.SavedProgramsViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.CadenceTheme
import com.example.ui.theme.rememberReducedMotion
import com.example.ui.workout.WorkoutZoneScreen
import com.example.ui.workout.WorkoutZoneViewModel
import kotlinx.coroutines.launch

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.produceState
import com.example.domain.WorkoutRecapData
import com.example.ui.recap.WorkoutRecapStudio

object Routes {
    const val CALENDAR = "calendar"
    const val SAVED_PROGRAMS = "saved_programs"
    const val SETTINGS = "settings"
    const val PROGRAM_EDITOR = "program_editor/{programId}"
    const val HISTORY_DETAIL = "history_detail/{sessionId}"
    const val WORKOUT_RECAP = "workout_recap/{sessionId}"
    const val WORKOUT_VEN = "workout_ven/{sessionId}"
    const val WORKOUT_ZONE = "workout_zone?programId={programId}&sessionId={sessionId}&buildMode={buildMode}"

    fun programEditor(programId: Long) = "program_editor/$programId"
    fun historyDetail(sessionId: Long) = "history_detail/$sessionId"
    fun workoutRecap(sessionId: Long) = "workout_recap/$sessionId"
    fun workoutVen(sessionId: Long) = "workout_ven/$sessionId"
    fun workoutForProgram(programId: Long) = "workout_zone?programId=$programId&sessionId=-1&buildMode=false"
    fun workoutForBuildProgram(programId: Long) = "workout_zone?programId=$programId&sessionId=-1&buildMode=true"
    fun workoutForSession(sessionId: Long) = "workout_zone?programId=-1&sessionId=$sessionId&buildMode=false"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TOP_LEVEL_DESTINATIONS = listOf(
    TopLevelDestination(
        route = Routes.CALENDAR,
        label = "Calendar",
        selectedIcon = Icons.Rounded.CalendarMonth,
        unselectedIcon = Icons.Outlined.CalendarMonth
    ),
    TopLevelDestination(
        route = Routes.SAVED_PROGRAMS,
        label = "Programs",
        selectedIcon = Icons.Rounded.FitnessCenter,
        unselectedIcon = Icons.Outlined.FitnessCenter
    ),
    TopLevelDestination(
        route = Routes.SETTINGS,
        label = "Settings",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
)

class MainActivity : ComponentActivity() {

    private var pendingWorkoutSessionId by mutableStateOf<Long?>(null)
    private var lockScreenWakeEnabled by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        disableSystemBarContrastScrim()
        handleIntent(intent)

        val app = application as CadenceApplication
        val initialSettings = UserSettings(themeMode = app.preferences.getInitialThemeModeSync())

        setContent {
            val settings by app.preferences.userSettings.collectAsStateWithLifecycle(
                initialValue = initialSettings
            )
            val restTimer by app.restTimerController.state.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val resolvedDark = when (settings.themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
                AppThemeMode.SYSTEM -> systemDark
            }

            LaunchedEffect(resolvedDark) {
                val barStyle = if (resolvedDark) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
                disableSystemBarContrastScrim()
            }

            LaunchedEffect(restTimer.expiredUnacknowledged) {
                if (!restTimer.expiredUnacknowledged && lockScreenWakeEnabled) {
                    applyLockScreenWake(enabled = false)
                }
            }

            val openedForActiveWorkout = remember {
                intent?.getBooleanExtra(RestTimerNotifications.EXTRA_OPEN_ACTIVE_WORKOUT, false) == true
            }
            var showSplash by remember { mutableStateOf(savedInstanceState == null && !openedForActiveWorkout) }

            CadenceTheme(themeMode = settings.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CadenceAppRoot(
                        app = app,
                        pendingWorkoutSessionId = pendingWorkoutSessionId,
                        onConsumedPendingWorkout = { pendingWorkoutSessionId = null }
                    )
                    AvenzoSplashOverlay(
                        visible = showSplash && pendingWorkoutSessionId == null,
                        onFinished = { showSplash = false }
                    )
                }
            }
        }
    }

    private fun disableSystemBarContrastScrim() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
    }

    @Suppress("DEPRECATION")
    private fun applyLockScreenWake(enabled: Boolean) {
        lockScreenWakeEnabled = enabled
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(enabled)
            setTurnScreenOn(enabled)
        } else {
            val flags = WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            if (enabled) {
                window.addFlags(flags)
            } else {
                window.clearFlags(flags)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(RestTimerNotifications.EXTRA_OPEN_ACTIVE_WORKOUT, false) == true) {
            val sessionIdHint = intent.getLongExtra(RestTimerNotifications.EXTRA_WORKOUT_SESSION_ID, -1L)
            val restCardIdHint = intent.getLongExtra(RestTimerNotifications.EXTRA_REST_CARD_ID, -1L)
            val wakeLockScreen = intent.getBooleanExtra(RestTimerNotifications.EXTRA_WAKE_LOCK_SCREEN, false)
            intent.removeExtra(RestTimerNotifications.EXTRA_OPEN_ACTIVE_WORKOUT)
            intent.removeExtra(RestTimerNotifications.EXTRA_WORKOUT_SESSION_ID)
            intent.removeExtra(RestTimerNotifications.EXTRA_REST_CARD_ID)
            intent.removeExtra(RestTimerNotifications.EXTRA_WAKE_LOCK_SCREEN)

            val app = application as CadenceApplication
            if (wakeLockScreen || app.restTimerController.state.value.expiredUnacknowledged) {
                applyLockScreenWake(enabled = true)
            }
            lifecycleScope.launch {
                val activeId = app.repository.getActiveSessionId()
                if (activeId != null) {
                    if (restCardIdHint > 0L) {
                        app.restTimerController.requestFocusOnRestCard(activeId, restCardIdHint)
                    }
                    pendingWorkoutSessionId = activeId
                } else if (sessionIdHint > 0L) {
                    // Only reopen if the hinted session is still present and active
                    pendingWorkoutSessionId = null
                }
            }
        }
    }
}

@Composable
private fun CadenceAppRoot(
    app: CadenceApplication,
    pendingWorkoutSessionId: Long?,
    onConsumedPendingWorkout: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val reducedMotion = rememberReducedMotion()

    var selectedTopTab by rememberSaveable { mutableStateOf(Routes.CALENDAR) }
    val visitedTopTabs = remember { mutableStateListOf(Routes.CALENDAR) }

    val calendarViewModel: CalendarViewModel = viewModel(
        factory = CalendarViewModel.Factory(app.repository)
    )
    val savedProgramsViewModel: SavedProgramsViewModel = viewModel(
        factory = SavedProgramsViewModel.Factory(app.repository)
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(app.preferences)
    )

    val showTopLevelNav = currentRoute == null || currentRoute == Routes.CALENDAR

    BackHandler(enabled = showTopLevelNav && selectedTopTab != Routes.CALENDAR) {
        selectedTopTab = Routes.CALENDAR
    }

    LaunchedEffect(pendingWorkoutSessionId, currentRoute) {
        if (pendingWorkoutSessionId != null && currentRoute != null) {
            val targetRoute = Routes.workoutForSession(pendingWorkoutSessionId)
            val currentSessionArg = backStackEntry?.arguments?.getLong("sessionId") ?: -1L
            val alreadyViewingTarget = currentRoute.startsWith("workout_zone") &&
                (currentSessionArg == pendingWorkoutSessionId || currentSessionArg <= 0L)
            if (!alreadyViewingTarget) {
                navController.navigate(targetRoute) {
                    popUpTo(Routes.CALENDAR) { inclusive = false }
                    launchSingleTop = true
                }
            }
            onConsumedPendingWorkout()
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val navigateTopLevel: (String) -> Unit = { route ->
            if (!visitedTopTabs.contains(route)) {
                visitedTopTabs.add(route)
            }
            selectedTopTab = route
            if (currentRoute != null && currentRoute != Routes.CALENDAR) {
                navController.popBackStack(Routes.CALENDAR, inclusive = false)
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    androidx.compose.foundation.layout.Column {
                        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = cadenceSystemBarAndCutoutInsets().only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                            ),
                            tonalElevation = 0.dp
                        ) {
                            TOP_LEVEL_DESTINATIONS.forEach { dest ->
                                val selected = selectedTopTab == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = cadenceSystemBarAndCutoutInsets().only(
                            WindowInsetsSides.Vertical + WindowInsetsSides.Start
                        ),
                        header = {
                            AvenzoBrandBadge(
                                size = 36.dp,
                                cornerRadius = 10.dp,
                                modifier = Modifier
                                    .padding(top = 12.dp, bottom = 10.dp)
                                    .testTag("nav_rail_brand_badge")
                            )
                        }
                    ) {
                        TOP_LEVEL_DESTINATIONS.forEach { dest ->
                            val selected = selectedTopTab == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag("nav_${dest.route}")
                            )
                        }
                    }
                    VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .then(
                            if (showTopLevelNav && useRail) {
                                Modifier.consumeWindowInsets(
                                    cadenceSystemBarAndCutoutInsets().only(WindowInsetsSides.Start)
                                )
                            } else {
                                Modifier
                            }
                        )
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.CALENDAR,
                        enterTransition = {
                            if (reducedMotion) EnterTransition.None else fadeIn(tween(140))
                        },
                        exitTransition = {
                            if (reducedMotion) ExitTransition.None else fadeOut(tween(100))
                        },
                        popEnterTransition = {
                            if (reducedMotion) EnterTransition.None else fadeIn(tween(120))
                        },
                        popExitTransition = {
                            if (reducedMotion) ExitTransition.None else fadeOut(tween(100))
                        }
                    ) {
                        composable(Routes.CALENDAR) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                visitedTopTabs.forEach { tabRoute ->
                                    key(tabRoute) {
                                        val isActive = selectedTopTab == tabRoute
                                        val tabModifier = Modifier
                                            .fillMaxSize()
                                            .zIndex(if (isActive) 1f else -1f)
                                            .graphicsLayer { alpha = if (isActive) 1f else 0f }
                                            .focusProperties { canFocus = isActive }
                                            .then(
                                                if (!isActive) {
                                                    Modifier
                                                        .clearAndSetSemantics {}
                                                        .pointerInput(Unit) {
                                                            awaitPointerEventScope {
                                                                while (true) {
                                                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                                                    event.changes.forEach { it.consume() }
                                                                }
                                                            }
                                                        }
                                                } else {
                                                    Modifier
                                                }
                                            )

                                        Box(modifier = tabModifier) {
                                            when (tabRoute) {
                                                Routes.CALENDAR -> CalendarScreen(
                                                    viewModel = calendarViewModel,
                                                    onOpenProgram = { programId ->
                                                        navController.navigate(Routes.programEditor(programId))
                                                    },
                                                    onStartWorkout = { programId ->
                                                        navController.navigate(Routes.workoutForProgram(programId))
                                                    },
                                                    onResumeActiveSession = { sessionId ->
                                                        navController.navigate(Routes.workoutForSession(sessionId))
                                                    },
                                                    onOpenHistoryDetail = { sessionId ->
                                                        navController.navigate(Routes.historyDetail(sessionId))
                                                    }
                                                )
                                                Routes.SAVED_PROGRAMS -> SavedProgramsScreen(
                                                    viewModel = savedProgramsViewModel,
                                                    onOpenTemplate = { templateId ->
                                                        navController.navigate(Routes.programEditor(templateId))
                                                    }
                                                )
                                                Routes.SETTINGS -> SettingsScreen(
                                                    viewModel = settingsViewModel
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        composable(
                            route = Routes.HISTORY_DETAIL,
                            arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
                        ) { entry ->
                            val sessionId = entry.arguments?.getLong("sessionId") ?: 0L
                            val vm: HistoryViewModel = viewModel(
                                factory = HistoryViewModel.Factory(app.repository)
                            )
                            HistoryDetailScreen(
                                sessionId = sessionId,
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() },
                                onOpenRecap = { id ->
                                    navController.navigate(Routes.workoutRecap(id))
                                },
                                onCreateVen = { id ->
                                    navController.navigate(Routes.workoutVen(id))
                                }
                            )
                        }

                        composable(
                            route = Routes.WORKOUT_VEN,
                            arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
                        ) { entry ->
                            val sessionId = entry.arguments?.getLong("sessionId") ?: 0L
                            val vm: HistoryViewModel = viewModel(
                                factory = HistoryViewModel.Factory(app.repository)
                            )
                            val uiState by vm.uiState.collectAsStateWithLifecycle()
                            val loadResult by produceState<Pair<Boolean, WorkoutRecapData?>>(
                                initialValue = false to null,
                                sessionId
                            ) {
                                val loaded = vm.loadWorkoutRecap(sessionId)
                                value = true to loaded
                            }
                            val (loaded, recap) = loadResult
                            when {
                                !loaded -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = androidx.compose.ui.Alignment.Center
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                                recap == null -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = androidx.compose.ui.Alignment.Center
                                    ) {
                                        androidx.compose.foundation.layout.Column(
                                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text("Workout details unavailable.")
                                            androidx.compose.material3.Button(onClick = { navController.popBackStack() }) {
                                                Text("Go back")
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    com.example.ui.ven.VenEditorScreen(
                                        recap = recap,
                                        weightUnit = uiState.settings.weightUnit,
                                        onExit = { navController.popBackStack() }
                                    )
                                }
                            }
                        }

                        composable(
                            route = Routes.WORKOUT_RECAP,
                            arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
                        ) { entry ->
                            val sessionId = entry.arguments?.getLong("sessionId") ?: 0L
                            val vm: HistoryViewModel = viewModel(
                                factory = HistoryViewModel.Factory(app.repository)
                            )
                            val uiState by vm.uiState.collectAsStateWithLifecycle()
                            val loadResult by produceState<Pair<Boolean, WorkoutRecapData?>>(
                                initialValue = false to null,
                                sessionId
                            ) {
                                val loaded = vm.loadWorkoutRecap(sessionId)
                                value = true to loaded
                            }
                            val (loaded, recap) = loadResult
                            when {
                                !loaded -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = androidx.compose.ui.Alignment.Center
                                    ) {
                                        CircularProgressIndicator()
                                    }
                                }
                                recap == null -> {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = androidx.compose.ui.Alignment.Center
                                    ) {
                                        androidx.compose.foundation.layout.Column(
                                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text("Workout recap unavailable.")
                                            androidx.compose.material3.Button(onClick = { navController.popBackStack() }) {
                                                Text("Go back")
                                            }
                                        }
                                    }
                                }
                                else -> {
                                    var openVen by androidx.compose.runtime.remember(sessionId) {
                                        androidx.compose.runtime.mutableStateOf(false)
                                    }
                                    if (openVen) {
                                        com.example.ui.ven.VenEditorScreen(
                                            recap = recap,
                                            weightUnit = uiState.settings.weightUnit,
                                            onExit = { openVen = false }
                                        )
                                    } else {
                                        WorkoutRecapStudio(
                                            recap = recap,
                                            weightUnit = uiState.settings.weightUnit,
                                            isCompletedFlow = false,
                                            onDone = { navController.popBackStack() },
                                            onOpenVen = { openVen = true }
                                        )
                                    }
                                }
                            }
                        }

                        // Settings tab is hosted inside the retained top-level container above.

                        composable(
                            route = Routes.PROGRAM_EDITOR,
                            arguments = listOf(navArgument("programId") { type = NavType.LongType })
                        ) { entry ->
                            val programId = entry.arguments?.getLong("programId") ?: 0L
                            val vm: ProgramEditorViewModel = viewModel(
                                key = "editor_$programId",
                                factory = ProgramEditorViewModel.Factory(programId, app.repository)
                            )
                            ProgramEditorScreen(
                                viewModel = vm,
                                onNavigateBack = { navController.popBackStack() },
                                onStartWorkout = { id ->
                                    navController.navigate(Routes.workoutForProgram(id))
                                },
                                onStartBuildWhileWorkingOut = { id ->
                                    navController.navigate(Routes.workoutForBuildProgram(id))
                                }
                            )
                        }

                        composable(
                            route = Routes.WORKOUT_ZONE,
                            arguments = listOf(
                                navArgument("programId") {
                                    type = NavType.LongType
                                    defaultValue = -1L
                                },
                                navArgument("sessionId") {
                                    type = NavType.LongType
                                    defaultValue = -1L
                                },
                                navArgument("buildMode") {
                                    type = NavType.BoolType
                                    defaultValue = false
                                }
                            )
                        ) { entry ->
                            val rawProgramId = entry.arguments?.getLong("programId") ?: -1L
                            val rawSessionId = entry.arguments?.getLong("sessionId") ?: -1L
                            val buildMode = entry.arguments?.getBoolean("buildMode") ?: false
                            val programId = rawProgramId.takeIf { it > 0L }
                            val sessionId = rawSessionId.takeIf { it > 0L }

                            val vm: WorkoutZoneViewModel = viewModel(
                                key = "workout_${programId}_${sessionId}_${buildMode}",
                                factory = WorkoutZoneViewModel.Factory(
                                    programId = programId,
                                    sessionId = sessionId,
                                    repository = app.repository,
                                    restTimerController = app.restTimerController,
                                    isBuildMode = buildMode
                                )
                            )
                            WorkoutZoneScreen(
                                viewModel = vm,
                                onExitToCalendar = {
                                    navController.popBackStack(Routes.CALENDAR, inclusive = false)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
