package com.moneytask.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TaskWorkflowStatus
import java.time.LocalDate

@Entity(
    tableName = "money_tasks",
    foreignKeys = [
        ForeignKey(
            entity = RecurringRuleEntity::class,
            parentColumns = ["id"],
            childColumns = ["recurrence_rule_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["default_category_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["workflow_status", "due_date"]),
        Index(value = ["recurrence_rule_id"]),
        Index(value = ["default_category_id"]),
        Index(value = ["occurrence_key"], unique = true),
        Index(value = ["archived_at"]),
    ],
)
data class MoneyTaskEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "title")
    val title: String,
    @ColumnInfo(name = "description", defaultValue = "''")
    val description: String = "",
    @ColumnInfo(name = "task_type")
    val taskType: TaskType,
    @ColumnInfo(name = "expected_amount_paise")
    val expectedAmountPaise: Long? = null,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'")
    val currencyCode: String = "INR",
    @ColumnInfo(name = "due_date")
    val dueDate: LocalDate,
    @ColumnInfo(name = "reminder_at_millis")
    val reminderAtMillis: Long? = null,
    @ColumnInfo(name = "reminder_days_before")
    val reminderDaysBefore: Int? = null,
    @ColumnInfo(name = "use_exact_alarm", defaultValue = "0")
    val useExactAlarm: Boolean = false,
    @ColumnInfo(name = "last_reminded_stage")
    val lastRemindedStage: String? = null,
    @ColumnInfo(name = "priority", defaultValue = "'MEDIUM'")
    val priority: TaskPriority = TaskPriority.MEDIUM,
    @ColumnInfo(name = "workflow_status", defaultValue = "'PENDING'")
    val workflowStatus: TaskWorkflowStatus = TaskWorkflowStatus.PENDING,
    @ColumnInfo(name = "recurrence_rule_id")
    val recurrenceRuleId: String? = null,
    @ColumnInfo(name = "occurrence_key")
    val occurrenceKey: String? = null,
    @ColumnInfo(name = "default_category_id")
    val defaultCategoryId: String? = null,
    @ColumnInfo(name = "completed_at")
    val completedAt: Long? = null,
    @ColumnInfo(name = "archived_at")
    val archivedAt: Long? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)
