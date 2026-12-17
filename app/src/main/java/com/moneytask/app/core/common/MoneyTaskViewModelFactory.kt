package com.moneytask.app.core.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.moneytask.app.feature.accounts.AccountDetailViewModel
import com.moneytask.app.feature.accounts.AccountsViewModel
import com.moneytask.app.feature.activity.ActivityViewModel
import com.moneytask.app.feature.backup.BackupAndRestoreViewModel
import com.moneytask.app.feature.budgets.BudgetsViewModel
import com.moneytask.app.feature.calendar.FinancialCalendarViewModel
import com.moneytask.app.feature.categories.CategoriesViewModel
import com.moneytask.app.feature.goals.SavingsGoalsViewModel
import com.moneytask.app.feature.home.HomeViewModel
import com.moneytask.app.feature.insights.InsightsViewModel
import com.moneytask.app.feature.more.MorePreferencesViewModel
import com.moneytask.app.feature.security.SecuritySettingsViewModel
import com.moneytask.app.feature.tasks.TaskEditorViewModel
import com.moneytask.app.feature.tasks.TasksViewModel
import com.moneytask.app.feature.transactions.EditorTransactionMode
import com.moneytask.app.feature.transactions.TransactionEditorViewModel

class MoneyTaskViewModelFactory(
    private val container: AppContainer,
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(
            accountRepository = container.accountRepository,
            categoryRepository = container.categoryRepository,
            ledgerRepository = container.ledgerRepository,
            taskRepository = container.taskRepository,
            clock = container.clock,
            budgetRepository = container.budgetRepository,
            goalRepository = container.goalRepository,
        ) as T

        modelClass.isAssignableFrom(InsightsViewModel::class.java) -> InsightsViewModel(
            ledgerRepository = container.ledgerRepository,
            categoryRepository = container.categoryRepository,
            budgetRepository = container.budgetRepository,
            goalRepository = container.goalRepository,
            accountRepository = container.accountRepository,
            clock = container.clock,
        ) as T

        modelClass.isAssignableFrom(BudgetsViewModel::class.java) -> BudgetsViewModel(
            budgetRepository = container.budgetRepository,
            categoryRepository = container.categoryRepository,
            clock = container.clock,
        ) as T

        modelClass.isAssignableFrom(SavingsGoalsViewModel::class.java) -> SavingsGoalsViewModel(
            goalRepository = container.goalRepository,
            accountRepository = container.accountRepository,
            clock = container.clock,
        ) as T

        modelClass.isAssignableFrom(FinancialCalendarViewModel::class.java) -> FinancialCalendarViewModel(
            ledgerRepository = container.ledgerRepository,
            taskRepository = container.taskRepository,
            categoryRepository = container.categoryRepository,
            accountRepository = container.accountRepository,
            clock = container.clock,
        ) as T

        modelClass.isAssignableFrom(TasksViewModel::class.java) -> TasksViewModel(
            taskRepository = container.taskRepository,
            accountRepository = container.accountRepository,
            categoryRepository = container.categoryRepository,
            reminderPreferencesRepository = container.reminderPreferencesRepository,
            reminderScheduler = container.reminderScheduler,
            clock = container.clock,
        ) as T

        modelClass.isAssignableFrom(ActivityViewModel::class.java) -> ActivityViewModel(
            ledgerRepository = container.ledgerRepository,
            accountRepository = container.accountRepository,
            categoryRepository = container.categoryRepository,
            clock = container.clock,
        ) as T

        modelClass.isAssignableFrom(AccountsViewModel::class.java) -> AccountsViewModel(
            accountRepository = container.accountRepository,
        ) as T

        modelClass.isAssignableFrom(CategoriesViewModel::class.java) -> CategoriesViewModel(
            categoryRepository = container.categoryRepository,
        ) as T

        modelClass.isAssignableFrom(MorePreferencesViewModel::class.java) -> MorePreferencesViewModel(
            reminderPreferencesRepository = container.reminderPreferencesRepository,
            reminderScheduler = container.reminderScheduler,
        ) as T

        modelClass.isAssignableFrom(BackupAndRestoreViewModel::class.java) -> BackupAndRestoreViewModel(
            portabilityRepository = container.portabilityRepository,
            accountRepository = container.accountRepository,
            categoryRepository = container.categoryRepository,
            ledgerRepository = container.ledgerRepository,
            importBatchRepository = container.importBatchRepository,
            clock = container.clock,
        ) as T

        modelClass.isAssignableFrom(SecuritySettingsViewModel::class.java) -> SecuritySettingsViewModel(
            appLockManager = container.appLockManager,
            biometricAuthenticator = container.biometricAuthenticator,
            appContext = container.applicationContext,
        ) as T

        else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }

    fun accountDetailFactory(accountId: String): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(AccountDetailViewModel::class.java)) {
                    return AccountDetailViewModel(
                        accountId = accountId,
                        accountRepository = container.accountRepository,
                        ledgerRepository = container.ledgerRepository,
                    ) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }

    fun transactionEditorFactory(
        initialMode: EditorTransactionMode,
        editingTransactionId: String?,
    ): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(TransactionEditorViewModel::class.java)) {
                    return TransactionEditorViewModel(
                        accountRepository = container.accountRepository,
                        categoryRepository = container.categoryRepository,
                        ledgerRepository = container.ledgerRepository,
                        clock = container.clock,
                        initialMode = initialMode,
                        editingTransactionId = editingTransactionId,
                    ) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }

    fun taskEditorFactory(editingTaskId: String?): ViewModelProvider.Factory =
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(TaskEditorViewModel::class.java)) {
                    return TaskEditorViewModel(
                        taskRepository = container.taskRepository,
                        categoryRepository = container.categoryRepository,
                        reminderScheduler = container.reminderScheduler,
                        clock = container.clock,
                        editingTaskId = editingTaskId,
                    ) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
}
