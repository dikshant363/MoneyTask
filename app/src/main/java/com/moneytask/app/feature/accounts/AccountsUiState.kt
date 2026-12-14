package com.moneytask.app.feature.accounts

import androidx.compose.runtime.Immutable
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.LedgerTransaction

@Immutable
data class AccountsUiState(
    val isLoading: Boolean = true,
    val showArchived: Boolean = false,
    val netWorthPaise: Long = 0L,
    val accounts: List<Account> = emptyList(),
    val errorMessage: String? = null,
    val actionFeedback: String? = null,
) {
    val visibleAccounts: List<Account>
        get() = if (showArchived) accounts else accounts.filter { !it.isArchived }
}

@Immutable
data class AccountDetailUiState(
    val isLoading: Boolean = true,
    val account: Account? = null,
    val transactions: List<LedgerTransaction> = emptyList(),
    val actionError: String? = null,
    val deleted: Boolean = false,
)

data class AccountFormDraft(
    val editingAccountId: String? = null,
    val name: String = "",
    val accountType: AccountType = AccountType.BANK,
    val openingAmountText: String = "",
    val openingIsLiability: Boolean = false,
)
