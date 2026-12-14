package com.moneytask.app.feature.transactions

import androidx.compose.runtime.Immutable
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.PaymentMethod
import java.time.LocalDate

enum class EditorTransactionMode(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income"),
    TRANSFER("Transfer"),
}

@Immutable
data class TransactionEditorUiState(
    val isEditMode: Boolean = false,
    val editingTransactionId: String? = null,
    val mode: EditorTransactionMode = EditorTransactionMode.EXPENSE,
    val amountInput: String = "",
    val parsedPaise: Long? = null,
    val amountError: String? = null,
    val accounts: List<Account> = emptyList(),
    val selectedAccountId: String? = null,
    val fromAccountId: String? = null,
    val toAccountId: String? = null,
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: String? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.UPI,
    val upiReference: String = "",
    val description: String = "",
    val transactionDate: LocalDate = LocalDate.now(),
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val formError: String? = null,
    val savedSuccessfully: Boolean = false,
)
