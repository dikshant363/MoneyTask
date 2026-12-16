package com.moneytask.app.data.mapper

import com.moneytask.app.data.local.dao.AccountWithDerivedBalanceRow
import com.moneytask.app.data.local.dao.BudgetWithSpentRow
import com.moneytask.app.data.local.dao.SavingsGoalWithAllocatedRow
import com.moneytask.app.data.local.dao.TaskPaymentDetailRow
import com.moneytask.app.data.local.dao.TaskWithPaidRow
import com.moneytask.app.data.local.entity.BudgetEntity
import com.moneytask.app.data.local.entity.CategoryEntity
import com.moneytask.app.data.local.entity.GoalAllocationEntity
import com.moneytask.app.data.local.entity.ImportBatchEntity
import com.moneytask.app.data.local.entity.RecurringRuleEntity
import com.moneytask.app.data.local.entity.SavingsGoalEntity
import com.moneytask.app.data.local.entity.TaskPaymentEntity
import com.moneytask.app.data.local.entity.TransactionEntity
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.Budget
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.GoalAllocation
import com.moneytask.app.domain.model.ImportBatch
import com.moneytask.app.domain.model.LedgerTransaction
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.RecurringRule
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.domain.model.TaskPayment
import com.moneytask.app.domain.model.TaskPaymentDetail
import com.moneytask.app.domain.model.TransactionType

fun AccountWithDerivedBalanceRow.toDomain(): Account = Account(
    id = id,
    name = name,
    accountType = accountType,
    currencyCode = currencyCode,
    derivedBalancePaise = derivedBalancePaise,
    createdAtMillis = createdAt,
    updatedAtMillis = updatedAt,
    archivedAtMillis = archivedAt,
)

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    name = name,
    categoryType = categoryType,
    iconKey = iconKey,
    colorKey = colorKey,
    isDefault = isDefault,
    archivedAtMillis = archivedAt,
)

fun TransactionEntity.toDomain(): LedgerTransaction = LedgerTransaction(
    id = id,
    transactionType = transactionType,
    amountPaise = amountPaise,
    currencyCode = currencyCode,
    accountId = accountId,
    fromAccountId = fromAccountId,
    toAccountId = toAccountId,
    categoryId = categoryId,
    paymentMethod = paymentMethod,
    upiReference = upiReference,
    description = description,
    transactionDate = transactionDate,
    createdAtMillis = createdAt,
    updatedAtMillis = updatedAt,
    voidedAtMillis = voidedAt,
    voidReason = voidReason,
    replacedByTransactionId = replacedByTransactionId,
    transferGroupId = transferGroupId,
    importBatchId = importBatchId,
)

fun TaskWithPaidRow.toDomain(): MoneyTask = MoneyTask(
    id = id,
    title = title,
    description = description,
    taskType = taskType,
    expectedAmountPaise = expectedAmountPaise,
    currencyCode = currencyCode,
    dueDate = dueDate,
    reminderAtMillis = reminderAtMillis,
    reminderDaysBefore = reminderDaysBefore,
    useExactAlarm = useExactAlarm,
    lastRemindedStage = lastRemindedStage,
    priority = priority,
    workflowStatus = workflowStatus,
    recurrenceRuleId = recurrenceRuleId,
    occurrenceKey = occurrenceKey,
    defaultCategoryId = defaultCategoryId,
    completedAtMillis = completedAt,
    archivedAtMillis = archivedAt,
    createdAtMillis = createdAt,
    updatedAtMillis = updatedAt,
    paidAmountPaise = paidAmountPaise,
)

fun TaskPaymentEntity.toDomain(): TaskPayment = TaskPayment(
    id = id,
    taskId = taskId,
    transactionId = transactionId,
    allocatedAmountPaise = allocatedAmountPaise,
    createdAtMillis = createdAt,
)

fun TaskPaymentDetailRow.toDomain(): TaskPaymentDetail {
    val summary = when (transactionType) {
        TransactionType.TRANSFER -> "${fromAccountName ?: "Source"} → ${toAccountName ?: "Savings"}"
        else -> accountName ?: "Account"
    }
    return TaskPaymentDetail(
        paymentId = paymentId,
        taskId = taskId,
        transactionId = transactionId,
        allocatedAmountPaise = allocatedAmountPaise,
        transactionType = transactionType,
        accountSummary = summary,
        paymentMethod = paymentMethod,
        upiReference = upiReference,
        description = description,
        transactionDate = transactionDate,
        createdAtMillis = createdAt,
        voidedAtMillis = voidedAt,
        voidReason = voidReason,
    )
}

fun RecurringRuleEntity.toDomain(): RecurringRule = RecurringRule(
    id = id,
    title = title,
    description = description,
    taskType = taskType,
    expectedAmountPaise = expectedAmountPaise,
    currencyCode = currencyCode,
    priority = priority,
    defaultCategoryId = defaultCategoryId,
    frequency = frequency,
    interval = interval,
    startDate = startDate,
    nextOccurrence = nextOccurrence,
    endDate = endDate,
    timezone = timezone,
    enabled = enabled,
    reminderDaysBefore = reminderDaysBefore,
)

fun RecurringRule.toEntity(): RecurringRuleEntity = RecurringRuleEntity(
    id = id,
    title = title,
    description = description,
    taskType = taskType,
    expectedAmountPaise = expectedAmountPaise,
    currencyCode = currencyCode,
    priority = priority,
    defaultCategoryId = defaultCategoryId,
    frequency = frequency,
    interval = interval,
    startDate = startDate,
    nextOccurrence = nextOccurrence,
    endDate = endDate,
    timezone = timezone,
    enabled = enabled,
    reminderDaysBefore = reminderDaysBefore,
)

fun BudgetWithSpentRow.toDomain(): Budget = Budget(
    id = id,
    categoryId = categoryId,
    limitPaise = limitPaise,
    currencyCode = currencyCode,
    period = period,
    startDate = startDate,
    rolloverPolicy = rolloverPolicy,
    spentPaise = spentPaise,
)

fun Budget.toEntity(): BudgetEntity = BudgetEntity(
    id = id,
    categoryId = categoryId,
    limitPaise = limitPaise,
    currencyCode = currencyCode,
    period = period,
    startDate = startDate,
    rolloverPolicy = rolloverPolicy,
)

fun BudgetEntity.toDomain(): Budget = Budget(
    id = id,
    categoryId = categoryId,
    limitPaise = limitPaise,
    currencyCode = currencyCode,
    period = period,
    startDate = startDate,
    rolloverPolicy = rolloverPolicy,
    spentPaise = 0L,
)

fun SavingsGoalWithAllocatedRow.toDomain(): SavingsGoal = SavingsGoal(
    id = id,
    title = title,
    targetPaise = targetPaise,
    currencyCode = currencyCode,
    deadline = deadline,
    status = status,
    allocatedPaise = allocatedPaise,
)

fun SavingsGoal.toEntity(): SavingsGoalEntity = SavingsGoalEntity(
    id = id,
    title = title,
    targetPaise = targetPaise,
    currencyCode = currencyCode,
    deadline = deadline,
    status = status,
)

fun GoalAllocationEntity.toDomain(): GoalAllocation = GoalAllocation(
    id = id,
    goalId = goalId,
    amountPaise = amountPaise,
    linkedTransactionId = linkedTransactionId,
    createdAtMillis = createdAt,
)

fun ImportBatchEntity.toDomain(): ImportBatch = ImportBatch(
    id = id,
    source = source,
    importedAtMillis = importedAt,
    recordCount = recordCount,
    importStatus = importStatus,
)

fun ImportBatch.toEntity(): ImportBatchEntity = ImportBatchEntity(
    id = id,
    source = source,
    importedAt = importedAtMillis,
    recordCount = recordCount,
    importStatus = importStatus,
)
