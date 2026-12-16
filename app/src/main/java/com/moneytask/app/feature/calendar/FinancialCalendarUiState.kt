package com.moneytask.app.feature.calendar

import androidx.compose.runtime.Immutable
import com.moneytask.app.domain.model.CalendarDaySummary
import com.moneytask.app.domain.model.FinancialCalendarMonthSummary
import java.time.LocalDate
import java.time.YearMonth

@Immutable
data class FinancialCalendarUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val today: LocalDate = LocalDate.now(),
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val monthSummary: FinancialCalendarMonthSummary? = null,
    val categoryNames: Map<String, String> = emptyMap(),
    val accountNames: Map<String, String> = emptyMap(),
) {
    val selectedDaySummary: CalendarDaySummary
        get() = monthSummary?.daysByDate?.get(selectedDate) ?: CalendarDaySummary(date = selectedDate)
}
