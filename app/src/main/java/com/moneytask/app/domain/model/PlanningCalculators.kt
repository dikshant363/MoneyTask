package com.moneytask.app.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Pure deterministic budget cycle and rollover evaluator operating solely in Long paise.
 */
object BudgetCalculator {

    private const val MAX_ROLLOVER_HISTORY_CYCLES = 2_000
    private val MAX_LONG_BD = BigDecimal(Long.MAX_VALUE)
    private val MIN_LONG_BD = BigDecimal(Long.MIN_VALUE + 1L)

    fun evaluate(
        budget: Budget,
        expenses: List<LedgerTransaction>,
        referenceDate: LocalDate,
    ): BudgetEvaluation {
        val qualifying = expenses.filter {
            !it.isVoided &&
                it.transactionType == TransactionType.EXPENSE &&
                it.categoryId == budget.categoryId
        }

        if (referenceDate.isBefore(budget.startDate)) {
            val (start0, end0) = cycleBounds(budget.startDate, budget.period, 0)
            val spent = sumInRange(qualifying, start0, end0)
            return BudgetEvaluation(
                budget = budget.copy(spentPaise = spent),
                periodStart = start0,
                periodEnd = end0,
                isUpcoming = true,
                rolloverDeltaPaise = 0L,
                effectiveLimitPaise = budget.limitPaise,
                spentPaise = spent,
            )
        }

        val currentIndex = cycleIndexForDate(budget.startDate, budget.period, referenceDate)
        val (curStart, curEnd) = cycleBounds(budget.startDate, budget.period, currentIndex)

        if (budget.rolloverPolicy == RolloverPolicy.NONE || currentIndex == 0) {
            val spent = sumInRange(qualifying, curStart, curEnd)
            return BudgetEvaluation(
                budget = budget.copy(spentPaise = spent),
                periodStart = curStart,
                periodEnd = curEnd,
                isUpcoming = false,
                rolloverDeltaPaise = 0L,
                effectiveLimitPaise = budget.limitPaise,
                spentPaise = spent,
            )
        }

        val firstEvalIndex = (currentIndex - MAX_ROLLOVER_HISTORY_CYCLES).coerceAtLeast(0)
        var carryBd = BigDecimal.ZERO
        val baseLimitBd = BigDecimal.valueOf(budget.limitPaise)
        for (idx in firstEvalIndex until currentIndex) {
            val (pStart, pEnd) = cycleBounds(budget.startDate, budget.period, idx)
            val pSpentBd = BigDecimal.valueOf(sumInRange(qualifying, pStart, pEnd))
            // Keep algebraic carry unclamped inside CARRY_ALL cycles so consecutive deficits accumulate accurately.
            val pEffectiveBd = if (budget.rolloverPolicy == RolloverPolicy.CARRY_ALL) {
                baseLimitBd.add(carryBd)
            } else {
                baseLimitBd.add(carryBd).max(BigDecimal.ZERO)
            }
            val diffBd = pEffectiveBd.subtract(pSpentBd)
            carryBd = when (budget.rolloverPolicy) {
                RolloverPolicy.NONE -> BigDecimal.ZERO
                RolloverPolicy.CARRY_UNUSED -> diffBd.max(BigDecimal.ZERO)
                RolloverPolicy.CARRY_ALL -> diffBd
            }
        }

        val curSpent = sumInRange(qualifying, curStart, curEnd)
        val clampedCarry = carryBd.min(MAX_LONG_BD).max(MIN_LONG_BD).longValueExact()
        val effectiveLimit = baseLimitBd.add(carryBd)
            .max(BigDecimal.ZERO)
            .min(MAX_LONG_BD)
            .longValueExact()
        return BudgetEvaluation(
            budget = budget.copy(spentPaise = curSpent),
            periodStart = curStart,
            periodEnd = curEnd,
            isUpcoming = false,
            rolloverDeltaPaise = clampedCarry,
            effectiveLimitPaise = effectiveLimit,
            spentPaise = curSpent,
        )
    }

    fun cycleIndexForDate(
        anchorStart: LocalDate,
        period: BudgetPeriod,
        targetDate: LocalDate,
    ): Int {
        if (targetDate.isBefore(anchorStart)) return 0
        return when (period) {
            BudgetPeriod.WEEKLY -> (ChronoUnit.DAYS.between(anchorStart, targetDate) / 7L).toInt()
            BudgetPeriod.MONTHLY -> {
                var idx = ChronoUnit.MONTHS.between(
                    anchorStart.withDayOfMonth(1),
                    targetDate.withDayOfMonth(1),
                ).toInt().coerceAtLeast(0)
                val (start, _) = cycleBounds(anchorStart, BudgetPeriod.MONTHLY, idx)
                if (targetDate.isBefore(start) && idx > 0) {
                    idx -= 1
                }
                val nextStart = cycleStart(anchorStart, BudgetPeriod.MONTHLY, idx + 1)
                if (!targetDate.isBefore(nextStart)) {
                    idx += 1
                }
                idx
            }
        }
    }

    fun cycleBounds(
        anchorStart: LocalDate,
        period: BudgetPeriod,
        cycleIndex: Int,
    ): Pair<LocalDate, LocalDate> {
        val start = cycleStart(anchorStart, period, cycleIndex)
        val nextStart = cycleStart(anchorStart, period, cycleIndex + 1)
        return start to nextStart.minusDays(1)
    }

    private fun cycleStart(
        anchorStart: LocalDate,
        period: BudgetPeriod,
        cycleIndex: Int,
    ): LocalDate = when (period) {
        BudgetPeriod.WEEKLY -> anchorStart.plusWeeks(cycleIndex.toLong())
        BudgetPeriod.MONTHLY -> {
            val targetMonth = YearMonth.from(anchorStart).plusMonths(cycleIndex.toLong())
            val clampedDay = minOf(anchorStart.dayOfMonth, targetMonth.lengthOfMonth())
            targetMonth.atDay(clampedDay)
        }
    }

    private fun sumInRange(
        expenses: List<LedgerTransaction>,
        start: LocalDate,
        end: LocalDate,
    ): Long {
        var total = 0L
        for (tx in expenses) {
            if (!tx.transactionDate.isBefore(start) && !tx.transactionDate.isAfter(end)) {
                total = Math.addExact(total, tx.amountPaise)
            }
        }
        return total
    }
}

enum class InsightsPeriod(val label: String) {
    THIS_MONTH("This month"),
    LAST_MONTH("Last month"),
    THREE_MONTHS("3 months"),
    SIX_MONTHS("6 months"),
    THIS_YEAR("This year"),
}

data class CategorySpendBreakdown(
    val categoryId: String,
    val categoryName: String,
    val spentPaise: Long,
    val sharePercent: Int,
    val transactionCount: Int,
)

data class MonthlyCashflowPoint(
    val month: YearMonth,
    val incomePaise: Long,
    val expensePaise: Long,
) {
    val netPaise: Long get() = incomePaise - expensePaise
}

data class InsightsSummary(
    val period: InsightsPeriod,
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val incomePaise: Long,
    val expensePaise: Long,
    val netCashflowPaise: Long,
    /** Basis points (100 = 1.00%), or null when incomePaise == 0L so zero-income periods stay honest. */
    val savingsRateBasisPoints: Long?,
    val categoryBreakdown: List<CategorySpendBreakdown>,
    val monthlyTrends: List<MonthlyCashflowPoint>,
    val budgetEvaluations: List<BudgetEvaluation>,
    val activeGoals: List<SavingsGoal>,
    val netWorthPaise: Long,
    val totalEarmarkedPaise: Long,
) {
    val unallocatedWealthPaise: Long get() = netWorthPaise - totalEarmarkedPaise
    val hasLedgerActivityInPeriod: Boolean
        get() = incomePaise > 0L || expensePaise > 0L || categoryBreakdown.isNotEmpty()
}

/**
 * Pure financial insight aggregator. Excludes transfers, opening balances/liabilities,
 * voided transactions, and standalone goal allocations from income & expense cashflow.
 */
object InsightsCalculator {

    fun dateRangeFor(period: InsightsPeriod, today: LocalDate): Pair<LocalDate, LocalDate> {
        val currentMonth = YearMonth.from(today)
        return when (period) {
            InsightsPeriod.THIS_MONTH -> currentMonth.atDay(1) to currentMonth.atEndOfMonth()
            InsightsPeriod.LAST_MONTH -> {
                val prev = currentMonth.minusMonths(1)
                prev.atDay(1) to prev.atEndOfMonth()
            }
            InsightsPeriod.THREE_MONTHS ->
                currentMonth.minusMonths(2).atDay(1) to currentMonth.atEndOfMonth()
            InsightsPeriod.SIX_MONTHS ->
                currentMonth.minusMonths(5).atDay(1) to currentMonth.atEndOfMonth()
            InsightsPeriod.THIS_YEAR ->
                LocalDate.of(today.year, 1, 1) to LocalDate.of(today.year, 12, 31)
        }
    }

    fun calculate(
        period: InsightsPeriod,
        today: LocalDate,
        transactions: List<LedgerTransaction>,
        categories: List<Category>,
        budgets: List<Budget>,
        goals: List<SavingsGoal>,
        netWorthPaise: Long,
    ): InsightsSummary {
        val (start, end) = dateRangeFor(period, today)
        val nonVoid = transactions.filter { !it.isVoided }
        val periodRows = nonVoid.filter {
            !it.transactionDate.isBefore(start) && !it.transactionDate.isAfter(end)
        }

        var income = 0L
        var expense = 0L
        val expenseByCategory = linkedMapOf<String, MutableList<LedgerTransaction>>()
        for (tx in periodRows) {
            when (tx.transactionType) {
                TransactionType.INCOME -> income = Math.addExact(income, tx.amountPaise)
                TransactionType.EXPENSE -> {
                    expense = Math.addExact(expense, tx.amountPaise)
                    val catKey = tx.categoryId ?: "uncategorized"
                    expenseByCategory.getOrPut(catKey) { mutableListOf() }.add(tx)
                }
                TransactionType.TRANSFER,
                TransactionType.OPENING_BALANCE,
                TransactionType.OPENING_LIABILITY,
                -> Unit
            }
        }

        val netCashflow = income - expense
        val savingsRateBps = if (income > 0L) {
            // Use BigDecimal so large Long paise * 10_000 never overflows; never clamp negative or >100% rates.
            BigDecimal.valueOf(netCashflow)
                .multiply(BigDecimal(10_000L))
                .divide(BigDecimal.valueOf(income), 0, RoundingMode.DOWN)
                .longValueExact()
        } else {
            null
        }

        val categoryNames = categories.associate {
            it.id to if (it.isArchived) "${it.name} (Archived)" else it.name
        }
        val categoryBreakdown = expenseByCategory.entries
            .map { (catId, txs) ->
                val catTotal = txs.fold(0L) { acc, tx -> Math.addExact(acc, tx.amountPaise) }
                val share = if (expense > 0L) {
                    BigDecimal.valueOf(catTotal)
                        .multiply(BigDecimal(100L))
                        .divide(BigDecimal.valueOf(expense), 0, RoundingMode.DOWN)
                        .min(BigDecimal(Int.MAX_VALUE))
                        .toInt()
                } else {
                    0
                }
                CategorySpendBreakdown(
                    categoryId = catId,
                    categoryName = categoryNames[catId] ?: "Other",
                    spentPaise = catTotal,
                    sharePercent = share,
                    transactionCount = txs.size,
                )
            }
            .sortedByDescending { it.spentPaise }

        val endMonth = YearMonth.from(today)
        val trendMonths = (5 downTo 0).map { endMonth.minusMonths(it.toLong()) }
        val trends = trendMonths.map { ym ->
            val mStart = ym.atDay(1)
            val mEnd = ym.atEndOfMonth()
            var mInc = 0L
            var mExp = 0L
            for (tx in nonVoid) {
                if (!tx.transactionDate.isBefore(mStart) && !tx.transactionDate.isAfter(mEnd)) {
                    when (tx.transactionType) {
                        TransactionType.INCOME -> mInc = Math.addExact(mInc, tx.amountPaise)
                        TransactionType.EXPENSE -> mExp = Math.addExact(mExp, tx.amountPaise)
                        TransactionType.TRANSFER,
                        TransactionType.OPENING_BALANCE,
                        TransactionType.OPENING_LIABILITY,
                        -> Unit
                    }
                }
            }
            MonthlyCashflowPoint(month = ym, incomePaise = mInc, expensePaise = mExp)
        }

        val budgetEvals = budgets.map { b -> BudgetCalculator.evaluate(b, nonVoid, today) }
        val activeGoals = goals.filter { it.status != GoalStatus.ARCHIVED }
        val totalEarmarked = activeGoals.fold(0L) { acc, goal -> Math.addExact(acc, goal.allocatedPaise) }

        return InsightsSummary(
            period = period,
            periodStart = start,
            periodEnd = end,
            incomePaise = income,
            expensePaise = expense,
            netCashflowPaise = netCashflow,
            savingsRateBasisPoints = savingsRateBps,
            categoryBreakdown = categoryBreakdown,
            monthlyTrends = trends,
            budgetEvaluations = budgetEvals,
            activeGoals = activeGoals,
            netWorthPaise = netWorthPaise,
            totalEarmarkedPaise = totalEarmarked,
        )
    }

    fun formatBasisPointsPercent(bps: Long?): String {
        if (bps == null) return "N/A"
        val bd = BigDecimal.valueOf(bps)
        val sign = if (bd.signum() < 0) "-" else ""
        val absBd = bd.abs()
        val hundred = BigDecimal(100L)
        val ten = BigDecimal(10L)
        val whole = absBd.divide(hundred, 0, RoundingMode.DOWN)
        val tenths = absBd.remainder(hundred).divide(ten, 0, RoundingMode.DOWN)
        return "$sign$whole.$tenths%"
    }
}

data class CalendarDaySummary(
    val date: LocalDate,
    val incomePaise: Long = 0L,
    val expensePaise: Long = 0L,
    val transferCount: Int = 0,
    val pendingTasksCount: Int = 0,
    val completedTasksCount: Int = 0,
    val completedUnpaidTasksCount: Int = 0,
    val overduePendingTasksCount: Int = 0,
    val pendingObligationsPaise: Long = 0L,
    val transactions: List<LedgerTransaction> = emptyList(),
    val tasks: List<MoneyTask> = emptyList(),
) {
    val netCashflowPaise: Long get() = incomePaise - expensePaise
    val hasUnpaidObligation: Boolean get() = pendingTasksCount > 0 || completedUnpaidTasksCount > 0
    val hasActivity: Boolean get() = transactions.isNotEmpty() || tasks.isNotEmpty()
}

data class FinancialCalendarMonthSummary(
    val month: YearMonth,
    val monthIncomePaise: Long,
    val monthExpensePaise: Long,
    val scheduledObligationsRemainingPaise: Long,
    val daysByDate: Map<LocalDate, CalendarDaySummary>,
)

object FinancialCalendarCalculator {

    fun summarizeMonth(
        month: YearMonth,
        today: LocalDate,
        transactions: List<LedgerTransaction>,
        tasks: List<MoneyTask>,
    ): FinancialCalendarMonthSummary {
        val mStart = month.atDay(1)
        val mEnd = month.atEndOfMonth()

        val monthTxs = transactions
            .filter { !it.isVoided && !it.transactionDate.isBefore(mStart) && !it.transactionDate.isAfter(mEnd) }
            .groupBy { it.transactionDate }

        val monthTasks = tasks
            .filter { !it.isArchived && !it.dueDate.isBefore(mStart) && !it.dueDate.isAfter(mEnd) }
            .groupBy { it.dueDate }

        var totalIncome = 0L
        var totalExpense = 0L
        var totalObligationsRemaining = 0L
        val daysMap = linkedMapOf<LocalDate, CalendarDaySummary>()

        for (dayOfMonth in 1..month.lengthOfMonth()) {
            val date = month.atDay(dayOfMonth)
            val dayTxs = monthTxs[date].orEmpty()
            val dayTasks = monthTasks[date].orEmpty()

            var dInc = 0L
            var dExp = 0L
            var dTransfers = 0
            for (tx in dayTxs) {
                when (tx.transactionType) {
                    TransactionType.INCOME -> dInc = Math.addExact(dInc, tx.amountPaise)
                    TransactionType.EXPENSE -> dExp = Math.addExact(dExp, tx.amountPaise)
                    TransactionType.TRANSFER -> dTransfers += 1
                    TransactionType.OPENING_BALANCE,
                    TransactionType.OPENING_LIABILITY,
                    -> Unit
                }
            }

            var pendingCount = 0
            var completedCount = 0
            var completedUnpaidCount = 0
            var overduePendingCount = 0
            var unpaidRemPaise = 0L
            for (t in dayTasks) {
                when (t.workflowStatus) {
                    TaskWorkflowStatus.PENDING -> {
                        pendingCount += 1
                        if (t.dueDate.isBefore(today)) overduePendingCount += 1
                        if (t.isMonetary &&
                            (t.paymentStatus == PaymentStatus.UNPAID || t.paymentStatus == PaymentStatus.PARTIALLY_PAID)
                        ) {
                            unpaidRemPaise = Math.addExact(unpaidRemPaise, t.remainingAmountPaise)
                        }
                    }
                    TaskWorkflowStatus.COMPLETED -> {
                        completedCount += 1
                        // Workflow completion never clears an unpaid monetary obligation; include remaining due.
                        if (t.isMonetary &&
                            (t.paymentStatus == PaymentStatus.UNPAID || t.paymentStatus == PaymentStatus.PARTIALLY_PAID)
                        ) {
                            completedUnpaidCount += 1
                            unpaidRemPaise = Math.addExact(unpaidRemPaise, t.remainingAmountPaise)
                        }
                    }
                    TaskWorkflowStatus.CANCELLED -> Unit
                }
            }

            totalIncome = Math.addExact(totalIncome, dInc)
            totalExpense = Math.addExact(totalExpense, dExp)
            totalObligationsRemaining = Math.addExact(totalObligationsRemaining, unpaidRemPaise)

            daysMap[date] = CalendarDaySummary(
                date = date,
                incomePaise = dInc,
                expensePaise = dExp,
                transferCount = dTransfers,
                pendingTasksCount = pendingCount,
                completedTasksCount = completedCount,
                completedUnpaidTasksCount = completedUnpaidCount,
                overduePendingTasksCount = overduePendingCount,
                pendingObligationsPaise = unpaidRemPaise,
                transactions = dayTxs,
                tasks = dayTasks,
            )
        }

        return FinancialCalendarMonthSummary(
            month = month,
            monthIncomePaise = totalIncome,
            monthExpensePaise = totalExpense,
            scheduledObligationsRemainingPaise = totalObligationsRemaining,
            daysByDate = daysMap,
        )
    }
}
