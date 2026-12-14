package com.moneytask.app.domain.model

import java.time.LocalDate

enum class BudgetPeriod {
    MONTHLY,
    WEEKLY,
}

enum class RolloverPolicy {
    NONE,
    CARRY_UNUSED,
    CARRY_ALL,
}

data class Budget(
    val id: String,
    val categoryId: String,
    val limitPaise: Long,
    val currencyCode: String = "INR",
    val period: BudgetPeriod,
    val startDate: LocalDate,
    val rolloverPolicy: RolloverPolicy = RolloverPolicy.NONE,
    val spentPaise: Long = 0L,
) {
    val remainingPaise: Long get() = limitPaise - spentPaise
}

enum class GoalStatus {
    ACTIVE,
    ACHIEVED,
    PAUSED,
    ARCHIVED,
}

data class SavingsGoal(
    val id: String,
    val title: String,
    val targetPaise: Long,
    val currencyCode: String = "INR",
    val deadline: LocalDate? = null,
    val status: GoalStatus = GoalStatus.ACTIVE,
    val allocatedPaise: Long = 0L,
) {
    val remainingPaise: Long get() = maxOf(0L, targetPaise - allocatedPaise)
}

data class GoalAllocation(
    val id: String,
    val goalId: String,
    val amountPaise: Long,
    val linkedTransactionId: String? = null,
    val createdAtMillis: Long,
)

enum class ImportStatus {
    COMPLETED,
    ROLLED_BACK,
    FAILED,
}

data class ImportBatch(
    val id: String,
    val source: String,
    val importedAtMillis: Long,
    val recordCount: Int,
    val importStatus: ImportStatus,
)
