package com.moneytask.app.feature.tasks

import androidx.lifecycle.ViewModel
import com.moneytask.app.ui.components.UiShellStateMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class TasksViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(TasksUiState())
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    fun selectFilter(filter: TaskFilterTab) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun selectMode(mode: UiShellStateMode) {
        _uiState.update { current ->
            when (mode) {
                UiShellStateMode.EMPTY -> current.copy(mode = mode, tasks = emptyList())
                UiShellStateMode.SAMPLE_PREVIEW -> current.copy(
                    mode = mode,
                    tasks = listOf(
                        TaskPreviewItem(
                            id = "sample-1",
                            title = "Electricity Bill",
                            taskTypeLabel = "Bill",
                            dueDateLabel = "Due 16 Dec",
                            expectedAmountPaise = 245_000L,
                            paidAmountPaise = 0L,
                            isTaskCompleted = false,
                            paymentStatus = PaymentStatusPreview.UNPAID,
                        ),
                        TaskPreviewItem(
                            id = "sample-2",
                            title = "Credit Card Statement",
                            taskTypeLabel = "Payment",
                            dueDateLabel = "Due 19 Dec",
                            expectedAmountPaise = 1_500_000L,
                            paidAmountPaise = 500_000L,
                            isTaskCompleted = false,
                            paymentStatus = PaymentStatusPreview.PARTIALLY_PAID,
                        ),
                        TaskPreviewItem(
                            id = "sample-3",
                            title = "Verify Rent Invoice (Checked off)",
                            taskTypeLabel = "Bill",
                            dueDateLabel = "Due 20 Dec",
                            expectedAmountPaise = 1_800_000L,
                            paidAmountPaise = 0L,
                            isTaskCompleted = true,
                            paymentStatus = PaymentStatusPreview.UNPAID,
                        ),
                        TaskPreviewItem(
                            id = "sample-4",
                            title = "Weekly Expense Review",
                            taskTypeLabel = "Review",
                            dueDateLabel = "Due Sunday",
                            expectedAmountPaise = null,
                            paidAmountPaise = 0L,
                            isTaskCompleted = true,
                            paymentStatus = PaymentStatusPreview.NOT_MONETARY,
                        ),
                    ),
                )
                UiShellStateMode.LOADING,
                UiShellStateMode.ERROR,
                -> current.copy(mode = mode)
            }
        }
    }
}
