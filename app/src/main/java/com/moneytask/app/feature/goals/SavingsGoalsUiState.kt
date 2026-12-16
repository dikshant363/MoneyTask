package com.moneytask.app.feature.goals

import androidx.compose.runtime.Immutable
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.GoalAllocation
import com.moneytask.app.domain.model.SavingsGoal

@Immutable
data class SavingsGoalsUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val allGoals: List<SavingsGoal> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val netWorthPaise: Long = 0L,
    val showArchived: Boolean = false,
    val selectedGoalId: String? = null,
    val selectedGoalAllocations: List<GoalAllocation> = emptyList(),
    val actionMessage: String? = null,
) {
    val visibleGoals: List<SavingsGoal>
        get() = if (showArchived) allGoals else allGoals.filter { it.status != com.moneytask.app.domain.model.GoalStatus.ARCHIVED }

    val selectedGoal: SavingsGoal?
        get() = allGoals.firstOrNull { it.id == selectedGoalId }

    val totalActiveEarmarkedPaise: Long
        get() = allGoals
            .filter { it.status != com.moneytask.app.domain.model.GoalStatus.ARCHIVED }
            .sumOf { it.allocatedPaise }

    val unallocatedWealthPaise: Long
        get() = netWorthPaise - totalActiveEarmarkedPaise
}
