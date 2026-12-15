package com.example.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.model.EnhancementMode
import com.example.data.model.ThemeMode
import com.example.ui.screens.CompareScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.viewmodel.ProcessingState
import com.example.ui.viewmodel.StudioViewModel

object FotoFixRoutes {
    const val ROUTE_HOME = "home"
    const val ROUTE_TOOLS = "tools"
    const val ROUTE_HISTORY = "history"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_EDITOR = "editor"
    const val ROUTE_COMPARE = "compare"
}

private enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(
        route = FotoFixRoutes.ROUTE_HOME,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home
    ),
    TOOLS(
        route = FotoFixRoutes.ROUTE_TOOLS,
        labelRes = R.string.nav_tools,
        selectedIcon = Icons.Rounded.AutoFixHigh,
        unselectedIcon = Icons.Outlined.AutoFixHigh
    ),
    HISTORY(
        route = FotoFixRoutes.ROUTE_HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History
    ),
    SETTINGS(
        route = FotoFixRoutes.ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )
}

@Composable
fun FotoFixAppRoot(
    viewModel: StudioViewModel
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val historyItems by viewModel.historyItems.collectAsStateWithLifecycle()
    val heroDemo by viewModel.heroDemo.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: FotoFixRoutes.ROUTE_HOME
    val isTopLevelRoute = TopLevelDestination.entries.any { it.route == currentRoute }

    val systemDark = isSystemInDarkTheme()
    val isCurrentlyDark = when (preferences.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    // Zero-permission Android Photo Picker (works reliably even when re-selecting the exact same photo)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.loadPhotoFromUri(uri) {
                if (navController.currentDestination?.route != FotoFixRoutes.ROUTE_EDITOR) {
                    navController.navigate(FotoFixRoutes.ROUTE_EDITOR) {
                        launchSingleTop = true
                    }
                }
            }
        } else {
            viewModel.clearPendingPickerMode()
        }
    }

    val launchGalleryPicker: (EnhancementMode?) -> Unit = { preferredMode ->
        viewModel.preparePickerWithMode(preferredMode)
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    // Show error feedback in snackbar
    val errorState = uiState.processingState as? ProcessingState.Error
    LaunchedEffect(errorState) {
        if (errorState != null) {
            snackbarHostState.showSnackbar(errorState.message)
            viewModel.clearError()
        }
    }

    // Show confirmation snackbar messages (gallery saved, history cleared)
    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbarMessage()
        }
    }

    val navigateToTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = if (isTopLevelRoute) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (isTopLevelRoute && !useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        tonalElevation = 0.dp
                    ) {
                        TopLevelDestination.entries.forEach { destination ->
                            val selected = currentRoute == destination.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTopLevel(destination.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                        contentDescription = stringResource(destination.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(destination.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("nav_bar_${destination.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelRoute && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ) {
                        TopLevelDestination.entries.forEach { destination ->
                            val selected = currentRoute == destination.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTopLevel(destination.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                        contentDescription = stringResource(destination.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(destination.labelRes),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("nav_rail_${destination.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = FotoFixRoutes.ROUTE_HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(FotoFixRoutes.ROUTE_HOME) {
                        HomeScreen(
                            heroDemo = heroDemo,
                            isDarkTheme = isCurrentlyDark,
                            onToggleTheme = { viewModel.toggleQuickTheme(isCurrentlyDark) },
                            onPickPhoto = { mode -> launchGalleryPicker(mode) },
                            onSelectSample = { sample ->
                                viewModel.loadSamplePhoto(sample) {
                                    navController.navigate(FotoFixRoutes.ROUTE_EDITOR) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }

                    composable(FotoFixRoutes.ROUTE_TOOLS) {
                        ToolsScreen(
                            onStartWithGallery = { mode -> launchGalleryPicker(mode) },
                            onTryWithSample = { sample, mode ->
                                viewModel.loadSamplePhoto(sample, overrideMode = mode) {
                                    navController.navigate(FotoFixRoutes.ROUTE_EDITOR) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }

                    composable(FotoFixRoutes.ROUTE_HISTORY) {
                        HistoryScreen(
                            items = historyItems,
                            onOpenItemInCompare = { item ->
                                viewModel.openHistoryInCompare(item) {
                                    navController.navigate(FotoFixRoutes.ROUTE_COMPARE) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onDeleteItem = { item -> viewModel.deleteHistoryItem(item) },
                            onClearAll = { viewModel.clearAllHistory() },
                            onPickPhoto = { launchGalleryPicker(EnhancementMode.DEBLUR) }
                        )
                    }

                    composable(FotoFixRoutes.ROUTE_SETTINGS) {
                        SettingsScreen(
                            preferences = preferences,
                            historyCount = historyItems.size,
                            onSelectTheme = { mode -> viewModel.setThemeMode(mode) },
                            onSelectFormat = { format -> viewModel.setExportFormat(format) },
                            onSelectQuality = { q -> viewModel.setExportQuality(q) },
                            onClearHistory = { viewModel.clearAllHistory() }
                        )
                    }

                    composable(FotoFixRoutes.ROUTE_EDITOR) {
                        EditorScreen(
                            uiState = uiState,
                            onBack = { navController.popBackStack() },
                            onChangePhoto = { launchGalleryPicker(uiState.config.mode) },
                            onSelectMode = { mode -> viewModel.updateEnhancementMode(mode) },
                            onUpdateIntensity = { value -> viewModel.updateIntensity(value) },
                            onSelectUpscaleFactor = { factor -> viewModel.updateUpscaleFactor(factor) },
                            onEnhanceClick = {
                                viewModel.enhanceCurrentPhoto {
                                    navController.navigate(FotoFixRoutes.ROUTE_COMPARE) {
                                        launchSingleTop = true
                                    }
                                }
                            }
                        )
                    }

                    composable(FotoFixRoutes.ROUTE_COMPARE) {
                        CompareScreen(
                            uiState = uiState,
                            exportFormat = preferences.exportFormat,
                            onBack = { navController.popBackStack() },
                            onEditAgain = {
                                val poppedToEditor = navController.popBackStack(
                                    route = FotoFixRoutes.ROUTE_EDITOR,
                                    inclusive = false
                                )
                                if (!poppedToEditor) {
                                    navController.navigate(FotoFixRoutes.ROUTE_EDITOR) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onPickNewPhoto = { launchGalleryPicker(uiState.config.mode) },
                            onSelectMode = { mode -> viewModel.updateEnhancementMode(mode) },
                            onReEnhance = { viewModel.enhanceCurrentPhoto {} },
                            onSaveToGallery = { viewModel.saveEnhancedPhotoToGallery() }
                        )
                    }
                }
            }
        }
    }
}
