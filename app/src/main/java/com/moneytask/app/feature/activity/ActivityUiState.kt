package com.moneytask.app.feature.activity

import androidx.compose.runtime.Immutable
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.LedgerTransaction
import com.moneytask.app.domain.model.TransactionType
import java.time.LocalDate

enum class ActivityFilterType(val label: String, val mappedType: TransactionType?) {
    ALL("All", null),
    EXPENSE("Expense", TransactionType.EXPENSE),
    INCOME("Income", TransactionType.INCOME),
    TRANSFER("Transfer", TransactionType.TRANSFER),
    OPENING("Opening", TransactionType.OPENING_BALANCE),
}

enum class ActivityDateRangePreset(val label: String) {
    ALL_TIME("All dates"),
    THIS_MONTH("This month"),
    LAST_30_DAYS("Last 30 days"),
    LAST_7_DAYS("Last 7 days"),
    CUSTOM("Custom range"),
}

@Immutable
data class ActivityTransactionRow(
    val transaction: LedgerTransaction,
    val title: String,
    val subtitle: String,
    val accountSummary: String,
    val categoryName: String?,
) {
    val id: String get() = transaction.id
    val isVoided: Boolean get() = transaction.isVoided
    val canEditOrVoid: Boolean
        get() = !transaction.isVoided &&
            transaction.transactionType != TransactionType.OPENING_BALANCE &&
            transaction.transactionType != TransactionType.OPENING_LIABILITY
}

@Immutable
data class ActivityDateGroup(
    val date: LocalDate,
    val dateLabel: String,
    val items: List<ActivityTransactionRow>,
)

@Immutable
data class ActivityUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val actionMessage: String? = null,
    val searchQuery: String = "",
    val selectedType: ActivityFilterType = ActivityFilterType.ALL,
    val datePreset: ActivityDateRangePreset = ActivityDateRangePreset.ALL_TIME,
    val customStartDate: LocalDate? = null,
    val customEndDate: LocalDate? = null,
    val selectedAccountId: String? = null,
    val selectedCategoryId: String? = null,
    val includeVoided: Boolean = false,
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val groups: List<ActivityDateGroup> = emptyList(),
    val totalVisibleCount: Int = 0,
    val filteredIncomePaise: Long = 0L,
    val filteredExpensePaise: Long = 0L,
    val selectedTransaction: ActivityTransactionRow? = null,
    val isVoidSubmitting: Boolean = false,
) {
    val hasActiveFilters: Boolean
        get() = searchQuery.isNotBlank() ||
            selectedType != ActivityFilterType.ALL ||
            datePreset != ActivityDateRangePreset.ALL_TIME ||
            selectedAccountId != null ||
            selectedCategoryId != null ||
            includeVoided
}
