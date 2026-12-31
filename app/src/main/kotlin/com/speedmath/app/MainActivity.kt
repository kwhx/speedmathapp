package com.speedmath.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.speedmath.app.data.db.SessionEntity
import com.speedmath.app.data.repository.AppSettings
import com.speedmath.app.data.repository.ThemeMode
import com.speedmath.app.di.SpeedMathApplication
import com.speedmath.domain.model.SessionMode
import com.speedmath.app.ui.grid.GridDrillScreen
import com.speedmath.app.ui.grid.GridDrillViewModel
import com.speedmath.app.ui.home.HomeScreen
import com.speedmath.app.ui.onboarding.OnboardingScreen
import com.speedmath.app.ui.placement.PlacementScreen
import com.speedmath.app.ui.placement.PlacementViewModel
import com.speedmath.app.ui.session.SessionScreen
import com.speedmath.app.ui.session.SessionViewModel
import com.speedmath.app.ui.settings.SettingsScreen
import com.speedmath.app.ui.stats.StatsScreen
import com.speedmath.app.ui.theme.LocalSpeedMathColors
import com.speedmath.app.ui.theme.LocalSpeedMathMotion
import com.speedmath.app.ui.theme.SpeedMathTheme

private object Routes {
    const val HOME = "home"
    const val ONBOARDING = "onboarding"
    const val PLACEMENT = "placement"
    const val SESSION = "session/{isMin}"
    const val STATS = "stats"
    const val SETTINGS = "settings"
    const val GRID = "grid"

    fun session(isMin: Boolean) = "session/$isMin"
}

class MainActivity : ComponentActivity() {

    private var openSessionTrigger by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openSessionTrigger = intent?.getBooleanExtra(EXTRA_START_DAILY_SESSION, false) == true

        val app = application as SpeedMathApplication
        val repo = app.container.repository
        val backupRepo = app.container.backupRepository
        val alarmScheduler = app.container.alarmScheduler

        setContent {
            val settingsState by repo.observeSettings().collectAsState(initial = null)
            var initialActiveSession by androidx.compose.runtime.remember { mutableStateOf<SessionEntity?>(null) }
            var activeSessionChecked by androidx.compose.runtime.remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                repo.ensureInitialized()
                initialActiveSession = repo.getActiveTodaySession()
                alarmScheduler.rescheduleDailyAlarm()
                activeSessionChecked = true
            }

            SpeedMathTheme(themeMode = settingsState?.themeMode ?: ThemeMode.DARK) {
                val loadedSettings: AppSettings? = settingsState
                val colors = LocalSpeedMathColors.current

                if (loadedSettings == null || !activeSessionChecked) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.ground),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("SpeedMath", color = colors.muted)
                    }
                } else {
                    val navController = rememberNavController()
                    val runningSession = initialActiveSession
                    val initialIsMin = runningSession?.mode == SessionMode.MINIMUM
                    val startDestination = when {
                        openSessionTrigger -> Routes.session(initialIsMin)
                        runningSession != null -> Routes.session(initialIsMin)
                        !loadedSettings.onboardingCompleted -> Routes.ONBOARDING
                        else -> Routes.HOME
                    }

                    LaunchedEffect(openSessionTrigger) {
                        if (openSessionTrigger) {
                            openSessionTrigger = false
                            val currentRoute = navController.currentBackStackEntry?.destination?.route
                            if (currentRoute != Routes.SESSION) {
                                val active = repo.getActiveTodaySession()
                                navController.navigate(Routes.session(active?.mode == SessionMode.MINIMUM)) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    }

                    val motion = LocalSpeedMathMotion.current
                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        enterTransition = {
                            slideInHorizontally(animationSpec = motion.defaultSpatial()) { it / 4 } +
                                fadeIn(animationSpec = motion.fastEffects())
                        },
                        exitTransition = {
                            slideOutHorizontally(animationSpec = motion.defaultSpatial()) { -it / 6 } +
                                fadeOut(animationSpec = motion.fastEffects())
                        },
                        popEnterTransition = {
                            slideInHorizontally(animationSpec = motion.defaultSpatial()) { -it / 4 } +
                                fadeIn(animationSpec = motion.fastEffects())
                        },
                        popExitTransition = {
                            slideOutHorizontally(animationSpec = motion.defaultSpatial()) { it / 4 } +
                                fadeOut(animationSpec = motion.fastEffects())
                        }
                    ) {
                        composable(Routes.ONBOARDING) {
                            OnboardingScreen(
                                repository = repo,
                                alarmScheduler = alarmScheduler,
                                onStartPlacement = {
                                    navController.navigate(Routes.PLACEMENT) {
                                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                                    }
                                },
                                onSkipToHome = {
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(Routes.HOME) {
                            HomeScreen(
                                repository = repo,
                                onStartDaily = { isMin ->
                                    navController.navigate(Routes.session(isMin))
                                },
                                onOpenStats = { navController.navigate(Routes.STATS) },
                                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                                onOpenGridDrill = { navController.navigate(Routes.GRID) },
                                onOpenOnboarding = { navController.navigate(Routes.ONBOARDING) }
                            )
                        }

                        composable(Routes.PLACEMENT) {
                            val vm: PlacementViewModel = viewModel(
                                factory = PlacementViewModel.Factory(repo)
                            )
                            PlacementScreen(
                                viewModel = vm,
                                onDone = {
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.HOME) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(
                            route = Routes.SESSION,
                            arguments = listOf(navArgument("isMin") { type = NavType.BoolType })
                        ) { backStackEntry ->
                            val isMin = backStackEntry.arguments?.getBoolean("isMin") ?: false
                            val vm: SessionViewModel = viewModel(
                                factory = SessionViewModel.Factory(repo, alarmScheduler, isMin)
                            )
                            SessionScreen(
                                viewModel = vm,
                                onExitToHome = {
                                    navController.navigate(Routes.HOME) {
                                        popUpTo(Routes.HOME) { inclusive = true }
                                        launchSingleTop = true
                                    }
                                }
                            )
                        }

                        composable(Routes.STATS) {
                            StatsScreen(
                                repository = repo,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                repository = repo,
                                backupRepository = backupRepo,
                                alarmScheduler = alarmScheduler,
                                onOpenOnboardingChecklist = { navController.navigate(Routes.ONBOARDING) },
                                onOpenPlacement = { navController.navigate(Routes.PLACEMENT) },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.GRID) {
                            val vm: GridDrillViewModel = viewModel(
                                factory = GridDrillViewModel.Factory(repo)
                            )
                            GridDrillScreen(
                                viewModel = vm,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_DAILY_SESSION, false)) {
            openSessionTrigger = true
        }
    }

    companion object {
        const val EXTRA_START_DAILY_SESSION = "extra_start_daily_session"
    }
}
