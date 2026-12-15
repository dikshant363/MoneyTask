package com.moneytask.app.feature.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.moneytask.app.domain.model.RecurrenceFrequency
import com.moneytask.app.domain.model.ReminderOffset
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorScreen(
    state: TaskEditorUiState,
    onUpdateTitle: (String) -> Unit,
    onUpdateDescription: (String) -> Unit,
    onSelectTaskType: (TaskType) -> Unit,
    onUpdateAmountInput: (String) -> Unit,
    onSelectDueDate: (LocalDate) -> Unit,
    onSelectPriority: (TaskPriority) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onSelectReminderOffset: (ReminderOffset) -> Unit,
    onSetRecurring: (Boolean) -> Unit,
    onSelectFrequency: (RecurrenceFrequency) -> Unit,
    onUpdateInterval: (String) -> Unit,
    onSelectEndDate: (LocalDate?) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    var showDueDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(state.savedSuccessfully) {
        if (state.savedSuccessfully) onCancel()
    }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = if (state.isEditMode) "Edit Money Task" else "New Money Task",
            subtitle = "Completion stays separate from ledger payment",
            navigationIcon = {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.semantics { contentDescription = "Cancel task editor" },
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
            },
        )

        if (state.isLoading) {
            Column(modifier = Modifier.padding(spacing.screenHorizontal)) {
                LoadingStateView("Loading task details...")
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = spacing.screenHorizontal,
                end = spacing.screenHorizontal,
                top = spacing.sm,
                bottom = spacing.xxxl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            item {
                MoneyTaskCard {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        OutlinedTextField(
                            value = state.title,
                            onValueChange = onUpdateTitle,
                            enabled = !state.isSaving,
                            singleLine = true,
                            label = { Text("Task title") },
                            placeholder = { Text("e.g., BESCOM Electricity Bill") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = state.description,
                            onValueChange = onUpdateDescription,
                            enabled = !state.isSaving,
                            minLines = 2,
                            maxLines = 3,
                            label = { Text("Notes / description (optional)") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "Task Type")
                Spacer(modifier = Modifier.padding(top = spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    TaskType.entries.forEach { type ->
                        FilterChip(
                            selected = state.taskType == type,
                            onClick = { onSelectTaskType(type) },
                            label = { Text(type.label) },
                        )
                    }
                }
            }

            item {
                MoneyTaskCard {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        OutlinedTextField(
                            value = state.amountInput,
                            onValueChange = onUpdateAmountInput,
                            enabled = !state.isSaving,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            label = {
                                Text(
                                    if (state.requiresAmount) {
                                        "Expected amount (₹, required)"
                                    } else {
                                        "Expected amount (₹, optional)"
                                    },
                                )
                            },
                            placeholder = { Text("0.00") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (state.taskType == TaskType.SAVINGS) {
                            Text(
                                text = "Payments on Savings tasks record account transfers without inflating monthly expenses.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (state.taskType != TaskType.SAVINGS && state.categories.isNotEmpty()) {
                item {
                    SectionHeader(title = "Default Expense Category")
                    Spacer(modifier = Modifier.padding(top = spacing.xs))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                    ) {
                        FilterChip(
                            selected = state.selectedCategoryId == null,
                            onClick = { onSelectCategory(null) },
                            label = { Text("None") },
                        )
                        state.categories.forEach { category ->
                            FilterChip(
                                selected = state.selectedCategoryId == category.id,
                                onClick = { onSelectCategory(category.id) },
                                label = { Text(category.name) },
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "Due Date & Priority")
                Spacer(modifier = Modifier.padding(top = spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    val today = LocalDate.now()
                    FilterChip(
                        selected = state.dueDate == today,
                        onClick = { onSelectDueDate(today) },
                        label = { Text("Today") },
                    )
                    FilterChip(
                        selected = state.dueDate == today.plusDays(1),
                        onClick = { onSelectDueDate(today.plusDays(1)) },
                        label = { Text("Tomorrow") },
                    )
                    FilterChip(
                        selected = state.dueDate == today.plusDays(7),
                        onClick = { onSelectDueDate(today.plusDays(7)) },
                        label = { Text("+7 days") },
                    )
                    OutlinedButton(
                        onClick = { showDueDatePicker = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                        Spacer(modifier = Modifier.padding(horizontal = spacing.xs))
                        Text(state.dueDate.format(dateFormatter))
                    }
                }
                Spacer(modifier = Modifier.padding(top = spacing.sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    TaskPriority.entries.forEach { p ->
                        FilterChip(
                            selected = state.priority == p,
                            onClick = { onSelectPriority(p) },
                            label = { Text(p.label) },
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "Local Reminder (WorkManager)")
                Spacer(modifier = Modifier.padding(top = spacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    ReminderOffset.entries.forEach { offset ->
                        FilterChip(
                            selected = state.reminderOffset == offset,
                            onClick = { onSelectReminderOffset(offset) },
                            label = { Text(offset.label) },
                        )
                    }
                }
                Text(
                    text = "Uses WorkManager deferrable background reminders (exact wall-clock delivery may vary under battery saver).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!state.isEditMode) {
                item {
                    MoneyTaskCard {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Recurring schedule", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Generates due tasks idempotently without auto-posting money.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.isRecurring,
                                    onCheckedChange = onSetRecurring,
                                )
                            }

                            if (state.isRecurring) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                                ) {
                                    RecurrenceFrequency.entries.forEach { freq ->
                                        FilterChip(
                                            selected = state.recurrenceFrequency == freq,
                                            onClick = { onSelectFrequency(freq) },
                                            label = { Text(freq.label) },
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = state.recurrenceIntervalInput,
                                    onValueChange = onUpdateInterval,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    label = { Text("Repeat every N periods") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedButton(onClick = { showEndDatePicker = true }) {
                                        Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                                        Spacer(modifier = Modifier.padding(horizontal = spacing.xs))
                                        Text(
                                            state.recurrenceEndDate?.let { "Ends ${it.format(dateFormatter)}" }
                                                ?: "No end date",
                                        )
                                    }
                                    if (state.recurrenceEndDate != null) {
                                        TextButton(onClick = { onSelectEndDate(null) }) {
                                            Text("Clear end date")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.formError != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.formError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(spacing.md),
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    OutlinedButton(
                        onClick = onCancel,
                        enabled = !state.isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = spacing.minTouchTarget),
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = onSave,
                        enabled = !state.isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = spacing.minTouchTarget),
                    ) {
                        Text(
                            when {
                                state.isSaving -> "Saving..."
                                state.isEditMode -> "Save Task"
                                state.isRecurring -> "Create Recurring Task"
                                else -> "Create Task"
                            },
                        )
                    }
                }
            }
        }
    }

    if (showDueDatePicker) {
        val initialMillis = state.dueDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDueDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            onSelectDueDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showDueDatePicker = false
                    },
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDueDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showEndDatePicker) {
        val seedDate = state.recurrenceEndDate ?: state.dueDate.plusMonths(6)
        val initialMillis = seedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            onSelectEndDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showEndDatePicker = false
                    },
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
