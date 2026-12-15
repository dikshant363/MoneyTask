package com.moneytask.app.feature.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.formatting.PaiseParser
import com.moneytask.app.core.notifications.ReminderScheduler
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.RecurrenceFrequency
import com.moneytask.app.domain.model.RecurringRule
import com.moneytask.app.domain.model.ReminderOffset
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.TaskRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

class TaskEditorViewModel(
    private val taskRepository: TaskRepository,
    private val categoryRepository: CategoryRepository,
    private val reminderScheduler: ReminderScheduler,
    private val clock: ClockProvider,
    private val editingTaskId: String? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TaskEditorUiState(
            editingTaskId = editingTaskId,
            dueDate = clock.today(),
        ),
    )
    val uiState: StateFlow<TaskEditorUiState> = _uiState.asStateFlow()

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val expenseCats = categoryRepository.observeActiveCategories(CategoryType.EXPENSE).first()
            if (editingTaskId != null) {
                val existing = taskRepository.observeTasks(includeArchived = true)
                    .first()
                    .firstOrNull { it.id == editingTaskId }
                if (existing == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            categories = expenseCats,
                            formError = "Task not found",
                        )
                    }
                    return@launch
                }
                val amountText = existing.expectedAmountPaise?.let {
                    BigDecimal.valueOf(it, 2).stripTrailingZeros().toPlainString()
                }.orEmpty()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        title = existing.title,
                        description = existing.description,
                        taskType = existing.taskType,
                        amountInput = amountText,
                        dueDate = existing.dueDate,
                        priority = existing.priority,
                        categories = expenseCats,
                        selectedCategoryId = existing.defaultCategoryId,
                        reminderOffset = ReminderOffset.fromDaysBefore(existing.reminderDaysBefore),
                        paidAmountPaise = existing.paidAmountPaise,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        categories = expenseCats,
                        selectedCategoryId = expenseCats.firstOrNull()?.id,
                    )
                }
            }
        }
    }

    fun updateTitle(title: String) = _uiState.update { it.copy(title = title, formError = null) }
    fun updateDescription(desc: String) = _uiState.update { it.copy(description = desc, formError = null) }
    fun selectTaskType(type: TaskType) = _uiState.update { it.copy(taskType = type, formError = null) }
    fun updateAmountInput(input: String) = _uiState.update { it.copy(amountInput = input, formError = null) }
    fun selectDueDate(date: LocalDate) = _uiState.update { it.copy(dueDate = date, formError = null) }
    fun selectPriority(priority: TaskPriority) = _uiState.update { it.copy(priority = priority) }
    fun selectCategory(categoryId: String?) = _uiState.update { it.copy(selectedCategoryId = categoryId) }
    fun selectReminderOffset(offset: ReminderOffset) = _uiState.update { it.copy(reminderOffset = offset) }
    fun setRecurring(enabled: Boolean) = _uiState.update { it.copy(isRecurring = enabled, formError = null) }
    fun selectRecurrenceFrequency(freq: RecurrenceFrequency) = _uiState.update { it.copy(recurrenceFrequency = freq) }
    fun updateRecurrenceInterval(input: String) = _uiState.update { it.copy(recurrenceIntervalInput = input, formError = null) }
    fun selectRecurrenceEndDate(date: LocalDate?) = _uiState.update { it.copy(recurrenceEndDate = date, formError = null) }

    fun save() {
        val current = _uiState.value
        if (current.isSaving) return

        val trimmedTitle = current.title.trim()
        if (trimmedTitle.isEmpty()) {
            _uiState.update { it.copy(formError = "Task title is required") }
            return
        }

        val amountPaise: Long? = if (current.amountInput.isBlank()) {
            if (current.requiresAmount) {
                _uiState.update {
                    it.copy(formError = "${current.taskType.label} tasks require an expected amount")
                }
                return
            }
            null
        } else {
            when (val res = PaiseParser.parse(current.amountInput, allowZero = false)) {
                is PaiseParser.ParseResult.Valid -> res.paise
                is PaiseParser.ParseResult.Invalid -> {
                    _uiState.update { it.copy(formError = res.reason) }
                    return
                }
            }
        }

        if (current.paidAmountPaise > 0L && (amountPaise == null || amountPaise < current.paidAmountPaise)) {
            _uiState.update { it.copy(formError = "Expected amount cannot be lower than already-paid amount") }
            return
        }

        val interval = if (current.isRecurring && !current.isEditMode) {
            val parsed = current.recurrenceIntervalInput.trim().toIntOrNull()
            if (parsed == null || parsed < 1) {
                _uiState.update { it.copy(formError = "Recurrence interval must be at least 1") }
                return
            }
            if (current.recurrenceEndDate != null && current.recurrenceEndDate.isBefore(current.dueDate)) {
                _uiState.update { it.copy(formError = "Recurrence end date cannot be before start due date") }
                return
            }
            parsed
        } else {
            1
        }

        _uiState.update { it.copy(isSaving = true, formError = null) }
        viewModelScope.launch {
            val resolvedCategoryId = if (current.taskType == TaskType.SAVINGS) null else current.selectedCategoryId
            val result: AppResult<Unit> = if (current.editingTaskId != null) {
                when (
                    val res = taskRepository.updateTask(
                        taskId = current.editingTaskId,
                        title = trimmedTitle,
                        description = current.description,
                        taskType = current.taskType,
                        expectedAmountPaise = amountPaise,
                        dueDate = current.dueDate,
                        priority = current.priority,
                        defaultCategoryId = resolvedCategoryId,
                        reminderDaysBefore = current.reminderOffset.daysBefore,
                    )
                ) {
                    is AppResult.Success -> {
                        reminderScheduler.scheduleOrCancelForTask(res.value)
                        AppResult.Success(Unit)
                    }
                    is AppResult.Error -> AppResult.Error(res.message, res.cause)
                }
            } else if (current.isRecurring) {
                // Save recurring rule and materialize due occurrences through the recurring engine (never ad-hoc UI duplication)
                val rule = RecurringRule(
                    id = UUID.randomUUID().toString(),
                    title = trimmedTitle,
                    description = current.description.trim(),
                    taskType = current.taskType,
                    expectedAmountPaise = amountPaise,
                    priority = current.priority,
                    defaultCategoryId = resolvedCategoryId,
                    frequency = current.recurrenceFrequency,
                    interval = interval,
                    startDate = current.dueDate,
                    nextOccurrence = current.dueDate,
                    endDate = current.recurrenceEndDate,
                    timezone = clock.zoneId().id,
                    enabled = true,
                    reminderDaysBefore = current.reminderOffset.daysBefore,
                )
                when (val saveRuleRes = taskRepository.saveRecurringRule(rule)) {
                    is AppResult.Success -> {
                        // Materialize up to today + 30 days? Or up to max(today, dueDate) so the scheduled dueDate task appears if due <= today,
                        // or materialize up to maxOf(clock.today(), current.dueDate) so the immediate first task is visible & inspectable!
                        val cutoff = maxOf(clock.today(), current.dueDate)
                        when (val matRes = taskRepository.materializeDueRecurringTasks(cutoff)) {
                            is AppResult.Success -> {
                                reminderScheduler.triggerImmediateReconciliation()
                                AppResult.Success(Unit)
                            }
                            is AppResult.Error -> AppResult.Error(matRes.message, matRes.cause)
                        }
                    }
                    is AppResult.Error -> AppResult.Error(saveRuleRes.message, saveRuleRes.cause)
                }
            } else {
                when (
                    val res = taskRepository.createTask(
                        title = trimmedTitle,
                        description = current.description,
                        taskType = current.taskType,
                        expectedAmountPaise = amountPaise,
                        dueDate = current.dueDate,
                        priority = current.priority,
                        defaultCategoryId = resolvedCategoryId,
                        reminderDaysBefore = current.reminderOffset.daysBefore,
                    )
                ) {
                    is AppResult.Success -> {
                        reminderScheduler.scheduleOrCancelForTask(res.value)
                        AppResult.Success(Unit)
                    }
                    is AppResult.Error -> AppResult.Error(res.message, res.cause)
                }
            }

            when (result) {
                is AppResult.Success -> _uiState.update { it.copy(isSaving = false, savedSuccessfully = true) }
                is AppResult.Error -> _uiState.update { it.copy(isSaving = false, formError = result.message) }
            }
        }
    }
}
