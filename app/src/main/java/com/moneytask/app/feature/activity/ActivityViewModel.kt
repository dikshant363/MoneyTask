package com.moneytask.app.feature.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.LedgerTransaction
import com.moneytask.app.domain.model.TransactionType
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.LedgerRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityViewModel(
    private val ledgerRepository: LedgerRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val clock: ClockProvider,
) : ViewModel() {

    private data class FilterCriteria(
        val searchQuery: String = "",
        val selectedType: ActivityFilterType = ActivityFilterType.ALL,
        val datePreset: ActivityDateRangePreset = ActivityDateRangePreset.ALL_TIME,
        val customStartDate: LocalDate? = null,
        val customEndDate: LocalDate? = null,
        val selectedAccountId: String? = null,
        val selectedCategoryId: String? = null,
        val includeVoided: Boolean = false,
    )

    private val filters = MutableStateFlow(FilterCriteria())
    private val _uiState = MutableStateFlow(ActivityUiState())
    val uiState: StateFlow<ActivityUiState> = _uiState.asStateFlow()

    private val dateHeaderFormatter = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy")

    init {
        observeActivity()
    }

    fun updateSearchQuery(query: String) {
        filters.update { it.copy(searchQuery = query) }
    }

    fun selectType(type: ActivityFilterType) {
        filters.update {
            // Opening / Transfer entries have no category, clear category filter if switching away.
            val nextCategory = if (type == ActivityFilterType.TRANSFER || type == ActivityFilterType.OPENING) {
                null
            } else {
                it.selectedCategoryId
            }
            it.copy(selectedType = type, selectedCategoryId = nextCategory)
        }
    }

    fun selectDatePreset(preset: ActivityDateRangePreset) {
        filters.update { it.copy(datePreset = preset) }
    }

    fun setCustomDateRange(startDate: LocalDate?, endDate: LocalDate?) {
        filters.update {
            if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
                it.copy(
                    datePreset = ActivityDateRangePreset.CUSTOM,
                    customStartDate = endDate,
                    customEndDate = startDate,
                )
            } else {
                it.copy(
                    datePreset = ActivityDateRangePreset.CUSTOM,
                    customStartDate = startDate,
                    customEndDate = endDate,
                )
            }
        }
    }

    fun selectAccountFilter(accountId: String?) {
        filters.update { it.copy(selectedAccountId = accountId) }
    }

    fun selectCategoryFilter(categoryId: String?) {
        filters.update { it.copy(selectedCategoryId = categoryId) }
    }

    fun setIncludeVoided(include: Boolean) {
        filters.update { it.copy(includeVoided = include) }
    }

    fun clearFilters() {
        filters.value = FilterCriteria()
    }

    fun openTransactionDetail(transactionId: String) {
        val found = _uiState.value.groups
            .asSequence()
            .flatMap { it.items.asSequence() }
            .firstOrNull { it.id == transactionId }
        _uiState.update { it.copy(selectedTransaction = found) }
    }

    fun dismissTransactionDetail() {
        _uiState.update { it.copy(selectedTransaction = null) }
    }

    fun voidSelectedTransaction(reason: String) {
        val target = _uiState.value.selectedTransaction ?: return
        if (_uiState.value.isVoidSubmitting) return
        _uiState.update { it.copy(isVoidSubmitting = true, actionMessage = null) }
        viewModelScope.launch {
            val cleanReason = reason.trim().ifEmpty { "Voided by owner" }
            when (val res = ledgerRepository.voidTransaction(target.id, cleanReason)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isVoidSubmitting = false,
                        selectedTransaction = null,
                        actionMessage = "Transaction voided with audit history preserved",
                    )
                }

                is AppResult.Error -> _uiState.update {
                    it.copy(
                        isVoidSubmitting = false,
                        actionMessage = res.message,
                    )
                }
            }
        }
    }

    fun clearActionMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }

    private fun observeActivity() {
        viewModelScope.launch {
            val filteredTransactionsFlow = filters.flatMapLatest { criteria ->
                val (startDate, endDate) = resolveDateRange(criteria)
                val queryType = if (criteria.selectedType == ActivityFilterType.OPENING) {
                    null
                } else {
                    criteria.selectedType.mappedType
                }
                ledgerRepository.observeTransactions(
                    startDate = startDate,
                    endDate = endDate,
                    accountId = criteria.selectedAccountId,
                    categoryId = criteria.selectedCategoryId,
                    transactionType = queryType,
                    searchQuery = criteria.searchQuery.trim(),
                    includeVoided = criteria.includeVoided,
                )
            }

            combine(
                filters,
                accountRepository.observeAllAccounts(),
                categoryRepository.observeCategoriesWithUsage(type = null, includeArchived = true),
                filteredTransactionsFlow,
            ) { criteria, accounts, categoriesWithUsage, transactions ->
                val categories = categoriesWithUsage.map { it.category }
                val accountMap = accounts.associateBy { it.id }
                val categoryMap = categories.associateBy { it.id }

                val adjustedTransactions = if (criteria.selectedType == ActivityFilterType.OPENING) {
                    transactions.filter {
                        it.transactionType == TransactionType.OPENING_BALANCE ||
                            it.transactionType == TransactionType.OPENING_LIABILITY
                    }
                } else {
                    transactions
                }

                val rows = adjustedTransactions.map { tx ->
                    mapRow(tx, accountMap, categoryMap)
                }

                val today = clock.today()
                val yesterday = today.minusDays(1)
                val grouped = rows
                    .groupBy { it.transaction.transactionDate }
                    .entries
                    .sortedByDescending { it.key }
                    .map { (date, dayRows) ->
                        val label = when (date) {
                            today -> "Today · ${date.format(DateTimeFormatter.ofPattern("dd MMM"))}"
                            yesterday -> "Yesterday · ${date.format(DateTimeFormatter.ofPattern("dd MMM"))}"
                            else -> date.format(dateHeaderFormatter)
                        }
                        ActivityDateGroup(date = date, dateLabel = label, items = dayRows)
                    }

                val activeRows = adjustedTransactions.filter { !it.isVoided }
                val incomeTotal = activeRows
                    .filter { it.transactionType == TransactionType.INCOME }
                    .sumOf { it.amountPaise }
                val expenseTotal = activeRows
                    .filter { it.transactionType == TransactionType.EXPENSE }
                    .sumOf { it.amountPaise }

                val currentSelectedId = _uiState.value.selectedTransaction?.id
                val refreshedSelection = currentSelectedId?.let { id ->
                    rows.firstOrNull { it.id == id }
                }

                _uiState.value.copy(
                    isLoading = false,
                    errorMessage = null,
                    searchQuery = criteria.searchQuery,
                    selectedType = criteria.selectedType,
                    datePreset = criteria.datePreset,
                    customStartDate = criteria.customStartDate,
                    customEndDate = criteria.customEndDate,
                    selectedAccountId = criteria.selectedAccountId,
                    selectedCategoryId = criteria.selectedCategoryId,
                    includeVoided = criteria.includeVoided,
                    accounts = accounts,
                    categories = categories,
                    groups = grouped,
                    totalVisibleCount = rows.size,
                    filteredIncomePaise = incomeTotal,
                    filteredExpensePaise = expenseTotal,
                    selectedTransaction = refreshedSelection,
                )
            }
                .catch { t ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = t.message ?: "Unable to load ledger activity",
                        )
                    }
                }
                .collect { nextState ->
                    _uiState.value = nextState
                }
        }
    }

    private fun resolveDateRange(criteria: FilterCriteria): Pair<LocalDate?, LocalDate?> {
        val today = clock.today()
        return when (criteria.datePreset) {
            ActivityDateRangePreset.ALL_TIME -> null to null
            ActivityDateRangePreset.THIS_MONTH -> {
                val ym = YearMonth.from(today)
                ym.atDay(1) to ym.atEndOfMonth()
            }
            ActivityDateRangePreset.LAST_30_DAYS -> today.minusDays(29) to today
            ActivityDateRangePreset.LAST_7_DAYS -> today.minusDays(6) to today
            ActivityDateRangePreset.CUSTOM -> criteria.customStartDate to criteria.customEndDate
        }
    }

    private fun mapRow(
        tx: LedgerTransaction,
        accounts: Map<String, Account>,
        categories: Map<String, Category>,
    ): ActivityTransactionRow {
        val categoryName = tx.categoryId?.let { categories[it]?.name }
        val accountSummary = when (tx.transactionType) {
            TransactionType.TRANSFER -> {
                val from = accounts[tx.fromAccountId]?.name ?: "Source"
                val to = accounts[tx.toAccountId]?.name ?: "Destination"
                "$from → $to"
            }

            else -> accounts[tx.accountId]?.name ?: "Account"
        }

        val title = when (tx.transactionType) {
            TransactionType.TRANSFER -> tx.description.ifBlank { "Account Transfer" }
            TransactionType.OPENING_BALANCE -> tx.description.ifBlank { "Opening Balance" }
            TransactionType.OPENING_LIABILITY -> tx.description.ifBlank { "Opening Liability" }
            TransactionType.INCOME, TransactionType.EXPENSE -> {
                tx.description.ifBlank { categoryName ?: tx.transactionType.name }
            }
        }

        val subtitleParts = buildList {
            if (!categoryName.isNullOrBlank()) add(categoryName)
            add(accountSummary)
            if (tx.transactionType != TransactionType.OPENING_BALANCE &&
                tx.transactionType != TransactionType.OPENING_LIABILITY
            ) {
                add(tx.paymentMethod.label)
            }
        }

        return ActivityTransactionRow(
            transaction = tx,
            title = title,
            subtitle = subtitleParts.joinToString(" · "),
            accountSummary = accountSummary,
            categoryName = categoryName,
        )
    }
}
