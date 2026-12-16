package com.moneytask.app.feature.budgets

import androidx.compose.runtime.Immutable
import com.moneytask.app.domain.model.BudgetEvaluation
import com.moneytask.app.domain.model.Category
import java.time.LocalDate

@Immutable
data class BudgetCardUiItem(
    val evaluation: BudgetEvaluation,
    val categoryName: String,
)

@Immutable
data class BudgetsUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val referenceDate: LocalDate = LocalDate.now(),
    val items: List<BudgetCardUiItem> = emptyList(),
    val expenseCategories: List<Category> = emptyList(),
    val totalEffectiveLimitPaise: Long = 0L,
    val totalSpentPaise: Long = 0L,
    val overspentCount: Int = 0,
    val actionMessage: String? = null,
) {
    val totalRemainingPaise: Long get() = totalEffectiveLimitPaise - totalSpentPaise
}
