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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.moneytask.app.core.formatting.InrFormatter
import com.moneytask.app.ui.components.EmptyStateView
import com.moneytask.app.ui.components.ErrorStateView
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.PreviewStateModeBar
import com.moneytask.app.ui.components.StatusBadge
import com.moneytask.app.ui.components.UiShellStateMode
import com.moneytask.app.ui.theme.MoneyAmountTextStyles
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TasksScreen(
    state: TasksUiState,
    onSelectMode: (UiShellStateMode) -> Unit,
    onSelectFilter: (TaskFilterTab) -> Unit,
    onOpenQuickAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "Tasks",
            subtitle = "Financial obligations & reminders",
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = spacing.screenHorizontal,
                end = spacing.screenHorizontal,
                top = spacing.sm,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            item {
                PreviewStateModeBar(
                    selectedMode = state.mode,
                    onSelectMode = onSelectMode,
                )
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Task completion never marks a bill paid; payment requires a linked transaction.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(spacing.md),
                    )
                }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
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

            when (state.mode) {
                UiShellStateMode.LOADING -> {
                    item {
                        LoadingStateView(message = "Loading money tasks...")
                    }
                }

                UiShellStateMode.ERROR -> {
                    item {
                        ErrorStateView(
                            title = "Could not load tasks",
                            message = "Placeholder error state for UI resilience verification.",
                            onRetry = { onSelectMode(UiShellStateMode.EMPTY) },
                        )
                    }
                }

                UiShellStateMode.EMPTY,
                UiShellStateMode.SAMPLE_PREVIEW,
                -> {
                    val items = state.visibleTasks
                    if (items.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Outlined.TaskAlt,
                                title = "No money tasks yet",
                                description = "Create bills, savings tasks, and payment obligations in Phase 6.",
                                actionLabel = "Preview quick add",
                                onActionClick = onOpenQuickAdd,
                            )
                        }
                    } else {
                        items(items, key = { it.id }) { task ->
                            TaskPreviewCard(task = task)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskPreviewCard(task: TaskPreviewItem) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic

    MoneyTaskCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = if (task.isTaskCompleted) {
                    Icons.Outlined.CheckCircle
                } else {
                    Icons.Outlined.RadioButtonUnchecked
                },
                contentDescription = if (task.isTaskCompleted) "Task completed" else "Task pending",
                tint = if (task.isTaskCompleted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    textDecoration = if (task.isTaskCompleted) TextDecoration.LineThrough else null,
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                Text(
                    text = "${task.taskTypeLabel} · ${task.dueDateLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(spacing.sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    StatusBadge(
                        label = if (task.isTaskCompleted) "Task: Completed" else "Task: Pending",
                        containerColor = semantic.completedNeutralContainer,
                        contentColor = semantic.onCompletedNeutralContainer,
                    )
                    when (task.paymentStatus) {
                        PaymentStatusPreview.UNPAID -> StatusBadge(
                            label = "Payment: Unpaid",
                            containerColor = semantic.expenseContainer,
                            contentColor = semantic.onExpenseContainer,
                        )
                        PaymentStatusPreview.PARTIALLY_PAID -> {
                            val expected = task.expectedAmountPaise ?: 0L
                            StatusBadge(
                                label = "Paid ${InrFormatter.format(task.paidAmountPaise)} / ${InrFormatter.format(expected)}",
                                containerColor = semantic.warningContainer,
                                contentColor = semantic.onWarningContainer,
                            )
                        }
                        PaymentStatusPreview.PAID -> StatusBadge(
                            label = "Payment: Paid",
                            containerColor = semantic.incomeContainer,
                            contentColor = semantic.onIncomeContainer,
                        )
                        PaymentStatusPreview.NOT_MONETARY -> StatusBadge(
                            label = "No payment required",
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (task.expectedAmountPaise != null) {
                MoneyAmountText(
                    amountPaise = task.expectedAmountPaise,
                    style = MoneyAmountTextStyles.listRow,
                    semanticLabelPrefix = "Expected amount",
                )
            }
        }
    }
}
