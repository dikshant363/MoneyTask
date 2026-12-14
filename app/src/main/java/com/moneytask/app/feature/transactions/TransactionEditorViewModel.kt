package com.moneytask.app.feature.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.formatting.PaiseParser
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.TransactionType
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.LedgerRepository
import com.moneytask.app.ui.components.AmountKeypadInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

class TransactionEditorViewModel(
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val ledgerRepository: LedgerRepository,
    private val clock: ClockProvider,
    initialMode: EditorTransactionMode = EditorTransactionMode.EXPENSE,
    editingTransactionId: String? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TransactionEditorUiState(
            isEditMode = editingTransactionId != null,
            editingTransactionId = editingTransactionId,
            mode = initialMode,
            transactionDate = clock.today(),
        ),
    )
    val uiState: StateFlow<TransactionEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            if (editingTransactionId != null) {
                loadTransactionForEdit(editingTransactionId)
            }
            combine(
                accountRepository.observeActiveAccounts(),
                categoryRepository.observeActiveCategories(),
            ) { accounts, categories ->
                accounts to categories
            }.collect { (accounts, allCategories) ->
                _uiState.update { current ->
                    val filteredCategories = when (current.mode) {
                        EditorTransactionMode.EXPENSE -> allCategories.filter { it.categoryType == CategoryType.EXPENSE }
                        EditorTransactionMode.INCOME -> allCategories.filter { it.categoryType == CategoryType.INCOME }
                        EditorTransactionMode.TRANSFER -> emptyList()
                    }
                    val nextAccountId = current.selectedAccountId?.takeIf { id -> accounts.any { it.id == id } }
                        ?: accounts.firstOrNull()?.id
                    val nextFromId = current.fromAccountId?.takeIf { id -> accounts.any { it.id == id } }
                        ?: accounts.firstOrNull()?.id
                    val nextToId = current.toAccountId?.takeIf { id -> accounts.any { it.id == id } }
                        ?: accounts.drop(1).firstOrNull()?.id
                        ?: accounts.firstOrNull()?.id
                    val nextCategoryId = current.selectedCategoryId?.takeIf { id -> filteredCategories.any { it.id == id } }
                        ?: filteredCategories.firstOrNull()?.id

                    current.copy(
                        accounts = accounts,
                        categories = allCategories,
                        selectedAccountId = nextAccountId,
                        fromAccountId = nextFromId,
                        toAccountId = nextToId,
                        selectedCategoryId = nextCategoryId,
                        isLoading = false,
                    )
                }
            }
        }
    }

    private suspend fun loadTransactionForEdit(transactionId: String) {
        val tx = ledgerRepository.observeTransactions(includeVoided = true)
            .first()
            .firstOrNull { it.id == transactionId }
        if (tx == null) {
            _uiState.update { it.copy(isLoading = false, formError = "Transaction not found") }
            return
        }
        val mode = when (tx.transactionType) {
            TransactionType.INCOME -> EditorTransactionMode.INCOME
            TransactionType.EXPENSE -> EditorTransactionMode.EXPENSE
            TransactionType.TRANSFER -> EditorTransactionMode.TRANSFER
            TransactionType.OPENING_BALANCE,
            TransactionType.OPENING_LIABILITY,
            -> {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        formError = "Opening balance entries cannot be edited directly",
                    )
                }
                return
            }
        }
        val decimalText = BigDecimal.valueOf(tx.amountPaise, 2)
            .stripTrailingZeros()
            .toPlainString()
        _uiState.update {
            it.copy(
                mode = mode,
                amountInput = decimalText,
                parsedPaise = tx.amountPaise,
                selectedAccountId = tx.accountId,
                fromAccountId = tx.fromAccountId,
                toAccountId = tx.toAccountId,
                selectedCategoryId = tx.categoryId,
                paymentMethod = tx.paymentMethod,
                upiReference = tx.upiReference.orEmpty(),
                description = tx.description,
                transactionDate = tx.transactionDate,
            )
        }
    }

    fun selectMode(mode: EditorTransactionMode) {
        if (_uiState.value.isEditMode) return
        _uiState.update { current ->
            val filtered = when (mode) {
                EditorTransactionMode.EXPENSE -> current.categories.filter { it.categoryType == CategoryType.EXPENSE }
                EditorTransactionMode.INCOME -> current.categories.filter { it.categoryType == CategoryType.INCOME }
                EditorTransactionMode.TRANSFER -> emptyList()
            }
            current.copy(
                mode = mode,
                selectedCategoryId = filtered.firstOrNull()?.id,
                paymentMethod = if (mode == EditorTransactionMode.TRANSFER) PaymentMethod.BANK_TRANSFER else current.paymentMethod,
                formError = null,
            )
        }
    }

    fun onDigit(digit: Char) = updateAmount(AmountKeypadInput.appendDigit(_uiState.value.amountInput, digit))
    fun onDecimal() = updateAmount(AmountKeypadInput.appendDecimalPoint(_uiState.value.amountInput))
    fun onBackspace() = updateAmount(AmountKeypadInput.backspace(_uiState.value.amountInput))
    fun onClearAmount() = updateAmount("")

    private fun updateAmount(nextInput: String) {
        val parsed = if (nextInput.isEmpty() || nextInput == "0.") {
            null
        } else {
            when (val res = PaiseParser.parse(nextInput)) {
                is PaiseParser.ParseResult.Valid -> res.paise
                is PaiseParser.ParseResult.Invalid -> null
            }
        }
        _uiState.update {
            it.copy(
                amountInput = nextInput,
                parsedPaise = parsed,
                amountError = null,
                formError = null,
            )
        }
    }

    fun selectAccount(accountId: String) = _uiState.update { it.copy(selectedAccountId = accountId, formError = null) }
    fun selectFromAccount(accountId: String) = _uiState.update { it.copy(fromAccountId = accountId, formError = null) }
    fun selectToAccount(accountId: String) = _uiState.update { it.copy(toAccountId = accountId, formError = null) }
    fun selectCategory(categoryId: String) = _uiState.update { it.copy(selectedCategoryId = categoryId, formError = null) }
    fun selectPaymentMethod(method: PaymentMethod) = _uiState.update { it.copy(paymentMethod = method) }
    fun updateUpiReference(ref: String) = _uiState.update { it.copy(upiReference = ref) }
    fun updateDescription(desc: String) = _uiState.update { it.copy(description = desc) }
    fun selectDate(date: LocalDate) = _uiState.update { it.copy(transactionDate = date) }

    fun save() {
        val current = _uiState.value
        if (current.isSaving) return

        val parseResult = PaiseParser.parse(current.amountInput)
        if (parseResult is PaiseParser.ParseResult.Invalid) {
            _uiState.update { it.copy(amountError = parseResult.reason) }
            return
        }
        val amountPaise = (parseResult as PaiseParser.ParseResult.Valid).paise

        if (current.mode == EditorTransactionMode.TRANSFER) {
            if (current.accounts.size < 2) {
                _uiState.update { it.copy(formError = "Create at least two active accounts to transfer funds") }
                return
            }
            if (current.fromAccountId == null || current.toAccountId == null) {
                _uiState.update { it.copy(formError = "Select both source and destination accounts") }
                return
            }
            if (current.fromAccountId == current.toAccountId) {
                _uiState.update { it.copy(formError = "Source and destination accounts must be different") }
                return
            }
        } else {
            if (current.selectedAccountId == null) {
                _uiState.update { it.copy(formError = "Create or select an account first") }
                return
            }
            if (current.selectedCategoryId == null) {
                _uiState.update { it.copy(formError = "Select a category") }
                return
            }
        }

        _uiState.update { it.copy(isSaving = true, formError = null, amountError = null) }

        viewModelScope.launch {
            val result = if (current.isEditMode && current.editingTransactionId != null) {
                ledgerRepository.editTransaction(
                    transactionId = current.editingTransactionId,
                    amountPaise = amountPaise,
                    accountId = current.selectedAccountId,
                    fromAccountId = current.fromAccountId,
                    toAccountId = current.toAccountId,
                    categoryId = current.selectedCategoryId,
                    transactionDate = current.transactionDate,
                    description = current.description,
                    paymentMethod = current.paymentMethod,
                    upiReference = current.upiReference.takeIf { current.paymentMethod == PaymentMethod.UPI },
                )
            } else {
                when (current.mode) {
                    EditorTransactionMode.EXPENSE -> ledgerRepository.recordIncomeOrExpense(
                        isIncome = false,
                        amountPaise = amountPaise,
                        accountId = current.selectedAccountId!!,
                        categoryId = current.selectedCategoryId!!,
                        transactionDate = current.transactionDate,
                        description = current.description,
                        paymentMethod = current.paymentMethod,
                        upiReference = current.upiReference.takeIf { current.paymentMethod == PaymentMethod.UPI },
                    )
                    EditorTransactionMode.INCOME -> ledgerRepository.recordIncomeOrExpense(
                        isIncome = true,
                        amountPaise = amountPaise,
                        accountId = current.selectedAccountId!!,
                        categoryId = current.selectedCategoryId!!,
                        transactionDate = current.transactionDate,
                        description = current.description,
                        paymentMethod = current.paymentMethod,
                        upiReference = current.upiReference.takeIf { current.paymentMethod == PaymentMethod.UPI },
                    )
                    EditorTransactionMode.TRANSFER -> ledgerRepository.transferBetweenAccounts(
                        fromAccountId = current.fromAccountId!!,
                        toAccountId = current.toAccountId!!,
                        amountPaise = amountPaise,
                        transactionDate = current.transactionDate,
                        description = current.description,
                        paymentMethod = current.paymentMethod,
                    )
                }
            }

            when (result) {
                is AppResult.Success -> _uiState.update { it.copy(isSaving = false, savedSuccessfully = true) }
                is AppResult.Error -> _uiState.update { it.copy(isSaving = false, formError = result.message) }
            }
        }
    }
}
