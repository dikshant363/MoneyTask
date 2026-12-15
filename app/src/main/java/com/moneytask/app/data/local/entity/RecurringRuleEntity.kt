package com.moneytask.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.moneytask.app.domain.model.RecurrenceFrequency
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import java.time.LocalDate

@Entity(
    tableName = "recurring_rules",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["default_category_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["enabled", "next_occurrence"]),
        Index(value = ["default_category_id"]),
    ],
)
data class RecurringRuleEntity(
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
    @ColumnInfo(name = "priority", defaultValue = "'MEDIUM'")
    val priority: TaskPriority = TaskPriority.MEDIUM,
    @ColumnInfo(name = "default_category_id")
    val defaultCategoryId: String? = null,
    @ColumnInfo(name = "frequency")
    val frequency: RecurrenceFrequency,
    @ColumnInfo(name = "interval", defaultValue = "1")
    val interval: Int = 1,
    @ColumnInfo(name = "start_date")
    val startDate: LocalDate,
    @ColumnInfo(name = "next_occurrence")
    val nextOccurrence: LocalDate,
    @ColumnInfo(name = "end_date")
    val endDate: LocalDate? = null,
    @ColumnInfo(name = "timezone")
    val timezone: String,
    @ColumnInfo(name = "enabled", defaultValue = "1")
    val enabled: Boolean = true,
    @ColumnInfo(name = "reminder_days_before")
    val reminderDaysBefore: Int? = null,
)
