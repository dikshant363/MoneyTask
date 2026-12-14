package com.moneytask.app.domain.model

import java.time.LocalDate

enum class TaskType {
    BILL,
    PAYMENT,
    SAVINGS,
    FINANCIAL_REVIEW,
    GENERAL,
}

enum class TaskPriority {
    LOW,
    MEDIUM,
    HIGH,
    URGENT,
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

data class MoneyTask(
    val id: String,
    val title: String,
    val description: String = "",
    val taskType: TaskType,
    val expectedAmountPaise: Long? = null,
    val currencyCode: String = "INR",
    val dueDate: LocalDate,
    val reminderAtMillis: Long? = null,
    val useExactAlarm: Boolean = false,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val workflowStatus: TaskWorkflowStatus = TaskWorkflowStatus.PENDING,
    val recurrenceRuleId: String? = null,
    val occurrenceKey: String? = null,
    val defaultCategoryId: String? = null,
    val completedAtMillis: Long? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val paidAmountPaise: Long = 0L,
) {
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
