package com.example.ui

import android.net.Uri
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
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.domain.model.TextSizeOption
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserProfile
import com.example.ui.screens.AnalyzeScreen
import com.example.ui.screens.AskLexGuardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ClauseSearchScreen
import com.example.ui.screens.CompareVersionsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeadlinesScreen
import com.example.ui.screens.DeveloperSettingsScreen
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.screens.DocumentsScreen
import com.example.ui.screens.IntelligenceScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LexGuardTheme
import com.example.ui.theme.LocalLexGuardColors
import com.example.ui.viewmodel.AnalyzeViewModel
import com.example.ui.viewmodel.AskLexGuardViewModel
import com.example.ui.viewmodel.AuthSessionState
import com.example.ui.viewmodel.AuthViewModel
import com.example.ui.viewmodel.ClauseSearchViewModel
import com.example.ui.viewmodel.CompareViewModel
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.DeadlinesViewModel
import com.example.ui.viewmodel.DocumentDetailViewModel
import com.example.ui.viewmodel.DocumentsViewModel
import com.example.ui.viewmodel.IntelligenceViewModel
import com.example.ui.viewmodel.ProfileViewModel
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.launch

internal const val ROUTE_DASHBOARD = "dashboard"
internal const val ROUTE_DOCUMENTS = "documents"
internal const val ROUTE_ANALYZE = "analyze"
internal const val ROUTE_PROFILE = "profile"

internal const val ROUTE_ASK_LEXGUARD = "ask_lexguard"
internal const val ROUTE_INTELLIGENCE = "intelligence"
internal const val ROUTE_COMPARE = "compare"
internal const val ROUTE_CLAUSE_SEARCH = "clause_search?query={query}"
internal const val ROUTE_DEADLINES = "deadlines"
internal const val ROUTE_SETTINGS = "settings"
internal const val ROUTE_DEVELOPER_SETTINGS = "developer_settings"
internal const val ROUTE_DOCUMENT_DETAIL = "document_detail/{docId}"

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val testTag: String
)

@Composable
fun LexGuardApp(container: AppContainer) {
    val selectedLanguage by container.preferences.selectedLanguage.collectAsStateWithLifecycle(
        initialValue = AppLanguage.EN
    )
    val themeMode by container.preferences.themeMode.collectAsStateWithLifecycle(
        initialValue = ThemeMode.SYSTEM
    )
    val textSizeOption by container.preferences.textSizeOption.collectAsStateWithLifecycle(
        initialValue = TextSizeOption.STANDARD
    )

    val strings = LocalizedStrings.get(selectedLanguage)
    val scope = rememberCoroutineScope()

    val authViewModel: AuthViewModel = viewModel(
        factory = viewModelFactory {
            initializer { AuthViewModel(container.authRepository) }
        }
    )
    val sessionState by authViewModel.sessionState.collectAsStateWithLifecycle()

    LexGuardTheme(themeMode = themeMode, textSizeOption = textSizeOption, language = selectedLanguage) {
        when (val session = sessionState) {
            AuthSessionState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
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
}

@Composable
internal fun AuthenticatedWorkspace(
    container: AppContainer,
    user: UserProfile,
    strings: AppStrings,
    activeLanguage: AppLanguage
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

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

    val askLexGuardVm: AskLexGuardViewModel = viewModel(
        key = "ask_lexguard_${user.id}",
        factory = viewModelFactory {
            initializer { AskLexGuardViewModel(container.documentRepository, user.id) }
        }
    )
    val selectedDocument by askLexGuardVm.selectedDocument.collectAsStateWithLifecycle()

    // Exact 4 Bottom Navigation Tabs: Home, Documents, Analysis, Profile
    val destinations = listOf(
        TopLevelDestination(ROUTE_DASHBOARD, strings.navDashboard, Icons.Outlined.Home, "nav_dashboard"),
        TopLevelDestination(ROUTE_DOCUMENTS, strings.navHistory, Icons.Outlined.FolderOpen, "nav_documents"),
        TopLevelDestination(ROUTE_ANALYZE, strings.navAnalyze, Icons.Outlined.Analytics, "nav_analyze"),
        TopLevelDestination(ROUTE_PROFILE, strings.navProfile, Icons.Outlined.Person, "nav_profile")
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

    fun openAskLexGuardForDoc(docId: Long?) {
        if (docId != null) {
            askLexGuardVm.selectDocument(docId)
        }
        navController.navigate(ROUTE_ASK_LEXGUARD) {
            launchSingleTop = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 640.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showChrome && !useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.secondary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                    unselectedIconColor = LocalLexGuardColors.current.mutedText,
                                    unselectedTextColor = LocalLexGuardColors.current.mutedText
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
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        destinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = dest.icon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.secondary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                    unselectedIconColor = LocalLexGuardColors.current.mutedText,
                                    unselectedTextColor = LocalLexGuardColors.current.mutedText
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
                            selectedDocument = selectedDocument,
                            onOpenProfile = { navigateTopLevel(ROUTE_PROFILE) },
                            onOpenAnalyze = { navigateTopLevel(ROUTE_ANALYZE) },
                            onOpenDocuments = { navigateTopLevel(ROUTE_DOCUMENTS) },
                            onOpenAskLexGuard = { docId -> openAskLexGuardForDoc(docId) },
                            onOpenRiskAnalytics = { navController.navigate(ROUTE_INTELLIGENCE) },
                            onOpenCompare = { navController.navigate(ROUTE_COMPARE) },
                            onOpenClauseSearch = { navController.navigate("clause_search?query=") }
                        )
                    }

                    composable(ROUTE_DOCUMENTS) {
                        val documentsVm: DocumentsViewModel = viewModel(
                            key = "documents_${user.id}",
                            factory = viewModelFactory {
                                initializer {
                                    DocumentsViewModel(
                                        documentRepository = container.documentRepository,
                                        userId = user.id,
                                        preferences = container.preferences
                                    )
                                }
                            }
                        )
                        DocumentsScreen(
                            viewModel = documentsVm,
                            strings = strings,
                            onOpenDocument = { docId ->
                                navController.navigate("document_detail/$docId")
                            },
                            onNavigateToAnalyze = { navigateTopLevel(ROUTE_ANALYZE) },
                            onOpenCompare = { navController.navigate(ROUTE_COMPARE) }
                        )
                    }

                    composable(ROUTE_ANALYZE) {
                        AnalyzeScreen(
                            viewModel = analyzeVm,
                            strings = strings,
                            onAnalysisComplete = { docId ->
                                askLexGuardVm.selectDocument(docId)
                                navController.navigate("document_detail/$docId")
                            }
                        )
                    }

                    composable(ROUTE_ASK_LEXGUARD) {
                        AskLexGuardScreen(
                            viewModel = askLexGuardVm,
                            strings = strings,
                            activeLanguage = activeLanguage,
                            onNavigateToAnalyze = { navigateTopLevel(ROUTE_ANALYZE) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(ROUTE_PROFILE) {
                        val profileVm: ProfileViewModel = viewModel(
                            key = "profile_${user.id}",
                            factory = viewModelFactory {
                                initializer {
                                    ProfileViewModel(
                                        authRepository = container.authRepository,
                                        userId = user.id,
                                        preferences = container.preferences
                                    )
                                }
                            }
                        )
                        ProfileScreen(
                            viewModel = profileVm,
                            user = user,
                            strings = strings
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
                                        legalAiRepository = container.legalAiRepository,
                                        documentRepository = container.documentRepository
                                    )
                                }
                            }
                        )
                        SettingsScreen(
                            viewModel = settingsVm,
                            user = user,
                            strings = strings,
                            onOpenDeveloperSettings = { navController.navigate(ROUTE_DEVELOPER_SETTINGS) },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(ROUTE_INTELLIGENCE) {
                        val intelVm: IntelligenceViewModel = viewModel(
                            key = "intel_${user.id}",
                            factory = viewModelFactory {
                                initializer { IntelligenceViewModel(container.documentRepository, user.id) }
                            }
                        )
                        IntelligenceScreen(
                            viewModel = intelVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(ROUTE_COMPARE) {
                        val compareVm: CompareViewModel = viewModel(
                            key = "compare_${user.id}",
                            factory = viewModelFactory {
                                initializer {
                                    CompareViewModel(
                                        documentRepository = container.documentRepository,
                                        documentExtractor = container.documentExtractor,
                                        userId = user.id
                                    )
                                }
                            }
                        )
                        CompareVersionsScreen(
                            viewModel = compareVm,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = ROUTE_CLAUSE_SEARCH,
                        arguments = listOf(
                            navArgument("query") {
                                type = NavType.StringType
                                defaultValue = ""
                            }
                        )
                    ) { entry ->
                        val initialQ = Uri.decode(entry.arguments?.getString("query").orEmpty())
                        val searchVm: ClauseSearchViewModel = viewModel(
                            key = "clause_search_${user.id}_$initialQ",
                            factory = viewModelFactory {
                                initializer {
                                    ClauseSearchViewModel(
                                        documentRepository = container.documentRepository,
                                        userId = user.id,
                                        initialQuery = initialQ
                                    )
                                }
                            }
                        )
                        ClauseSearchScreen(
                            viewModel = searchVm,
                            strings = strings,
                            onOpenDocument = { docId ->
                                navController.navigate("document_detail/$docId")
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(ROUTE_DEADLINES) {
                        val deadlinesVm: DeadlinesViewModel = viewModel(
                            key = "deadlines_${user.id}",
                            factory = viewModelFactory {
                                initializer { DeadlinesViewModel(container.documentRepository, user.id) }
                            }
                        )
                        DeadlinesScreen(
                            viewModel = deadlinesVm,
                            onOpenDocument = { docId ->
                                navController.navigate("document_detail/$docId")
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(ROUTE_DEVELOPER_SETTINGS) {
                        val settingsVm: SettingsViewModel = viewModel(
                            key = "dev_settings_${user.id}",
                            factory = viewModelFactory {
                                initializer {
                                    SettingsViewModel(
                                        preferences = container.preferences,
                                        authRepository = container.authRepository,
                                        legalAiRepository = container.legalAiRepository,
                                        documentRepository = container.documentRepository
                                    )
                                }
                            }
                        )
                        DeveloperSettingsScreen(
                            viewModel = settingsVm,
                            onBack = { navController.popBackStack() }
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
                                initializer {
                                    DocumentDetailViewModel(
                                        documentRepository = container.documentRepository,
                                        documentId = docId,
                                        preferences = container.preferences
                                    )
                                }
                            }
                        )
                        DocumentDetailScreen(
                            viewModel = detailVm,
                            strings = strings,
                            onAskAboutDocument = { targetDocId ->
                                openAskLexGuardForDoc(targetDocId)
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
