package com.moneytask.app.domain.model

import java.time.LocalDate
import java.time.ZoneId

enum class TaskType(val label: String) {
    BILL("Bill"),
    PAYMENT("Payment"),
    SAVINGS("Savings"),
    FINANCIAL_REVIEW("Financial Review"),
    GENERAL("General"),
}

enum class TaskPriority(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    URGENT("Urgent"),
}

enum class TaskWorkflowStatus {
    PENDING,
    COMPLETED,
    CANCELLED,
}

enum class PaymentStatus {
    NOT_APPLICABLE,
    UNPAID,
    PARTIALLY_PAID,
    PAID,
}

enum class ReminderOffset(val daysBefore: Int?, val label: String) {
    NONE(null, "No reminder"),
    ON_DUE_DATE(0, "On due date"),
    ONE_DAY_BEFORE(1, "1 day before"),
    THREE_DAYS_BEFORE(3, "3 days before"),
    ONE_WEEK_BEFORE(7, "1 week before");

    companion object {
        fun fromDaysBefore(daysBefore: Int?): ReminderOffset =
            entries.firstOrNull { it.daysBefore == daysBefore } ?: NONE
    }
}

object TaskReminderSchedule {
    const val DEFAULT_REMINDER_HOUR = 9
    const val DEFAULT_REMINDER_MINUTE = 0

    fun computeReminderAtMillis(
        dueDate: LocalDate,
        reminderDaysBefore: Int?,
        zoneId: ZoneId,
    ): Long? {
        if (reminderDaysBefore == null || reminderDaysBefore < 0) return null
        val reminderDate = dueDate.minusDays(reminderDaysBefore.toLong())
        return reminderDate
            .atTime(DEFAULT_REMINDER_HOUR, DEFAULT_REMINDER_MINUTE)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()
    }
}

data class MoneyTask(
    val id: String,
    val title: String,
    val description: String = "",
    val taskType: TaskType,
    val expectedAmountPaise: Long? = null,
    val currencyCode: String = "INR",
    val dueDate: LocalDate,
    val reminderAtMillis: Long? = null,
    val reminderDaysBefore: Int? = null,
    val useExactAlarm: Boolean = false,
    val lastRemindedStage: String? = null,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val workflowStatus: TaskWorkflowStatus = TaskWorkflowStatus.PENDING,
    val recurrenceRuleId: String? = null,
    val occurrenceKey: String? = null,
    val defaultCategoryId: String? = null,
    val completedAtMillis: Long? = null,
    val archivedAtMillis: Long? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val paidAmountPaise: Long = 0L,
) {
    val isArchived: Boolean get() = archivedAtMillis != null

    val isMonetary: Boolean
        get() = expectedAmountPaise != null && expectedAmountPaise > 0L

    val supportsPaymentAllocation: Boolean
        get() = isMonetary && (taskType == TaskType.BILL || taskType == TaskType.PAYMENT || taskType == TaskType.SAVINGS)

    val remainingAmountPaise: Long
        get() = expectedAmountPaise?.let { maxOf(0L, it - paidAmountPaise) } ?: 0L

    val paymentStatus: PaymentStatus
        get() {
            val expected = expectedAmountPaise ?: return PaymentStatus.NOT_APPLICABLE
            if (expected <= 0L) return PaymentStatus.NOT_APPLICABLE
            return when {
                paidAmountPaise <= 0L -> PaymentStatus.UNPAID
                paidAmountPaise < expected -> PaymentStatus.PARTIALLY_PAID
                else -> PaymentStatus.PAID
            }
        }
}

data class TaskPayment(
    val id: String,
    val taskId: String,
    val transactionId: String,
    val allocatedAmountPaise: Long,
    val createdAtMillis: Long,
)

data class TaskPaymentDetail(
    val paymentId: String,
    val taskId: String,
    val transactionId: String,
    val allocatedAmountPaise: Long,
    val transactionType: TransactionType,
    val accountSummary: String,
    val paymentMethod: PaymentMethod,
    val upiReference: String?,
    val description: String,
    val transactionDate: LocalDate,
    val createdAtMillis: Long,
    val voidedAtMillis: Long?,
    val voidReason: String?,
) {
    val isVoided: Boolean get() = voidedAtMillis != null
}
