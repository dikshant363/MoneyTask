package com.moneytask.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.moneytask.app.data.local.entity.MoneyTaskEntity
import com.moneytask.app.data.local.entity.RecurringRuleEntity
import com.moneytask.app.data.local.entity.TaskPaymentEntity
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TaskWorkflowStatus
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
    @ColumnInfo(name = "use_exact_alarm") val useExactAlarm: Boolean,
    @ColumnInfo(name = "priority") val priority: TaskPriority,
    @ColumnInfo(name = "workflow_status") val workflowStatus: TaskWorkflowStatus,
    @ColumnInfo(name = "recurrence_rule_id") val recurrenceRuleId: String?,
    @ColumnInfo(name = "occurrence_key") val occurrenceKey: String?,
    @ColumnInfo(name = "default_category_id") val defaultCategoryId: String?,
    @ColumnInfo(name = "completed_at") val completedAt: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "paid_amount_paise") val paidAmountPaise: Long,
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
        GROUP BY mt.id
        ORDER BY mt.due_date ASC, mt.created_at ASC
        """,
    )
    fun observeTasksWithPayments(): Flow<List<TaskWithPaidRow>>

    @Query("SELECT * FROM money_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MoneyTaskEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: MoneyTaskEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: MoneyTaskEntity): Long

    @Query(
        """
        UPDATE money_tasks
        SET workflow_status = :status, completed_at = :completedAt, updated_at = :updatedAt
        WHERE id = :taskId
        """,
    )
    suspend fun updateWorkflowStatus(
        taskId: String,
        status: TaskWorkflowStatus,
        completedAt: Long?,
        updatedAt: Long,
    )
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

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: TaskPaymentEntity)
}

@Dao
interface RecurringRuleDao {

    @Query("SELECT * FROM recurring_rules WHERE enabled = 1 AND next_occurrence <= :upToDate")
    suspend fun getDueEnabledRules(upToDate: LocalDate): List<RecurringRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: RecurringRuleEntity)

    @Query("UPDATE recurring_rules SET next_occurrence = :nextOccurrence, enabled = :enabled WHERE id = :id")
    suspend fun updateScheduleState(id: String, nextOccurrence: LocalDate, enabled: Boolean)
}
