package com.moneytask.app.domain.model

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class RecurrenceFrequency(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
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
    val reminderDaysBefore: Int? = null,
) {
    fun occurrenceKeyFor(date: LocalDate): String = "$id:${date.toEpochDay()}"
}

/**
 * Deterministic recurrence date calculation that preserves anchor day-of-month across
 * short months (e.g. Jan 31 -> Feb 28/29 -> Mar 31) and leap years.
 */
object RecurrenceCalculator {

    fun nextDate(
        current: LocalDate,
        frequency: RecurrenceFrequency,
        interval: Int,
        anchorStartDate: LocalDate = current,
    ): LocalDate {
        require(interval >= 1) { "Recurrence interval must be >= 1" }
        return when (frequency) {
            RecurrenceFrequency.DAILY -> current.plusDays(interval.toLong())
            RecurrenceFrequency.WEEKLY -> current.plusWeeks(interval.toLong())
            RecurrenceFrequency.MONTHLY -> {
                val anchor = if (anchorStartDate.isAfter(current)) current else anchorStartDate
                val monthsBetween = ChronoUnit.MONTHS.between(
                    anchor.withDayOfMonth(1),
                    current.withDayOfMonth(1),
                )
                var step = maxOf(1L, (monthsBetween / interval) + 1L)
                var next = anchor.plusMonths(step * interval)
                while (!next.isAfter(current)) {
                    step++
                    next = anchor.plusMonths(step * interval)
                }
                next
            }
            RecurrenceFrequency.YEARLY -> {
                val anchor = if (anchorStartDate.isAfter(current)) current else anchorStartDate
                val yearsBetween = (current.year - anchor.year).toLong()
                var step = maxOf(1L, (yearsBetween / interval) + 1L)
                var next = anchor.plusYears(step * interval)
                while (!next.isAfter(current)) {
                    step++
                    next = anchor.plusYears(step * interval)
                }
                next
            }
        }
    }
}
