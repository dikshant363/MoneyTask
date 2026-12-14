package com.moneytask.app.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.moneytask.app.core.common.AppContainer
import com.moneytask.app.core.common.MoneyTaskViewModelFactory
import com.moneytask.app.feature.accounts.AccountDetailScreen
import com.moneytask.app.feature.accounts.AccountDetailViewModel
import com.moneytask.app.feature.accounts.AccountsScreen
import com.moneytask.app.feature.accounts.AccountsViewModel
import com.moneytask.app.feature.activity.ActivityScreen
import com.moneytask.app.feature.activity.ActivityViewModel
import com.moneytask.app.feature.categories.CategoriesScreen
import com.moneytask.app.feature.categories.CategoriesViewModel
import com.moneytask.app.feature.home.HomeScreen
import com.moneytask.app.feature.home.HomeViewModel
import com.moneytask.app.feature.insights.InsightsScreen
import com.moneytask.app.feature.insights.InsightsViewModel
import com.moneytask.app.feature.more.MoreDetailPlaceholderScreen
import com.moneytask.app.feature.more.MoreScreen
import com.moneytask.app.feature.more.MoreSection
import com.moneytask.app.feature.tasks.TasksScreen
import com.moneytask.app.feature.tasks.TasksViewModel
import com.moneytask.app.feature.transactions.EditorTransactionMode
import com.moneytask.app.feature.transactions.TransactionEditorScreen
import com.moneytask.app.feature.transactions.TransactionEditorViewModel
import com.moneytask.app.ui.components.QuickAddSheet
import com.moneytask.app.ui.theme.ThemeMode

@Composable
fun MoneyTaskAppShell(
    container: AppContainer,
    themeMode: ThemeMode,
    onSelectThemeMode: (ThemeMode) -> Unit,
    homeViewModel: HomeViewModel? = null,
    tasksViewModel: TasksViewModel = viewModel(),
    insightsViewModel: InsightsViewModel = viewModel(),
    navController: NavHostController = rememberNavController(),
    modifier: Modifier = Modifier,
) {
    val factory = remember(container) { MoneyTaskViewModelFactory(container) }
    val resolvedHomeViewModel = homeViewModel ?: viewModel(factory = factory)
    val activityViewModel: ActivityViewModel = viewModel(factory = factory)
    val accountsViewModel: AccountsViewModel = viewModel(factory = factory)
    val categoriesViewModel: CategoriesViewModel = viewModel(factory = factory)

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = TopLevelDestination.entries.any { it.route == currentRoute }

    var showQuickAddSheet by rememberSaveable { mutableStateOf(false) }

    val navigateTopLevel: (TopLevelDestination) -> Unit = { destination ->
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openTransactionEditor: (EditorTransactionMode, String?) -> Unit = { mode, txId ->
        navController.navigate(MoneyTaskRoutes.transactionEditor(mode.name, txId)) {
            launchSingleTop = true
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                MoneyTaskBottomBar(
                    currentRoute = currentRoute,
                    onSelectDestination = navigateTopLevel,
                )
            }
        },
        floatingActionButton = {
            if (showBottomBar) {
                FloatingActionButton(
                    onClick = { showQuickAddSheet = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.semantics {
                        contentDescription = "Add transaction or money task"
                    },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.HOME.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            enterTransition = { fadeIn(animationSpec = tween(150)) },
            exitTransition = { fadeOut(animationSpec = tween(120)) },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
        ) {
            composable(TopLevelDestination.HOME.route) {
                val state by resolvedHomeViewModel.uiState.collectAsStateWithLifecycle()
                HomeScreen(
                    state = state,
                    onToggleBalanceVisibility = resolvedHomeViewModel::toggleBalanceVisibility,
                    onOpenTransactionEditor = { mode -> openTransactionEditor(mode, null) },
                    onNavigateToActivity = { navigateTopLevel(TopLevelDestination.ACTIVITY) },
                    onNavigateToAccounts = {
                        navController.navigate(MoneyTaskRoutes.ACCOUNTS) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(TopLevelDestination.TASKS.route) {
                val state by tasksViewModel.uiState.collectAsStateWithLifecycle()
                TasksScreen(
                    state = state,
                    onSelectMode = tasksViewModel::selectMode,
                    onSelectFilter = tasksViewModel::selectFilter,
                    onOpenQuickAdd = { showQuickAddSheet = true },
                )
            }

            composable(TopLevelDestination.ACTIVITY.route) {
                val state by activityViewModel.uiState.collectAsStateWithLifecycle()
                ActivityScreen(
                    state = state,
                    onSearchQueryChange = activityViewModel::updateSearchQuery,
                    onSelectType = activityViewModel::selectType,
                    onSelectDatePreset = activityViewModel::selectDatePreset,
                    onSelectCustomDateRange = activityViewModel::setCustomDateRange,
                    onSelectAccountFilter = activityViewModel::selectAccountFilter,
                    onSelectCategoryFilter = activityViewModel::selectCategoryFilter,
                    onSetIncludeVoided = activityViewModel::setIncludeVoided,
                    onClearFilters = activityViewModel::clearFilters,
                    onSelectTransaction = activityViewModel::openTransactionDetail,
                    onDismissTransaction = activityViewModel::dismissTransactionDetail,
                    onEditTransaction = { txId ->
                        openTransactionEditor(EditorTransactionMode.EXPENSE, txId)
                    },
                    onVoidTransaction = activityViewModel::voidSelectedTransaction,
                    onOpenQuickAdd = { showQuickAddSheet = true },
                    onClearActionMessage = activityViewModel::clearActionMessage,
                )
            }

            composable(TopLevelDestination.INSIGHTS.route) {
                val state by insightsViewModel.uiState.collectAsStateWithLifecycle()
                InsightsScreen(
                    state = state,
                    onSelectMode = insightsViewModel::selectMode,
                    onSelectPeriod = insightsViewModel::selectPeriod,
                )
            }

            composable(TopLevelDestination.MORE.route) {
                MoreScreen(
                    themeMode = themeMode,
                    onSelectThemeMode = onSelectThemeMode,
                    onOpenSection = { section ->
                        when (section) {
                            MoreSection.ACCOUNTS -> navController.navigate(MoneyTaskRoutes.ACCOUNTS) {
                                launchSingleTop = true
                            }
                            MoreSection.CATEGORIES -> navController.navigate(MoneyTaskRoutes.CATEGORIES) {
                                launchSingleTop = true
                            }
                            else -> navController.navigate(MoneyTaskRoutes.moreDetail(section.id)) {
                                launchSingleTop = true
                            }
                        }
                    },
                )
            }

            composable(MoneyTaskRoutes.ACCOUNTS) {
                val state by accountsViewModel.uiState.collectAsStateWithLifecycle()
                AccountsScreen(
                    state = state,
                    onToggleShowArchived = accountsViewModel::toggleShowArchived,
                    onSaveAccount = accountsViewModel::saveAccount,
                    onOpenAccountDetail = { accountId ->
                        navController.navigate(MoneyTaskRoutes.accountDetail(accountId)) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable(
                route = MoneyTaskRoutes.ACCOUNT_DETAIL_PATTERN,
                arguments = listOf(navArgument("accountId") { type = NavType.StringType }),
            ) { entry ->
                val accountId = entry.arguments?.getString("accountId").orEmpty()
                val detailViewModel: AccountDetailViewModel = viewModel(
                    key = "account_$accountId",
                    factory = factory.accountDetailFactory(accountId),
                )
                val state by detailViewModel.uiState.collectAsStateWithLifecycle()
                AccountDetailScreen(
                    state = state,
                    onEditMetadata = detailViewModel::updateMetadata,
                    onToggleArchive = detailViewModel::toggleArchive,
                    onDeleteIfUnused = detailViewModel::deleteAccountIfUnused,
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable(MoneyTaskRoutes.CATEGORIES) {
                val state by categoriesViewModel.uiState.collectAsStateWithLifecycle()
                CategoriesScreen(
                    state = state,
                    onSelectType = categoriesViewModel::selectType,
                    onToggleShowArchived = categoriesViewModel::toggleShowArchived,
                    onSaveCategory = categoriesViewModel::saveCategory,
                    onSetArchived = categoriesViewModel::setArchived,
                    onDeleteIfUnused = categoriesViewModel::deleteIfUnused,
                    onNavigateBack = { navController.popBackStack() },
                )
            }

            composable(
                route = MoneyTaskRoutes.TRANSACTION_EDITOR_PATTERN,
                arguments = listOf(
                    navArgument("mode") {
                        type = NavType.StringType
                        defaultValue = EditorTransactionMode.EXPENSE.name
                    },
                    navArgument("txId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                val modeName = entry.arguments?.getString("mode").orEmpty()
                val txId = entry.arguments?.getString("txId")?.takeIf { it.isNotBlank() }
                val initialMode = EditorTransactionMode.entries.firstOrNull { it.name == modeName }
                    ?: EditorTransactionMode.EXPENSE
                val editorViewModel: TransactionEditorViewModel = viewModel(
                    key = "editor_${modeName}_${txId.orEmpty()}",
                    factory = factory.transactionEditorFactory(initialMode, txId),
                )
                val state by editorViewModel.uiState.collectAsStateWithLifecycle()
                TransactionEditorScreen(
                    state = state,
                    onSelectMode = editorViewModel::selectMode,
                    onDigit = editorViewModel::onDigit,
                    onDecimal = editorViewModel::onDecimal,
                    onBackspace = editorViewModel::onBackspace,
                    onClearAmount = editorViewModel::onClearAmount,
                    onSelectAccount = editorViewModel::selectAccount,
                    onSelectFromAccount = editorViewModel::selectFromAccount,
                    onSelectToAccount = editorViewModel::selectToAccount,
                    onSelectCategory = editorViewModel::selectCategory,
                    onSelectPaymentMethod = editorViewModel::selectPaymentMethod,
                    onUpdateUpiReference = editorViewModel::updateUpiReference,
                    onUpdateDescription = editorViewModel::updateDescription,
                    onSelectDate = editorViewModel::selectDate,
                    onSave = editorViewModel::save,
                    onCancel = { navController.popBackStack() },
                    onNavigateToAccounts = {
                        navController.navigate(MoneyTaskRoutes.ACCOUNTS) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(
                route = MoneyTaskRoutes.MORE_DETAIL_PATTERN,
                arguments = listOf(
                    navArgument("sectionId") { type = NavType.StringType },
                ),
            ) { entry ->
                val sectionId = entry.arguments?.getString("sectionId").orEmpty()
                val section = MoreSection.fromId(sectionId) ?: MoreSection.ABOUT
                MoreDetailPlaceholderScreen(
                    section = section,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
    }

    if (showQuickAddSheet) {
        QuickAddSheet(
            onDismiss = { showQuickAddSheet = false },
            onSelectTransactionMode = { mode -> openTransactionEditor(mode, null) },
        )
    }
}
