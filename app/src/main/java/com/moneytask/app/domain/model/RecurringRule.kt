package com.moneytask.app.domain.model

import java.time.LocalDate

enum class RecurrenceFrequency {
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY,
}

data class RecurringRule(
    val id: String,
    val title: String,
    val description: String = "",
    val taskType: TaskType = TaskType.BILL,
    val expectedAmountPaise: Long? = null,
    val currencyCode: String = "INR",
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val defaultCategoryId: String? = null,
    val frequency: RecurrenceFrequency,
    val interval: Int = 1,
    val startDate: LocalDate,
    val nextOccurrence: LocalDate,
    val endDate: LocalDate? = null,
    val timezone: String,
    val enabled: Boolean = true,
) {
    fun occurrenceKeyFor(date: LocalDate): String = "$id:${date.toEpochDay()}"
}

/** Deterministic recurrence date calculation with month-end clamping and interval validation. */
object RecurrenceCalculator {

    fun nextDate(
        current: LocalDate,
        frequency: RecurrenceFrequency,
        interval: Int,
    ): LocalDate {
        require(interval >= 1) { "Recurrence interval must be >= 1" }
        return when (frequency) {
            RecurrenceFrequency.DAILY -> current.plusDays(interval.toLong())
            RecurrenceFrequency.WEEKLY -> current.plusWeeks(interval.toLong())
            RecurrenceFrequency.MONTHLY -> current.plusMonths(interval.toLong())
            RecurrenceFrequency.YEARLY -> current.plusYears(interval.toLong())
        }
    }
}
