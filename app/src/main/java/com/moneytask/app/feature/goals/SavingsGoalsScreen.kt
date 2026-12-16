package com.moneytask.app.feature.goals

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.moneytask.app.core.formatting.InrFormatter
import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.GoalAllocation
import com.moneytask.app.domain.model.GoalStatus
import com.moneytask.app.domain.model.SavingsGoal
import com.moneytask.app.ui.components.EmptyStateView
import com.moneytask.app.ui.components.ErrorStateView
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.PrimaryTopBarAddButton
import com.moneytask.app.ui.components.StatusBadge
import com.moneytask.app.ui.theme.MoneyAmountTextStyles
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SavingsGoalsScreen(
    state: SavingsGoalsUiState,
    onNavigateBack: () -> Unit,
    onToggleShowArchived: () -> Unit,
    onSelectGoalForDetail: (String?) -> Unit,
    onSaveGoal: (
        existing: SavingsGoal?,
        title: String,
        targetInput: String,
        deadline: LocalDate?,
        onError: (String) -> Unit,
        onSaved: () -> Unit,
    ) -> Unit,
    onAllocateManual: (
        goalId: String,
        amountInput: String,
        isRelease: Boolean,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) -> Unit,
    onTransferAndAllocate: (
        goalId: String,
        fromAccountId: String,
        toAccountId: String,
        amountInput: String,
        note: String,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) -> Unit,
    onSetGoalStatus: (String, GoalStatus) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onClearActionMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    var editingGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var allocationGoal by remember { mutableStateOf<SavingsGoal?>(null) }
    var confirmDeleteGoalId by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "Savings Goals",
            subtitle = "Earmark wealth without double-counting",
            navigationIcon = {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.semantics { contentDescription = "Navigate back" },
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                }
            },
            actions = {
                PrimaryTopBarAddButton(
                    contentDescription = "Add savings goal",
                    onClick = {
                        editingGoal = null
                        showEditorSheet = true
                    },
                )
            },
        )

        when {
            state.isLoading -> LoadingStateView(message = "Loading savings goals...")
            state.errorMessage != null -> ErrorStateView(
                title = "Unable to load savings goals",
                message = state.errorMessage,
                onRetry = {},
            )
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = spacing.screenHorizontal,
                        end = spacing.screenHorizontal,
                        top = spacing.sm,
                        bottom = spacing.xxl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    if (state.actionMessage != null) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = spacing.md, vertical = spacing.sm),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(state.actionMessage, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    TextButton(onClick = onClearActionMessage) { Text("Dismiss") }
                                }
                            }
                        }
                    }

                    item {
                        MoneyTaskCard {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Text("Wealth Allocation Integrity", style = MaterialTheme.typography.titleMedium)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Net worth", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(state.netWorthPaise, style = MoneyAmountTextStyles.summaryMetric)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Earmarked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(state.totalActiveEarmarkedPaise, style = MoneyAmountTextStyles.summaryMetric, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Unallocated", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(
                                            state.unallocatedWealthPaise,
                                            style = MoneyAmountTextStyles.summaryMetric,
                                            color = if (state.unallocatedWealthPaise < 0L) semantic.warning else semantic.income,
                                        )
                                    }
                                }
                                Text(
                                    text = if (state.unallocatedWealthPaise < 0L) {
                                        "Notice: Earmarked goals exceed current net worth by ${InrFormatter.format(-state.unallocatedWealthPaise)}. Goal allocations never inflate net worth or account balances."
                                    } else {
                                        "Goal allocations earmark existing wealth only and do not double-count net worth or monthly expenses."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (state.unallocatedWealthPaise < 0L) semantic.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Goals (${state.visibleGoals.size})",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            FilterChip(
                                selected = state.showArchived,
                                onClick = onToggleShowArchived,
                                label = { Text("Show archived") },
                            )
                        }
                    }

                    if (state.visibleGoals.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Outlined.Savings,
                                title = "No savings goals yet",
                                description = "Create goals for emergencies, travel, or purchases and earmark wealth cleanly.",
                                actionLabel = "New goal",
                                onActionClick = {
                                    editingGoal = null
                                    showEditorSheet = true
                                },
                            )
                        }
                    } else {
                        items(state.visibleGoals, key = { it.id }) { goal ->
                            val progress = if (goal.targetPaise <= 0L) 0f else {
                                (goal.allocatedPaise.toFloat() / goal.targetPaise.toFloat()).coerceIn(0f, 1f)
                            }
                            MoneyTaskCard(
                                modifier = Modifier.clickable { onSelectGoalForDetail(goal.id) },
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(goal.title, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = goal.deadline?.let { "Target date ${it.format(dateFmt)}" } ?: "No fixed deadline",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        StatusBadge(
                                            label = goal.status.label,
                                            containerColor = when (goal.status) {
                                                GoalStatus.ACHIEVED -> semantic.income.copy(alpha = 0.14f)
                                                GoalStatus.PAUSED -> semantic.warning.copy(alpha = 0.14f)
                                                GoalStatus.ARCHIVED -> MaterialTheme.colorScheme.surfaceContainer
                                                GoalStatus.ACTIVE -> MaterialTheme.colorScheme.primaryContainer
                                            },
                                            contentColor = when (goal.status) {
                                                GoalStatus.ACHIEVED -> semantic.income
                                                GoalStatus.PAUSED -> semantic.warning
                                                GoalStatus.ARCHIVED -> MaterialTheme.colorScheme.onSurfaceVariant
                                                GoalStatus.ACTIVE -> MaterialTheme.colorScheme.onPrimaryContainer
                                            },
                                        )
                                    }

                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth(),
                                        trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "${InrFormatter.format(goal.allocatedPaise)} / ${InrFormatter.format(goal.targetPaise)} (${goal.progressPercent}%)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "Left ${InrFormatter.format(goal.remainingPaise)}",
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                    }

                                    if (goal.status == GoalStatus.ACTIVE || goal.status == GoalStatus.PAUSED) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                            OutlinedButton(
                                                onClick = { allocationGoal = goal },
                                                modifier = Modifier.heightIn(min = spacing.minTouchTarget),
                                            ) {
                                                Text("Allocate / Transfer")
                                            }
                                            TextButton(
                                                onClick = { onSelectGoalForDetail(goal.id) },
                                                modifier = Modifier.heightIn(min = spacing.minTouchTarget),
                                            ) {
                                                Text("History & Actions")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditorSheet) {
        GoalEditorSheet(
            existing = editingGoal,
            onDismiss = { showEditorSheet = false },
            onSave = { title, targetInput, deadline, onErr ->
                onSaveGoal(editingGoal, title, targetInput, deadline, onErr) {
                    showEditorSheet = false
                }
            },
        )
    }

    allocationGoal?.let { goal ->
        GoalAllocationSheet(
            goal = goal,
            accounts = state.accounts,
            onDismiss = { allocationGoal = null },
            onAllocateManual = { amountInput, isRelease, onErr ->
                onAllocateManual(goal.id, amountInput, isRelease, onErr) {
                    allocationGoal = null
                }
            },
            onTransferAndAllocate = { fromId, toId, amountInput, note, onErr ->
                onTransferAndAllocate(goal.id, fromId, toId, amountInput, note, onErr) {
                    allocationGoal = null
                }
            },
        )
    }

    state.selectedGoal?.let { detailGoal ->
        GoalDetailSheet(
            goal = detailGoal,
            allocations = state.selectedGoalAllocations,
            onDismiss = { onSelectGoalForDetail(null) },
            onEdit = {
                onSelectGoalForDetail(null)
                editingGoal = detailGoal
                showEditorSheet = true
            },
            onOpenAllocate = {
                onSelectGoalForDetail(null)
                allocationGoal = detailGoal
            },
            onSetStatus = { status ->
                onSetGoalStatus(detailGoal.id, status)
                onSelectGoalForDetail(null)
            },
            onRequestDelete = {
                onSelectGoalForDetail(null)
                confirmDeleteGoalId = detailGoal.id
            },
        )
    }

    confirmDeleteGoalId?.let { goalId ->
        AlertDialog(
            onDismissRequest = { confirmDeleteGoalId = null },
            title = { Text("Delete Savings Goal?") },
            text = { Text("Removes this goal and its earmarks. Any linked account transfers remain preserved in Activity.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteGoalId = null
                        onDeleteGoal(goalId)
                    },
                ) { Text("Delete", color = semantic.expense) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteGoalId = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalEditorSheet(
    existing: SavingsGoal?,
    onDismiss: () -> Unit,
    onSave: (String, String, LocalDate?, (String) -> Unit) -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var targetInput by remember(existing) {
        mutableStateOf(
            existing?.let {
                val whole = it.targetPaise / 100L
                val rem = it.targetPaise % 100L
                if (rem == 0L) whole.toString() else "$whole.${rem.toString().padStart(2, '0')}"
            }.orEmpty(),
        )
    }
    var deadline by remember(existing) { mutableStateOf(existing?.deadline) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(if (existing == null) "New Savings Goal" else "Edit Savings Goal", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; errorText = null },
                singleLine = true,
                label = { Text("Goal title") },
                placeholder = { Text("Emergency Fund") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = targetInput,
                onValueChange = { targetInput = it; errorText = null },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                label = { Text("Target amount (₹)") },
                placeholder = { Text("50000") },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.heightIn(min = spacing.minTouchTarget),
                ) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                    Spacer(modifier = Modifier.padding(horizontal = spacing.xs))
                    Text(deadline?.let { "Deadline ${it.format(dateFmt)}" } ?: "Optional deadline")
                }
                if (deadline != null) {
                    TextButton(onClick = { deadline = null }) { Text("Clear") }
                }
            }
            if (errorText != null) {
                Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = spacing.minTouchTarget)) { Text("Cancel") }
                Button(
                    onClick = { onSave(title, targetInput, deadline) { errorText = it } },
                    modifier = Modifier.weight(1f).heightIn(min = spacing.minTouchTarget),
                ) { Text("Save Goal") }
            }
            Spacer(modifier = Modifier.height(spacing.lg))
        }
    }

    if (showDatePicker) {
        val initialMillis = (deadline ?: LocalDate.now().plusMonths(3))
            .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            deadline = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                ) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) { DatePicker(state = pickerState) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GoalAllocationSheet(
    goal: SavingsGoal,
    accounts: List<Account>,
    onDismiss: () -> Unit,
    onAllocateManual: (String, Boolean, (String) -> Unit) -> Unit,
    onTransferAndAllocate: (String, String, String, String, (String) -> Unit) -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    var mode by remember { mutableStateOf(0) } // 0 = Earmark, 1 = Release, 2 = Transfer + Earmark
    var amountInput by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var fromId by remember(accounts) { mutableStateOf(accounts.firstOrNull()?.id.orEmpty()) }
    var toId by remember(accounts) { mutableStateOf(accounts.getOrNull(1)?.id ?: accounts.firstOrNull()?.id.orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(goal.title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = "Currently allocated ${InrFormatter.format(goal.allocatedPaise)} · Target ${InrFormatter.format(goal.targetPaise)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                FilterChip(selected = mode == 0, onClick = { mode = 0; errorText = null }, label = { Text("Earmark") })
                FilterChip(selected = mode == 1, onClick = { mode = 1; errorText = null }, label = { Text("Release") })
                if (accounts.size >= 2) {
                    FilterChip(selected = mode == 2, onClick = { mode = 2; errorText = null }, label = { Text("Transfer & Earmark") })
                }
            }

            OutlinedTextField(
                value = amountInput,
                onValueChange = { amountInput = it; errorText = null },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                label = { Text("Amount (₹)") },
                placeholder = { Text("1000") },
                modifier = Modifier.fillMaxWidth(),
            )

            if (mode == 2) {
                Text("From Account", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    accounts.forEach { acc ->
                        FilterChip(selected = acc.id == fromId, onClick = { fromId = acc.id }, label = { Text(acc.name) })
                    }
                }
                Text("To Account", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    accounts.forEach { acc ->
                        FilterChip(selected = acc.id == toId, onClick = { toId = acc.id }, label = { Text(acc.name) })
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    singleLine = true,
                    label = { Text("Transfer note (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    text = if (mode == 0) {
                        "Earmarking allocates existing wealth without changing account balances or expenses."
                    } else {
                        "Releasing returns earmarked money to unallocated wealth without creating income."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (errorText != null) {
                Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = spacing.minTouchTarget)) { Text("Cancel") }
                Button(
                    onClick = {
                        when (mode) {
                            0 -> onAllocateManual(amountInput, false) { errorText = it }
                            1 -> onAllocateManual(amountInput, true) { errorText = it }
                            else -> onTransferAndAllocate(fromId, toId, amountInput, note) { errorText = it }
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = spacing.minTouchTarget),
                ) { Text("Confirm") }
            }
            Spacer(modifier = Modifier.height(spacing.lg))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GoalDetailSheet(
    goal: SavingsGoal,
    allocations: List<GoalAllocation>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onOpenAllocate: () -> Unit,
    onSetStatus: (GoalStatus) -> Unit,
    onRequestDelete: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val fmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    val zone = remember { ZoneId.systemDefault() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(goal.title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = "${InrFormatter.format(goal.allocatedPaise)} allocated of ${InrFormatter.format(goal.targetPaise)} target (${goal.progressPercent}%)",
                style = MaterialTheme.typography.bodyMedium,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                OutlinedButton(onClick = onOpenAllocate, modifier = Modifier.heightIn(min = spacing.minTouchTarget)) {
                    Text("Allocate")
                }
                OutlinedButton(onClick = onEdit, modifier = Modifier.heightIn(min = spacing.minTouchTarget)) {
                    Text("Edit")
                }
                if (goal.status == GoalStatus.ACTIVE) {
                    OutlinedButton(onClick = { onSetStatus(GoalStatus.ACHIEVED) }, modifier = Modifier.heightIn(min = spacing.minTouchTarget)) {
                        Text("Mark Achieved")
                    }
                    OutlinedButton(onClick = { onSetStatus(GoalStatus.PAUSED) }, modifier = Modifier.heightIn(min = spacing.minTouchTarget)) {
                        Text("Pause")
                    }
                } else {
                    OutlinedButton(onClick = { onSetStatus(GoalStatus.ACTIVE) }, modifier = Modifier.heightIn(min = spacing.minTouchTarget)) {
                        Text("Resume")
                    }
                }
                if (goal.status != GoalStatus.ARCHIVED) {
                    TextButton(onClick = { onSetStatus(GoalStatus.ARCHIVED) }) { Text("Archive") }
                }
                TextButton(onClick = onRequestDelete) { Text("Delete", color = semantic.expense) }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text("Allocation History (${allocations.size})", style = MaterialTheme.typography.titleSmall)
            if (allocations.isEmpty()) {
                Text("No allocations recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                allocations.forEach { alloc ->
                    val date = Instant.ofEpochMilli(alloc.createdAtMillis).atZone(zone).toLocalDate()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = if (alloc.linkedTransactionId != null) "Linked account transfer" else if (alloc.amountPaise >= 0L) "Manual earmark" else "Released earmark",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(date.format(fmt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        MoneyAmountText(
                            amountPaise = kotlin.math.abs(alloc.amountPaise),
                            style = MoneyAmountTextStyles.listRow,
                            prefix = if (alloc.amountPaise >= 0L) "+" else "-",
                            color = if (alloc.amountPaise >= 0L) semantic.income else semantic.expense,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(spacing.lg))
        }
    }
}
