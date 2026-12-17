package com.moneytask.app.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.moneytask.app.feature.backup.BackupAndRestoreScreen
import com.moneytask.app.feature.backup.BackupAndRestoreViewModel
import com.moneytask.app.feature.budgets.BudgetsScreen
import com.moneytask.app.feature.budgets.BudgetsViewModel
import com.moneytask.app.feature.calendar.FinancialCalendarScreen
import com.moneytask.app.feature.calendar.FinancialCalendarViewModel
import com.moneytask.app.feature.categories.CategoriesScreen
import com.moneytask.app.feature.categories.CategoriesViewModel
import com.moneytask.app.feature.goals.SavingsGoalsScreen
import com.moneytask.app.feature.goals.SavingsGoalsViewModel
import com.moneytask.app.feature.home.HomeScreen
import com.moneytask.app.feature.home.HomeViewModel
import com.moneytask.app.feature.insights.InsightsScreen
import com.moneytask.app.feature.insights.InsightsViewModel
import com.moneytask.app.feature.more.AboutScreen
import com.moneytask.app.feature.more.MoreDetailPlaceholderScreen
import com.moneytask.app.feature.more.MorePreferencesViewModel
import com.moneytask.app.feature.more.MoreScreen
import com.moneytask.app.feature.more.MoreSection
import com.moneytask.app.feature.security.SecuritySettingsScreen
import com.moneytask.app.feature.security.SecuritySettingsViewModel
import com.moneytask.app.feature.tasks.TaskEditorScreen
import com.moneytask.app.feature.tasks.TaskEditorViewModel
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
    modifier: Modifier = Modifier,
    startDestinationRoute: String = TopLevelDestination.HOME.route,
    homeViewModel: HomeViewModel? = null,
    insightsViewModel: InsightsViewModel? = null,
    navController: NavHostController = rememberNavController(),
) {
    val factory = remember(container) { MoneyTaskViewModelFactory(container) }
    val resolvedHomeViewModel = homeViewModel ?: viewModel(factory = factory)
    val resolvedInsightsViewModel = insightsViewModel ?: viewModel(factory = factory)
    val tasksViewModel: TasksViewModel = viewModel(factory = factory)
    val activityViewModel: ActivityViewModel = viewModel(factory = factory)
    val accountsViewModel: AccountsViewModel = viewModel(factory = factory)
    val categoriesViewModel: CategoriesViewModel = viewModel(factory = factory)
    val budgetsViewModel: BudgetsViewModel = viewModel(factory = factory)
    val goalsViewModel: SavingsGoalsViewModel = viewModel(factory = factory)
    val calendarViewModel: FinancialCalendarViewModel = viewModel(factory = factory)
    val morePrefsViewModel: MorePreferencesViewModel = viewModel(factory = factory)
    val backupAndRestoreViewModel: BackupAndRestoreViewModel = viewModel(factory = factory)
    val securitySettingsViewModel: SecuritySettingsViewModel = viewModel(factory = factory)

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

    val openTaskEditor: (String?) -> Unit = { taskId ->
        navController.navigate(MoneyTaskRoutes.taskEditor(taskId)) {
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
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = startDestinationRoute,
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
                    onOpenQuickAdd = { showQuickAddSheet = true },
                    onOpenTransactionEditor = { mode -> openTransactionEditor(mode, null) },
                    onNavigateToTasks = { navigateTopLevel(TopLevelDestination.TASKS) },
                    onNavigateToActivity = { navigateTopLevel(TopLevelDestination.ACTIVITY) },
                    onNavigateToAccounts = {
                        navController.navigate(MoneyTaskRoutes.ACCOUNTS) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToBudgets = {
                        navController.navigate(MoneyTaskRoutes.BUDGETS) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToGoals = {
                        navController.navigate(MoneyTaskRoutes.SAVINGS_GOALS) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(TopLevelDestination.TASKS.route) {
                val state by tasksViewModel.uiState.collectAsStateWithLifecycle()
                TasksScreen(
                    state = state,
                    onSelectFilter = tasksViewModel::selectFilter,
                    onSearchQueryChange = tasksViewModel::updateSearchQuery,
                    onToggleCompleted = tasksViewModel::toggleTaskCompletion,
                    onOpenTaskDetail = tasksViewModel::openTaskDetail,
                    onDismissTaskDetail = tasksViewModel::dismissTaskDetail,
                    onOpenPaymentSheet = tasksViewModel::openPaymentSheet,
                    onCreateTask = { openTaskEditor(null) },
                    onEditTask = { taskId -> openTaskEditor(taskId) },
                    onCancelTask = tasksViewModel::cancelTask,
                    onReopenTask = tasksViewModel::reopenTask,
                    onSetTaskArchived = tasksViewModel::setTaskArchived,
                    onVoidLinkedPayment = tasksViewModel::voidLinkedPayment,
                    onSetRecurringRuleEnabled = tasksViewModel::setRecurringRuleEnabled,
                    onDeleteRecurringRule = tasksViewModel::deleteRecurringRule,
                    onMaterializeRecurringNow = tasksViewModel::materializeRecurringTasksNow,
                    onOpenQuickAdd = { showQuickAddSheet = true },
                    onClearActionMessage = tasksViewModel::clearActionMessage,
                    onDismissPaymentSheet = tasksViewModel::dismissPaymentSheet,
                    onPaymentDigit = tasksViewModel::onPaymentDigit,
                    onPaymentDecimal = tasksViewModel::onPaymentDecimal,
                    onPaymentBackspace = tasksViewModel::onPaymentBackspace,
                    onPaymentClearAmount = tasksViewModel::onPaymentClearAmount,
                    onPaymentQuickFraction = tasksViewModel::setQuickPaymentFraction,
                    onPaymentSelectAccount = { tasksViewModel.updatePaymentDraft(accountId = it) },
                    onPaymentSelectToAccount = { tasksViewModel.updatePaymentDraft(toAccountId = it) },
                    onPaymentSelectCategory = { tasksViewModel.updatePaymentDraft(categoryId = it) },
                    onPaymentSelectMethod = { tasksViewModel.updatePaymentDraft(paymentMethod = it) },
                    onPaymentUpdateUpiRef = { tasksViewModel.updatePaymentDraft(upiReference = it) },
                    onPaymentUpdateDescription = { tasksViewModel.updatePaymentDraft(description = it) },
                    onPaymentSelectDate = { tasksViewModel.updatePaymentDraft(transactionDate = it) },
                    onSubmitTaskPayment = tasksViewModel::submitTaskPayment,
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
                val state by resolvedInsightsViewModel.uiState.collectAsStateWithLifecycle()
                InsightsScreen(
                    state = state,
                    onSelectPeriod = resolvedInsightsViewModel::selectPeriod,
                    onOpenQuickAdd = { showQuickAddSheet = true },
                    onNavigateToBudgets = {
                        navController.navigate(MoneyTaskRoutes.BUDGETS) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToGoals = {
                        navController.navigate(MoneyTaskRoutes.SAVINGS_GOALS) {
                            launchSingleTop = true
                        }
                    },
                )
            }

            composable(TopLevelDestination.MORE.route) {
                val prefs by morePrefsViewModel.reminderPreferences.collectAsStateWithLifecycle()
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
                            MoreSection.BUDGETS -> navController.navigate(MoneyTaskRoutes.BUDGETS) {
                                launchSingleTop = true
                            }
                            MoreSection.SAVINGS_GOALS -> navController.navigate(MoneyTaskRoutes.SAVINGS_GOALS) {
                                launchSingleTop = true
                            }
                            MoreSection.FINANCIAL_CALENDAR -> navController.navigate(MoneyTaskRoutes.CALENDAR) {
                                launchSingleTop = true
                            }
                            MoreSection.BACKUP_AND_RESTORE -> navController.navigate(MoneyTaskRoutes.BACKUP_AND_RESTORE) {
                                launchSingleTop = true
                            }
                            MoreSection.SECURITY_AND_APP_LOCK -> navController.navigate(MoneyTaskRoutes.SECURITY) {
                                launchSingleTop = true
                            }
                            else -> navController.navigate(MoneyTaskRoutes.moreDetail(section.id)) {
                                launchSingleTop = true
                            }
                        }
                    },
                    reminderPreferences = prefs,
                    onSetRemindersEnabled = morePrefsViewModel::setRemindersEnabled,
                    onSetOverdueRemindersEnabled = morePrefsViewModel::setOverdueRemindersEnabled,
                    onSetHideAmountsInNotifications = morePrefsViewModel::setHideAmountsInNotifications,
                    onOpenQuickAdd = { showQuickAddSheet = true },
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

            composable(MoneyTaskRoutes.BUDGETS) {
                val state by budgetsViewModel.uiState.collectAsStateWithLifecycle()
                BudgetsScreen(
                    state = state,
                    onNavigateBack = { navController.popBackStack() },
                    onSaveBudget = budgetsViewModel::saveBudget,
                    onDeleteBudget = budgetsViewModel::deleteBudget,
                    onClearActionMessage = budgetsViewModel::clearActionMessage,
                )
            }

            composable(MoneyTaskRoutes.SAVINGS_GOALS) {
                val state by goalsViewModel.uiState.collectAsStateWithLifecycle()
                SavingsGoalsScreen(
                    state = state,
                    onNavigateBack = { navController.popBackStack() },
                    onToggleShowArchived = goalsViewModel::toggleShowArchived,
                    onSelectGoalForDetail = goalsViewModel::selectGoalForDetail,
                    onSaveGoal = goalsViewModel::saveGoal,
                    onAllocateManual = goalsViewModel::allocateManual,
                    onTransferAndAllocate = goalsViewModel::transferAndAllocate,
                    onSetGoalStatus = goalsViewModel::setGoalStatus,
                    onDeleteGoal = goalsViewModel::deleteGoal,
                    onClearActionMessage = goalsViewModel::clearActionMessage,
                )
            }

            composable(MoneyTaskRoutes.CALENDAR) {
                val state by calendarViewModel.uiState.collectAsStateWithLifecycle()
                FinancialCalendarScreen(
                    state = state,
                    onNavigateBack = { navController.popBackStack() },
                    onPreviousMonth = calendarViewModel::previousMonth,
                    onNextMonth = calendarViewModel::nextMonth,
                    onJumpToToday = calendarViewModel::jumpToToday,
                    onSelectDate = calendarViewModel::selectDate,
                )
            }

            composable(MoneyTaskRoutes.BACKUP_AND_RESTORE) {
                val state by backupAndRestoreViewModel.uiState.collectAsStateWithLifecycle()
                BackupAndRestoreScreen(
                    state = state,
                    onNavigateBack = { navController.popBackStack() },
                    onSelectTab = backupAndRestoreViewModel::selectTab,
                    onClearStatusMessage = backupAndRestoreViewModel::clearStatusMessage,
                    suggestedCsvExportFileName = backupAndRestoreViewModel::suggestedCsvExportFileName,
                    suggestedBackupFileName = backupAndRestoreViewModel::suggestedBackupFileName,
                    onExportCsv = backupAndRestoreViewModel::exportCsv,
                    onLoadCsvDocument = backupAndRestoreViewModel::loadCsvDocument,
                    onUpdateCsvFieldMapping = backupAndRestoreViewModel::updateCsvFieldMapping,
                    onUpdateAmountConvention = backupAndRestoreViewModel::updateAmountConvention,
                    onUpdateDefaultImportAccount = backupAndRestoreViewModel::updateDefaultImportAccount,
                    onUpdateDefaultExpenseCategory = backupAndRestoreViewModel::updateDefaultExpenseCategory,
                    onUpdateDefaultIncomeCategory = backupAndRestoreViewModel::updateDefaultIncomeCategory,
                    onPreviewCsvImport = backupAndRestoreViewModel::previewCsvImport,
                    onSetDuplicateResolution = backupAndRestoreViewModel::setDuplicateResolution,
                    onSetAllPotentialDuplicateResolutions = backupAndRestoreViewModel::setAllPotentialDuplicateResolutions,
                    onConfirmCsvImport = backupAndRestoreViewModel::confirmCsvImport,
                    onCreateEncryptedBackup = backupAndRestoreViewModel::createEncryptedBackup,
                    onLoadEncryptedBackup = backupAndRestoreViewModel::loadEncryptedBackupForInspection,
                    onDecryptAndValidateRestore = backupAndRestoreViewModel::decryptAndValidateRestoreBackup,
                    onConfirmAndApplyRestore = backupAndRestoreViewModel::confirmAndApplyBackupRestore,
                    onCancelPendingRestore = backupAndRestoreViewModel::cancelPendingRestore,
                )
            }

            composable(MoneyTaskRoutes.SECURITY) {
                val state by securitySettingsViewModel.uiState.collectAsStateWithLifecycle()
                SecuritySettingsScreen(
                    state = state,
                    onNavigateBack = { navController.popBackStack() },
                    onEnableWithPin = securitySettingsViewModel::enableAppLockWithPin,
                    onChangePin = securitySettingsViewModel::changePin,
                    onDisableWithPin = securitySettingsViewModel::disableAppLock,
                    onSetBiometricEnabled = securitySettingsViewModel::setBiometricEnabled,
                    onSelectTimeout = securitySettingsViewModel::setTimeout,
                    onSetFlagSecureEnabled = securitySettingsViewModel::setFlagSecureEnabled,
                    onLockNow = securitySettingsViewModel::lockNow,
                    onClearStatusMessage = securitySettingsViewModel::clearStatusMessage,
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
                route = MoneyTaskRoutes.TASK_EDITOR_PATTERN,
                arguments = listOf(
                    navArgument("taskId") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                val taskId = entry.arguments?.getString("taskId")?.takeIf { it.isNotBlank() }
                val editorViewModel: TaskEditorViewModel = viewModel(
                    key = "task_editor_${taskId.orEmpty()}",
                    factory = factory.taskEditorFactory(taskId),
                )
                val state by editorViewModel.uiState.collectAsStateWithLifecycle()
                TaskEditorScreen(
                    state = state,
                    onUpdateTitle = editorViewModel::updateTitle,
                    onUpdateDescription = editorViewModel::updateDescription,
                    onSelectTaskType = editorViewModel::selectTaskType,
                    onUpdateAmountInput = editorViewModel::updateAmountInput,
                    onSelectDueDate = editorViewModel::selectDueDate,
                    onSelectPriority = editorViewModel::selectPriority,
                    onSelectCategory = editorViewModel::selectCategory,
                    onSelectReminderOffset = editorViewModel::selectReminderOffset,
                    onSetRecurring = editorViewModel::setRecurring,
                    onSelectFrequency = editorViewModel::selectRecurrenceFrequency,
                    onUpdateInterval = editorViewModel::updateRecurrenceInterval,
                    onSelectEndDate = editorViewModel::selectRecurrenceEndDate,
                    onSave = editorViewModel::save,
                    onCancel = { navController.popBackStack() },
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
                if (section == MoreSection.ABOUT) {
                    AboutScreen(
                        onNavigateBack = { navController.popBackStack() },
                    )
                } else {
                    MoreDetailPlaceholderScreen(
                        section = section,
                        onNavigateBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }

    if (showQuickAddSheet) {
        QuickAddSheet(
            onDismiss = { showQuickAddSheet = false },
            onSelectTransactionMode = { mode -> openTransactionEditor(mode, null) },
            onSelectNewTask = { openTaskEditor(null) },
        )
    }
}
