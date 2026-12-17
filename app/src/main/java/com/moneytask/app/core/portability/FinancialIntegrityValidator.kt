package com.moneytask.app.core.portability

import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.DatabaseIntegritySnapshot
import com.moneytask.app.domain.model.TransactionType
import kotlinx.coroutines.flow.first

/**
 * Verifies database-wide foreign-key, ledger, transfer, task-payment, budget,
 * and savings-goal invariants, and captures an exact integer-paise snapshot for reconciliation.
 */
object FinancialIntegrityValidator {

    suspend fun validateAndSnapshot(
        database: MoneyTaskDatabase,
        reminderPreferences: ReminderPreferences = ReminderPreferences(),
    ): Result<DatabaseIntegritySnapshot> = runCatching {
        val db = database.openHelper.readableDatabase
        db.query("PRAGMA foreign_key_check").use { cursor ->
            if (cursor.moveToFirst()) {
                val tableName = cursor.getString(0)
                throw IllegalStateException("Foreign-key integrity violation detected in table $tableName")
            }
        }

        val accounts = database.accountDao().getAllRaw()
        val categories = database.categoryDao().getAllRaw()
        val transactions = database.transactionDao().getAllRaw()
        val recurringRules = database.recurringRuleDao().getAllRaw()
        val tasks = database.moneyTaskDao().getAllRaw()
        val taskPayments = database.taskPaymentDao().getAllRaw()
        val budgets = database.budgetDao().getAllRaw()
        val goals = database.savingsGoalDao().getAllGoalsRaw()
        val goalAllocations = database.savingsGoalDao().getAllAllocationsRaw()
        val importBatches = database.importBatchDao().getAllRaw()
        val schemaMetadata = database.schemaMetadataDao().getAllRaw()

        val accountIds = accounts.mapTo(HashSet()) { it.id }
        val categoryById = categories.associateBy { it.id }
        val txById = transactions.associateBy { it.id }
        val taskById = tasks.associateBy { it.id }
        val goalIds = goals.mapTo(HashSet()) { it.id }
        val ruleIds = recurringRules.mapTo(HashSet()) { it.id }

        val accountBalances = accounts.associate { it.id to 0L }.toMutableMap()
        var totalIncomePaise = 0L
        var totalExpensePaise = 0L
        var totalTransferPaise = 0L

        for (tx in transactions) {
            require(tx.amountPaise > 0L) { "Transaction ${tx.id} has non-positive amount" }
            when (tx.transactionType) {
                TransactionType.OPENING_BALANCE, TransactionType.INCOME -> {
                    val accId = tx.accountId ?: throw IllegalStateException("Missing accountId on ${tx.id}")
                    require(accId in accountIds) { "Transaction ${tx.id} references missing account $accId" }
                    if (tx.transactionType == TransactionType.INCOME) {
                        val catId = tx.categoryId ?: throw IllegalStateException("Missing categoryId on income ${tx.id}")
                        require(catId in categoryById) { "Income ${tx.id} references missing category $catId" }
                    }
                    if (tx.voidedAt == null) {
                        accountBalances[accId] = safeAdd(accountBalances.getValue(accId), tx.amountPaise)
                        if (tx.transactionType == TransactionType.INCOME) {
                            totalIncomePaise = safeAdd(totalIncomePaise, tx.amountPaise)
                        }
                    }
                }

                TransactionType.OPENING_LIABILITY, TransactionType.EXPENSE -> {
                    val accId = tx.accountId ?: throw IllegalStateException("Missing accountId on ${tx.id}")
                    require(accId in accountIds) { "Transaction ${tx.id} references missing account $accId" }
                    if (tx.transactionType == TransactionType.EXPENSE) {
                        val catId = tx.categoryId ?: throw IllegalStateException("Missing categoryId on expense ${tx.id}")
                        require(catId in categoryById) { "Expense ${tx.id} references missing category $catId" }
                    }
                    if (tx.voidedAt == null) {
                        accountBalances[accId] = safeSubtract(accountBalances.getValue(accId), tx.amountPaise)
                        if (tx.transactionType == TransactionType.EXPENSE) {
                            totalExpensePaise = safeAdd(totalExpensePaise, tx.amountPaise)
                        }
                    }
                }

                TransactionType.TRANSFER -> {
                    val fromId = tx.fromAccountId ?: throw IllegalStateException("Missing fromAccountId on transfer ${tx.id}")
                    val toId = tx.toAccountId ?: throw IllegalStateException("Missing toAccountId on transfer ${tx.id}")
                    require(fromId != toId) { "Self-transfer detected on ${tx.id}" }
                    require(fromId in accountIds && toId in accountIds) { "Transfer ${tx.id} references missing account" }
                    require(tx.accountId == null) { "Transfer ${tx.id} must not set accountId" }
                    if (tx.voidedAt == null) {
                        accountBalances[fromId] = safeSubtract(accountBalances.getValue(fromId), tx.amountPaise)
                        accountBalances[toId] = safeAdd(accountBalances.getValue(toId), tx.amountPaise)
                        totalTransferPaise = safeAdd(totalTransferPaise, tx.amountPaise)
                    }
                }
            }
            tx.replacedByTransactionId?.let { repId ->
                require(repId in txById) { "Replacement transaction $repId missing for ${tx.id}" }
            }
        }

        // Verify Task -> RecurringRule & TaskPayment invariants
        for (task in tasks) {
            task.recurrenceRuleId?.let { rid ->
                require(rid in ruleIds) { "Task ${task.id} references missing recurring rule $rid" }
            }
            task.defaultCategoryId?.let { cid ->
                require(cid in categoryById) { "Task ${task.id} references missing category $cid" }
            }
        }

        val validPaidPerTask = mutableMapOf<String, Long>()
        for (payment in taskPayments) {
            require(payment.allocatedAmountPaise > 0L) { "TaskPayment ${payment.id} has non-positive allocation" }
            require(payment.taskId in taskById) { "TaskPayment ${payment.id} references missing task" }
            val linkedTx = txById[payment.transactionId]
                ?: throw IllegalStateException("TaskPayment ${payment.id} references missing transaction")
            if (linkedTx.voidedAt == null) {
                validPaidPerTask[payment.taskId] = safeAdd(
                    validPaidPerTask[payment.taskId] ?: 0L,
                    payment.allocatedAmountPaise,
                )
            }
        }
        for ((taskId, paidSum) in validPaidPerTask) {
            val expected = taskById.getValue(taskId).expectedAmountPaise
            if (expected != null) {
                require(paidSum <= expected) { "Task $taskId overpaid ($paidSum > $expected)" }
            }
        }

        // Verify Budgets & CategoryType consistency
        val budgetSpentById = mutableMapOf<String, Long>()
        for (budget in budgets) {
            require(budget.limitPaise > 0L) { "Budget ${budget.id} has non-positive limit" }
            val cat = categoryById[budget.categoryId]
                ?: throw IllegalStateException("Budget ${budget.id} references missing category")
            require(cat.categoryType == CategoryType.EXPENSE) {
                "Budget ${budget.id} must reference an EXPENSE category"
            }
            budgetSpentById[budget.id] = transactions
                .filter {
                    it.voidedAt == null &&
                        it.transactionType == TransactionType.EXPENSE &&
                        it.categoryId == budget.categoryId &&
                        it.transactionDate >= budget.startDate
                }
                .fold(0L) { acc, tx -> safeAdd(acc, tx.amountPaise) }
        }

        // Verify Goals & GoalAllocation invariants
        val goalAllocatedById = goals.associate { it.id to 0L }.toMutableMap()
        for (alloc in goalAllocations) {
            require(alloc.goalId in goalIds) { "GoalAllocation ${alloc.id} references missing goal" }
            require(alloc.amountPaise != 0L) { "GoalAllocation ${alloc.id} has zero amount" }
            val linkedTx = alloc.linkedTransactionId?.let { txById[it] }
            if (alloc.linkedTransactionId != null && linkedTx == null) {
                throw IllegalStateException("GoalAllocation ${alloc.id} references missing transaction")
            }
            if (linkedTx == null || linkedTx.voidedAt == null) {
                goalAllocatedById[alloc.goalId] = safeAdd(
                    goalAllocatedById.getValue(alloc.goalId),
                    alloc.amountPaise,
                )
            }
        }
        for ((goalId, allocSum) in goalAllocatedById) {
            require(allocSum >= 0L) { "Savings goal $goalId has negative allocated balance" }
        }

        // Confirm Room's SQL derived account balances reconcile with ledger walk
        val roomBalances = database.accountDao()
            .observeAccountsWithBalances(includeArchived = true)
            .first()
            .associate { it.id to it.derivedBalancePaise }
        require(roomBalances == accountBalances) {
            "Room derived account balances diverged from ledger audit walk"
        }

        var netWorthPaise = 0L
        for (balance in accountBalances.values) {
            netWorthPaise = safeAdd(netWorthPaise, balance)
        }
        var totalGoalAllocatedPaise = 0L
        for (allocated in goalAllocatedById.values) {
            totalGoalAllocatedPaise = safeAdd(totalGoalAllocatedPaise, allocated)
        }

        DatabaseIntegritySnapshot(
            accountCount = accounts.size,
            categoryCount = categories.size,
            transactionCount = transactions.size,
            recurringRuleCount = recurringRules.size,
            taskCount = tasks.size,
            taskPaymentCount = taskPayments.size,
            budgetCount = budgets.size,
            goalCount = goals.size,
            goalAllocationCount = goalAllocations.size,
            importBatchCount = importBatches.size,
            schemaMetadataCount = schemaMetadata.size,
            netWorthPaise = netWorthPaise,
            nonVoidIncomePaise = totalIncomePaise,
            nonVoidExpensePaise = totalExpensePaise,
            nonVoidTransferPaise = totalTransferPaise,
            totalGoalAllocatedPaise = totalGoalAllocatedPaise,
            accountBalancesById = accountBalances,
            budgetSpentById = budgetSpentById,
            goalAllocatedById = goalAllocatedById,
            remindersEnabled = reminderPreferences.remindersEnabled,
            overdueRemindersEnabled = reminderPreferences.overdueRemindersEnabled,
            hideAmountsInNotifications = reminderPreferences.hideAmountsInNotifications,
        )
    }

    private fun safeAdd(a: Long, b: Long): Long {
        if ((b > 0L && a > Long.MAX_VALUE - b) || (b < 0L && a < Long.MIN_VALUE - b)) {
            throw ArithmeticException("Long paise overflow in integrity validation")
        }
        return a + b
    }

    private fun safeSubtract(a: Long, b: Long): Long {
        if (b == Long.MIN_VALUE) {
            throw ArithmeticException("Long paise underflow in integrity validation")
        }
        return safeAdd(a, -b)
    }
}
