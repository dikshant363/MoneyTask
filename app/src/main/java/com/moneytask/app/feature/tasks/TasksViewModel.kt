package com.moneytask.app.feature.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.formatting.PaiseParser
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.core.notifications.ReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderScheduler
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.PaymentStatus
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.model.TaskWorkflowStatus
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.TaskRepository
import com.moneytask.app.ui.components.AmountKeypadInput
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class TasksViewModel(
    private val taskRepository: TaskRepository,
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val reminderPreferencesRepository: ReminderPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
    private val clock: ClockProvider,
) : ViewModel() {

    private data class FilterState(
        val selectedFilter: TaskFilterTab = TaskFilterTab.PENDING,
        val searchQuery: String = "",
    )

    private val filterState = MutableStateFlow(FilterState())
    private val selectedTaskIdFlow = MutableStateFlow<String?>(null)
    private val _uiState = MutableStateFlow(TasksUiState())
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    private var latestAccounts = emptyList<com.moneytask.app.domain.model.Account>()
    private var latestExpenseCategories = emptyList<com.moneytask.app.domain.model.Category>()

    init {
        observeTasksData()
    }

    fun selectFilter(tab: TaskFilterTab) {
        filterState.update { it.copy(selectedFilter = tab) }
    }

    fun updateSearchQuery(query: String) {
        filterState.update { it.copy(searchQuery = query) }
    }

    fun clearActionMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }

    fun openTaskDetail(taskId: String) {
        selectedTaskIdFlow.value = taskId
    }

    fun dismissTaskDetail() {
        selectedTaskIdFlow.value = null
        _uiState.update { it.copy(selectedTaskDetail = null, selectedTaskPayments = emptyList()) }
    }

    fun toggleTaskCompletion(task: MoneyTask) {
        viewModelScope.launch {
            if (task.workflowStatus == TaskWorkflowStatus.CANCELLED) {
                when (val res = taskRepository.reopenTask(task.id)) {
                    is AppResult.Success -> {
                        reminderScheduler.triggerImmediateReconciliation()
                        _uiState.update { it.copy(actionMessage = "Task reopened") }
                    }
                    is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
                }
                return@launch
            }
            val nextCompleted = task.workflowStatus != TaskWorkflowStatus.COMPLETED
            when (val res = taskRepository.setTaskCompleted(task.id, nextCompleted)) {
                is AppResult.Success -> {
                    if (nextCompleted) {
                        reminderScheduler.cancelForTask(task.id)
                    } else {
                        reminderScheduler.scheduleOrCancelForTask(task.copy(workflowStatus = TaskWorkflowStatus.PENDING))
                    }
                    _uiState.update {
                        it.copy(
                            actionMessage = if (nextCompleted) {
                                "Task marked completed (payment status remains independent)"
                            } else {
                                "Task reopened"
                            },
                        )
                    }
                }
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
            }
        }
    }

    fun cancelTask(taskId: String) {
        viewModelScope.launch {
            when (val res = taskRepository.cancelTask(taskId)) {
                is AppResult.Success -> {
                    reminderScheduler.cancelForTask(taskId)
                    _uiState.update {
                        it.copy(actionMessage = "Task cancelled; linked payment history preserved")
                    }
                }
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
            }
        }
    }

    fun reopenTask(taskId: String) {
        viewModelScope.launch {
            when (val res = taskRepository.reopenTask(taskId)) {
                is AppResult.Success -> {
                    reminderScheduler.triggerImmediateReconciliation()
                    _uiState.update { it.copy(actionMessage = "Task reopened") }
                }
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
            }
        }
    }

    fun setTaskArchived(taskId: String, archived: Boolean) {
        viewModelScope.launch {
            when (val res = taskRepository.setTaskArchived(taskId, archived)) {
                is AppResult.Success -> {
                    if (archived) {
                        reminderScheduler.cancelForTask(taskId)
                        dismissTaskDetail()
                    } else {
                        reminderScheduler.triggerImmediateReconciliation()
                    }
                    _uiState.update {
                        it.copy(actionMessage = if (archived) "Task archived" else "Task restored from archive")
                    }
                }
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
            }
        }
    }

    fun openPaymentSheet(task: MoneyTask) {
        if (latestAccounts.isEmpty()) {
            _uiState.update {
                it.copy(actionMessage = "Create an active account first before recording a payment.")
            }
            return
        }
        val remaining = task.remainingAmountPaise
        if (remaining <= 0L) {
            _uiState.update { it.copy(actionMessage = "This task is already fully paid.") }
            return
        }
        if (task.taskType == TaskType.SAVINGS && latestAccounts.size < 2) {
            _uiState.update {
                it.copy(actionMessage = "Savings task transfers require at least two active accounts.")
            }
            return
        }

        val defaultSource = latestAccounts.firstOrNull { it.accountType != AccountType.SAVINGS }?.id
            ?: latestAccounts.first().id
        val defaultDestSavings = if (task.taskType == TaskType.SAVINGS) {
            latestAccounts.firstOrNull { it.id != defaultSource && it.accountType == AccountType.SAVINGS }?.id
                ?: latestAccounts.firstOrNull { it.id != defaultSource }?.id
        } else {
            null
        }
        val defaultCategoryId = task.defaultCategoryId
            ?.takeIf { id -> latestExpenseCategories.any { it.id == id } }
            ?: latestExpenseCategories.firstOrNull()?.id

        val initialDecimal = BigDecimal.valueOf(remaining, 2).stripTrailingZeros().toPlainString()
        _uiState.update {
            it.copy(
                paymentDraft = TaskPaymentDraftState(
                    task = task,
                    amountInput = initialDecimal,
                    parsedPaise = remaining,
                    accountId = defaultSource,
                    toAccountId = defaultDestSavings,
                    categoryId = defaultCategoryId,
                    paymentMethod = if (task.taskType == TaskType.SAVINGS) PaymentMethod.BANK_TRANSFER else PaymentMethod.UPI,
                    description = task.title,
                    transactionDate = clock.today(),
                    accounts = latestAccounts,
                    expenseCategories = latestExpenseCategories,
                ),
            )
        }
    }

    fun dismissPaymentSheet() {
        _uiState.update { it.copy(paymentDraft = null) }
    }

    fun onPaymentDigit(digit: Char) = updatePaymentAmount { AmountKeypadInput.appendDigit(it, digit) }
    fun onPaymentDecimal() = updatePaymentAmount { AmountKeypadInput.appendDecimalPoint(it) }
    fun onPaymentBackspace() = updatePaymentAmount { AmountKeypadInput.backspace(it) }
    fun onPaymentClearAmount() = updatePaymentAmount { "" }

    fun setQuickPaymentFraction(numerator: Long, denominator: Long) {
        val draft = _uiState.value.paymentDraft ?: return
        val remaining = draft.task.remainingAmountPaise
        val targetPaise = ((remaining * numerator) / denominator).coerceAtLeast(1L)
        val text = BigDecimal.valueOf(targetPaise, 2).stripTrailingZeros().toPlainString()
        _uiState.update {
            it.copy(
                paymentDraft = draft.copy(
                    amountInput = text,
                    parsedPaise = targetPaise,
                    errorMessage = null,
                ),
            )
        }
    }

    private fun updatePaymentAmount(transform: (String) -> String) {
        _uiState.update { state ->
            val draft = state.paymentDraft ?: return@update state
            val next = transform(draft.amountInput)
            val parsed = if (next.isEmpty() || next == "0.") {
                null
            } else {
                when (val res = PaiseParser.parse(next)) {
                    is PaiseParser.ParseResult.Valid -> res.paise
                    is PaiseParser.ParseResult.Invalid -> null
                }
            }
            state.copy(
                paymentDraft = draft.copy(
                    amountInput = next,
                    parsedPaise = parsed,
                    errorMessage = null,
                ),
            )
        }
    }

    fun updatePaymentDraft(
        accountId: String? = null,
        toAccountId: String? = null,
        categoryId: String? = null,
        paymentMethod: PaymentMethod? = null,
        upiReference: String? = null,
        description: String? = null,
        transactionDate: LocalDate? = null,
    ) {
        _uiState.update { state ->
            val draft = state.paymentDraft ?: return@update state
            state.copy(
                paymentDraft = draft.copy(
                    accountId = accountId ?: draft.accountId,
                    toAccountId = toAccountId ?: draft.toAccountId,
                    categoryId = categoryId ?: draft.categoryId,
                    paymentMethod = paymentMethod ?: draft.paymentMethod,
                    upiReference = upiReference ?: draft.upiReference,
                    description = description ?: draft.description,
                    transactionDate = transactionDate ?: draft.transactionDate,
                    errorMessage = null,
                ),
            )
        }
    }

    fun submitTaskPayment() {
        val draft = _uiState.value.paymentDraft ?: return
        if (draft.isSubmitting) return

        val amountPaise = when (val res = PaiseParser.parse(draft.amountInput)) {
            is PaiseParser.ParseResult.Valid -> res.paise
            is PaiseParser.ParseResult.Invalid -> {
                _uiState.update {
                    it.copy(paymentDraft = draft.copy(errorMessage = res.reason))
                }
                return
            }
        }
        val remaining = draft.task.remainingAmountPaise
        if (amountPaise > remaining) {
            _uiState.update {
                it.copy(
                    paymentDraft = draft.copy(
                        errorMessage = "Payment exceeds remaining balance",
                    ),
                )
            }
            return
        }
        val sourceAccountId = draft.accountId
        if (sourceAccountId.isNullOrBlank()) {
            _uiState.update { it.copy(paymentDraft = draft.copy(errorMessage = "Select a source account")) }
            return
        }
        val isSavings = draft.task.taskType == TaskType.SAVINGS
        if (isSavings && (draft.toAccountId.isNullOrBlank() || draft.toAccountId == sourceAccountId)) {
            _uiState.update {
                it.copy(paymentDraft = draft.copy(errorMessage = "Select a distinct destination savings account"))
            }
            return
        }
        val catId = draft.categoryId ?: draft.expenseCategories.firstOrNull()?.id.orEmpty()
        if (!isSavings && catId.isBlank()) {
            _uiState.update { it.copy(paymentDraft = draft.copy(errorMessage = "Select an expense category")) }
            return
        }

        _uiState.update { it.copy(paymentDraft = draft.copy(isSubmitting = true, errorMessage = null)) }
        viewModelScope.launch {
            val result = taskRepository.recordTaskPayment(
                taskId = draft.task.id,
                accountId = sourceAccountId,
                categoryId = catId,
                paymentAmountPaise = amountPaise,
                transactionDate = draft.transactionDate,
                description = draft.description,
                paymentMethod = draft.paymentMethod,
                upiReference = draft.upiReference.takeIf { it.isNotBlank() },
                toAccountId = if (isSavings) draft.toAccountId else null,
            )
            when (result) {
                is AppResult.Success -> {
                    reminderScheduler.triggerImmediateReconciliation()
                    _uiState.update {
                        it.copy(
                            paymentDraft = null,
                            actionMessage = "Payment recorded & linked to task",
                        )
                    }
                }
                is AppResult.Error -> {
                    _uiState.update { state ->
                        state.copy(
                            paymentDraft = state.paymentDraft?.copy(
                                isSubmitting = false,
                                errorMessage = result.message,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun voidLinkedPayment(transactionId: String, reason: String) {
        viewModelScope.launch {
            when (val res = taskRepository.voidLinkedPaymentTransaction(transactionId, reason)) {
                is AppResult.Success -> {
                    reminderScheduler.triggerImmediateReconciliation()
                    _uiState.update {
                        it.copy(actionMessage = "Linked payment voided; remaining task balance recalculated")
                    }
                }
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
            }
        }
    }

    fun setRecurringRuleEnabled(ruleId: String, enabled: Boolean) {
        viewModelScope.launch {
            when (val res = taskRepository.setRecurringRuleEnabled(ruleId, enabled)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(actionMessage = if (enabled) "Recurring schedule resumed" else "Recurring schedule paused")
                }
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
            }
        }
    }

    fun deleteRecurringRule(ruleId: String) {
        viewModelScope.launch {
            when (val res = taskRepository.deleteRecurringRule(ruleId)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(actionMessage = "Recurring rule deleted; past task occurrences preserved")
                }
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
            }
        }
    }

    fun materializeRecurringTasksNow() {
        viewModelScope.launch {
            when (val res = taskRepository.materializeDueRecurringTasks(upToDate = null)) {
                is AppResult.Success -> {
                    reminderScheduler.triggerImmediateReconciliation()
                    _uiState.update {
                        it.copy(
                            actionMessage = if (res.value > 0) {
                                "Generated ${res.value} due recurring task(s)"
                            } else {
                                "All recurring schedules are up to date"
                            },
                        )
                    }
                }
                is AppResult.Error -> _uiState.update { it.copy(actionMessage = res.message) }
            }
        }
    }

    private fun observeTasksData() {
        viewModelScope.launch {
            val detailPaymentsFlow = selectedTaskIdFlow.flatMapLatest { taskId ->
                if (taskId == null) flowOf(emptyList()) else taskRepository.observeTaskPayments(taskId)
            }

            combine(
                filterState,
                taskRepository.observeTasks(includeArchived = true),
                accountRepository.observeActiveAccounts(),
                categoryRepository.observeActiveCategories(null),
                taskRepository.observeRecurringRules(),
                reminderPreferencesRepository.observePreferences(),
                detailPaymentsFlow,
                selectedTaskIdFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val criteria = values[0] as FilterState
                @Suppress("UNCHECKED_CAST")
                val allTasks = values[1] as List<MoneyTask>
                @Suppress("UNCHECKED_CAST")
                val accounts = values[2] as List<com.moneytask.app.domain.model.Account>
                @Suppress("UNCHECKED_CAST")
                val categories = values[3] as List<com.moneytask.app.domain.model.Category>
                @Suppress("UNCHECKED_CAST")
                val rules = values[4] as List<com.moneytask.app.domain.model.RecurringRule>
                val prefs = values[5] as ReminderPreferences
                @Suppress("UNCHECKED_CAST")
                val detailPayments = values[6] as List<com.moneytask.app.domain.model.TaskPaymentDetail>
                val selectedId = values[7] as String?

                latestAccounts = accounts
                latestExpenseCategories = categories.filter { it.categoryType == CategoryType.EXPENSE }
                val catMap = categories.associate { it.id to it.name }
                val today = clock.today()

                val activeNonArchived = allTasks.filter { !it.isArchived }
                val pendingActive = activeNonArchived.filter { it.workflowStatus == TaskWorkflowStatus.PENDING }
                val overdueCount = pendingActive.count { it.dueDate.isBefore(today) }
                val todayCount = pendingActive.count { it.dueDate == today }
                val upcomingCount = pendingActive.count { it.dueDate.isAfter(today) }
                val pendingUnpaidTotal = pendingActive
                    .filter { it.paymentStatus == PaymentStatus.UNPAID || it.paymentStatus == PaymentStatus.PARTIALLY_PAID }
                    .sumOf { it.remainingAmountPaise }

                val query = criteria.searchQuery.trim().lowercase()
                fun matchesQuery(task: MoneyTask): Boolean = query.isEmpty() ||
                    task.title.lowercase().contains(query) ||
                    task.description.lowercase().contains(query)

                fun toRow(task: MoneyTask): TaskDisplayRow = TaskDisplayRow(
                    task = task,
                    categoryName = task.defaultCategoryId?.let { catMap[it] },
                    isOverdue = !task.isArchived && task.workflowStatus == TaskWorkflowStatus.PENDING && task.dueDate.isBefore(today),
                    isDueToday = !task.isArchived && task.workflowStatus == TaskWorkflowStatus.PENDING && task.dueDate == today,
                )

                val filteredRows = when (criteria.selectedFilter) {
                    TaskFilterTab.PENDING -> pendingActive.filter(::matchesQuery).map(::toRow)
                    TaskFilterTab.OVERDUE -> pendingActive.filter { it.dueDate.isBefore(today) && matchesQuery(it) }.map(::toRow)
                    TaskFilterTab.TODAY -> pendingActive.filter { it.dueDate == today && matchesQuery(it) }.map(::toRow)
                    TaskFilterTab.UPCOMING -> pendingActive.filter { it.dueDate.isAfter(today) && matchesQuery(it) }.map(::toRow)
                    TaskFilterTab.COMPLETED -> activeNonArchived
                        .filter { it.workflowStatus == TaskWorkflowStatus.COMPLETED && matchesQuery(it) }
                        .map(::toRow)
                    TaskFilterTab.ALL -> activeNonArchived.filter(::matchesQuery).map(::toRow)
                    TaskFilterTab.ARCHIVED -> allTasks.filter { it.isArchived && matchesQuery(it) }.map(::toRow)
                }

                val sections = buildSections(criteria.selectedFilter, filteredRows)
                val selectedDetail = selectedId?.let { id ->
                    allTasks.firstOrNull { it.id == id }?.let(::toRow)
                }

                _uiState.value.copy(
                    isLoading = false,
                    errorMessage = null,
                    searchQuery = criteria.searchQuery,
                    selectedFilter = criteria.selectedFilter,
                    overdueCount = overdueCount,
                    todayCount = todayCount,
                    upcomingCount = upcomingCount,
                    pendingUnpaidTotalPaise = pendingUnpaidTotal,
                    sections = sections,
                    visibleCount = filteredRows.size,
                    selectedTaskDetail = selectedDetail,
                    selectedTaskPayments = detailPayments,
                    recurringRules = rules,
                    reminderPreferences = prefs,
                )
            }
                .catch { t ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = t.message ?: "Unable to load money tasks",
                        )
                    }
                }
                .collect { next -> _uiState.value = next }
        }
    }

    private fun buildSections(
        tab: TaskFilterTab,
        rows: List<TaskDisplayRow>,
    ): List<TaskSectionGroup> {
        if (rows.isEmpty()) return emptyList()
        return when (tab) {
            TaskFilterTab.PENDING, TaskFilterTab.ALL -> {
                val overdue = rows.filter { it.isOverdue }
                val today = rows.filter { it.isDueToday }
                val upcoming = rows.filter {
                    !it.task.isArchived && it.task.workflowStatus == TaskWorkflowStatus.PENDING && !it.isOverdue && !it.isDueToday
                }
                val completed = rows.filter { it.task.workflowStatus == TaskWorkflowStatus.COMPLETED }
                val cancelled = rows.filter { it.task.workflowStatus == TaskWorkflowStatus.CANCELLED }
                buildList {
                    if (overdue.isNotEmpty()) add(TaskSectionGroup("overdue", "Overdue (${overdue.size})", overdue))
                    if (today.isNotEmpty()) add(TaskSectionGroup("today", "Due Today (${today.size})", today))
                    if (upcoming.isNotEmpty()) add(TaskSectionGroup("upcoming", "Upcoming (${upcoming.size})", upcoming))
                    if (completed.isNotEmpty()) add(TaskSectionGroup("completed", "Completed (${completed.size})", completed))
                    if (cancelled.isNotEmpty()) add(TaskSectionGroup("cancelled", "Cancelled (${cancelled.size})", cancelled))
                }
            }
            else -> listOf(TaskSectionGroup(tab.name.lowercase(), "${tab.label} (${rows.size})", rows))
        }
    }
}
