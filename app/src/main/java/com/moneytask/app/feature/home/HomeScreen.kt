package com.moneytask.app.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytask.app.core.formatting.InrFormatter
import com.moneytask.app.domain.model.TransactionType
import com.moneytask.app.feature.transactions.EditorTransactionMode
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
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onToggleBalanceVisibility: () -> Unit,
    onOpenQuickAdd: () -> Unit,
    onOpenTransactionEditor: (EditorTransactionMode) -> Unit,
    onNavigateToTasks: () -> Unit,
    onNavigateToActivity: () -> Unit,
    onNavigateToAccounts: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToGoals: () -> Unit = {},
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM") }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "MoneyTask",
            subtitle = "Local-only personal ledger & tasks",
            actions = {
                IconButton(
                    onClick = onToggleBalanceVisibility,
                    modifier = Modifier.semantics {
                        contentDescription = if (state.isBalanceHidden) "Show balances" else "Hide balances"
                    },
                ) {
                    Icon(
                        imageVector = if (state.isBalanceHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = null,
                    )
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
                bottom = spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.sectionGap),
        ) {
            when {
                state.isLoading -> {
                    item { LoadingStateView("Loading local ledger...") }
                }

                state.errorMessage != null -> {
                    item {
                        ErrorStateView(
                            title = "Unable to load financial summary",
                            message = state.errorMessage,
                            onRetry = {},
                        )
                    }
                }

                else -> {
                    item {
                        BalanceHeroCard(
                            state = state,
                            semanticIncome = semantic.income,
                            semanticExpense = semantic.expense,
                        )
                    }

                    item {
                        SectionHeader(title = "Quick actions")
                        Spacer(modifier = Modifier.height(spacing.sm))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs),
                        ) {
                            AssistChip(
                                onClick = { onOpenTransactionEditor(EditorTransactionMode.EXPENSE) },
                                leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                                label = { Text("Add expense") },
                            )
                            AssistChip(
                                onClick = { onOpenTransactionEditor(EditorTransactionMode.INCOME) },
                                leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                                label = { Text("Add income") },
                            )
                            AssistChip(
                                onClick = { onOpenTransactionEditor(EditorTransactionMode.TRANSFER) },
                                leadingIcon = { Icon(Icons.Outlined.SwapHoriz, contentDescription = null) },
                                label = { Text("Transfer") },
                            )
                            AssistChip(
                                onClick = onNavigateToAccounts,
                                leadingIcon = { Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null) },
                                label = { Text("Accounts") },
                            )
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Obligations & Tasks",
                            actionLabel = "All tasks",
                            onActionClick = onNavigateToTasks,
                        )
                        Spacer(modifier = Modifier.height(spacing.sm))
                        val combinedObligations = (state.overdueTasks + state.upcomingTasks).take(4)
                        if (combinedObligations.isEmpty() && state.recentlyCompletedTasks.isEmpty() && state.unpaidObligationsTotalPaise == 0L) {
                            EmptyStateView(
                                icon = Icons.Outlined.TaskAlt,
                                title = "No upcoming obligations",
                                description = "Bills, payment reminders, and savings tasks appear here.",
                                actionLabel = "Open tasks",
                                onActionClick = onNavigateToTasks,
                            )
                        } else {
                            MoneyTaskCard(modifier = Modifier.clickable(onClick = onNavigateToTasks)) {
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
                                            amountPaise = state.unpaidObligationsTotalPaise,
                                            style = MoneyAmountTextStyles.summaryMetric,
                                            isMasked = state.isBalanceHidden,
                                            semanticLabelPrefix = "Pending unpaid obligations",
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "${state.overdueTasks.size} overdue · ${state.upcomingTasks.size} upcoming",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (state.overdueTasks.isNotEmpty()) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "${state.partiallyPaidCount} partially paid",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(spacing.xs))
                                Text(
                                    text = state.obligationsPeriodLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                if (combinedObligations.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(spacing.md))
                                    combinedObligations.forEachIndexed { idx, task ->
                                        val isOverdue = state.overdueTasks.any { it.id == task.id }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(task.title, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    text = buildString {
                                                        append(if (isOverdue) "Overdue · " else "Due ")
                                                        append(task.dueDate.format(dateFmt))
                                                        append(" · ")
                                                        append(task.paymentStatus.name.replace('_', ' '))
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (isOverdue) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            if (task.isMonetary) {
                                                MoneyAmountText(
                                                    amountPaise = task.remainingAmountPaise,
                                                    style = MoneyAmountTextStyles.listRow,
                                                    isMasked = state.isBalanceHidden,
                                                )
                                            }
                                        }
                                        if (idx < combinedObligations.lastIndex) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(vertical = spacing.xs),
                                                color = MaterialTheme.colorScheme.outlineVariant,
                                            )
                                        }
                                    }
                                }

                                if (state.recentlyCompletedTasks.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(spacing.md))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Spacer(modifier = Modifier.height(spacing.sm))
                                    Text(
                                        text = "Recently completed",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    state.recentlyCompletedTasks.forEach { done ->
                                        Row(
                                            modifier = Modifier.padding(top = spacing.xs),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                            Text(
                                                text = "${done.title} (${done.paymentStatus.name.replace('_', ' ')})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Budgets & Savings Goals",
                            actionLabel = if (state.budgetEvaluations.isNotEmpty() || state.activeGoals.isEmpty()) "Budgets" else "Goals",
                            onActionClick = {
                                if (state.budgetEvaluations.isNotEmpty() || state.activeGoals.isEmpty()) {
                                    onNavigateToBudgets()
                                } else {
                                    onNavigateToGoals()
                                }
                            },
                        )
                        Spacer(modifier = Modifier.height(spacing.sm))
                        MoneyTaskCard {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                if (state.budgetEvaluations.isEmpty() && state.activeGoals.isEmpty()) {
                                    Text(
                                        text = "No budgets or savings goals set yet. Configure category spending caps or goal earmarks.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                } else {
                                    if (state.budgetEvaluations.isNotEmpty()) {
                                        val topBudgets = state.budgetEvaluations.take(2)
                                        topBudgets.forEach { eval ->
                                            val catName = state.categoryNamesById[eval.budget.categoryId] ?: "Budget"
                                            val pct = if (eval.effectiveLimitPaise <= 0L) 0f else {
                                                (eval.spentPaise.toFloat() / eval.effectiveLimitPaise.toFloat()).coerceIn(0f, 1f)
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(catName, style = MaterialTheme.typography.titleSmall)
                                                    Text(
                                                        text = "${InrFormatter.format(eval.spentPaise)} / ${InrFormatter.format(eval.effectiveLimitPaise)}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (eval.overspentPaise > 0L) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                LinearProgressIndicator(
                                                    progress = { pct },
                                                    color = if (eval.overspentPaise > 0L) semantic.expense else MaterialTheme.colorScheme.primary,
                                                    trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                        }
                                    }
                                    if (state.activeGoals.isNotEmpty()) {
                                        if (state.budgetEvaluations.isNotEmpty()) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${state.activeGoals.size} active savings goal(s)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                )
                                                Text(
                                                    text = "Earmarked from existing wealth (no net-worth double-count)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            MoneyAmountText(
                                                amountPaise = state.totalEarmarkedGoalsPaise,
                                                style = MoneyAmountTextStyles.listRow,
                                                isMasked = state.isBalanceHidden,
                                            )
                                        }
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                                ) {
                                    AssistChip(
                                        onClick = onNavigateToBudgets,
                                        leadingIcon = { Icon(Icons.Outlined.PieChart, contentDescription = null) },
                                        label = { Text("Budgets") },
                                    )
                                    AssistChip(
                                        onClick = onNavigateToGoals,
                                        leadingIcon = { Icon(Icons.Outlined.Savings, contentDescription = null) },
                                        label = { Text("Savings goals") },
                                    )
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Accounts (${state.accounts.size})",
                            actionLabel = "Manage",
                            onActionClick = onNavigateToAccounts,
                        )
                        Spacer(modifier = Modifier.height(spacing.sm))
                        if (state.accounts.isEmpty()) {
                            EmptyStateView(
                                icon = Icons.Outlined.AccountBalanceWallet,
                                title = "No accounts added yet",
                                description = "Create a Bank, Cash, or Savings account to begin recording transactions.",
                                actionLabel = "Add account",
                                onActionClick = onNavigateToAccounts,
                            )
                        } else {
                            MoneyTaskCard {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                                    state.accounts.forEachIndexed { idx, account ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(account.name, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    text = account.accountType.name.replace('_', ' '),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            MoneyAmountText(
                                                amountPaise = account.derivedBalancePaise,
                                                style = MoneyAmountTextStyles.listRow,
                                                isMasked = state.isBalanceHidden,
                                                semanticLabelPrefix = account.name,
                                            )
                                        }
                                        if (idx < state.accounts.lastIndex) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Recent activity",
                            actionLabel = "All activity",
                            onActionClick = onNavigateToActivity,
                        )
                        Spacer(modifier = Modifier.height(spacing.sm))
                        if (state.recentActivity.isEmpty()) {
                            EmptyStateView(
                                icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                                title = "No recent transactions",
                                description = "Recorded income, expenses, transfers, and opening balances appear here.",
                                modifier = Modifier.padding(bottom = spacing.lg),
                            )
                        } else {
                            MoneyTaskCard {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                                    state.recentActivity.forEachIndexed { idx, tx ->
                                        val title = tx.description.ifEmpty {
                                            state.categoryNamesById[tx.categoryId]
                                                ?: tx.transactionType.name.replace('_', ' ')
                                        }
                                        val subtitle = when (tx.transactionType) {
                                            TransactionType.TRANSFER -> {
                                                val from = state.accountNamesById[tx.fromAccountId] ?: "Account"
                                                val to = state.accountNamesById[tx.toAccountId] ?: "Account"
                                                "$from → $to"
                                            }
                                            else -> state.accountNamesById[tx.accountId] ?: "Account"
                                        }
                                        val (color, prefix) = when (tx.transactionType) {
                                            TransactionType.INCOME, TransactionType.OPENING_BALANCE ->
                                                semantic.income to "+"
                                            TransactionType.EXPENSE, TransactionType.OPENING_LIABILITY ->
                                                semantic.expense to "-"
                                            TransactionType.TRANSFER ->
                                                semantic.transfer to "⇄ "
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(title, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            MoneyAmountText(
                                                amountPaise = tx.amountPaise,
                                                style = MoneyAmountTextStyles.listRow,
                                                color = color,
                                                prefix = prefix,
                                                isMasked = state.isBalanceHidden,
                                            )
                                        }
                                        if (idx < state.recentActivity.lastIndex) {
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(spacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = state.encryptedStorageSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceHeroCard(
    state: HomeUiState,
    semanticIncome: Color,
    semanticExpense: Color,
) {
    val spacing = MoneyTaskThemeTokens.spacing

    MoneyTaskCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Net worth (Active accounts)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            StatusBadge(
                label = "Ledger derived",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(modifier = Modifier.height(spacing.xs))
        MoneyAmountText(
            amountPaise = state.totalBalancePaise,
            style = MoneyAmountTextStyles.heroBalance,
            isMasked = state.isBalanceHidden,
            semanticLabelPrefix = "Net worth",
        )
        if (state.reportingPeriodLabel.isNotEmpty()) {
            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = state.reportingPeriodLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(spacing.md))
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 320.dp
            if (isWide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    MetricSummaryBlock(
                        label = "Month income",
                        amountPaise = state.monthlyIncomePaise,
                        color = semanticIncome,
                        isMasked = state.isBalanceHidden,
                        modifier = Modifier.weight(1f),
                    )
                    MetricSummaryBlock(
                        label = "Month expense",
                        amountPaise = state.monthlyExpensePaise,
                        color = semanticExpense,
                        isMasked = state.isBalanceHidden,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    MetricSummaryBlock(
                        label = "Month income",
                        amountPaise = state.monthlyIncomePaise,
                        color = semanticIncome,
                        isMasked = state.isBalanceHidden,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    MetricSummaryBlock(
                        label = "Month expense",
                        amountPaise = state.monthlyExpensePaise,
                        color = semanticExpense,
                        isMasked = state.isBalanceHidden,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricSummaryBlock(
    label: String,
    amountPaise: Long,
    color: Color,
    isMasked: Boolean,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.padding(spacing.md)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(spacing.xxs))
            MoneyAmountText(
                amountPaise = amountPaise,
                style = MoneyAmountTextStyles.summaryMetric,
                color = color,
                isMasked = isMasked,
                semanticLabelPrefix = label,
            )
        }
    }
}
