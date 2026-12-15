package com.moneytask.app.feature.tasks

import androidx.compose.runtime.Immutable
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.RecurringRule
import com.moneytask.app.domain.model.TaskPaymentDetail
import java.time.LocalDate

enum class TaskFilterTab(val label: String) {
    PENDING("Pending"),
    OVERDUE("Overdue"),
    TODAY("Today"),
    UPCOMING("Upcoming"),
    COMPLETED("Completed"),
    ALL("All"),
    ARCHIVED("Archived"),
}

@Immutable
data class TaskDisplayRow(
    val task: MoneyTask,
    val categoryName: String?,
    val isOverdue: Boolean,
    val isDueToday: Boolean,
)

@Immutable
data class TaskSectionGroup(
    val key: String,
    val title: String,
    val items: List<TaskDisplayRow>,
)

@Immutable
data class TaskPaymentDraftState(
    val task: MoneyTask,
    val amountInput: String,
    val parsedPaise: Long?,
    val accountId: String?,
    val toAccountId: String?,
    val categoryId: String?,
    val paymentMethod: PaymentMethod = PaymentMethod.UPI,
    val upiReference: String = "",
    val description: String = "",
    val transactionDate: LocalDate,
    val accounts: List<Account> = emptyList(),
    val expenseCategories: List<Category> = emptyList(),
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

@Immutable
data class TasksUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val actionMessage: String? = null,
    val searchQuery: String = "",
    val selectedFilter: TaskFilterTab = TaskFilterTab.PENDING,
    val overdueCount: Int = 0,
    val todayCount: Int = 0,
    val upcomingCount: Int = 0,
    val pendingUnpaidTotalPaise: Long = 0L,
    val sections: List<TaskSectionGroup> = emptyList(),
    val visibleCount: Int = 0,
    val selectedTaskDetail: TaskDisplayRow? = null,
    val selectedTaskPayments: List<TaskPaymentDetail> = emptyList(),
    val paymentDraft: TaskPaymentDraftState? = null,
    val recurringRules: List<RecurringRule> = emptyList(),
    val reminderPreferences: ReminderPreferences = ReminderPreferences(),
)
