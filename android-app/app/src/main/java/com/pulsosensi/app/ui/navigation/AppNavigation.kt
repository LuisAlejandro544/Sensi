package com.pulsosensi.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.pulsosensi.app.data.shizuku.ShizukuManager
import com.pulsosensi.app.ui.components.ErrorDetailDialog
import com.pulsosensi.app.ui.components.TouchCalibrationDialog
import com.pulsosensi.app.ui.screens.DeviceAuditScreen
import com.pulsosensi.app.ui.screens.HomeScreen
import com.pulsosensi.app.ui.screens.ProfilesScreen
import com.pulsosensi.app.ui.screens.QuestionnaireScreen
import com.pulsosensi.app.ui.screens.ResultScreen
import com.pulsosensi.app.ui.screens.SettingsScreen
import com.pulsosensi.app.ui.screens.ShizukuScreen
import com.pulsosensi.app.ui.screens.VideoAnalysisScreen
import kotlinx.coroutines.launch
import com.pulsosensi.app.ui.state.PulsoSensiViewModel
import com.pulsosensi.app.ui.theme.ObsidianBg
import com.pulsosensi.app.ui.theme.SignalOrange
import com.pulsosensi.app.ui.theme.SlateSurface
import com.pulsosensi.app.ui.theme.TextPrimary
import com.pulsosensi.app.ui.theme.TextSecondary

/** Rutas tipadas de navegación multipantalla de PulsoSensi. */
sealed class AppRoute(val route: String, val title: String) {
    data object Home : AppRoute("home", "PulsoSensi")
    data object Questionnaire : AppRoute("wizard", "Asistente")
    data object Results : AppRoute("results", "Resultado")
    data object Device : AppRoute("device", "Dispositivo")
    data object Profiles : AppRoute("profiles", "Perfiles")
    data object VideoAnalysis : AppRoute("video_analysis", "Analizar video")
    data object Shizuku : AppRoute("shizuku", "Shizuku")
    data object Settings : AppRoute("settings", "Ajustes")
}

private data class BottomNavTab(
    val route: AppRoute,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomNavTab(AppRoute.Home, "Inicio", Icons.Rounded.Home),
    BottomNavTab(AppRoute.Questionnaire, "Asistente", Icons.Rounded.Tune),
    BottomNavTab(AppRoute.Device, "Equipo", Icons.Rounded.Devices),
    BottomNavTab(AppRoute.Profiles, "Perfiles", Icons.Rounded.Bookmark)
)

/**
 * Contenedor principal con barra superior, barra inferior multipantalla y Snackbar
 * para notificaciones rápidas de copia, guardado o calibración.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigation(
    viewModel: PulsoSensiViewModel,
    shizukuManager: ShizukuManager
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    fun showQuickMessage(message: String) {
        coroutineScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    var showHomeCalibrationDialog by remember { mutableStateOf(false) }

    fun navigateToTab(route: String) {
        if (uiState.settings.hapticFeedbackEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(uiState.userMessage) {
        uiState.userMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeUserMessage()
        }
    }

    LaunchedEffect(uiState.errorMessage) {
        uiState.errorMessage?.let { error ->
            snackbarHostState.showSnackbar(error)
            viewModel.consumeErrorMessage()
        }
    }

    val isSecondaryScreen = currentRoute == AppRoute.Results.route ||
        currentRoute == AppRoute.VideoAnalysis.route ||
        currentRoute == AppRoute.Shizuku.route ||
        currentRoute == AppRoute.Settings.route
    val topBarTitle = when (currentRoute) {
        AppRoute.Home.route -> AppRoute.Home.title
        AppRoute.Questionnaire.route -> AppRoute.Questionnaire.title
        AppRoute.Results.route -> AppRoute.Results.title
        AppRoute.Device.route -> "Auditoría de equipo"
        AppRoute.Profiles.route -> AppRoute.Profiles.title
        AppRoute.VideoAnalysis.route -> AppRoute.VideoAnalysis.title
        AppRoute.Shizuku.route -> "Shizuku y Game Booster"
        AppRoute.Settings.route -> AppRoute.Settings.title
        else -> AppRoute.Home.title
    }

    Scaffold(
        containerColor = ObsidianBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SlateSurface,
                    titleContentColor = TextPrimary
                ),
                title = { Text(topBarTitle) },
                navigationIcon = {
                    if (isSecondaryScreen) {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Volver",
                                tint = TextPrimary
                            )
                        }
                    }
                },
                actions = {
                    if (currentRoute != AppRoute.Settings.route) {
                        IconButton(onClick = { navController.navigate(AppRoute.Settings.route) }) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Abrir ajustes",
                                tint = TextSecondary
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (!isSecondaryScreen) {
                NavigationBar(containerColor = SlateSurface) {
                    bottomTabs.forEach { tab ->
                        val selected = currentDestination?.hierarchy?.any { it.route == tab.route.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTab(tab.route.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SignalOrange,
                                selectedTextColor = SignalOrange,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                                indicatorColor = SignalOrange.copy(alpha = 0.16f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppRoute.Home.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(AppRoute.Home.route) {
                HomeScreen(
                    uiState = uiState,
                    onStartWizard = {
                        viewModel.startNewWizard()
                        navigateToTab(AppRoute.Questionnaire.route)
                    },
                    onOpenDeviceAudit = { navigateToTab(AppRoute.Device.route) },
                    onOpenProfiles = { navigateToTab(AppRoute.Profiles.route) },
                    onOpenCalibration = {
                        if (uiState.deviceProfile != null) showHomeCalibrationDialog = true
                    },
                    onOpenVideoAnalysis = {
                        navController.navigate(AppRoute.VideoAnalysis.route)
                    },
                    onOpenShizuku = {
                        navController.navigate(AppRoute.Shizuku.route)
                    },
                    onRefreshHardware = { viewModel.refreshHardware() },
                    onOpenProfileResult = { profile ->
                        viewModel.openSavedProfile(profile)
                        navController.navigate(AppRoute.Results.route)
                    }
                )
            }

            composable(AppRoute.Questionnaire.route) {
                QuestionnaireScreen(
                    uiState = uiState,
                    onStepChange = { viewModel.setWizardStep(it) },
                    onPreferenceSelected = { viewModel.updatePreference(it) },
                    onFineTuneChange = { viewModel.updateFineTune(it) },
                    onDpiModeSelected = { viewModel.updateDpiMode(it) },
                    onToggleWeapon = { viewModel.toggleWeapon(it) },
                    onGripSelected = { viewModel.updateGripStyle(it) },
                    onScaleSelected = { viewModel.updateScale(it) },
                    onGyroToggle = { viewModel.updateUseGyroscope(it) },
                    onProfileNameChange = { viewModel.updateProfileName(it) },
                    onGenerateClick = {
                        viewModel.generateSensitivity {
                            navController.navigate(AppRoute.Results.route)
                        }
                    }
                )
            }

            composable(AppRoute.Results.route) {
                ResultScreen(
                    profile = uiState.currentResult,
                    formatProfileText = viewModel::formatProfileAsText,
                    onSaveProfile = { customName -> viewModel.saveCurrentProfile(customName) },
                    onStartNewWizard = {
                        viewModel.startNewWizard()
                        navController.popBackStack()
                        navigateToTab(AppRoute.Questionnaire.route)
                    },
                    onNotify = { message -> showQuickMessage(message) }
                )
            }

            composable(AppRoute.Device.route) {
                DeviceAuditScreen(
                    uiState = uiState,
                    onRefreshHardware = { viewModel.refreshHardware() },
                    onSaveCalibration = { viewModel.saveTouchCalibration(it) },
                    onClearCalibration = { viewModel.clearTouchCalibration() }
                )
            }

            composable(AppRoute.Profiles.route) {
                ProfilesScreen(
                    profiles = uiState.savedProfiles,
                    formatProfileText = viewModel::formatProfileAsText,
                    onOpenProfile = { profile ->
                        viewModel.openSavedProfile(profile)
                        navController.navigate(AppRoute.Results.route)
                    },
                    onDeleteProfile = { viewModel.deleteProfile(it) },
                    onStartNewWizard = {
                        viewModel.startNewWizard()
                        navigateToTab(AppRoute.Questionnaire.route)
                    },
                    onNotify = { message -> showQuickMessage(message) }
                )
            }

            composable(AppRoute.VideoAnalysis.route) {
                VideoAnalysisScreen(
                    device = uiState.deviceProfile,
                    onApplyCalibration = { sample ->
                        viewModel.saveTouchCalibration(sample)
                        navController.popBackStack()
                    },
                    onNotify = { message -> showQuickMessage(message) }
                )
            }

            composable(AppRoute.Shizuku.route) {
                ShizukuScreen(
                    status = uiState.shizukuStatus,
                    boosterState = uiState.boosterState,
                    onRefreshStatus = { viewModel.refreshShizukuStatus() },
                    onRequestPermission = { viewModel.requestShizukuPermission() },
                    onSelectDownscale = { viewModel.updateBoosterDownscale(it) },
                    onToggleRestrictMetaServices = { viewModel.updateRestrictMetaServices(it) },
                    onRunDiagnosticScript = { scriptId -> viewModel.runBoosterDiagnostic(scriptId) },
                    onLaunchFreeFire = { pkg -> viewModel.launchFreeFireWithBooster(pkg) },
                    onDeactivateBooster = { viewModel.deactivateBoosterAndRestore() },
                    onCreateOpenShizukuIntent = shizukuManager::createOpenShizukuIntent,
                    onCreateDownloadShizukuIntent = shizukuManager::createDownloadShizukuIntent,
                    onShowErrorReport = { msg -> viewModel.showShizukuErrorReport(msg) },
                    onNotify = { message -> showQuickMessage(message) }
                )
            }

            composable(AppRoute.Settings.route) {
                SettingsScreen(
                    settings = uiState.settings,
                    savedCount = uiState.savedProfiles.size,
                    onUpdateSettings = { viewModel.updateSettings(it) },
                    onClearHistory = { viewModel.clearAllProfiles() }
                )
            }
        }
    }

    val calibrationDevice = uiState.deviceProfile
    if (showHomeCalibrationDialog && calibrationDevice != null) {
        TouchCalibrationDialog(
            device = calibrationDevice,
            onSaveCalibration = { viewModel.saveTouchCalibration(it) },
            onDismiss = { showHomeCalibrationDialog = false }
        )
    }

    val activeErrorReport = uiState.errorReport
    if (activeErrorReport != null) {
        ErrorDetailDialog(
            report = activeErrorReport,
            onCopied = { showQuickMessage("Reporte de error copiado al portapapeles.") },
            onDismiss = { viewModel.dismissErrorReport() }
        )
    }
}
