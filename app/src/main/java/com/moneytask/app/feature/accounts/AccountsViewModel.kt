package com.moneytask.app.feature.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.formatting.PaiseParser
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.LedgerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AccountsViewModel(
    private val accountRepository: AccountRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountsUiState())
    val uiState: StateFlow<AccountsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                accountRepository.observeAllAccounts(),
                accountRepository.observeNetWorthPaise(),
            ) { accounts, netWorth ->
                accounts to netWorth
            }
                .catch { t ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = t.message ?: "Unable to load accounts") }
                }
                .collect { (accounts, netWorth) ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            accounts = accounts,
                            netWorthPaise = netWorth,
                            errorMessage = null,
                        )
                    }
                }
        }
    }

    fun toggleShowArchived(show: Boolean) {
        _uiState.update { it.copy(showArchived = show) }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(actionFeedback = null, errorMessage = null) }
    }

    fun saveAccount(draft: AccountFormDraft, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val trimmed = draft.name.trim()
        if (trimmed.isEmpty()) {
            onError("Account name is required")
            return
        }

        val openingPaise = if (draft.editingAccountId == null && draft.openingAmountText.isNotBlank()) {
            when (val res = PaiseParser.parse(draft.openingAmountText, allowZero = true)) {
                is PaiseParser.ParseResult.Valid -> res.paise
                is PaiseParser.ParseResult.Invalid -> {
                    onError(res.reason)
                    return
                }
            }
        } else {
            0L
        }

        viewModelScope.launch {
            val result = if (draft.editingAccountId == null) {
                accountRepository.createAccount(
                    name = trimmed,
                    accountType = draft.accountType,
                    openingAmountPaise = openingPaise,
                    openingIsLiability = draft.openingIsLiability,
                )
            } else {
                accountRepository.updateAccount(
                    accountId = draft.editingAccountId,
                    name = trimmed,
                    accountType = draft.accountType,
                )
            }

            when (result) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            actionFeedback = if (draft.editingAccountId == null) "Account created" else "Account updated",
                        )
                    }
                    onSuccess()
                }
                is AppResult.Error -> onError(result.message)
            }
        }
    }
}

class AccountDetailViewModel(
    private val accountId: String,
    private val accountRepository: AccountRepository,
    private val ledgerRepository: LedgerRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountDetailUiState())
    val uiState: StateFlow<AccountDetailUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                accountRepository.observeAllAccounts(),
                ledgerRepository.observeTransactions(accountId = accountId, includeVoided = true),
            ) { accounts, transactions ->
                accounts.firstOrNull { it.id == accountId } to transactions
            }.collect { (account, txs) ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        account = account,
                        transactions = txs,
                    )
                }
            }
        }
    }

    fun updateMetadata(name: String, type: AccountType, onDone: () -> Unit) {
        viewModelScope.launch {
            when (val res = accountRepository.updateAccount(accountId, name, type)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(actionError = null) }
                    onDone()
                }
                is AppResult.Error -> _uiState.update { it.copy(actionError = res.message) }
            }
        }
    }

    fun toggleArchive(archive: Boolean) {
        viewModelScope.launch {
            val res = if (archive) {
                accountRepository.archiveAccount(accountId)
            } else {
                accountRepository.unarchiveAccount(accountId)
            }
            if (res is AppResult.Error) {
                _uiState.update { it.copy(actionError = res.message) }
            }
        }
    }

    fun deleteAccountIfUnused() {
        viewModelScope.launch {
            when (val res = accountRepository.deleteAccountIfUnused(accountId)) {
                is AppResult.Success -> _uiState.update { it.copy(deleted = true, actionError = null) }
                is AppResult.Error -> _uiState.update { it.copy(actionError = res.message) }
            }
        }
    }
}
