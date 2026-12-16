package com.moneytask.app.data.repository

import androidx.room.withTransaction
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.IndiaDefaultSeedData
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.data.local.entity.AccountEntity
import com.moneytask.app.data.local.entity.CategoryEntity
import com.moneytask.app.data.local.entity.GoalAllocationEntity
import com.moneytask.app.data.local.entity.MoneyTaskEntity
import com.moneytask.app.data.local.entity.TaskPaymentEntity
import com.moneytask.app.data.local.entity.TransactionEntity
import com.moneytask.app.data.mapper.toDomain
import com.moneytask.app.data.mapper.toEntity
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.Budget
import com.moneytask.app.domain.model.BudgetCalculator
import com.moneytask.app.domain.model.BudgetEvaluation
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.GoalAllocation
import com.moneytask.app.domain.model.GoalStatus
import com.moneytask.app.domain.model.ImportBatch
import com.moneytask.app.domain.model.LedgerTransaction
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.RecurrenceCalculator
import com.moneytask.app.domain.model.RecurringRule
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.domain.model.TaskPayment
import com.moneytask.app.domain.model.TaskPaymentDetail
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskReminderSchedule
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TaskWorkflowStatus
import com.moneytask.app.domain.model.TransactionType
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.BudgetRepository
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.CategoryWithUsage
import com.moneytask.app.domain.repository.GoalRepository
import com.moneytask.app.domain.repository.ImportBatchRepository
import com.moneytask.app.domain.repository.LedgerRepository
import com.moneytask.app.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

class RoomAccountRepository(
    private val database: MoneyTaskDatabase,
    private val clock: ClockProvider,
    private val dispatchers: DispatcherProvider,
) : AccountRepository {

    private val accountDao = database.accountDao()
    private val transactionDao = database.transactionDao()

    override fun observeActiveAccounts(): Flow<List<Account>> =
        accountDao.observeAccountsWithBalances(includeArchived = false)
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeAllAccounts(): Flow<List<Account>> =
        accountDao.observeAccountsWithBalances(includeArchived = true)
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeNetWorthPaise(): Flow<Long> =
        accountDao.observeAccountsWithBalances(includeArchived = true)
            .map { rows -> rows.sumOf { it.derivedBalancePaise } }
            .flowOn(dispatchers.io)

    override suspend fun createAccount(
        name: String,
        accountType: AccountType,
        openingAmountPaise: Long,
        openingIsLiability: Boolean,
        currencyCode: String,
    ): AppResult<Account> = withContext(dispatchers.io) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return@withContext AppResult.Error("Account name is required")
        }
        if (openingAmountPaise < 0L) {
            return@withContext AppResult.Error("Opening amount must be non-negative")
        }

        try {
            val now = clock.nowEpochMillis()
            val accountId = UUID.randomUUID().toString()
            val entity = AccountEntity(
                id = accountId,
                name = trimmed,
                accountType = accountType,
                currencyCode = currencyCode,
                createdAt = now,
                updatedAt = now,
            )

            database.withTransaction {
                accountDao.insert(entity)
                if (openingAmountPaise > 0L) {
                    val txType = if (openingIsLiability) {
                        TransactionType.OPENING_LIABILITY
                    } else {
                        TransactionType.OPENING_BALANCE
                    }
                    transactionDao.insert(
                        TransactionEntity(
                            id = UUID.randomUUID().toString(),
                            transactionType = txType,
                            amountPaise = openingAmountPaise,
                            currencyCode = currencyCode,
                            accountId = accountId,
                            description = if (openingIsLiability) "Opening liability" else "Opening balance",
                            transactionDate = clock.today(),
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                }
            }

            val signedOpening = if (openingIsLiability) -openingAmountPaise else openingAmountPaise
            AppResult.Success(
                Account(
                    id = accountId,
                    name = trimmed,
                    accountType = accountType,
                    currencyCode = currencyCode,
                    derivedBalancePaise = signedOpening,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
            )
        } catch (t: Throwable) {
            AppResult.Error("Unable to create account", t)
        }
    }

    override suspend fun updateAccount(
        accountId: String,
        name: String,
        accountType: AccountType,
    ): AppResult<Unit> = withContext(dispatchers.io) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return@withContext AppResult.Error("Account name is required")
        }
        try {
            val now = clock.nowEpochMillis()
            val updated = accountDao.updateMetadata(accountId, trimmed, accountType, updatedAt = now)
            if (updated == 0) AppResult.Error("Account not found") else AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error("Unable to update account", t)
        }
    }

    override suspend fun archiveAccount(accountId: String): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            val now = clock.nowEpochMillis()
            val updated = accountDao.setArchived(accountId, archivedAt = now, updatedAt = now)
            if (updated == 0) AppResult.Error("Account not found") else AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error("Unable to archive account", t)
        }
    }

    override suspend fun unarchiveAccount(accountId: String): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            val now = clock.nowEpochMillis()
            val updated = accountDao.setArchived(accountId, archivedAt = null, updatedAt = now)
            if (updated == 0) AppResult.Error("Account not found") else AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error("Unable to restore account", t)
        }
    }

    override suspend fun deleteAccountIfUnused(accountId: String): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            database.withTransaction {
                val existing = accountDao.getById(accountId)
                    ?: throw IllegalArgumentException("Account not found")
                val usage = accountDao.countReferencingTransactions(existing.id)
                require(usage == 0) {
                    "Account has $usage ledger record(s). Archive it instead to preserve financial history."
                }
                accountDao.deleteById(existing.id)
            }
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to delete account", t)
        }
    }
}

class RoomCategoryRepository(
    private val database: MoneyTaskDatabase,
    private val clock: ClockProvider,
    private val dispatchers: DispatcherProvider,
) : CategoryRepository {

    private val categoryDao = database.categoryDao()

    override fun observeActiveCategories(type: CategoryType?): Flow<List<Category>> =
        categoryDao.observeActive(type)
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeCategoriesWithUsage(
        type: CategoryType?,
        includeArchived: Boolean,
    ): Flow<List<CategoryWithUsage>> =
        categoryDao.observeWithUsage(type, includeArchived)
            .map { rows ->
                rows.map { row ->
                    CategoryWithUsage(
                        category = Category(
                            id = row.id,
                            name = row.name,
                            categoryType = row.categoryType,
                            iconKey = row.iconKey,
                            colorKey = row.colorKey,
                            isDefault = row.isDefault,
                            archivedAtMillis = row.archivedAt,
                        ),
                        usageCount = row.usageCount,
                    )
                }
            }
            .flowOn(dispatchers.io)

    override suspend fun seedDefaultCategories(): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            categoryDao.insertAllIgnore(IndiaDefaultSeedData.defaultCategories())
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error("Unable to seed default categories", t)
        }
    }

    override suspend fun createCategory(
        name: String,
        categoryType: CategoryType,
        iconKey: String,
        colorKey: String,
    ): AppResult<Category> = withContext(dispatchers.io) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return@withContext AppResult.Error("Category name is required")
        }
        try {
            val entity = CategoryEntity(
                id = UUID.randomUUID().toString(),
                name = trimmed,
                categoryType = categoryType,
                iconKey = iconKey,
                colorKey = colorKey,
                isDefault = false,
            )
            categoryDao.insert(entity)
            AppResult.Success(entity.toDomain())
        } catch (t: Throwable) {
            AppResult.Error("Unable to create category", t)
        }
    }

    override suspend fun updateCategory(
        categoryId: String,
        name: String,
        iconKey: String,
        colorKey: String,
    ): AppResult<Unit> = withContext(dispatchers.io) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return@withContext AppResult.Error("Category name is required")
        }
        try {
            val updated = categoryDao.updateMetadata(categoryId, trimmed, iconKey, colorKey)
            if (updated == 0) AppResult.Error("Category not found") else AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error("Unable to update category", t)
        }
    }

    override suspend fun setCategoryArchived(categoryId: String, archived: Boolean): AppResult<Unit> =
        withContext(dispatchers.io) {
            try {
                val archivedAt = if (archived) clock.nowEpochMillis() else null
                val updated = categoryDao.setArchived(categoryId, archivedAt)
                if (updated == 0) AppResult.Error("Category not found") else AppResult.Success(Unit)
            } catch (t: Throwable) {
                AppResult.Error("Unable to update category archive state", t)
            }
        }

    override suspend fun deleteCategoryIfUnused(categoryId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            try {
                database.withTransaction {
                    val existing = categoryDao.getById(categoryId)
                        ?: throw IllegalArgumentException("Category not found")
                    require(!existing.isDefault) {
                        "Default India categories cannot be deleted; archive them instead."
                    }
                    val usage = categoryDao.countUsage(existing.id)
                    require(usage == 0) {
                        "Category is referenced by $usage record(s). Archive it instead to preserve history."
                    }
                    categoryDao.deleteById(existing.id)
                }
                AppResult.Success(Unit)
            } catch (t: Throwable) {
                AppResult.Error(t.message ?: "Unable to delete category", t)
            }
        }
}

class RoomLedgerRepository(
    private val database: MoneyTaskDatabase,
    private val clock: ClockProvider,
    private val dispatchers: DispatcherProvider,
) : LedgerRepository {

    private val accountDao = database.accountDao()
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()

    override fun observeTransactions(
        startDate: LocalDate?,
        endDate: LocalDate?,
        accountId: String?,
        categoryId: String?,
        transactionType: TransactionType?,
        searchQuery: String,
        includeVoided: Boolean,
    ): Flow<List<LedgerTransaction>> {
        val trimmedQuery = searchQuery.trim()
        val pattern = if (trimmedQuery.isEmpty()) null else "%$trimmedQuery%"
        return transactionDao.observeFiltered(
            startDate = startDate,
            endDate = endDate,
            accountId = accountId,
            categoryId = categoryId,
            transactionType = transactionType,
            searchPattern = pattern,
            includeVoided = includeVoided,
        )
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)
    }

    override fun observePeriodIncomeExpense(
        startDate: LocalDate,
        endDate: LocalDate,
    ): Flow<Pair<Long, Long>> =
        transactionDao.observePeriodIncomeExpense(startDate, endDate)
            .map { it.incomePaise to it.expensePaise }
            .flowOn(dispatchers.io)

    override suspend fun recordIncomeOrExpense(
        isIncome: Boolean,
        amountPaise: Long,
        accountId: String,
        categoryId: String,
        transactionDate: LocalDate,
        description: String,
        paymentMethod: PaymentMethod,
        upiReference: String?,
        importBatchId: String?,
    ): AppResult<LedgerTransaction> = withContext(dispatchers.io) {
        if (amountPaise <= 0L) {
            return@withContext AppResult.Error("Transaction amount must be positive")
        }
        try {
            val now = clock.nowEpochMillis()
            val entity = database.withTransaction {
                val account = accountDao.getById(accountId)
                    ?: throw IllegalArgumentException("Account not found")
                require(account.archivedAt == null) { "Account is archived" }

                val category = categoryDao.getById(categoryId)
                    ?: throw IllegalArgumentException("Category not found")
                val expectedType = if (isIncome) CategoryType.INCOME else CategoryType.EXPENSE
                require(category.categoryType == expectedType) { "Category type mismatch" }

                val tx = TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    transactionType = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE,
                    amountPaise = amountPaise,
                    currencyCode = account.currencyCode,
                    accountId = accountId,
                    categoryId = categoryId,
                    paymentMethod = paymentMethod,
                    upiReference = upiReference?.trim()?.takeIf { it.isNotEmpty() },
                    description = description.trim(),
                    transactionDate = transactionDate,
                    createdAt = now,
                    updatedAt = now,
                    importBatchId = importBatchId,
                )
                transactionDao.insert(tx)
                tx
            }
            AppResult.Success(entity.toDomain())
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to record transaction", t)
        }
    }

    override suspend fun transferBetweenAccounts(
        fromAccountId: String,
        toAccountId: String,
        amountPaise: Long,
        transactionDate: LocalDate,
        description: String,
        paymentMethod: PaymentMethod,
    ): AppResult<LedgerTransaction> = withContext(dispatchers.io) {
        if (amountPaise <= 0L) {
            return@withContext AppResult.Error("Transfer amount must be positive")
        }
        if (fromAccountId == toAccountId) {
            return@withContext AppResult.Error("Source and destination accounts must differ")
        }
        try {
            val now = clock.nowEpochMillis()
            val entity = database.withTransaction {
                val fromAccount = accountDao.getById(fromAccountId)
                    ?: throw IllegalArgumentException("Source account not found")
                val toAccount = accountDao.getById(toAccountId)
                    ?: throw IllegalArgumentException("Destination account not found")
                require(fromAccount.archivedAt == null && toAccount.archivedAt == null) {
                    "Cannot transfer involving archived account"
                }

                val tx = TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    transactionType = TransactionType.TRANSFER,
                    amountPaise = amountPaise,
                    currencyCode = fromAccount.currencyCode,
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    paymentMethod = paymentMethod,
                    description = description.trim(),
                    transactionDate = transactionDate,
                    createdAt = now,
                    updatedAt = now,
                    transferGroupId = UUID.randomUUID().toString(),
                )
                transactionDao.insert(tx)
                tx
            }
            AppResult.Success(entity.toDomain())
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to complete transfer", t)
        }
    }

    override suspend fun editTransaction(
        transactionId: String,
        amountPaise: Long,
        accountId: String?,
        fromAccountId: String?,
        toAccountId: String?,
        categoryId: String?,
        transactionDate: LocalDate,
        description: String,
        paymentMethod: PaymentMethod,
        upiReference: String?,
    ): AppResult<LedgerTransaction> = withContext(dispatchers.io) {
        if (amountPaise <= 0L) {
            return@withContext AppResult.Error("Transaction amount must be positive")
        }
        try {
            val now = clock.nowEpochMillis()
            val replacement = database.withTransaction {
                val original = transactionDao.getById(transactionId)
                    ?: throw IllegalArgumentException("Transaction not found")
                require(original.voidedAt == null) { "Voided transactions cannot be edited" }
                require(
                    original.transactionType == TransactionType.INCOME ||
                        original.transactionType == TransactionType.EXPENSE ||
                        original.transactionType == TransactionType.TRANSFER,
                ) { "Opening balance entries cannot be edited directly" }
                require(transactionDao.countLinkedTaskPayments(transactionId) == 0) {
                    "Transactions linked to task payments must be voided instead of edited"
                }

                val newId = UUID.randomUUID().toString()
                val newEntity = when (original.transactionType) {
                    TransactionType.INCOME, TransactionType.EXPENSE -> {
                        val targetAccountId = accountId
                            ?: throw IllegalArgumentException("Account is required")
                        val targetCategoryId = categoryId
                            ?: throw IllegalArgumentException("Category is required")
                        val account = accountDao.getById(targetAccountId)
                            ?: throw IllegalArgumentException("Account not found")
                        require(account.archivedAt == null) { "Account is archived" }
                        val category = categoryDao.getById(targetCategoryId)
                            ?: throw IllegalArgumentException("Category not found")
                        val expectedType = if (original.transactionType == TransactionType.INCOME) {
                            CategoryType.INCOME
                        } else {
                            CategoryType.EXPENSE
                        }
                        require(category.categoryType == expectedType) { "Category type mismatch" }
                        TransactionEntity(
                            id = newId,
                            transactionType = original.transactionType,
                            amountPaise = amountPaise,
                            currencyCode = account.currencyCode,
                            accountId = targetAccountId,
                            categoryId = targetCategoryId,
                            paymentMethod = paymentMethod,
                            upiReference = upiReference?.trim()?.takeIf { it.isNotEmpty() },
                            description = description.trim(),
                            transactionDate = transactionDate,
                            createdAt = now,
                            updatedAt = now,
                            importBatchId = original.importBatchId,
                        )
                    }
                    TransactionType.TRANSFER -> {
                        val srcId = fromAccountId
                            ?: throw IllegalArgumentException("Source account is required")
                        val dstId = toAccountId
                            ?: throw IllegalArgumentException("Destination account is required")
                        require(srcId != dstId) { "Source and destination accounts must differ" }
                        val fromAccount = accountDao.getById(srcId)
                            ?: throw IllegalArgumentException("Source account not found")
                        val toAccount = accountDao.getById(dstId)
                            ?: throw IllegalArgumentException("Destination account not found")
                        require(fromAccount.archivedAt == null && toAccount.archivedAt == null) {
                            "Cannot transfer involving archived account"
                        }
                        TransactionEntity(
                            id = newId,
                            transactionType = TransactionType.TRANSFER,
                            amountPaise = amountPaise,
                            currencyCode = fromAccount.currencyCode,
                            fromAccountId = srcId,
                            toAccountId = dstId,
                            paymentMethod = paymentMethod,
                            upiReference = upiReference?.trim()?.takeIf { it.isNotEmpty() },
                            description = description.trim(),
                            transactionDate = transactionDate,
                            createdAt = now,
                            updatedAt = now,
                            transferGroupId = UUID.randomUUID().toString(),
                        )
                    }
                    TransactionType.OPENING_BALANCE,
                    TransactionType.OPENING_LIABILITY,
                    -> error("Unreachable")
                }

                transactionDao.insert(newEntity)
                val voidCount = transactionDao.markVoided(
                    id = original.id,
                    voidedAt = now,
                    voidReason = "Replaced by edit",
                    replacedByTransactionId = newId,
                    updatedAt = now,
                )
                require(voidCount == 1) { "Concurrent edit/void conflict detected" }
                newEntity
            }
            AppResult.Success(replacement.toDomain())
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to edit transaction", t)
        }
    }

    override suspend fun voidTransaction(
        transactionId: String,
        reason: String,
    ): AppResult<Unit> = withContext(dispatchers.io) {
        val cleanReason = reason.trim().ifEmpty { "Voided by owner" }
        try {
            val now = clock.nowEpochMillis()
            val updated = transactionDao.markVoided(
                id = transactionId,
                voidedAt = now,
                voidReason = cleanReason,
                replacedByTransactionId = null,
                updatedAt = now,
            )
            if (updated == 0) {
                AppResult.Error("Transaction not found or already voided")
            } else {
                AppResult.Success(Unit)
            }
        } catch (t: Throwable) {
            AppResult.Error("Unable to void transaction", t)
        }
    }
}

class RoomTaskRepository(
    private val database: MoneyTaskDatabase,
    private val clock: ClockProvider,
    private val dispatchers: DispatcherProvider,
) : TaskRepository {

    private val accountDao = database.accountDao()
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()
    private val taskDao = database.moneyTaskDao()
    private val taskPaymentDao = database.taskPaymentDao()
    private val recurringRuleDao = database.recurringRuleDao()

    override fun observeTasks(includeArchived: Boolean): Flow<List<MoneyTask>> =
        taskDao.observeTasksWithPayments(includeArchived)
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeTaskPayments(taskId: String): Flow<List<TaskPaymentDetail>> =
        taskPaymentDao.observePaymentDetailsForTask(taskId)
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeRecurringRules(): Flow<List<RecurringRule>> =
        recurringRuleDao.observeAll()
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override suspend fun createTask(
        title: String,
        description: String,
        taskType: TaskType,
        expectedAmountPaise: Long?,
        dueDate: LocalDate,
        priority: TaskPriority,
        defaultCategoryId: String?,
        reminderAtMillis: Long?,
        useExactAlarm: Boolean,
        reminderDaysBefore: Int?,
    ): AppResult<MoneyTask> = withContext(dispatchers.io) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            return@withContext AppResult.Error("Task title is required")
        }
        if (expectedAmountPaise != null && expectedAmountPaise <= 0L) {
            return@withContext AppResult.Error("Expected amount must be positive")
        }
        if ((taskType == TaskType.BILL || taskType == TaskType.PAYMENT || taskType == TaskType.SAVINGS) &&
            expectedAmountPaise == null
        ) {
            return@withContext AppResult.Error("Bills, payment, and savings tasks require an expected amount")
        }
        if (reminderDaysBefore != null && reminderDaysBefore < 0) {
            return@withContext AppResult.Error("Reminder offset cannot be negative")
        }

        try {
            val now = clock.nowEpochMillis()
            val resolvedReminderMillis = reminderAtMillis ?: TaskReminderSchedule.computeReminderAtMillis(
                dueDate = dueDate,
                reminderDaysBefore = reminderDaysBefore,
                zoneId = clock.zoneId(),
            )
            val entity = MoneyTaskEntity(
                id = UUID.randomUUID().toString(),
                title = trimmed,
                description = description.trim(),
                taskType = taskType,
                expectedAmountPaise = expectedAmountPaise,
                dueDate = dueDate,
                reminderAtMillis = resolvedReminderMillis,
                reminderDaysBefore = reminderDaysBefore,
                useExactAlarm = useExactAlarm,
                priority = priority,
                defaultCategoryId = defaultCategoryId,
                createdAt = now,
                updatedAt = now,
            )
            taskDao.insert(entity)
            AppResult.Success(
                MoneyTask(
                    id = entity.id,
                    title = entity.title,
                    description = entity.description,
                    taskType = entity.taskType,
                    expectedAmountPaise = entity.expectedAmountPaise,
                    dueDate = entity.dueDate,
                    reminderAtMillis = entity.reminderAtMillis,
                    reminderDaysBefore = entity.reminderDaysBefore,
                    useExactAlarm = entity.useExactAlarm,
                    priority = entity.priority,
                    defaultCategoryId = entity.defaultCategoryId,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
            )
        } catch (t: Throwable) {
            AppResult.Error("Unable to create task", t)
        }
    }

    override suspend fun updateTask(
        taskId: String,
        title: String,
        description: String,
        taskType: TaskType,
        expectedAmountPaise: Long?,
        dueDate: LocalDate,
        priority: TaskPriority,
        defaultCategoryId: String?,
        reminderDaysBefore: Int?,
        useExactAlarm: Boolean,
    ): AppResult<MoneyTask> = withContext(dispatchers.io) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            return@withContext AppResult.Error("Task title is required")
        }
        if (expectedAmountPaise != null && expectedAmountPaise <= 0L) {
            return@withContext AppResult.Error("Expected amount must be positive")
        }
        if ((taskType == TaskType.BILL || taskType == TaskType.PAYMENT || taskType == TaskType.SAVINGS) &&
            expectedAmountPaise == null
        ) {
            return@withContext AppResult.Error("Bills, payment, and savings tasks require an expected amount")
        }
        if (reminderDaysBefore != null && reminderDaysBefore < 0) {
            return@withContext AppResult.Error("Reminder offset cannot be negative")
        }
        try {
            val now = clock.nowEpochMillis()
            val updated = database.withTransaction {
                val existing = taskDao.getById(taskId)
                    ?: throw IllegalArgumentException("Task not found")
                require(existing.archivedAt == null) { "Unarchive task before editing" }
                val paidSum = taskPaymentDao.getValidPaidSumForTask(taskId)
                if (paidSum > 0L) {
                    require(expectedAmountPaise != null && expectedAmountPaise >= paidSum) {
                        "Expected amount cannot be lower than paid amount"
                    }
                    if (existing.taskType == TaskType.SAVINGS && taskType != TaskType.SAVINGS) {
                        throw IllegalStateException("Cannot change Savings task type after payments are recorded")
                    }
                    if (existing.taskType != TaskType.SAVINGS && taskType == TaskType.SAVINGS) {
                        throw IllegalStateException("Cannot switch payable task to Savings after payments are recorded")
                    }
                }
                val scheduleChanged = existing.dueDate != dueDate || existing.reminderDaysBefore != reminderDaysBefore
                val nextReminderAt = TaskReminderSchedule.computeReminderAtMillis(
                    dueDate = dueDate,
                    reminderDaysBefore = reminderDaysBefore,
                    zoneId = clock.zoneId(),
                )
                val nextStage = if (scheduleChanged) null else existing.lastRemindedStage
                taskDao.updateMetadata(
                    taskId = taskId,
                    title = trimmed,
                    description = description.trim(),
                    taskType = taskType,
                    expectedAmountPaise = expectedAmountPaise,
                    dueDate = dueDate,
                    priority = priority,
                    defaultCategoryId = defaultCategoryId,
                    reminderDaysBefore = reminderDaysBefore,
                    reminderAtMillis = nextReminderAt,
                    useExactAlarm = useExactAlarm,
                    lastRemindedStage = nextStage,
                    updatedAt = now,
                )
                MoneyTask(
                    id = existing.id,
                    title = trimmed,
                    description = description.trim(),
                    taskType = taskType,
                    expectedAmountPaise = expectedAmountPaise,
                    currencyCode = existing.currencyCode,
                    dueDate = dueDate,
                    reminderAtMillis = nextReminderAt,
                    reminderDaysBefore = reminderDaysBefore,
                    useExactAlarm = useExactAlarm,
                    lastRemindedStage = nextStage,
                    priority = priority,
                    workflowStatus = existing.workflowStatus,
                    recurrenceRuleId = existing.recurrenceRuleId,
                    occurrenceKey = existing.occurrenceKey,
                    defaultCategoryId = defaultCategoryId,
                    completedAtMillis = existing.completedAt,
                    archivedAtMillis = existing.archivedAt,
                    createdAtMillis = existing.createdAt,
                    updatedAtMillis = now,
                    paidAmountPaise = paidSum,
                )
            }
            AppResult.Success(updated)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to update task", t)
        }
    }

    override suspend fun setTaskCompleted(taskId: String, completed: Boolean): AppResult<Unit> =
        withContext(dispatchers.io) {
            try {
                val now = clock.nowEpochMillis()
                database.withTransaction {
                    val existing = taskDao.getById(taskId)
                        ?: throw IllegalArgumentException("Task not found")
                    require(existing.archivedAt == null) { "Archived tasks cannot change workflow status" }
                    if (completed) {
                        require(existing.workflowStatus != TaskWorkflowStatus.CANCELLED) {
                            "Cancelled tasks must be reopened before completing"
                        }
                    }
                    taskDao.updateWorkflowStatus(
                        taskId = taskId,
                        status = if (completed) TaskWorkflowStatus.COMPLETED else TaskWorkflowStatus.PENDING,
                        completedAt = if (completed) now else null,
                        updatedAt = now,
                    )
                }
                AppResult.Success(Unit)
            } catch (t: Throwable) {
                AppResult.Error(t.message ?: "Unable to update task completion", t)
            }
        }

    override suspend fun cancelTask(taskId: String): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            val now = clock.nowEpochMillis()
            database.withTransaction {
                val existing = taskDao.getById(taskId)
                    ?: throw IllegalArgumentException("Task not found")
                require(existing.archivedAt == null) { "Archived tasks cannot be cancelled" }
                taskDao.updateWorkflowStatus(
                    taskId = taskId,
                    status = TaskWorkflowStatus.CANCELLED,
                    completedAt = null,
                    updatedAt = now,
                )
            }
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to cancel task", t)
        }
    }

    override suspend fun reopenTask(taskId: String): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            val now = clock.nowEpochMillis()
            database.withTransaction {
                val existing = taskDao.getById(taskId)
                    ?: throw IllegalArgumentException("Task not found")
                require(existing.archivedAt == null) { "Unarchive task before reopening" }
                taskDao.updateWorkflowStatus(
                    taskId = taskId,
                    status = TaskWorkflowStatus.PENDING,
                    completedAt = null,
                    updatedAt = now,
                )
            }
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to reopen task", t)
        }
    }

    override suspend fun setTaskArchived(taskId: String, archived: Boolean): AppResult<Unit> =
        withContext(dispatchers.io) {
            try {
                val now = clock.nowEpochMillis()
                val updated = taskDao.setArchived(
                    taskId = taskId,
                    archivedAt = if (archived) now else null,
                    updatedAt = now,
                )
                if (updated == 0) {
                    AppResult.Error("Task not found")
                } else {
                    AppResult.Success(Unit)
                }
            } catch (t: Throwable) {
                AppResult.Error("Unable to update archive status", t)
            }
        }

    override suspend fun recordTaskPayment(
        taskId: String,
        accountId: String,
        categoryId: String,
        paymentAmountPaise: Long,
        transactionDate: LocalDate,
        description: String,
        paymentMethod: PaymentMethod,
        upiReference: String?,
        toAccountId: String?,
    ): AppResult<TaskPayment> = withContext(dispatchers.io) {
        if (paymentAmountPaise <= 0L) {
            return@withContext AppResult.Error("Payment amount must be positive")
        }
        try {
            val now = clock.nowEpochMillis()
            val paymentEntity = database.withTransaction {
                val task = taskDao.getById(taskId)
                    ?: throw IllegalArgumentException("Task not found")
                require(task.archivedAt == null) { "Cannot record payment for an archived task" }
                require(task.workflowStatus != TaskWorkflowStatus.CANCELLED) {
                    "Cannot record payment for a cancelled task"
                }
                val expected = task.expectedAmountPaise
                    ?: throw IllegalStateException("Non-monetary tasks cannot accept payments")
                require(expected > 0L) { "Non-monetary tasks cannot accept payments" }

                val alreadyPaid = taskPaymentDao.getValidPaidSumForTask(taskId)
                val remaining = expected - alreadyPaid
                require(paymentAmountPaise <= remaining) {
                    "Payment exceeds remaining payable amount"
                }

                val account = accountDao.getById(accountId)
                    ?: throw IllegalArgumentException("Account not found")
                require(account.archivedAt == null) { "Account is archived" }

                val txId = UUID.randomUUID().toString()
                val txEntity = if (task.taskType == TaskType.SAVINGS) {
                    val dstId = toAccountId
                        ?: throw IllegalArgumentException("Destination savings account is required")
                    require(accountId != dstId) { "Source and destination savings accounts must differ" }
                    val dstAccount = accountDao.getById(dstId)
                        ?: throw IllegalArgumentException("Destination account not found")
                    require(dstAccount.archivedAt == null) { "Destination account is archived" }
                    TransactionEntity(
                        id = txId,
                        transactionType = TransactionType.TRANSFER,
                        amountPaise = paymentAmountPaise,
                        currencyCode = account.currencyCode,
                        fromAccountId = accountId,
                        toAccountId = dstId,
                        paymentMethod = paymentMethod,
                        upiReference = upiReference?.trim()?.takeIf { it.isNotEmpty() },
                        description = description.trim().ifEmpty { task.title },
                        transactionDate = transactionDate,
                        createdAt = now,
                        updatedAt = now,
                        transferGroupId = UUID.randomUUID().toString(),
                    )
                } else {
                    val category = categoryDao.getById(categoryId)
                        ?: throw IllegalArgumentException("Category not found")
                    require(category.categoryType == CategoryType.EXPENSE) {
                        "Task payments must link to an expense category"
                    }
                    TransactionEntity(
                        id = txId,
                        transactionType = TransactionType.EXPENSE,
                        amountPaise = paymentAmountPaise,
                        currencyCode = account.currencyCode,
                        accountId = accountId,
                        categoryId = categoryId,
                        paymentMethod = paymentMethod,
                        upiReference = upiReference?.trim()?.takeIf { it.isNotEmpty() },
                        description = description.trim().ifEmpty { task.title },
                        transactionDate = transactionDate,
                        createdAt = now,
                        updatedAt = now,
                    )
                }
                transactionDao.insert(txEntity)

                val tp = TaskPaymentEntity(
                    id = UUID.randomUUID().toString(),
                    taskId = taskId,
                    transactionId = txId,
                    allocatedAmountPaise = paymentAmountPaise,
                    createdAt = now,
                )
                taskPaymentDao.insert(tp)
                tp
            }
            AppResult.Success(paymentEntity.toDomain())
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to record task payment", t)
        }
    }

    override suspend fun voidLinkedPaymentTransaction(
        transactionId: String,
        reason: String,
    ): AppResult<Unit> = withContext(dispatchers.io) {
        val cleanReason = reason.trim().ifEmpty { "Voided task payment" }
        try {
            val now = clock.nowEpochMillis()
            val updated = transactionDao.markVoided(
                id = transactionId,
                voidedAt = now,
                voidReason = cleanReason,
                replacedByTransactionId = null,
                updatedAt = now,
            )
            if (updated == 0) {
                AppResult.Error("Payment transaction not found or already voided")
            } else {
                AppResult.Success(Unit)
            }
        } catch (t: Throwable) {
            AppResult.Error("Unable to void linked payment", t)
        }
    }

    override suspend fun saveRecurringRule(rule: RecurringRule): AppResult<Unit> =
        withContext(dispatchers.io) {
            try {
                val trimmedTitle = rule.title.trim()
                require(trimmedTitle.isNotEmpty()) { "Recurring rule title is required" }
                require(rule.interval >= 1) { "Recurrence interval must be >= 1" }
                if (rule.expectedAmountPaise != null) {
                    require(rule.expectedAmountPaise > 0L) { "Expected amount must be positive" }
                }
                if (rule.endDate != null) {
                    require(!rule.endDate.isBefore(rule.startDate)) { "End date cannot precede start date" }
                }
                // Validate zoneId cleanly before persisting
                ZoneId.of(rule.timezone)
                recurringRuleDao.upsert(rule.copy(title = trimmedTitle).toEntity())
                AppResult.Success(Unit)
            } catch (t: Throwable) {
                AppResult.Error(t.message ?: "Unable to save recurring rule", t)
            }
        }

    override suspend fun setRecurringRuleEnabled(ruleId: String, enabled: Boolean): AppResult<Unit> =
        withContext(dispatchers.io) {
            try {
                val updated = recurringRuleDao.setEnabled(ruleId, enabled)
                if (updated == 0) AppResult.Error("Recurring rule not found") else AppResult.Success(Unit)
            } catch (t: Throwable) {
                AppResult.Error("Unable to update recurring rule", t)
            }
        }

    override suspend fun deleteRecurringRule(ruleId: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            try {
                val deleted = recurringRuleDao.deleteById(ruleId)
                if (deleted == 0) AppResult.Error("Recurring rule not found") else AppResult.Success(Unit)
            } catch (t: Throwable) {
                AppResult.Error("Unable to delete recurring rule", t)
            }
        }

    override suspend fun materializeDueRecurringTasks(upToDate: LocalDate?): AppResult<Int> =
        withContext(dispatchers.io) {
            try {
                val nowInstant = clock.nowInstant()
                val now = nowInstant.toEpochMilli()
                var createdCount = 0
                database.withTransaction {
                    val rules = if (upToDate != null) {
                        recurringRuleDao.getDueEnabledRules(upToDate)
                    } else {
                        recurringRuleDao.getAllEnabledRules()
                    }
                    for (rule in rules) {
                        val zone = runCatching { ZoneId.of(rule.timezone) }.getOrElse { clock.zoneId() }
                        val ruleCutoff = upToDate ?: nowInstant.atZone(zone).toLocalDate()
                        var cursor = rule.nextOccurrence
                        var stillEnabled = rule.enabled
                        while (stillEnabled && !cursor.isAfter(ruleCutoff)) {
                            val end = rule.endDate
                            if (end != null && cursor.isAfter(end)) {
                                stillEnabled = false
                                break
                            }
                            val occurrenceKey = "${rule.id}:${cursor.toEpochDay()}"
                            val reminderMillis = TaskReminderSchedule.computeReminderAtMillis(
                                dueDate = cursor,
                                reminderDaysBefore = rule.reminderDaysBefore,
                                zoneId = zone,
                            )
                            val rowId = taskDao.insertIgnore(
                                MoneyTaskEntity(
                                    id = UUID.randomUUID().toString(),
                                    title = rule.title,
                                    description = rule.description,
                                    taskType = rule.taskType,
                                    expectedAmountPaise = rule.expectedAmountPaise,
                                    currencyCode = rule.currencyCode,
                                    dueDate = cursor,
                                    reminderAtMillis = reminderMillis,
                                    reminderDaysBefore = rule.reminderDaysBefore,
                                    priority = rule.priority,
                                    workflowStatus = TaskWorkflowStatus.PENDING,
                                    recurrenceRuleId = rule.id,
                                    occurrenceKey = occurrenceKey,
                                    defaultCategoryId = rule.defaultCategoryId,
                                    createdAt = now,
                                    updatedAt = now,
                                ),
                            )
                            if (rowId != -1L) {
                                createdCount++
                            }
                            cursor = RecurrenceCalculator.nextDate(
                                current = cursor,
                                frequency = rule.frequency,
                                interval = rule.interval,
                                anchorStartDate = rule.startDate,
                            )
                            if (end != null && cursor.isAfter(end)) {
                                stillEnabled = false
                            }
                        }
                        recurringRuleDao.updateScheduleState(rule.id, cursor, stillEnabled)
                    }
                }
                AppResult.Success(createdCount)
            } catch (t: Throwable) {
                AppResult.Error("Unable to materialize recurring tasks", t)
            }
        }

    override suspend fun getPendingActiveTasksForReminders(): List<MoneyTask> =
        withContext(dispatchers.io) {
            taskDao.getPendingActiveTasksForReminders().map { it.toDomain() }
        }

    override suspend fun markReminderStage(taskId: String, stage: String): AppResult<Unit> =
        withContext(dispatchers.io) {
            try {
                taskDao.markRemindedStage(taskId, stage, clock.nowEpochMillis())
                AppResult.Success(Unit)
            } catch (t: Throwable) {
                AppResult.Error("Unable to record reminder stage", t)
            }
        }
}

class RoomBudgetRepository(
    private val database: MoneyTaskDatabase,
    private val dispatchers: DispatcherProvider,
) : BudgetRepository {

    private val budgetDao = database.budgetDao()
    private val categoryDao = database.categoryDao()
    private val transactionDao = database.transactionDao()

    override fun observeBudgetsForRange(startDate: LocalDate, endDate: LocalDate): Flow<List<Budget>> =
        budgetDao.observeBudgetsWithSpent(startDate, endDate)
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeBudgets(): Flow<List<Budget>> =
        budgetDao.observeAllRaw()
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeBudgetEvaluations(referenceDate: LocalDate): Flow<List<BudgetEvaluation>> =
        combine(
            budgetDao.observeAllRaw(),
            transactionDao.observeFiltered(
                startDate = null,
                endDate = null,
                accountId = null,
                categoryId = null,
                transactionType = TransactionType.EXPENSE,
                searchPattern = null,
                includeVoided = false,
            ),
        ) { budgetRows, expenseRows ->
            val txs = expenseRows.map { it.toDomain() }
            budgetRows.map { entity ->
                BudgetCalculator.evaluate(entity.toDomain(), txs, referenceDate)
            }
        }.flowOn(dispatchers.io)

    override suspend fun upsertBudget(budget: Budget): AppResult<Unit> = withContext(dispatchers.io) {
        if (budget.limitPaise <= 0L) {
            return@withContext AppResult.Error("Budget limit must be positive")
        }
        try {
            database.withTransaction {
                val category = categoryDao.getById(budget.categoryId)
                    ?: throw IllegalArgumentException("Category not found")
                require(category.categoryType == CategoryType.EXPENSE) {
                    "Budgets can only track Expense categories"
                }
                val duplicate = budgetDao.getByKey(budget.categoryId, budget.period, budget.startDate)
                require(duplicate == null || duplicate.id == budget.id) {
                    "A ${budget.period.label.lowercase()} budget already exists for ${category.name} starting ${budget.startDate}"
                }
                budgetDao.upsert(budget.toEntity())
            }
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to save budget", t)
        }
    }

    override suspend fun deleteBudget(budgetId: String): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            val count = database.withTransaction {
                budgetDao.deleteById(budgetId)
            }
            if (count > 0) AppResult.Success(Unit) else AppResult.Error("Budget not found")
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to delete budget", t)
        }
    }
}

class RoomGoalRepository(
    private val database: MoneyTaskDatabase,
    private val clock: ClockProvider,
    private val dispatchers: DispatcherProvider,
) : GoalRepository {

    private val goalDao = database.savingsGoalDao()
    private val accountDao = database.accountDao()
    private val transactionDao = database.transactionDao()

    override fun observeGoals(): Flow<List<SavingsGoal>> =
        goalDao.observeGoalsWithAllocated()
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override fun observeAllocations(goalId: String): Flow<List<GoalAllocation>> =
        goalDao.observeActiveAllocationsForGoal(goalId)
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override suspend fun createGoal(goal: SavingsGoal): AppResult<Unit> = withContext(dispatchers.io) {
        val cleanTitle = goal.title.trim()
        if (cleanTitle.isEmpty()) {
            return@withContext AppResult.Error("Goal title is required")
        }
        if (goal.targetPaise <= 0L) {
            return@withContext AppResult.Error("Goal target must be positive")
        }
        try {
            goalDao.insertGoal(goal.copy(title = cleanTitle).toEntity())
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error("Unable to create savings goal", t)
        }
    }

    override suspend fun updateGoal(goal: SavingsGoal): AppResult<Unit> = withContext(dispatchers.io) {
        val cleanTitle = goal.title.trim()
        if (cleanTitle.isEmpty()) {
            return@withContext AppResult.Error("Goal title is required")
        }
        if (goal.targetPaise <= 0L) {
            return@withContext AppResult.Error("Goal target must be positive")
        }
        try {
            database.withTransaction {
                val existing = goalDao.getById(goal.id) ?: throw IllegalArgumentException("Savings goal not found")
                val updated = goalDao.updateGoalFields(
                    id = existing.id,
                    title = cleanTitle,
                    targetPaise = goal.targetPaise,
                    deadline = goal.deadline,
                    status = goal.status,
                )
                require(updated > 0) { "Savings goal update failed" }
            }
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to update savings goal", t)
        }
    }

    override suspend fun updateGoalStatus(goalId: String, status: GoalStatus): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            val updated = database.withTransaction {
                goalDao.updateStatus(goalId, status)
            }
            if (updated > 0) AppResult.Success(Unit) else AppResult.Error("Savings goal not found")
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to update goal status", t)
        }
    }

    override suspend fun deleteGoal(goalId: String): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            val deleted = database.withTransaction {
                goalDao.deleteById(goalId)
            }
            if (deleted > 0) AppResult.Success(Unit) else AppResult.Error("Savings goal not found")
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to delete goal", t)
        }
    }

    override suspend fun recordAllocation(
        goalId: String,
        amountPaise: Long,
        linkedTransactionId: String?,
    ): AppResult<GoalAllocation> = withContext(dispatchers.io) {
        if (amountPaise == 0L) {
            return@withContext AppResult.Error("Allocation amount cannot be zero")
        }
        try {
            val now = clock.nowEpochMillis()
            val entity = database.withTransaction {
                goalDao.getById(goalId) ?: throw IllegalArgumentException("Savings goal not found")
                if (linkedTransactionId != null) {
                    val tx = transactionDao.getById(linkedTransactionId)
                        ?: throw IllegalArgumentException("Linked transaction not found")
                    require(tx.voidedAt == null) { "Linked transaction is voided" }
                }
                val current = goalDao.getAllocatedSum(goalId)
                require(current + amountPaise >= 0L) {
                    "Goal allocation cannot become negative"
                }
                val allocation = GoalAllocationEntity(
                    id = UUID.randomUUID().toString(),
                    goalId = goalId,
                    amountPaise = amountPaise,
                    linkedTransactionId = linkedTransactionId,
                    createdAt = now,
                )
                goalDao.insertAllocation(allocation)
                allocation
            }
            AppResult.Success(entity.toDomain())
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to record goal allocation", t)
        }
    }

    override suspend fun transferAndAllocateToGoal(
        goalId: String,
        fromAccountId: String,
        toAccountId: String,
        amountPaise: Long,
        transactionDate: LocalDate,
        description: String,
    ): AppResult<GoalAllocation> = withContext(dispatchers.io) {
        if (amountPaise <= 0L) {
            return@withContext AppResult.Error("Transfer amount must be positive")
        }
        if (fromAccountId == toAccountId) {
            return@withContext AppResult.Error("Source and destination accounts must differ")
        }
        try {
            val now = clock.nowEpochMillis()
            val entity = database.withTransaction {
                val goal = goalDao.getById(goalId) ?: throw IllegalArgumentException("Savings goal not found")
                val from = accountDao.getById(fromAccountId)
                    ?: throw IllegalArgumentException("Source account not found")
                val to = accountDao.getById(toAccountId)
                    ?: throw IllegalArgumentException("Destination account not found")
                require(from.archivedAt == null && to.archivedAt == null) {
                    "Archived accounts cannot be used for transfers"
                }
                val txId = UUID.randomUUID().toString()
                val transferTx = TransactionEntity(
                    id = txId,
                    transactionType = TransactionType.TRANSFER,
                    amountPaise = amountPaise,
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    paymentMethod = PaymentMethod.BANK_TRANSFER,
                    description = description.trim().ifEmpty { "Goal transfer: ${goal.title}" },
                    transactionDate = transactionDate,
                    createdAt = now,
                    updatedAt = now,
                    transferGroupId = UUID.randomUUID().toString(),
                )
                transactionDao.insert(transferTx)
                val allocation = GoalAllocationEntity(
                    id = UUID.randomUUID().toString(),
                    goalId = goalId,
                    amountPaise = amountPaise,
                    linkedTransactionId = txId,
                    createdAt = now,
                )
                goalDao.insertAllocation(allocation)
                allocation
            }
            AppResult.Success(entity.toDomain())
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to transfer and allocate", t)
        }
    }
}

class RoomImportBatchRepository(
    private val database: MoneyTaskDatabase,
    private val dispatchers: DispatcherProvider,
) : ImportBatchRepository {

    private val dao = database.importBatchDao()

    override fun observeBatches(): Flow<List<ImportBatch>> =
        dao.observeAll()
            .map { rows -> rows.map { it.toDomain() } }
            .flowOn(dispatchers.io)

    override suspend fun recordBatch(batch: ImportBatch): AppResult<Unit> = withContext(dispatchers.io) {
        try {
            dao.insert(batch.toEntity())
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error("Unable to record import batch", t)
        }
    }
}
