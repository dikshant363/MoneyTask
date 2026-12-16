package com.moneytask.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.BudgetEvaluation
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.GoalStatus
import com.moneytask.app.domain.model.LedgerTransaction
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.PaymentStatus
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.domain.model.TaskWorkflowStatus
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.BudgetRepository
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.GoalRepository
import com.moneytask.app.domain.repository.LedgerRepository
import com.moneytask.app.domain.repository.TaskRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class HomeViewModel(
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val ledgerRepository: LedgerRepository,
    private val taskRepository: TaskRepository,
    private val clock: ClockProvider,
    private val budgetRepository: BudgetRepository? = null,
    private val goalRepository: GoalRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        observeDashboard()
    }

    fun setStorageStatus(status: String) {
        _uiState.update { it.copy(encryptedStorageSummary = status) }
    }

    fun toggleBalanceVisibility() {
        _uiState.update { it.copy(isBalanceHidden = !it.isBalanceHidden) }
    }

    fun refresh() {
        observeDashboard()
    }

    private fun observeDashboard() {
        val today = clock.today()
        val currentMonth = YearMonth.from(today)
        val monthStart = currentMonth.atDay(1)
        val monthEnd = currentMonth.atEndOfMonth()
        val periodLabel = "${currentMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy"))} · Excludes transfers & opening balances"
        val upcomingHorizon = today.plusDays(7)

        viewModelScope.launch {
            val budgetsFlow = budgetRepository?.observeBudgetEvaluations(today) ?: flowOf(emptyList())
            val goalsFlow = goalRepository?.observeGoals() ?: flowOf(emptyList())

            combine(
                accountRepository.observeActiveAccounts(),
                accountRepository.observeNetWorthPaise(),
                ledgerRepository.observePeriodIncomeExpense(monthStart, monthEnd),
                ledgerRepository.observeTransactions(includeVoided = false),
                categoryRepository.observeCategoriesWithUsage(null, includeArchived = true)
                    .map { list -> list.map { it.category } },
                taskRepository.observeTasks(includeArchived = false),
                budgetsFlow,
                goalsFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val accounts = values[0] as List<Account>
                val netWorth = values[1] as Long
                @Suppress("UNCHECKED_CAST")
                val incomeExpense = values[2] as Pair<Long, Long>
                @Suppress("UNCHECKED_CAST")
                val transactions = values[3] as List<LedgerTransaction>
                @Suppress("UNCHECKED_CAST")
                val categories = values[4] as List<Category>
                @Suppress("UNCHECKED_CAST")
                val tasks = values[5] as List<MoneyTask>
                @Suppress("UNCHECKED_CAST")
                val budgetEvals = values[6] as List<BudgetEvaluation>
                @Suppress("UNCHECKED_CAST")
                val allGoals = values[7] as List<SavingsGoal>
                val activeGoals = allGoals.filter { it.status != GoalStatus.ARCHIVED }
                val earmarkedTotal = activeGoals.sumOf { it.allocatedPaise }

                val pendingActive = tasks.filter { !it.isArchived && it.workflowStatus == TaskWorkflowStatus.PENDING }
                val overdue = pendingActive.filter { it.dueDate.isBefore(today) }
                val upcoming = pendingActive.filter { !it.dueDate.isBefore(today) && !it.dueDate.isAfter(upcomingHorizon) }
                val unpaidTotal = pendingActive
                    .filter { it.paymentStatus == PaymentStatus.UNPAID || it.paymentStatus == PaymentStatus.PARTIALLY_PAID }
                    .sumOf { it.remainingAmountPaise }
                val partiallyPaidCount = pendingActive.count { it.paymentStatus == PaymentStatus.PARTIALLY_PAID }
                val recentlyCompleted = tasks
                    .filter { !it.isArchived && it.workflowStatus == TaskWorkflowStatus.COMPLETED }
                    .sortedByDescending { it.completedAtMillis ?: it.updatedAtMillis }
                    .take(3)

                DashboardSnapshot(
                    accounts = accounts,
                    netWorthPaise = netWorth,
                    incomePaise = incomeExpense.first,
                    expensePaise = incomeExpense.second,
                    recentTransactions = transactions.take(5),
                    overdueTasks = overdue,
                    upcomingTasks = upcoming,
                    unpaidObligationsTotalPaise = unpaidTotal,
                    partiallyPaidCount = partiallyPaidCount,
                    recentlyCompletedTasks = recentlyCompleted,
                    budgetEvaluations = budgetEvals,
                    activeGoals = activeGoals,
                    totalEarmarkedGoalsPaise = earmarkedTotal,
                    accountNames = accounts.associate { it.id to it.name },
                    categoryNames = categories.associate {
                        it.id to if (it.isArchived) "${it.name} (Archived)" else it.name
                    },
                )
            }
                .catch { t ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = t.message ?: "Unable to load financial dashboard",
                        )
                    }
                }
                .collect { snap ->
                    _uiState.update { current ->
                        current.copy(
                            isLoading = false,
                            reportingPeriodLabel = periodLabel,
                            totalBalancePaise = snap.netWorthPaise,
                            monthlyIncomePaise = snap.incomePaise,
                            monthlyExpensePaise = snap.expensePaise,
                            accounts = snap.accounts,
                            recentActivity = snap.recentTransactions,
                            overdueTasks = snap.overdueTasks,
                            upcomingTasks = snap.upcomingTasks,
                            unpaidObligationsTotalPaise = snap.unpaidObligationsTotalPaise,
                            partiallyPaidCount = snap.partiallyPaidCount,
                            recentlyCompletedTasks = snap.recentlyCompletedTasks,
                            budgetEvaluations = snap.budgetEvaluations,
                            activeGoals = snap.activeGoals,
                            totalEarmarkedGoalsPaise = snap.totalEarmarkedGoalsPaise,
                            accountNamesById = snap.accountNames,
                            categoryNamesById = snap.categoryNames,
                            errorMessage = null,
                        )
                    }
                }
        }
    }

    private data class DashboardSnapshot(
        val accounts: List<Account>,
        val netWorthPaise: Long,
        val incomePaise: Long,
        val expensePaise: Long,
        val recentTransactions: List<LedgerTransaction>,
        val overdueTasks: List<MoneyTask>,
        val upcomingTasks: List<MoneyTask>,
        val unpaidObligationsTotalPaise: Long,
        val partiallyPaidCount: Int,
        val recentlyCompletedTasks: List<MoneyTask>,
        val budgetEvaluations: List<BudgetEvaluation>,
        val activeGoals: List<SavingsGoal>,
        val totalEarmarkedGoalsPaise: Long,
        val accountNames: Map<String, String>,
        val categoryNames: Map<String, String>,
    )
}
