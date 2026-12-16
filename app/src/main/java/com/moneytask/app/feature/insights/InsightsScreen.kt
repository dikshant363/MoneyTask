package com.moneytask.app.feature.insights

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytask.app.core.formatting.InrFormatter
import com.moneytask.app.domain.model.InsightsCalculator
import com.moneytask.app.domain.model.InsightsPeriod
import com.moneytask.app.domain.model.MonthlyCashflowPoint
import com.moneytask.app.ui.components.EmptyStateView
import com.moneytask.app.ui.components.ErrorStateView
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.PrimaryTopBarAddButton
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.theme.MoneyAmountTextStyles
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(
    state: InsightsUiState,
    onSelectPeriod: (InsightsPeriod) -> Unit,
    onOpenQuickAdd: () -> Unit,
    onNavigateToBudgets: () -> Unit,
    onNavigateToGoals: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val rangeFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    val monthFmt = remember { DateTimeFormatter.ofPattern("MMM") }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "Insights",
            subtitle = "Ledger-derived reports & planning health",
            actions = {
                PrimaryTopBarAddButton(
                    contentDescription = "Add transaction or money task",
                    onClick = onOpenQuickAdd,
                )
            },
        )

        when {
            state.isLoading -> LoadingStateView(message = "Computing ledger insights...")
            state.errorMessage != null -> ErrorStateView(
                title = "Unable to compute insights",
                message = state.errorMessage,
                onRetry = {},
            )
            state.summary == null -> EmptyStateView(
                icon = Icons.Outlined.BarChart,
                title = "No ledger insights yet",
                description = "Add income or expense entries to unlock cashflow and category analytics.",
                actionLabel = "Add entry",
                onActionClick = onOpenQuickAdd,
            )
            else -> {
                val summary = state.summary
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
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                            verticalArrangement = Arrangement.spacedBy(spacing.xs),
                        ) {
                            InsightsPeriod.entries.forEach { period ->
                                FilterChip(
                                    selected = period == state.selectedPeriod,
                                    onClick = { onSelectPeriod(period) },
                                    label = { Text(period.label) },
                                )
                            }
                        }
                    }

                    item {
                        MoneyTaskCard {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Text(
                                    text = "${summary.periodStart.format(rangeFmt)} – ${summary.periodEnd.format(rangeFmt)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(summary.incomePaise, style = MoneyAmountTextStyles.summaryMetric, color = semantic.income)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Expenses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(summary.expensePaise, style = MoneyAmountTextStyles.summaryMetric, color = semantic.expense)
                                    }
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column {
                                        Text("Net cashflow", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(
                                            amountPaise = kotlin.math.abs(summary.netCashflowPaise),
                                            style = MoneyAmountTextStyles.listRow,
                                            prefix = if (summary.netCashflowPaise >= 0L) "+" else "-",
                                            color = if (summary.netCashflowPaise >= 0L) semantic.income else semantic.expense,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Savings rate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = InsightsCalculator.formatBasisPointsPercent(summary.savingsRateBasisPoints),
                                            style = MoneyAmountTextStyles.listRow,
                                            color = if ((summary.savingsRateBasisPoints ?: 0L) >= 0L) MaterialTheme.colorScheme.onSurface else semantic.expense,
                                        )
                                    }
                                }
                                Text(
                                    text = "Derived from non-voided Income & Expense rows only; transfers, opening balances, and goal earmarks are excluded.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (!summary.hasLedgerActivityInPeriod) {
                        item {
                            EmptyStateView(
                                icon = Icons.Outlined.BarChart,
                                title = "No income or expenses in ${summary.period.label.lowercase()}",
                                description = "Add transactions in Activity or try a broader date window above.",
                                actionLabel = "Add transaction",
                                onActionClick = onOpenQuickAdd,
                            )
                        }
                    } else {
                        item {
                            SectionHeader(title = "Top Spending Categories")
                            Spacer(modifier = Modifier.height(spacing.xs))
                            MoneyTaskCard {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                                    if (summary.categoryBreakdown.isEmpty()) {
                                        Text(
                                            text = "No expenses recorded in this period.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    } else {
                                        summary.categoryBreakdown.forEach { cat ->
                                            val ratio = if (summary.expensePaise > 0L) {
                                                (cat.spentPaise.toFloat() / summary.expensePaise.toFloat()).coerceIn(0f, 1f)
                                            } else {
                                                0f
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                ) {
                                                    Text(
                                                        text = "${cat.categoryName} (${cat.transactionCount})",
                                                        style = MaterialTheme.typography.titleSmall,
                                                    )
                                                    Text(
                                                        text = "${InrFormatter.format(cat.spentPaise)} · ${cat.sharePercent}%",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                LinearProgressIndicator(
                                                    progress = { ratio },
                                                    color = semantic.expense,
                                                    trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(title = "6-Month Cashflow Trend")
                        Spacer(modifier = Modifier.height(spacing.xs))
                        MoneyTaskCard {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                MonthlyTrendBarChart(
                                    points = summary.monthlyTrends,
                                    incomeColor = semantic.income,
                                    expenseColor = semantic.expense,
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    summary.monthlyTrends.forEach { pt ->
                                        Text(
                                            text = pt.month.format(monthFmt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Text(
                                    text = "Green bars show monthly income; red bars show monthly expense.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Budget Performance (${summary.budgetEvaluations.size})",
                            actionLabel = "Manage",
                            onActionClick = onNavigateToBudgets,
                        )
                        Spacer(modifier = Modifier.height(spacing.xs))
                        MoneyTaskCard {
                            if (summary.budgetEvaluations.isEmpty()) {
                                Text(
                                    text = "No category budgets configured yet. Open Budgets from More or tap Manage.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                    summary.budgetEvaluations.forEach { eval ->
                                        val catName = state.budgetCategoryNames[eval.budget.categoryId] ?: "Category"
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
                            }
                        }
                    }

                    item {
                        SectionHeader(
                            title = "Savings Goals & Wealth Allocation",
                            actionLabel = "Manage",
                            onActionClick = onNavigateToGoals,
                        )
                        Spacer(modifier = Modifier.height(spacing.xs))
                        MoneyTaskCard {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Net worth", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(summary.netWorthPaise, style = MoneyAmountTextStyles.listRow)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Earmarked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(summary.totalEarmarkedPaise, style = MoneyAmountTextStyles.listRow, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Unallocated", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(summary.unallocatedWealthPaise, style = MoneyAmountTextStyles.listRow)
                                    }
                                }
                                if (summary.activeGoals.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    summary.activeGoals.forEach { g ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(g.title, style = MaterialTheme.typography.bodySmall)
                                            Text(
                                                text = "${InrFormatter.format(g.allocatedPaise)} / ${InrFormatter.format(g.targetPaise)} (${g.progressPercent}%)",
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
                        Text(
                            text = "Note: Pre-app opening balances reflect account wealth at setup and are not retrofitted into historical income/expense months.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyTrendBarChart(
    points: List<MonthlyCashflowPoint>,
    incomeColor: androidx.compose.ui.graphics.Color,
    expenseColor: androidx.compose.ui.graphics.Color,
) {
    val maxVal = remember(points) {
        points.maxOfOrNull { maxOf(it.incomePaise, it.expensePaise) }?.coerceAtLeast(1L) ?: 1L
    }
    val desc = remember(points) {
        points.joinToString("; ") {
            "${it.month}: income ${InrFormatter.format(it.incomePaise)}, expense ${InrFormatter.format(it.expensePaise)}"
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .semantics { contentDescription = desc },
    ) {
        if (points.isEmpty()) return@Canvas
        val slotWidth = size.width / points.size
        val barWidth = (slotWidth * 0.28f).coerceAtLeast(6f)
        val gap = (slotWidth * 0.08f).coerceAtLeast(2f)
        val maxHeight = size.height - 8f

        points.forEachIndexed { index, pt ->
            val centerX = slotWidth * index + slotWidth / 2f
            val incHeight = ((pt.incomePaise.toDouble() / maxVal.toDouble()) * maxHeight).toFloat().coerceAtLeast(if (pt.incomePaise > 0L) 4f else 0f)
            val expHeight = ((pt.expensePaise.toDouble() / maxVal.toDouble()) * maxHeight).toFloat().coerceAtLeast(if (pt.expensePaise > 0L) 4f else 0f)

            if (incHeight > 0f) {
                drawRoundRect(
                    color = incomeColor,
                    topLeft = Offset(centerX - barWidth - gap / 2f, size.height - incHeight),
                    size = Size(barWidth, incHeight),
                    cornerRadius = CornerRadius(6f, 6f),
                )
            }
            if (expHeight > 0f) {
                drawRoundRect(
                    color = expenseColor,
                    topLeft = Offset(centerX + gap / 2f, size.height - expHeight),
                    size = Size(barWidth, expHeight),
                    cornerRadius = CornerRadius(6f, 6f),
                )
            }
        }
    }
}
