package com.moneytask.app.feature.tasks

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moneytask.app.core.formatting.InrFormatter
import com.moneytask.app.core.notifications.TaskNotificationDisplayer
import com.moneytask.app.domain.model.MoneyTask
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.PaymentStatus
import com.moneytask.app.domain.model.RecurringRule
import com.moneytask.app.domain.model.ReminderOffset
import com.moneytask.app.domain.model.TaskPaymentDetail
import com.moneytask.app.domain.model.TaskPriority
import com.moneytask.app.domain.model.TaskWorkflowStatus
import com.moneytask.app.ui.components.EmptyStateView
import com.moneytask.app.ui.components.ErrorStateView
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.PrimaryTopBarAddButton
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.components.StatusBadge
import com.moneytask.app.ui.theme.MoneyAmountTextStyles
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    state: TasksUiState,
    onSelectFilter: (TaskFilterTab) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleCompleted: (MoneyTask) -> Unit,
    onOpenTaskDetail: (String) -> Unit,
    onDismissTaskDetail: () -> Unit,
    onOpenPaymentSheet: (MoneyTask) -> Unit,
    onCreateTask: () -> Unit,
    onEditTask: (String) -> Unit,
    onCancelTask: (String) -> Unit,
    onReopenTask: (String) -> Unit,
    onSetTaskArchived: (String, Boolean) -> Unit,
    onVoidLinkedPayment: (String, String) -> Unit,
    onSetRecurringRuleEnabled: (String, Boolean) -> Unit,
    onDeleteRecurringRule: (String) -> Unit,
    onMaterializeRecurringNow: () -> Unit,
    onOpenQuickAdd: () -> Unit,
    onClearActionMessage: () -> Unit,
    onDismissPaymentSheet: () -> Unit,
    onPaymentDigit: (Char) -> Unit,
    onPaymentDecimal: () -> Unit,
    onPaymentBackspace: () -> Unit,
    onPaymentClearAmount: () -> Unit,
    onPaymentQuickFraction: (Long, Long) -> Unit,
    onPaymentSelectAccount: (String) -> Unit,
    onPaymentSelectToAccount: (String) -> Unit,
    onPaymentSelectCategory: (String) -> Unit,
    onPaymentSelectMethod: (PaymentMethod) -> Unit,
    onPaymentUpdateUpiRef: (String) -> Unit,
    onPaymentUpdateDescription: (String) -> Unit,
    onPaymentSelectDate: (LocalDate) -> Unit,
    onSubmitTaskPayment: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }

    var hasNotifPermission by remember {
        mutableStateOf(TaskNotificationDisplayer.hasNotificationPermission(context))
    }
    var permissionDeniedExplained by remember { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotifPermission = granted || TaskNotificationDisplayer.hasNotificationPermission(context)
        if (!granted) permissionDeniedExplained = true
    }

    var showRecurringSheet by remember { mutableStateOf(false) }
    var confirmCancelTaskId by remember { mutableStateOf<String?>(null) }
    var confirmVoidPaymentTxId by remember { mutableStateOf<String?>(null) }
    var voidPaymentReason by remember { mutableStateOf("Voided task payment") }
    var confirmDeleteRuleId by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "Tasks",
            subtitle = "Obligations, reminders & payments",
            actions = {
                IconButton(
                    onClick = { showRecurringSheet = true },
                    modifier = Modifier.semantics { contentDescription = "Manage recurring rules" },
                ) {
                    Icon(Icons.Outlined.EventRepeat, contentDescription = null)
                }
                PrimaryTopBarAddButton(
                    contentDescription = "Add transaction or money task",
                    onClick = onOpenQuickAdd,
                )
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = spacing.screenHorizontal,
                end = spacing.screenHorizontal,
                top = spacing.sm,
                bottom = 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            if (!state.actionMessage.isNullOrBlank()) {
                item {
                    MoneyTaskCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = state.actionMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onClearActionMessage) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasNotifPermission &&
                state.reminderPreferences.remindersEnabled
            ) {
                item {
                    MoneyTaskCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Enable local reminder alerts",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = if (permissionDeniedExplained) {
                                        "Notifications are currently blocked. Tasks and due dates remain tracked locally; you can allow notifications in Android App Settings anytime."
                                    } else {
                                        "Used solely for local bill & obligation alerts. Financial amounts stay hidden on your lock screen by default."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (!permissionDeniedExplained) {
                            Spacer(modifier = Modifier.height(spacing.sm))
                            OutlinedButton(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                            ) {
                                Text("Allow notifications")
                            }
                        }
                    }
                }
            }

            item {
                MoneyTaskCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pending unpaid total",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            MoneyAmountText(
                                amountPaise = state.pendingUnpaidTotalPaise,
                                style = MoneyAmountTextStyles.summaryMetric,
                                semanticLabelPrefix = "Pending unpaid obligations",
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${state.overdueCount} overdue · ${state.todayCount} due today",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.overdueCount > 0) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${state.upcomingCount} upcoming · ${state.recurringRules.count { it.enabled }} recurring",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(spacing.xs))
                    Text(
                        text = "Task completion never marks a bill paid; payment requires a linked transaction.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    AssistChip(
                        onClick = onCreateTask,
                        leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                        label = { Text("New task") },
                    )
                    AssistChip(
                        onClick = { showRecurringSheet = true },
                        leadingIcon = { Icon(Icons.Outlined.EventRepeat, contentDescription = null) },
                        label = { Text("Recurring (${state.recurringRules.size})") },
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotBlank()) {
                            IconButton(
                                onClick = { onSearchQueryChange("") },
                                modifier = Modifier.semantics { contentDescription = "Clear task search" },
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = null)
                            }
                        }
                    },
                    placeholder = { Text("Search tasks or notes") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    TaskFilterTab.entries.forEach { tab ->
                        FilterChip(
                            selected = tab == state.selectedFilter,
                            onClick = { onSelectFilter(tab) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }

            when {
                state.isLoading -> {
                    item { LoadingStateView(message = "Loading money tasks...") }
                }

                state.errorMessage != null -> {
                    item {
                        ErrorStateView(
                            title = "Could not load tasks",
                            message = state.errorMessage,
                            onRetry = { onSelectFilter(TaskFilterTab.PENDING) },
                        )
                    }
                }

                state.sections.isEmpty() -> {
                    item {
                        EmptyStateView(
                            icon = Icons.Outlined.TaskAlt,
                            title = if (state.searchQuery.isNotBlank()) {
                                "No matching tasks"
                            } else {
                                "No ${state.selectedFilter.label.lowercase()} tasks"
                            },
                            description = "Create a bill, payment obligation, savings goal task, or review reminder locally.",
                            actionLabel = if (state.searchQuery.isNotBlank()) "Clear search" else "New task",
                            onActionClick = {
                                if (state.searchQuery.isNotBlank()) onSearchQueryChange("") else onCreateTask()
                            },
                        )
                    }
                }

                else -> {
                    state.sections.forEach { section ->
                        item(key = "header_${section.key}") {
                            SectionHeader(title = section.title)
                        }
                        items(section.items, key = { it.task.id }) { row ->
                            TaskItemCard(
                                row = row,
                                dateFmt = dateFmt,
                                onToggleCompleted = { onToggleCompleted(row.task) },
                                onClick = { onOpenTaskDetail(row.task.id) },
                                onRecordPayment = { onOpenPaymentSheet(row.task) },
                            )
                        }
                    }
                }
            }
        }
    }

    state.selectedTaskDetail?.let { detailRow ->
        TaskDetailSheet(
            row = detailRow,
            payments = state.selectedTaskPayments,
            dateFmt = dateFmt,
            onDismiss = onDismissTaskDetail,
            onToggleCompleted = { onToggleCompleted(detailRow.task) },
            onRecordPayment = { onOpenPaymentSheet(detailRow.task) },
            onEdit = {
                onDismissTaskDetail()
                onEditTask(detailRow.task.id)
            },
            onRequestCancel = { confirmCancelTaskId = detailRow.task.id },
            onReopen = { onReopenTask(detailRow.task.id) },
            onToggleArchive = { archived -> onSetTaskArchived(detailRow.task.id, archived) },
            onRequestVoidPayment = { txId ->
                voidPaymentReason = "Voided task payment"
                confirmVoidPaymentTxId = txId
            },
        )
    }

    state.paymentDraft?.let { draft ->
        TaskPaymentSheet(
            draft = draft,
            onDismiss = onDismissPaymentSheet,
            onDigit = onPaymentDigit,
            onDecimal = onPaymentDecimal,
            onBackspace = onPaymentBackspace,
            onClearAmount = onPaymentClearAmount,
            onQuickFraction = onPaymentQuickFraction,
            onSelectAccount = onPaymentSelectAccount,
            onSelectToAccount = onPaymentSelectToAccount,
            onSelectCategory = onPaymentSelectCategory,
            onSelectPaymentMethod = onPaymentSelectMethod,
            onUpdateUpiReference = onPaymentUpdateUpiRef,
            onUpdateDescription = onPaymentUpdateDescription,
            onSelectDate = onPaymentSelectDate,
            onSubmit = onSubmitTaskPayment,
        )
    }

    if (showRecurringSheet) {
        RecurringRulesSheet(
            rules = state.recurringRules,
            dateFmt = dateFmt,
            onDismiss = { showRecurringSheet = false },
            onSetEnabled = onSetRecurringRuleEnabled,
            onRequestDelete = { ruleId -> confirmDeleteRuleId = ruleId },
            onMaterializeNow = onMaterializeRecurringNow,
        )
    }

    confirmCancelTaskId?.let { targetId ->
        AlertDialog(
            onDismissRequest = { confirmCancelTaskId = null },
            title = { Text("Cancel Task?") },
            text = {
                Text("Cancelling marks this task cancelled and stops future reminders without deleting linked payment records.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmCancelTaskId = null
                        onCancelTask(targetId)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Cancel Task") }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancelTaskId = null }) { Text("Keep Task") }
            },
        )
    }

    confirmVoidPaymentTxId?.let { txId ->
        AlertDialog(
            onDismissRequest = { confirmVoidPaymentTxId = null },
            title = { Text("Void Linked Payment?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(
                        "Voiding removes this transaction from account balances and recalculates the task's remaining payable amount while keeping an audit record.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = voidPaymentReason,
                        onValueChange = { voidPaymentReason = it },
                        singleLine = true,
                        label = { Text("Void reason") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmVoidPaymentTxId = null
                        onVoidLinkedPayment(txId, voidPaymentReason)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Confirm Void") }
            },
            dismissButton = {
                TextButton(onClick = { confirmVoidPaymentTxId = null }) { Text("Cancel") }
            },
        )
    }

    confirmDeleteRuleId?.let { ruleId ->
        AlertDialog(
            onDismissRequest = { confirmDeleteRuleId = null },
            title = { Text("Delete Recurring Schedule?") },
            text = {
                Text("This stops generating future tasks. Previously generated tasks and payments are preserved.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteRuleId = null
                        onDeleteRecurringRule(ruleId)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) { Text("Delete Rule") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteRuleId = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskItemCard(
    row: TaskDisplayRow,
    dateFmt: DateTimeFormatter,
    onToggleCompleted: () -> Unit,
    onClick: () -> Unit,
    onRecordPayment: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val task = row.task
    val isCompleted = task.workflowStatus == TaskWorkflowStatus.COMPLETED
    val isCancelled = task.workflowStatus == TaskWorkflowStatus.CANCELLED

    val (payLabel, payContainer, payContent) = when (task.paymentStatus) {
        PaymentStatus.UNPAID -> Triple("Unpaid", semantic.warningContainer, semantic.onWarningContainer)
        PaymentStatus.PARTIALLY_PAID -> Triple("Partially paid", semantic.transferContainer, semantic.transfer)
        PaymentStatus.PAID -> Triple("Paid", semantic.incomeContainer, semantic.income)
        PaymentStatus.NOT_APPLICABLE -> Triple("Not monetary", MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.colorScheme.onSurfaceVariant)
    }

    val priorityColors = when (task.priority) {
        TaskPriority.URGENT -> semantic.expenseContainer to semantic.expense
        TaskPriority.HIGH -> semantic.warningContainer to semantic.onWarningContainer
        TaskPriority.MEDIUM -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        TaskPriority.LOW -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }

    MoneyTaskCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            if (!task.isArchived) {
                IconButton(
                    onClick = onToggleCompleted,
                    modifier = Modifier.semantics {
                        contentDescription = if (isCompleted) {
                            "Reopen ${task.title}"
                        } else {
                            "Mark ${task.title} completed"
                        }
                    },
                ) {
                    Icon(
                        imageVector = when {
                            isCompleted -> Icons.Outlined.CheckCircle
                            isCancelled -> Icons.Outlined.Block
                            else -> Icons.Outlined.RadioButtonUnchecked
                        },
                        contentDescription = null,
                        tint = when {
                            isCompleted -> MaterialTheme.colorScheme.primary
                            isCancelled -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        textDecoration = if (isCompleted || isCancelled) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(spacing.xxs))
                Text(
                    text = buildString {
                        append(task.taskType.label)
                        row.categoryName?.let { append(" · $it") }
                        append(" · ")
                        append(
                            when {
                                row.isOverdue -> "Overdue (${task.dueDate.format(dateFmt)})"
                                row.isDueToday -> "Due today"
                                else -> "Due ${task.dueDate.format(dateFmt)}"
                            },
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (row.isOverdue) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(spacing.sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    StatusBadge(
                        label = when {
                            task.isArchived -> "Archived"
                            isCompleted -> "Done"
                            isCancelled -> "Cancelled"
                            else -> "Pending"
                        },
                        containerColor = if (isCompleted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (isCompleted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StatusBadge(
                        label = payLabel,
                        containerColor = payContainer,
                        contentColor = payContent,
                    )
                    StatusBadge(
                        label = task.priority.label,
                        containerColor = priorityColors.first,
                        contentColor = priorityColors.second,
                    )
                    if (task.reminderDaysBefore != null) {
                        StatusBadge(
                            label = ReminderOffset.fromDaysBefore(task.reminderDaysBefore).label,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (task.recurrenceRuleId != null) {
                        StatusBadge(
                            label = "Recurring",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (task.isMonetary) {
                    Spacer(modifier = Modifier.height(spacing.sm))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Expected ${InrFormatter.format(task.expectedAmountPaise!!)} · Paid ${InrFormatter.format(task.paidAmountPaise)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "Remaining ${InrFormatter.format(task.remainingAmountPaise)}",
                                style = MoneyAmountTextStyles.listRow,
                                color = if (task.remainingAmountPaise > 0L) MaterialTheme.colorScheme.onSurface else semantic.income,
                            )
                        }
                        if (task.supportsPaymentAllocation &&
                            !task.isArchived &&
                            task.workflowStatus != TaskWorkflowStatus.CANCELLED &&
                            task.remainingAmountPaise > 0L
                        ) {
                            OutlinedButton(onClick = onRecordPayment) {
                                Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(spacing.xs))
                                Text("Pay")
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TaskDetailSheet(
    row: TaskDisplayRow,
    payments: List<TaskPaymentDetail>,
    dateFmt: DateTimeFormatter,
    onDismiss: () -> Unit,
    onToggleCompleted: () -> Unit,
    onRecordPayment: () -> Unit,
    onEdit: () -> Unit,
    onRequestCancel: () -> Unit,
    onReopen: () -> Unit,
    onToggleArchive: (Boolean) -> Unit,
    onRequestVoidPayment: (String) -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val task = row.task
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
            if (task.description.isNotBlank()) {
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                StatusBadge(
                    label = "Workflow: ${task.workflowStatus.name}",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                StatusBadge(
                    label = "Payment: ${task.paymentStatus.name.replace('_', ' ')}",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                if (task.isArchived) {
                    StatusBadge(
                        label = "Archived",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            MoneyTaskCard {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    MetaRow("Type", task.taskType.label)
                    MetaRow("Due date", task.dueDate.format(dateFmt))
                    MetaRow("Priority", task.priority.label)
                    row.categoryName?.let { MetaRow("Default category", it) }
                    MetaRow("Reminder", ReminderOffset.fromDaysBefore(task.reminderDaysBefore).label)
                    if (task.recurrenceRuleId != null) {
                        MetaRow("Origin", "Recurring schedule")
                    }
                    if (task.isMonetary) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = spacing.xs))
                        MetaRow("Expected", InrFormatter.format(task.expectedAmountPaise!!))
                        MetaRow("Paid (non-voided)", InrFormatter.format(task.paidAmountPaise))
                        MetaRow("Remaining", InrFormatter.format(task.remainingAmountPaise))
                    }
                }
            }

            if (!task.isArchived) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    if (task.supportsPaymentAllocation &&
                        task.workflowStatus != TaskWorkflowStatus.CANCELLED &&
                        task.remainingAmountPaise > 0L
                    ) {
                        Button(onClick = onRecordPayment) {
                            Icon(Icons.Outlined.Payments, contentDescription = null)
                            Spacer(modifier = Modifier.size(spacing.xs))
                            Text("Record Payment")
                        }
                    }
                    when (task.workflowStatus) {
                        TaskWorkflowStatus.PENDING -> OutlinedButton(onClick = onToggleCompleted) {
                            Text("Mark Done")
                        }
                        TaskWorkflowStatus.COMPLETED -> OutlinedButton(onClick = onToggleCompleted) {
                            Text("Reopen")
                        }
                        TaskWorkflowStatus.CANCELLED -> OutlinedButton(onClick = onReopen) {
                            Text("Reopen")
                        }
                    }
                    OutlinedButton(onClick = onEdit) {
                        Icon(Icons.Outlined.Edit, contentDescription = null)
                        Spacer(modifier = Modifier.size(spacing.xs))
                        Text("Edit")
                    }
                    if (task.workflowStatus != TaskWorkflowStatus.CANCELLED) {
                        OutlinedButton(onClick = onRequestCancel) {
                            Text("Cancel Task")
                        }
                    }
                    OutlinedButton(onClick = { onToggleArchive(true) }) {
                        Icon(Icons.Outlined.Archive, contentDescription = null)
                        Spacer(modifier = Modifier.size(spacing.xs))
                        Text("Archive")
                    }
                }
            } else {
                OutlinedButton(onClick = { onToggleArchive(false) }) {
                    Icon(Icons.Outlined.Unarchive, contentDescription = null)
                    Spacer(modifier = Modifier.size(spacing.xs))
                    Text("Unarchive Task")
                }
            }

            if (task.isMonetary || payments.isNotEmpty()) {
                SectionHeader(title = "Payment History (${payments.size})")
                if (payments.isEmpty()) {
                    Text(
                        text = "No linked ledger payments recorded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    MoneyTaskCard {
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                            payments.forEachIndexed { idx, pay ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${InrFormatter.format(pay.allocatedAmountPaise)} · ${pay.paymentMethod.label}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                textDecoration = if (pay.isVoided) TextDecoration.LineThrough else TextDecoration.None,
                                            ),
                                            color = if (pay.isVoided) MaterialTheme.colorScheme.onSurfaceVariant else semantic.income,
                                        )
                                        Text(
                                            text = "${pay.accountSummary} · ${pay.transactionDate.format(dateFmt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (pay.isVoided) {
                                            Text(
                                                text = "Voided: ${pay.voidReason ?: "Voided"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                    if (!pay.isVoided) {
                                        TextButton(onClick = { onRequestVoidPayment(pay.transactionId) }) {
                                            Text("Void", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                                if (idx < payments.lastIndex) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(spacing.md))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringRulesSheet(
    rules: List<RecurringRule>,
    dateFmt: DateTimeFormatter,
    onDismiss: () -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onRequestDelete: (String) -> Unit,
    onMaterializeNow: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Recurring Schedules", style = MaterialTheme.typography.titleLarge)
                OutlinedButton(onClick = onMaterializeNow) {
                    Text("Check Due Now")
                }
            }
            Text(
                text = "Schedules materialize task occurrences idempotently on device. Disabling or deleting a rule keeps existing task history intact.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (rules.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Outlined.EventRepeat,
                    title = "No recurring schedules",
                    description = "Turn on 'Recurring schedule' when creating a task to automate upcoming reminders.",
                )
            } else {
                rules.forEach { rule ->
                    MoneyTaskCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rule.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Every ${rule.interval} ${rule.frequency.label.lowercase()} · Next ${rule.nextOccurrence.format(dateFmt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                rule.expectedAmountPaise?.let { amt ->
                                    Text(
                                        text = "${InrFormatter.format(amt)} · ${rule.taskType.label}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { enabled -> onSetEnabled(rule.id, enabled) },
                            )
                            IconButton(
                                onClick = { onRequestDelete(rule.id) },
                                modifier = Modifier.semantics { contentDescription = "Delete ${rule.title} rule" },
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(spacing.md))
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
