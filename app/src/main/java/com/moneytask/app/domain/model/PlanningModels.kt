package com.moneytask.app.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

enum class BudgetPeriod(val label: String) {
    MONTHLY("Monthly"),
    WEEKLY("Weekly"),
}

enum class RolloverPolicy(val label: String, val summary: String) {
    NONE("No rollover", "Each period starts cleanly at the configured limit."),
    CARRY_UNUSED("Carry unused", "Unspent surplus rolls forward; overspending resets to zero."),
    CARRY_ALL("Carry surplus & deficit", "Unspent surplus adds and overspending subtracts next period."),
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

data class BudgetEvaluation(
    val budget: Budget,
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val isUpcoming: Boolean,
    val rolloverDeltaPaise: Long,
    val effectiveLimitPaise: Long,
    val spentPaise: Long,
) {
    val remainingPaise: Long get() = effectiveLimitPaise - spentPaise
    val overspentPaise: Long get() = maxOf(0L, -remainingPaise)
    val utilizationPercent: Int
        get() = if (effectiveLimitPaise <= 0L) {
            if (spentPaise > 0L) 100 else 0
        } else {
            BigDecimal.valueOf(spentPaise)
                .multiply(BigDecimal(100))
                .divide(BigDecimal.valueOf(effectiveLimitPaise), 0, RoundingMode.DOWN)
                .max(BigDecimal.ZERO)
                .min(BigDecimal(Int.MAX_VALUE))
                .toInt()
        }
}

enum class GoalStatus(val label: String) {
    ACTIVE("Active"),
    ACHIEVED("Achieved"),
    PAUSED("Paused"),
    ARCHIVED("Archived"),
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
    val progressPercent: Int
        get() = if (targetPaise <= 0L) {
            0
        } else {
            BigDecimal.valueOf(allocatedPaise)
                .multiply(BigDecimal(100))
                .divide(BigDecimal.valueOf(targetPaise), 0, RoundingMode.DOWN)
                .max(BigDecimal.ZERO)
                .min(BigDecimal(Int.MAX_VALUE))
                .toInt()
        }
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
