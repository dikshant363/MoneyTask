package com.moneytask.app.feature.tasks

import com.moneytask.app.ui.components.UiShellStateMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TasksViewModelTest {

    @Test
    fun `completed sample task preserves unpaid payment status`() {
        val vm = TasksViewModel()
        vm.selectMode(UiShellStateMode.SAMPLE_PREVIEW)
        vm.selectFilter(TaskFilterTab.COMPLETED)

        val completed = vm.uiState.value.visibleTasks
        assertTrue(completed.isNotEmpty())
        val completedBill = completed.first { it.expectedAmountPaise != null }
        assertTrue(completedBill.isTaskCompleted)
        assertEquals(PaymentStatusPreview.UNPAID, completedBill.paymentStatus)
    }

    @Test
    fun `empty mode returns zero tasks`() {
        val vm = TasksViewModel()
        assertEquals(UiShellStateMode.EMPTY, vm.uiState.value.mode)
        assertTrue(vm.uiState.value.visibleTasks.isEmpty())
    }
}
