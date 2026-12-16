package com.moneytask.app.feature.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.formatting.PaiseParser
import com.moneytask.app.domain.model.GoalStatus
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.GoalRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class SavingsGoalsViewModel(
    private val goalRepository: GoalRepository,
    private val accountRepository: AccountRepository,
    private val clock: ClockProvider,
) : ViewModel() {

    private val selectedGoalIdFlow = MutableStateFlow<String?>(null)
    private val _uiState = MutableStateFlow(SavingsGoalsUiState())
    val uiState: StateFlow<SavingsGoalsUiState> = _uiState.asStateFlow()

    init {
        observeGoals()
    }

    private fun observeGoals() {
        viewModelScope.launch {
            val selectedAllocationsFlow = selectedGoalIdFlow.flatMapLatest { goalId ->
                if (goalId == null) flowOf(emptyList()) else goalRepository.observeAllocations(goalId)
            }
            combine(
                goalRepository.observeGoals(),
                accountRepository.observeActiveAccounts(),
                accountRepository.observeNetWorthPaise(),
                selectedGoalIdFlow,
                selectedAllocationsFlow,
            ) { goals, accounts, netWorth, selectedId, allocations ->
                Quintuple(goals, accounts, netWorth, selectedId, allocations)
            }
                .catch { t ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = t.message ?: "Unable to load savings goals")
                    }
                }
                .collect { (goals, accounts, netWorth, selectedId, allocations) ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = null,
                            allGoals = goals,
                            accounts = accounts,
                            netWorthPaise = netWorth,
                            selectedGoalId = selectedId,
                            selectedGoalAllocations = allocations,
                        )
                    }
                }
        }
    }

    fun toggleShowArchived() {
        _uiState.update { it.copy(showArchived = !it.showArchived) }
    }

    fun selectGoalForDetail(goalId: String?) {
        selectedGoalIdFlow.value = goalId
    }

    fun saveGoal(
        existing: SavingsGoal?,
        title: String,
        targetInput: String,
        deadline: LocalDate?,
        onValidationError: (String) -> Unit,
        onSaved: () -> Unit,
    ) {
        if (title.trim().isEmpty()) {
            onValidationError("Goal title is required")
            return
        }
        val targetPaise = when (val parsed = PaiseParser.parse(targetInput)) {
            is PaiseParser.ParseResult.Invalid -> {
                onValidationError(parsed.reason)
                return
            }
            is PaiseParser.ParseResult.Valid -> parsed.paise
        }

        viewModelScope.launch {
            val res = if (existing == null) {
                goalRepository.createGoal(
                    SavingsGoal(
                        id = UUID.randomUUID().toString(),
                        title = title.trim(),
                        targetPaise = targetPaise,
                        deadline = deadline,
                        status = GoalStatus.ACTIVE,
                    ),
                )
            } else {
                goalRepository.updateGoal(
                    existing.copy(
                        title = title.trim(),
                        targetPaise = targetPaise,
                        deadline = deadline,
                    ),
                )
            }
            when (res) {
                is AppResult.Error -> onValidationError(res.message)
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(actionMessage = if (existing == null) "Savings goal created" else "Savings goal updated")
                    }
                    onSaved()
                }
            }
        }
    }

    fun allocateManual(
        goalId: String,
        amountInput: String,
        isRelease: Boolean,
        onValidationError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) {
        val paise = when (val parsed = PaiseParser.parse(amountInput)) {
            is PaiseParser.ParseResult.Invalid -> {
                onValidationError(parsed.reason)
                return
            }
            is PaiseParser.ParseResult.Valid -> parsed.paise
        }
        val signedDelta = if (isRelease) -paise else paise

        viewModelScope.launch {
            when (val res = goalRepository.recordAllocation(goalId, signedDelta)) {
                is AppResult.Error -> onValidationError(res.message)
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            actionMessage = if (isRelease) {
                                "Released allocation back to unallocated wealth"
                            } else {
                                "Wealth earmarked to goal (net worth unchanged)"
                            },
                        )
                    }
                    onSuccess()
                }
            }
        }
    }

    fun transferAndAllocate(
        goalId: String,
        fromAccountId: String,
        toAccountId: String,
        amountInput: String,
        note: String,
        onValidationError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) {
        val paise = when (val parsed = PaiseParser.parse(amountInput)) {
            is PaiseParser.ParseResult.Invalid -> {
                onValidationError(parsed.reason)
                return
            }
            is PaiseParser.ParseResult.Valid -> parsed.paise
        }

        viewModelScope.launch {
            when (
                val res = goalRepository.transferAndAllocateToGoal(
                    goalId = goalId,
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    amountPaise = paise,
                    transactionDate = clock.today(),
                    description = note,
                )
            ) {
                is AppResult.Error -> onValidationError(res.message)
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(actionMessage = "Transfer recorded & earmarked to goal")
                    }
                    onSuccess()
                }
            }
        }
    }

    fun setGoalStatus(goalId: String, status: GoalStatus) {
        viewModelScope.launch {
            when (val res = goalRepository.updateGoalStatus(goalId, status)) {
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
                is AppResult.Success -> _uiState.update { it.copy(actionMessage = "Goal marked ${status.label.lowercase()}") }
            }
        }
    }

    fun deleteGoal(goalId: String) {
        viewModelScope.launch {
            when (val res = goalRepository.deleteGoal(goalId)) {
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
                is AppResult.Success -> {
                    if (selectedGoalIdFlow.value == goalId) {
                        selectedGoalIdFlow.value = null
                    }
                    _uiState.update { it.copy(actionMessage = "Goal removed; linked account transfers kept in Activity") }
                }
            }
        }
    }

    fun clearActionMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E,
)
