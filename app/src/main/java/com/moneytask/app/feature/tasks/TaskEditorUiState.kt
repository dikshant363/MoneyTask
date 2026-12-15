package com.moneytask.app.feature.tasks

import androidx.compose.runtime.Immutable
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.RecurrenceFrequency
import com.moneytask.app.domain.model.ReminderOffset
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import java.time.LocalDate

@Immutable
data class TaskEditorUiState(
    val editingTaskId: String? = null,
    val isLoading: Boolean = true,
    val title: String = "",
    val description: String = "",
    val taskType: TaskType = TaskType.BILL,
    val amountInput: String = "",
    val dueDate: LocalDate = LocalDate.now(),
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: String? = null,
    val reminderOffset: ReminderOffset = ReminderOffset.ONE_DAY_BEFORE,
    val isRecurring: Boolean = false,
    val recurrenceFrequency: RecurrenceFrequency = RecurrenceFrequency.MONTHLY,
    val recurrenceIntervalInput: String = "1",
    val recurrenceEndDate: LocalDate? = null,
    val paidAmountPaise: Long = 0L,
    val formError: String? = null,
    val isSaving: Boolean = false,
    val savedSuccessfully: Boolean = false,
) {
    val isEditMode: Boolean get() = editingTaskId != null
    val requiresAmount: Boolean
        get() = taskType == TaskType.BILL || taskType == TaskType.PAYMENT || taskType == TaskType.SAVINGS
}
