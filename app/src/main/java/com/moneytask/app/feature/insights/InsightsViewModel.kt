package com.moneytask.app.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.domain.model.Budget
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.InsightsCalculator
import com.moneytask.app.domain.model.InsightsPeriod
import com.moneytask.app.domain.model.LedgerTransaction
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.BudgetRepository
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.GoalRepository
import com.moneytask.app.domain.repository.LedgerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class InsightsViewModel(
    private val ledgerRepository: LedgerRepository,
    private val categoryRepository: CategoryRepository,
    private val budgetRepository: BudgetRepository,
    private val goalRepository: GoalRepository,
    private val accountRepository: AccountRepository,
    private val clock: ClockProvider,
) : ViewModel() {

    private val selectedPeriodFlow = MutableStateFlow(InsightsPeriod.THIS_MONTH)
    private val _uiState = MutableStateFlow(InsightsUiState())
    val uiState: StateFlow<InsightsUiState> = _uiState.asStateFlow()

    init {
        observeInsights()
    }

    private fun observeInsights() {
        val today = clock.today()
        viewModelScope.launch {
            combine(
                selectedPeriodFlow,
                ledgerRepository.observeTransactions(includeVoided = false),
                categoryRepository.observeCategoriesWithUsage(type = null, includeArchived = true)
                    .map { list -> list.map { it.category } },
                budgetRepository.observeBudgets(),
                goalRepository.observeGoals(),
                accountRepository.observeNetWorthPaise(),
            ) { values ->
                val period = values[0] as InsightsPeriod
                @Suppress("UNCHECKED_CAST")
                val transactions = values[1] as List<LedgerTransaction>
                @Suppress("UNCHECKED_CAST")
                val categories = values[2] as List<Category>
                @Suppress("UNCHECKED_CAST")
                val budgets = values[3] as List<Budget>
                @Suppress("UNCHECKED_CAST")
                val goals = values[4] as List<SavingsGoal>
                val netWorth = values[5] as Long

                val summary = InsightsCalculator.calculate(
                    period = period,
                    today = today,
                    transactions = transactions,
                    categories = categories,
                    budgets = budgets,
                    goals = goals,
                    netWorthPaise = netWorth,
                )
                InsightsUiState(
                    isLoading = false,
                    errorMessage = null,
                    selectedPeriod = period,
                    summary = summary,
                    budgetCategoryNames = categories.associate {
                        it.id to if (it.isArchived) "${it.name} (Archived)" else it.name
                    },
                )
            }
                .catch { t ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = t.message ?: "Unable to compute financial insights")
                    }
                }
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    fun selectPeriod(period: InsightsPeriod) {
        selectedPeriodFlow.value = period
    }
}
