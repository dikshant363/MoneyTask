package com.moneytask.app.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.LedgerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class HomeViewModel(
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val ledgerRepository: LedgerRepository,
    private val clock: ClockProvider,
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
        val currentMonth = YearMonth.from(clock.today())
        val monthStart = currentMonth.atDay(1)
        val monthEnd = currentMonth.atEndOfMonth()
        val periodLabel = "${currentMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy"))} · Excludes transfers & opening balances"

        viewModelScope.launch {
            combine(
                accountRepository.observeActiveAccounts(),
                accountRepository.observeNetWorthPaise(),
                ledgerRepository.observePeriodIncomeExpense(monthStart, monthEnd),
                ledgerRepository.observeTransactions(includeVoided = false),
                categoryRepository.observeActiveCategories(null),
            ) { accounts, netWorth, incomeExpense, transactions, categories ->
                DashboardSnapshot(
                    accounts = accounts,
                    netWorthPaise = netWorth,
                    incomePaise = incomeExpense.first,
                    expensePaise = incomeExpense.second,
                    recentTransactions = transactions.take(5),
                    accountNames = accounts.associate { it.id to it.name },
                    categoryNames = categories.associate { it.id to it.name },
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
                            accountNamesById = snap.accountNames,
                            categoryNamesById = snap.categoryNames,
                            errorMessage = null,
                        )
                    }
                }
        }
    }

    private data class DashboardSnapshot(
        val accounts: List<com.moneytask.app.domain.model.Account>,
        val netWorthPaise: Long,
        val incomePaise: Long,
        val expensePaise: Long,
        val recentTransactions: List<com.moneytask.app.domain.model.LedgerTransaction>,
        val accountNames: Map<String, String>,
        val categoryNames: Map<String, String>,
    )
}
