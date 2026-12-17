package com.moneytask.app.domain.repository

import com.moneytask.app.core.common.AppResult
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.BackupContainerHeader
import com.moneytask.app.domain.model.BackupCreateResult
import com.moneytask.app.domain.model.BackupRestorePreview
import com.moneytask.app.domain.model.BackupRestoreResult
import com.moneytask.app.domain.model.Budget
import com.moneytask.app.domain.model.BudgetEvaluation
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.CsvColumnMapping
import com.moneytask.app.domain.model.CsvDuplicateResolution
import com.moneytask.app.domain.model.CsvExportResult
import com.moneytask.app.domain.model.CsvImportPreview
import com.moneytask.app.domain.model.CsvImportResult
import com.moneytask.app.domain.model.CsvParsedDocument
import com.moneytask.app.domain.model.GoalAllocation
import com.moneytask.app.domain.model.GoalStatus
import com.moneytask.app.domain.model.ImportBatch
import com.moneytask.app.domain.model.LedgerTransaction
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.RecurringRule
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.domain.model.TaskPayment
import com.moneytask.app.domain.model.TaskPaymentDetail
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

data class CategoryWithUsage(
    val category: Category,
    val usageCount: Int,
)

interface AccountRepository {
    fun observeActiveAccounts(): Flow<List<Account>>
    fun observeAllAccounts(): Flow<List<Account>>
    fun observeNetWorthPaise(): Flow<Long>
    suspend fun createAccount(
        name: String,
        accountType: AccountType,
        openingAmountPaise: Long = 0L,
        openingIsLiability: Boolean = false,
        currencyCode: String = "INR",
    ): AppResult<Account>
    suspend fun updateAccount(
        accountId: String,
        name: String,
        accountType: AccountType,
    ): AppResult<Unit>
    suspend fun archiveAccount(accountId: String): AppResult<Unit>
    suspend fun unarchiveAccount(accountId: String): AppResult<Unit>
    suspend fun deleteAccountIfUnused(accountId: String): AppResult<Unit>
}

interface CategoryRepository {
    fun observeActiveCategories(type: CategoryType? = null): Flow<List<Category>>
    fun observeCategoriesWithUsage(
        type: CategoryType? = null,
        includeArchived: Boolean = true,
    ): Flow<List<CategoryWithUsage>>
    suspend fun seedDefaultCategories(): AppResult<Unit>
    suspend fun createCategory(
        name: String,
        categoryType: CategoryType,
        iconKey: String,
        colorKey: String,
    ): AppResult<Category>
    suspend fun updateCategory(
        categoryId: String,
        name: String,
        iconKey: String,
        colorKey: String,
    ): AppResult<Unit>
    suspend fun setCategoryArchived(categoryId: String, archived: Boolean): AppResult<Unit>
    suspend fun deleteCategoryIfUnused(categoryId: String): AppResult<Unit>
}

interface LedgerRepository {
    fun observeTransactions(
        startDate: LocalDate? = null,
        endDate: LocalDate? = null,
        accountId: String? = null,
        categoryId: String? = null,
        transactionType: TransactionType? = null,
        searchQuery: String = "",
        includeVoided: Boolean = false,
    ): Flow<List<LedgerTransaction>>

    fun observePeriodIncomeExpense(
        startDate: LocalDate,
        endDate: LocalDate,
    ): Flow<Pair<Long, Long>>

    suspend fun recordIncomeOrExpense(
        isIncome: Boolean,
        amountPaise: Long,
        accountId: String,
        categoryId: String,
        transactionDate: LocalDate,
        description: String = "",
        paymentMethod: PaymentMethod = PaymentMethod.OTHER,
        upiReference: String? = null,
        importBatchId: String? = null,
    ): AppResult<LedgerTransaction>

    suspend fun transferBetweenAccounts(
        fromAccountId: String,
        toAccountId: String,
        amountPaise: Long,
        transactionDate: LocalDate,
        description: String = "",
        paymentMethod: PaymentMethod = PaymentMethod.BANK_TRANSFER,
    ): AppResult<LedgerTransaction>

    /**
     * Auditable edit: voids the posted transaction with reason "Replaced by edit" and
     * inserts an atomic replacement record so ledger history is never silently overwritten.
     */
    suspend fun editTransaction(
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
    ): AppResult<LedgerTransaction>

    suspend fun voidTransaction(
        transactionId: String,
        reason: String = "Voided by owner",
    ): AppResult<Unit>
}

interface TaskRepository {
    fun observeTasks(includeArchived: Boolean = false): Flow<List<MoneyTask>>
    fun observeTaskPayments(taskId: String): Flow<List<TaskPaymentDetail>>
    fun observeRecurringRules(): Flow<List<RecurringRule>>

    suspend fun createTask(
        title: String,
        description: String = "",
        taskType: TaskType,
        expectedAmountPaise: Long? = null,
        dueDate: LocalDate,
        priority: TaskPriority = TaskPriority.MEDIUM,
        defaultCategoryId: String? = null,
        reminderAtMillis: Long? = null,
        useExactAlarm: Boolean = false,
        reminderDaysBefore: Int? = null,
    ): AppResult<MoneyTask>

    suspend fun updateTask(
        taskId: String,
        title: String,
        description: String = "",
        taskType: TaskType,
        expectedAmountPaise: Long? = null,
        dueDate: LocalDate,
        priority: TaskPriority = TaskPriority.MEDIUM,
        defaultCategoryId: String? = null,
        reminderDaysBefore: Int? = null,
        useExactAlarm: Boolean = false,
    ): AppResult<MoneyTask>

    suspend fun setTaskCompleted(taskId: String, completed: Boolean): AppResult<Unit>
    suspend fun cancelTask(taskId: String): AppResult<Unit>
    suspend fun reopenTask(taskId: String): AppResult<Unit>
    suspend fun setTaskArchived(taskId: String, archived: Boolean): AppResult<Unit>

    suspend fun recordTaskPayment(
        taskId: String,
        accountId: String,
        categoryId: String,
        paymentAmountPaise: Long,
        transactionDate: LocalDate,
        description: String = "",
        paymentMethod: PaymentMethod = PaymentMethod.UPI,
        upiReference: String? = null,
        toAccountId: String? = null,
    ): AppResult<TaskPayment>

    suspend fun voidLinkedPaymentTransaction(
        transactionId: String,
        reason: String = "Voided task payment",
    ): AppResult<Unit>

    suspend fun saveRecurringRule(rule: RecurringRule): AppResult<Unit>
    suspend fun setRecurringRuleEnabled(ruleId: String, enabled: Boolean): AppResult<Unit>
    suspend fun deleteRecurringRule(ruleId: String): AppResult<Unit>
    suspend fun materializeDueRecurringTasks(upToDate: LocalDate? = null): AppResult<Int>

    suspend fun getPendingActiveTasksForReminders(): List<MoneyTask>
    suspend fun markReminderStage(taskId: String, stage: String): AppResult<Unit>
}

interface BudgetRepository {
    fun observeBudgetsForRange(startDate: LocalDate, endDate: LocalDate): Flow<List<Budget>>
    fun observeBudgets(): Flow<List<Budget>>
    fun observeBudgetEvaluations(referenceDate: LocalDate): Flow<List<BudgetEvaluation>>
    suspend fun upsertBudget(budget: Budget): AppResult<Unit>
    suspend fun deleteBudget(budgetId: String): AppResult<Unit>
}

interface GoalRepository {
    fun observeGoals(): Flow<List<SavingsGoal>>
    fun observeAllocations(goalId: String): Flow<List<GoalAllocation>>
    suspend fun createGoal(goal: SavingsGoal): AppResult<Unit>
    suspend fun updateGoal(goal: SavingsGoal): AppResult<Unit>
    suspend fun updateGoalStatus(goalId: String, status: GoalStatus): AppResult<Unit>
    suspend fun deleteGoal(goalId: String): AppResult<Unit>
    suspend fun recordAllocation(
        goalId: String,
        amountPaise: Long,
        linkedTransactionId: String? = null,
    ): AppResult<GoalAllocation>
    suspend fun transferAndAllocateToGoal(
        goalId: String,
        fromAccountId: String,
        toAccountId: String,
        amountPaise: Long,
        transactionDate: LocalDate,
        description: String = "",
    ): AppResult<GoalAllocation>
}

interface ImportBatchRepository {
    fun observeBatches(): Flow<List<ImportBatch>>
    suspend fun recordBatch(batch: ImportBatch): AppResult<Unit>
}

interface PortabilityRepository {
    suspend fun exportTransactionsCsv(outputStream: OutputStream): AppResult<CsvExportResult>

    suspend fun parseCsvDocument(
        sourceName: String,
        inputStream: InputStream,
    ): AppResult<CsvParsedDocument>

    suspend fun previewCsvImport(
        document: CsvParsedDocument,
        mapping: CsvColumnMapping,
    ): AppResult<CsvImportPreview>

    suspend fun commitCsvImport(
        preview: CsvImportPreview,
        potentialDuplicateResolutions: Map<Int, CsvDuplicateResolution>,
    ): AppResult<CsvImportResult>

    suspend fun createEncryptedBackup(
        passphrase: CharArray,
        confirmPassphrase: CharArray,
        outputStream: OutputStream,
    ): AppResult<BackupCreateResult>

    suspend fun inspectEncryptedBackupHeader(
        containerBytes: ByteArray,
    ): AppResult<BackupContainerHeader>

    suspend fun decryptAndValidateBackupForRestore(
        sourceName: String,
        containerBytes: ByteArray,
        passphrase: CharArray,
    ): AppResult<Pair<BackupRestorePreview, ByteArray>>

    suspend fun applyValidatedBackupRestore(
        decryptedArchiveJson: ByteArray,
    ): AppResult<BackupRestoreResult>
}
