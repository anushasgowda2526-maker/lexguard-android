package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.di.AppContainer
import com.example.domain.i18n.AppStrings
import com.example.domain.i18n.LocalizedStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.UserProfile
import com.example.ui.screens.AnalyzeScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SoftAlabaster
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SubtlePurple
import com.example.ui.viewmodel.AnalyzeViewModel
import com.example.ui.viewmodel.AuthSessionState
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.DocumentDetailViewModel
import com.example.ui.viewmodel.HistoryViewModel
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

private const val ROUTE_DASHBOARD = "dashboard"
private const val ROUTE_ANALYZE = "analyze"
private const val ROUTE_HISTORY = "history"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_DOCUMENT_DETAIL = "document_detail/{docId}"

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun LexGuardApp(container: AppContainer) {
    val selectedLanguage by container.preferences.selectedLanguage.collectAsStateWithLifecycle(
        initialValue = AppLanguage.EN
    )
    val strings = LocalizedStrings.get(selectedLanguage)
    val scope = rememberCoroutineScope()

    val authViewModel: AuthViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AuthViewModel(container.authRepository) }
        }
    )
    val sessionState by authViewModel.sessionState.collectAsStateWithLifecycle()

    when (val session = sessionState) {
        AuthSessionState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PureWhite),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = DeepNavy)
            }
        }

        AuthSessionState.Unauthenticated -> {
            AuthScreen(
                viewModel = authViewModel,
                strings = strings,
                selectedLanguage = selectedLanguage,
                onLanguageSelected = { lang ->
                    scope.launch { container.preferences.setLanguage(lang) }
                }
            )
        }

        is AuthSessionState.Authenticated -> {
            key(session.user.id) {
                AuthenticatedWorkspace(
                    container = container,
                    user = session.user,
                    strings = strings,
                    activeLanguage = selectedLanguage
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    container: AppContainer,
    user: UserProfile,
    strings: AppStrings,
    activeLanguage: AppLanguage
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val destinations = listOf(
        TopLevelDestination(ROUTE_DASHBOARD, strings.navDashboard, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
        TopLevelDestination(ROUTE_ANALYZE, strings.navAnalyze, Icons.Rounded.Analytics, Icons.Outlined.Analytics, "nav_analyze"),
        TopLevelDestination(ROUTE_HISTORY, strings.navHistory, Icons.Rounded.History, Icons.Outlined.History, "nav_history"),
        TopLevelDestination(ROUTE_SETTINGS, strings.navSettings, Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
    )

    val showChrome = currentRoute in destinations.map { it.route }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 640.dp

        Scaffold(
            containerColor = SoftAlabaster,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showChrome && !useNavRail) {
                    NavigationBar(
                        containerColor = PureWhite,
                        tonalElevation = 0.dp
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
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
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = SubtlePurple,
                                    selectedTextColor = DeepNavy,
                                    indicatorColor = SoftLavender,
                                    unselectedIconColor = SlateMuted,
                                    unselectedTextColor = SlateMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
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
                if (showChrome && useNavRail) {
                    NavigationRail(containerColor = PureWhite) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = SubtlePurple,
                                    selectedTextColor = DeepNavy,
                                    indicatorColor = SoftLavender,
                                    unselectedIconColor = SlateMuted,
                                    unselectedTextColor = SlateMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_DASHBOARD,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_DASHBOARD) {
                        val dashboardVm: DashboardViewModel = viewModel(
                            key = "dashboard_${user.id}",
                            factory = viewModelFactory {
                                initializer { DashboardViewModel(container.documentRepository, user.id) }
                            }
                        )
                        DashboardScreen(
                            viewModel = dashboardVm,
                            user = user,
                            strings = strings,
                            onNavigateToAnalyze = { navigateTopLevel(ROUTE_ANALYZE) },
                            onNavigateToHistory = { navigateTopLevel(ROUTE_HISTORY) },
                            onOpenDocument = { docId ->
                                navController.navigate("document_detail/$docId")
                            }
                        )
                    }

                    composable(ROUTE_ANALYZE) {
                        val analyzeVm: AnalyzeViewModel = viewModel(
                            key = "analyze_${user.id}",
                            factory = viewModelFactory {
                                initializer {
                                    AnalyzeViewModel(
                                        documentRepository = container.documentRepository,
                                        documentExtractor = container.documentExtractor,
                                        preferences = container.preferences,
                                        userId = user.id
                                    )
                                }
                            }
                        )
                        AnalyzeScreen(
                            viewModel = analyzeVm,
                            strings = strings,
                            onAnalysisComplete = { docId ->
                                navController.navigate("document_detail/$docId")
                            }
                        )
                    }

                    composable(ROUTE_HISTORY) {
                        val historyVm: HistoryViewModel = viewModel(
                            key = "history_${user.id}",
                            factory = viewModelFactory {
                                initializer { HistoryViewModel(container.documentRepository, user.id) }
                            }
                        )
                        HistoryScreen(
                            viewModel = historyVm,
                            strings = strings,
                            onOpenDocument = { docId ->
                                navController.navigate("document_detail/$docId")
                            }
                        )
                    }

                    composable(ROUTE_SETTINGS) {
                        val settingsVm: SettingsViewModel = viewModel(
                            key = "settings_${user.id}",
                            factory = viewModelFactory {
                                initializer {
                                    SettingsViewModel(
                                        preferences = container.preferences,
                                        authRepository = container.authRepository,
                                        legalAiRepository = container.legalAiRepository
                                    )
                                }
                            }
                        )
                        SettingsScreen(
                            viewModel = settingsVm,
                            user = user,
                            strings = strings
                        )
                    }

                    composable(
                        route = ROUTE_DOCUMENT_DETAIL,
                        arguments = listOf(navArgument("docId") { type = NavType.LongType })
                    ) { entry ->
                        val docId = entry.arguments?.getLong("docId") ?: 0L
                        val detailVm: DocumentDetailViewModel = viewModel(
                            key = "detail_${user.id}_$docId",
                            factory = viewModelFactory {
                                initializer { DocumentDetailViewModel(container.documentRepository, docId) }
                            }
                        )
                        DocumentDetailScreen(
                            viewModel = detailVm,
                            strings = strings,
                            activeLanguage = activeLanguage,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
