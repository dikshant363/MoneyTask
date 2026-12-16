package com.moneytask.app.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.FinancialCalendarCalculator
import com.moneytask.app.domain.model.LedgerTransaction
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.LedgerRepository
import com.moneytask.app.domain.repository.TaskRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

class FinancialCalendarViewModel(
    private val ledgerRepository: LedgerRepository,
    private val taskRepository: TaskRepository,
    private val categoryRepository: CategoryRepository,
    private val accountRepository: AccountRepository,
    private val clock: ClockProvider,
) : ViewModel() {

    private val initialToday = clock.today()
    private val selectedMonthFlow = MutableStateFlow(YearMonth.from(initialToday))
    private val selectedDateFlow = MutableStateFlow(initialToday)

    private val _uiState = MutableStateFlow(
        FinancialCalendarUiState(
            today = initialToday,
            selectedMonth = YearMonth.from(initialToday),
            selectedDate = initialToday,
        ),
    )
    val uiState: StateFlow<FinancialCalendarUiState> = _uiState.asStateFlow()

    init {
        observeCalendar()
    }

    private fun observeCalendar() {
        val today = clock.today()
        viewModelScope.launch {
            combine(
                selectedMonthFlow,
                selectedDateFlow,
                ledgerRepository.observeTransactions(includeVoided = false),
                taskRepository.observeTasks(includeArchived = false),
                categoryRepository.observeCategoriesWithUsage(type = null, includeArchived = true)
                    .map { list -> list.map { it.category } },
                accountRepository.observeAllAccounts(),
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val month = values[0] as YearMonth
                val selectedDate = values[1] as LocalDate
                @Suppress("UNCHECKED_CAST")
                val txs = values[2] as List<LedgerTransaction>
                @Suppress("UNCHECKED_CAST")
                val tasks = values[3] as List<MoneyTask>
                @Suppress("UNCHECKED_CAST")
                val categories = values[4] as List<Category>
                @Suppress("UNCHECKED_CAST")
                val accounts = values[5] as List<Account>

                val summary = FinancialCalendarCalculator.summarizeMonth(
                    month = month,
                    today = today,
                    transactions = txs,
                    tasks = tasks,
                )
                FinancialCalendarUiState(
                    isLoading = false,
                    errorMessage = null,
                    today = today,
                    selectedMonth = month,
                    selectedDate = selectedDate,
                    monthSummary = summary,
                    categoryNames = categories.associate { it.id to it.name },
                    accountNames = accounts.associate { it.id to it.name },
                )
            }
                .catch { t ->
                    _uiState.update {
                        it.copy(isLoading = false, errorMessage = t.message ?: "Unable to load financial calendar")
                    }
                }
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    fun selectMonth(month: YearMonth) {
        selectedMonthFlow.value = month
        val today = clock.today()
        selectedDateFlow.value = if (YearMonth.from(today) == month) today else month.atDay(1)
    }

    fun previousMonth() {
        selectMonth(selectedMonthFlow.value.minusMonths(1))
    }

    fun nextMonth() {
        selectMonth(selectedMonthFlow.value.plusMonths(1))
    }

    fun jumpToToday() {
        val today = clock.today()
        selectedMonthFlow.value = YearMonth.from(today)
        selectedDateFlow.value = today
    }

    fun selectDate(date: LocalDate) {
        selectedDateFlow.value = date
        if (YearMonth.from(date) != selectedMonthFlow.value) {
            selectedMonthFlow.value = YearMonth.from(date)
        }
    }
}
