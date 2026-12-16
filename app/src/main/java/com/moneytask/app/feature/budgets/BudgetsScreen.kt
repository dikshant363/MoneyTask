package com.moneytask.app.feature.budgets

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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import com.moneytask.app.domain.model.Budget
import com.moneytask.app.domain.model.BudgetPeriod
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.RolloverPolicy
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
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BudgetsScreen(
    state: BudgetsUiState,
    onNavigateBack: () -> Unit,
    onSaveBudget: (
        existingId: String?,
        categoryId: String,
        limitInput: String,
        period: BudgetPeriod,
        startDate: LocalDate,
        rolloverPolicy: RolloverPolicy,
        onValidationError: (String) -> Unit,
        onSaved: () -> Unit,
    ) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onClearActionMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    var editingBudget by remember { mutableStateOf<Budget?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var confirmDeleteBudgetId by remember { mutableStateOf<String?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "Budgets",
            subtitle = "Expense category limits & rollover",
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
                    contentDescription = "Add category budget",
                    onClick = {
                        editingBudget = null
                        showEditorSheet = true
                    },
                )
            },
        )

        when {
            state.isLoading -> LoadingStateView(message = "Calculating category budgets...")
            state.errorMessage != null -> ErrorStateView(
                title = "Unable to load budgets",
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
                                    Text(
                                        text = state.actionMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = onClearActionMessage) {
                                        Text("Dismiss")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        MoneyTaskCard {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Active cycle summary",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    if (state.overspentCount > 0) {
                                        StatusBadge(
                                            label = "${state.overspentCount} overspent",
                                            containerColor = semantic.expense.copy(alpha = 0.14f),
                                            contentColor = semantic.expense,
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Effective limit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(state.totalEffectiveLimitPaise, style = MoneyAmountTextStyles.summaryMetric)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Qualifying spend", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(state.totalSpentPaise, style = MoneyAmountTextStyles.summaryMetric, color = semantic.expense)
                                    }
                                }
                                Text(
                                    text = "Tracks non-voided expense entries only; transfers and goal allocations are excluded.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (state.items.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Outlined.PieChart,
                                title = "No budgets configured yet",
                                description = "Set monthly or weekly limits on expense categories to monitor spend and optional rollovers.",
                                actionLabel = "Create budget",
                                onActionClick = {
                                    editingBudget = null
                                    showEditorSheet = true
                                },
                            )
                        }
                    } else {
                        items(state.items, key = { it.evaluation.budget.id }) { item ->
                            val eval = item.evaluation
                            val isOver = eval.overspentPaise > 0L
                            val progress = if (eval.effectiveLimitPaise <= 0L) {
                                if (eval.spentPaise > 0L) 1f else 0f
                            } else {
                                (eval.spentPaise.toFloat() / eval.effectiveLimitPaise.toFloat()).coerceIn(0f, 1f)
                            }
                            val barColor = when {
                                isOver -> semantic.expense
                                eval.utilizationPercent >= 80 -> semantic.warning
                                else -> MaterialTheme.colorScheme.primary
                            }

                            MoneyTaskCard {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.categoryName, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = "${eval.budget.period.label} · ${eval.periodStart.format(dateFmt)} – ${eval.periodEnd.format(dateFmt)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Row {
                                            IconButton(
                                                onClick = {
                                                    editingBudget = eval.budget
                                                    showEditorSheet = true
                                                },
                                                modifier = Modifier.semantics { contentDescription = "Edit ${item.categoryName} budget" },
                                            ) {
                                                Icon(Icons.Outlined.Edit, contentDescription = null)
                                            }
                                            IconButton(
                                                onClick = { confirmDeleteBudgetId = eval.budget.id },
                                                modifier = Modifier.semantics { contentDescription = "Delete ${item.categoryName} budget" },
                                            ) {
                                                Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                                            }
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                                    ) {
                                        StatusBadge(
                                            label = eval.budget.rolloverPolicy.label,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (eval.isUpcoming) {
                                            StatusBadge(
                                                label = "Starts ${eval.budget.startDate.format(dateFmt)}",
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                            )
                                        }
                                        if (eval.rolloverDeltaPaise != 0L) {
                                            val prefix = if (eval.rolloverDeltaPaise > 0L) "+" else "-"
                                            StatusBadge(
                                                label = "Rollover $prefix${InrFormatter.format(kotlin.math.abs(eval.rolloverDeltaPaise))}",
                                                containerColor = if (eval.rolloverDeltaPaise > 0L) semantic.income.copy(alpha = 0.14f) else semantic.expense.copy(alpha = 0.14f),
                                                contentColor = if (eval.rolloverDeltaPaise > 0L) semantic.income else semantic.expense,
                                            )
                                        }
                                        if (isOver) {
                                            StatusBadge(
                                                label = "Overspent ${InrFormatter.format(eval.overspentPaise)}",
                                                containerColor = semantic.expense.copy(alpha = 0.14f),
                                                contentColor = semantic.expense,
                                            )
                                        }
                                    }

                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = barColor,
                                        trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth(),
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "Spent ${InrFormatter.format(eval.spentPaise)} of ${InrFormatter.format(eval.effectiveLimitPaise)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = if (isOver) {
                                                "Over ${InrFormatter.format(eval.overspentPaise)}"
                                            } else {
                                                "Left ${InrFormatter.format(eval.remainingPaise)}"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isOver) semantic.expense else semantic.income,
                                        )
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
        BudgetEditorSheet(
            existing = editingBudget,
            categories = state.expenseCategories,
            defaultDate = state.referenceDate.withDayOfMonth(1),
            onDismiss = { showEditorSheet = false },
            onSave = { catId, limitInput, period, startDate, rollover, onErr ->
                onSaveBudget(
                    editingBudget?.id,
                    catId,
                    limitInput,
                    period,
                    startDate,
                    rollover,
                    onErr,
                ) { showEditorSheet = false }
            },
        )
    }

    confirmDeleteBudgetId?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmDeleteBudgetId = null },
            title = { Text("Delete Budget?") },
            text = { Text("Deletes only this spending limit rule. Your recorded transactions remain intact.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteBudgetId = null
                        onDeleteBudget(id)
                    },
                ) {
                    Text("Delete", color = semantic.expense)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteBudgetId = null }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BudgetEditorSheet(
    existing: Budget?,
    categories: List<Category>,
    defaultDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (
        categoryId: String,
        limitInput: String,
        period: BudgetPeriod,
        startDate: LocalDate,
        rolloverPolicy: RolloverPolicy,
        onError: (String) -> Unit,
    ) -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    var selectedCategoryId by remember(existing, categories) {
        mutableStateOf(existing?.categoryId ?: categories.firstOrNull()?.id.orEmpty())
    }
    var limitInput by remember(existing) {
        mutableStateOf(
            existing?.let {
                val whole = it.limitPaise / 100L
                val rem = it.limitPaise % 100L
                if (rem == 0L) whole.toString() else "$whole.${rem.toString().padStart(2, '0')}"
            }.orEmpty(),
        )
    }
    var period by remember(existing) { mutableStateOf(existing?.period ?: BudgetPeriod.MONTHLY) }
    var startDate by remember(existing) { mutableStateOf(existing?.startDate ?: defaultDate) }
    var rolloverPolicy by remember(existing) { mutableStateOf(existing?.rolloverPolicy ?: RolloverPolicy.NONE) }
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
            Text(
                text = if (existing == null) "New Category Budget" else "Edit Category Budget",
                style = MaterialTheme.typography.titleLarge,
            )

            Text("Expense Category", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                categories.forEach { cat ->
                    FilterChip(
                        selected = cat.id == selectedCategoryId,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text(cat.name) },
                    )
                }
            }

            OutlinedTextField(
                value = limitInput,
                onValueChange = { limitInput = it; errorText = null },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                label = { Text("Budget limit (₹)") },
                placeholder = { Text("5000") },
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Cycle Period", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                BudgetPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = { period = p },
                        label = { Text(p.label) },
                    )
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.heightIn(min = spacing.minTouchTarget),
            ) {
                Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                Spacer(modifier = Modifier.padding(horizontal = spacing.xs))
                Text("Cycle anchor start: ${startDate.format(dateFmt)}")
            }

            Text("Rollover Policy", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                RolloverPolicy.entries.forEach { policy ->
                    FilterChip(
                        selected = rolloverPolicy == policy,
                        onClick = { rolloverPolicy = policy },
                        label = { Text(policy.label) },
                    )
                }
            }
            Text(
                text = rolloverPolicy.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (errorText != null) {
                Text(
                    text = errorText!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = spacing.minTouchTarget),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        if (selectedCategoryId.isBlank()) {
                            errorText = "Select an expense category"
                        } else {
                            onSave(selectedCategoryId, limitInput, period, startDate, rolloverPolicy) { msg ->
                                errorText = msg
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = spacing.minTouchTarget),
                ) {
                    Text("Save Budget")
                }
            }
            Spacer(modifier = Modifier.height(spacing.lg))
        }
    }

    if (showDatePicker) {
        val initialMillis = startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            startDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) { DatePicker(state = pickerState) }
    }
}
