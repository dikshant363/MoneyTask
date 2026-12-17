package com.moneytask.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.moneytask.app.data.local.entity.MoneyTaskEntity
import com.moneytask.app.data.local.entity.RecurringRuleEntity
import com.moneytask.app.data.local.entity.TaskPaymentEntity
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TaskWorkflowStatus
import com.moneytask.app.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class TaskWithPaidRow(
    @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "task_type") val taskType: TaskType,
    @ColumnInfo(name = "expected_amount_paise") val expectedAmountPaise: Long?,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "due_date") val dueDate: LocalDate,
    @ColumnInfo(name = "reminder_at_millis") val reminderAtMillis: Long?,
    @ColumnInfo(name = "reminder_days_before") val reminderDaysBefore: Int?,
    @ColumnInfo(name = "use_exact_alarm") val useExactAlarm: Boolean,
    @ColumnInfo(name = "last_reminded_stage") val lastRemindedStage: String?,
    @ColumnInfo(name = "priority") val priority: TaskPriority,
    @ColumnInfo(name = "workflow_status") val workflowStatus: TaskWorkflowStatus,
    @ColumnInfo(name = "recurrence_rule_id") val recurrenceRuleId: String?,
    @ColumnInfo(name = "occurrence_key") val occurrenceKey: String?,
    @ColumnInfo(name = "default_category_id") val defaultCategoryId: String?,
    @ColumnInfo(name = "completed_at") val completedAt: Long?,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "paid_amount_paise") val paidAmountPaise: Long,
)

data class TaskPaymentDetailRow(
    @ColumnInfo(name = "payment_id") val paymentId: String,
    @ColumnInfo(name = "task_id") val taskId: String,
    @ColumnInfo(name = "transaction_id") val transactionId: String,
    @ColumnInfo(name = "allocated_amount_paise") val allocatedAmountPaise: Long,
    @ColumnInfo(name = "transaction_type") val transactionType: TransactionType,
    @ColumnInfo(name = "account_name") val accountName: String?,
    @ColumnInfo(name = "from_account_name") val fromAccountName: String?,
    @ColumnInfo(name = "to_account_name") val toAccountName: String?,
    @ColumnInfo(name = "payment_method") val paymentMethod: PaymentMethod,
    @ColumnInfo(name = "upi_reference") val upiReference: String?,
    @ColumnInfo(name = "description") val description: String,
    @ColumnInfo(name = "transaction_date") val transactionDate: LocalDate,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "voided_at") val voidedAt: Long?,
    @ColumnInfo(name = "void_reason") val voidReason: String?,
)

@Dao
interface MoneyTaskDao {

    @Query(
        """
        SELECT mt.*,
               COALESCE(SUM(CASE WHEN t.voided_at IS NULL THEN tp.allocated_amount_paise ELSE 0 END), 0) AS paid_amount_paise
        FROM money_tasks mt
        LEFT JOIN task_payments tp ON tp.task_id = mt.id
        LEFT JOIN transactions t ON t.id = tp.transaction_id
        WHERE (:includeArchived = 1 OR mt.archived_at IS NULL)
        GROUP BY mt.id
        ORDER BY (mt.archived_at IS NOT NULL) ASC, mt.due_date ASC, mt.created_at ASC
        """,
    )
    fun observeTasksWithPayments(includeArchived: Boolean = false): Flow<List<TaskWithPaidRow>>

    @Query(
        """
        SELECT mt.*,
               COALESCE(SUM(CASE WHEN t.voided_at IS NULL THEN tp.allocated_amount_paise ELSE 0 END), 0) AS paid_amount_paise
        FROM money_tasks mt
        LEFT JOIN task_payments tp ON tp.task_id = mt.id
        LEFT JOIN transactions t ON t.id = tp.transaction_id
        WHERE mt.archived_at IS NULL AND mt.workflow_status = 'PENDING'
        GROUP BY mt.id
        ORDER BY mt.due_date ASC, mt.created_at ASC
        """,
    )
    suspend fun getPendingActiveTasksForReminders(): List<TaskWithPaidRow>

    @Query("SELECT * FROM money_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MoneyTaskEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: MoneyTaskEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: MoneyTaskEntity): Long

    @Query(
        """
        UPDATE money_tasks
        SET title = :title,
            description = :description,
            task_type = :taskType,
            expected_amount_paise = :expectedAmountPaise,
            due_date = :dueDate,
            priority = :priority,
            default_category_id = :defaultCategoryId,
            reminder_days_before = :reminderDaysBefore,
            reminder_at_millis = :reminderAtMillis,
            use_exact_alarm = :useExactAlarm,
            last_reminded_stage = :lastRemindedStage,
            updated_at = :updatedAt
        WHERE id = :taskId AND archived_at IS NULL
        """,
    )
    suspend fun updateMetadata(
        taskId: String,
        title: String,
        description: String,
        taskType: TaskType,
        expectedAmountPaise: Long?,
        dueDate: LocalDate,
        priority: TaskPriority,
        defaultCategoryId: String?,
        reminderDaysBefore: Int?,
        reminderAtMillis: Long?,
        useExactAlarm: Boolean,
        lastRemindedStage: String?,
        updatedAt: Long,
    ): Int

    @Query(
        """
        UPDATE money_tasks
        SET workflow_status = :status, completed_at = :completedAt, updated_at = :updatedAt
        WHERE id = :taskId AND archived_at IS NULL
        """,
    )
    suspend fun updateWorkflowStatus(
        taskId: String,
        status: TaskWorkflowStatus,
        completedAt: Long?,
        updatedAt: Long,
    ): Int

    @Query(
        """
        UPDATE money_tasks
        SET archived_at = :archivedAt, updated_at = :updatedAt
        WHERE id = :taskId
        """,
    )
    suspend fun setArchived(
        taskId: String,
        archivedAt: Long?,
        updatedAt: Long,
    ): Int

    @Query(
        """
        UPDATE money_tasks
        SET last_reminded_stage = :stage, updated_at = :updatedAt
        WHERE id = :taskId
        """,
    )
    suspend fun markRemindedStage(
        taskId: String,
        stage: String,
        updatedAt: Long,
    ): Int

    @Query("SELECT * FROM money_tasks ORDER BY created_at ASC, id ASC")
    suspend fun getAllRaw(): List<MoneyTaskEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<MoneyTaskEntity>)

    @Query("DELETE FROM money_tasks")
    suspend fun deleteAll()
}

@Dao
interface TaskPaymentDao {

    @Query(
        """
        SELECT COALESCE(SUM(tp.allocated_amount_paise), 0)
        FROM task_payments tp
        INNER JOIN transactions t ON t.id = tp.transaction_id
        WHERE tp.task_id = :taskId AND t.voided_at IS NULL
        """,
    )
    suspend fun getValidPaidSumForTask(taskId: String): Long

    @Query(
        """
        SELECT tp.id AS payment_id,
               tp.task_id AS task_id,
               tp.transaction_id AS transaction_id,
               tp.allocated_amount_paise AS allocated_amount_paise,
               t.transaction_type AS transaction_type,
               acc.name AS account_name,
               src.name AS from_account_name,
               dst.name AS to_account_name,
               t.payment_method AS payment_method,
               t.upi_reference AS upi_reference,
               t.description AS description,
               t.transaction_date AS transaction_date,
               tp.created_at AS created_at,
               t.voided_at AS voided_at,
               t.void_reason AS void_reason
        FROM task_payments tp
        INNER JOIN transactions t ON t.id = tp.transaction_id
        LEFT JOIN accounts acc ON acc.id = t.account_id
        LEFT JOIN accounts src ON src.id = t.from_account_id
        LEFT JOIN accounts dst ON dst.id = t.to_account_id
        WHERE tp.task_id = :taskId
        ORDER BY tp.created_at DESC
        """,
    )
    fun observePaymentDetailsForTask(taskId: String): Flow<List<TaskPaymentDetailRow>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: TaskPaymentEntity)

    @Query("SELECT * FROM task_payments ORDER BY created_at ASC, id ASC")
    suspend fun getAllRaw(): List<TaskPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<TaskPaymentEntity>)

    @Query("DELETE FROM task_payments")
    suspend fun deleteAll()
}

@Dao
interface RecurringRuleDao {

    @Query("SELECT * FROM recurring_rules ORDER BY enabled DESC, next_occurrence ASC, title ASC")
    fun observeAll(): Flow<List<RecurringRuleEntity>>

    @Query("SELECT * FROM recurring_rules WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RecurringRuleEntity?

    @Query("SELECT * FROM recurring_rules WHERE enabled = 1 AND next_occurrence <= :upToDate")
    suspend fun getDueEnabledRules(upToDate: LocalDate): List<RecurringRuleEntity>

    @Query("SELECT * FROM recurring_rules WHERE enabled = 1")
    suspend fun getAllEnabledRules(): List<RecurringRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: RecurringRuleEntity)

    @Query("UPDATE recurring_rules SET next_occurrence = :nextOccurrence, enabled = :enabled WHERE id = :id")
    suspend fun updateScheduleState(id: String, nextOccurrence: LocalDate, enabled: Boolean)

    @Query("UPDATE recurring_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean): Int

    @Query("DELETE FROM recurring_rules WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("SELECT * FROM recurring_rules ORDER BY start_date ASC, id ASC")
    suspend fun getAllRaw(): List<RecurringRuleEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<RecurringRuleEntity>)

    @Query("DELETE FROM recurring_rules")
    suspend fun deleteAll()
}
