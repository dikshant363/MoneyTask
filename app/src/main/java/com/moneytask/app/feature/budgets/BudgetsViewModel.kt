package com.moneytask.app.feature.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.formatting.PaiseParser
import com.moneytask.app.domain.model.Budget
import com.moneytask.app.domain.model.BudgetPeriod
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.RolloverPolicy
import com.moneytask.app.domain.repository.BudgetRepository
import com.moneytask.app.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

class BudgetsViewModel(
    private val budgetRepository: BudgetRepository,
    private val categoryRepository: CategoryRepository,
    private val clock: ClockProvider,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BudgetsUiState(referenceDate = clock.today()))
    val uiState: StateFlow<BudgetsUiState> = _uiState.asStateFlow()

    init {
        observeBudgets()
    }

    private fun observeBudgets() {
        val today = clock.today()
        viewModelScope.launch {
            combine(
                budgetRepository.observeBudgetEvaluations(today),
                categoryRepository.observeCategoriesWithUsage(CategoryType.EXPENSE, includeArchived = true)
                    .map { list -> list.map { it.category } },
            ) { evals, allCategories ->
                val catNames = allCategories.associate {
                    it.id to if (it.isArchived) "${it.name} (Archived)" else it.name
                }
                val activeCategories = allCategories.filter { !it.isArchived }
                val items = evals.map { eval ->
                    BudgetCardUiItem(
                        evaluation = eval,
                        categoryName = catNames[eval.budget.categoryId] ?: "Expense Category",
                    )
                }
                val totalLimit = evals.fold(0L) { acc, e -> Math.addExact(acc, e.effectiveLimitPaise) }
                val totalSpent = evals.fold(0L) { acc, e -> Math.addExact(acc, e.spentPaise) }
                val overspent = evals.count { it.overspentPaise > 0L }
                Triple(items, activeCategories, Triple(totalLimit, totalSpent, overspent))
            }
                .catch { t ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = t.message ?: "Unable to load budgets",
                        )
                    }
                }
                .collect { (items, categories, totals) ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = null,
                            referenceDate = today,
                            items = items,
                            expenseCategories = categories,
                            totalEffectiveLimitPaise = totals.first,
                            totalSpentPaise = totals.second,
                            overspentCount = totals.third,
                        )
                    }
                }
        }
    }

    fun saveBudget(
        existingId: String?,
        categoryId: String,
        limitInput: String,
        period: BudgetPeriod,
        startDate: LocalDate,
        rolloverPolicy: RolloverPolicy,
        onValidationError: (String) -> Unit,
        onSaved: () -> Unit,
    ) {
        val limitPaise = when (val parsed = PaiseParser.parse(limitInput)) {
            is PaiseParser.ParseResult.Invalid -> {
                onValidationError(parsed.reason)
                return
            }
            is PaiseParser.ParseResult.Valid -> parsed.paise
        }

        viewModelScope.launch {
            val budget = Budget(
                id = existingId ?: UUID.randomUUID().toString(),
                categoryId = categoryId,
                limitPaise = limitPaise,
                period = period,
                startDate = startDate,
                rolloverPolicy = rolloverPolicy,
            )
            when (val res = budgetRepository.upsertBudget(budget)) {
                is AppResult.Error -> onValidationError(res.message)
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(actionMessage = if (existingId == null) "Budget created" else "Budget updated")
                    }
                    onSaved()
                }
            }
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            when (val res = budgetRepository.deleteBudget(budgetId)) {
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
                is AppResult.Success -> _uiState.update { it.copy(actionMessage = "Budget deleted; ledger transactions unchanged") }
            }
        }
    }

    fun clearActionMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }
}
