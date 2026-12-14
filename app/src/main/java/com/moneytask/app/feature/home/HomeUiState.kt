package com.moneytask.app.feature.home

import androidx.compose.runtime.Immutable
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.LedgerTransaction

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val isBalanceHidden: Boolean = false,
    val encryptedStorageSummary: String = "Initializing local store...",
    val reportingPeriodLabel: String = "",
    val totalBalancePaise: Long = 0L,
    val monthlyIncomePaise: Long = 0L,
    val monthlyExpensePaise: Long = 0L,
    val accounts: List<Account> = emptyList(),
    val recentActivity: List<LedgerTransaction> = emptyList(),
    val accountNamesById: Map<String, String> = emptyMap(),
    val categoryNamesById: Map<String, String> = emptyMap(),
    val errorMessage: String? = null,
)
