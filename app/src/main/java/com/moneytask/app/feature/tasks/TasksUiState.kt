package com.moneytask.app.feature.tasks

import androidx.compose.runtime.Immutable
import com.moneytask.app.ui.components.UiShellStateMode

enum class TaskFilterTab(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    COMPLETED("Completed"),
}

enum class PaymentStatusPreview {
    UNPAID,
    PARTIALLY_PAID,
    PAID,
    NOT_MONETARY,
}

@Immutable
data class TaskPreviewItem(
    val id: String,
    val title: String,
    val taskTypeLabel: String,
    val dueDateLabel: String,
    val expectedAmountPaise: Long?,
    val paidAmountPaise: Long,
    val isTaskCompleted: Boolean,
    val paymentStatus: PaymentStatusPreview,
)

@Immutable
data class TasksUiState(
    val mode: UiShellStateMode = UiShellStateMode.EMPTY,
    val selectedFilter: TaskFilterTab = TaskFilterTab.ALL,
    val tasks: List<TaskPreviewItem> = emptyList(),
) {
    val visibleTasks: List<TaskPreviewItem>
        get() = when (selectedFilter) {
            TaskFilterTab.ALL -> tasks
            TaskFilterTab.PENDING -> tasks.filter { !it.isTaskCompleted }
            TaskFilterTab.COMPLETED -> tasks.filter { it.isTaskCompleted }
        }
}
