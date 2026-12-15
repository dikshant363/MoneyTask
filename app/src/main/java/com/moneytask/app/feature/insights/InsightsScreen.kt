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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytask.app.ui.components.EmptyStateView
import com.moneytask.app.ui.components.ErrorStateView
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.PreviewStateModeBar
import com.moneytask.app.ui.components.PrimaryTopBarAddButton
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.components.UiShellStateMode
import com.moneytask.app.ui.theme.MoneyAmountTextStyles
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(
    state: InsightsUiState,
    onSelectMode: (UiShellStateMode) -> Unit,
    onSelectPeriod: (InsightsPeriodPreview) -> Unit,
    modifier: Modifier = Modifier,
    onOpenQuickAdd: () -> Unit = {},
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "Insights",
            subtitle = "Cashflow & category overview",
            actions = {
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
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            item {
                PreviewStateModeBar(
                    selectedMode = state.mode,
                    onSelectMode = onSelectMode,
                )
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    InsightsPeriodPreview.entries.forEach { period ->
                        FilterChip(
                            selected = period == state.selectedPeriod,
                            onClick = { onSelectPeriod(period) },
                            label = { Text(period.label) },
                        )
                    }
                }
            }

            when (state.mode) {
                UiShellStateMode.LOADING -> {
                    item {
                        LoadingStateView(message = "Preparing insights layout...")
                    }
                }

                UiShellStateMode.ERROR -> {
                    item {
                        ErrorStateView(
                            title = "Could not load insights",
                            message = "Placeholder error state for UI resilience verification.",
                            onRetry = { onSelectMode(UiShellStateMode.EMPTY) },
                        )
                    }
                }

                UiShellStateMode.EMPTY -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            SummaryStatCard(
                                label = "Income",
                                amountPaise = 0L,
                                color = semantic.income,
                                modifier = Modifier.weight(1f),
                            )
                            SummaryStatCard(
                                label = "Expense",
                                amountPaise = 0L,
                                color = semantic.expense,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item {
                        EmptyStateView(
                            icon = Icons.Outlined.BarChart,
                            title = "No financial insights yet",
                            description = "Reports and charts compute automatically from real Room transactions in Phase 7. No conclusions are fabricated here.",
                        )
                    }
                }

                UiShellStateMode.SAMPLE_PREVIEW -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            SummaryStatCard(
                                label = "Income",
                                amountPaise = state.incomePaise,
                                color = semantic.income,
                                modifier = Modifier.weight(1f),
                            )
                            SummaryStatCard(
                                label = "Expense",
                                amountPaise = state.expensePaise,
                                color = semantic.expense,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item {
                        SummaryStatCard(
                            label = "Net cashflow (Sample placeholder)",
                            amountPaise = state.netPaise,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        SectionHeader(title = "Income vs. expense chart (Placeholder)")
                        Spacer(modifier = Modifier.height(spacing.xs))
                        MoneyTaskCard {
                            val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            val incomeColor = semantic.income
                            val expenseColor = semantic.expense
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(120.dp)
                                    .semantics {
                                        contentDescription = "Placeholder bar chart frame comparing sample income and expense layout"
                                    },
                            ) {
                                val barWidth = size.width * 0.14f
                                val gap = size.width * 0.08f
                                val baseBottom = size.height - 8.dp.toPx()
                                val heights = listOf(0.85f, 0.42f, 0.72f, 0.50f)
                                heights.forEachIndexed { idx, ratio ->
                                    val x = 12.dp.toPx() + idx * (barWidth + gap)
                                    val barH = (size.height - 20.dp.toPx()) * ratio
                                    drawRoundRect(
                                        color = trackColor,
                                        topLeft = Offset(x, 8.dp.toPx()),
                                        size = Size(barWidth, size.height - 16.dp.toPx()),
                                        cornerRadius = CornerRadius(8.dp.toPx()),
                                    )
                                    drawRoundRect(
                                        color = if (idx % 2 == 0) incomeColor else expenseColor,
                                        topLeft = Offset(x, baseBottom - barH),
                                        size = Size(barWidth, barH),
                                        cornerRadius = CornerRadius(8.dp.toPx()),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(spacing.sm))
                            Text(
                                text = "Visual chart container only; real series values arrive in Phase 7.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    item {
                        SectionHeader(title = "Category breakdown (Placeholder)")
                        Spacer(modifier = Modifier.height(spacing.xs))
                        MoneyTaskCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.lg),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val primaryRing = MaterialTheme.colorScheme.primary
                                val secondaryRing = semantic.transfer
                                val trackRing = MaterialTheme.colorScheme.surfaceContainerHigh
                                Canvas(
                                    modifier = Modifier
                                        .size(88.dp)
                                        .semantics {
                                            contentDescription = "Placeholder donut chart ring for category breakdown"
                                        },
                                ) {
                                    val stroke = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                                    drawArc(
                                        color = trackRing,
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = stroke,
                                    )
                                    drawArc(
                                        color = primaryRing,
                                        startAngle = -90f,
                                        sweepAngle = 210f,
                                        useCenter = false,
                                        style = stroke,
                                    )
                                    drawArc(
                                        color = secondaryRing,
                                        startAngle = 132f,
                                        sweepAngle = 110f,
                                        useCenter = false,
                                        style = stroke,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Category share layout",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Spacer(modifier = Modifier.height(spacing.xs))
                                    Text(
                                        text = "Will aggregate expense categories from Room queries once Phase 5 & 7 are implemented.",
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
}

@Composable
private fun SummaryStatCard(
    label: String,
    amountPaise: Long,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    MoneyTaskCard(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(spacing.xs))
        MoneyAmountText(
            amountPaise = amountPaise,
            style = MoneyAmountTextStyles.summaryMetric,
            color = color,
            semanticLabelPrefix = label,
        )
    }
}
