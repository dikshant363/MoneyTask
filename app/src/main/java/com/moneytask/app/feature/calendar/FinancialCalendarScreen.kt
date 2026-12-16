package com.moneytask.app.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moneytask.app.core.formatting.InrFormatter
import com.moneytask.app.domain.model.CalendarDaySummary
import com.moneytask.app.domain.model.PaymentStatus
import com.moneytask.app.domain.model.TaskWorkflowStatus
import com.moneytask.app.domain.model.TransactionType
import com.moneytask.app.ui.components.ErrorStateView
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.components.StatusBadge
import com.moneytask.app.ui.theme.MoneyAmountTextStyles
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun FinancialCalendarScreen(
    state: FinancialCalendarUiState,
    onNavigateBack: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToToday: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val monthFmt = remember { DateTimeFormatter.ofPattern("MMMM yyyy") }
    val dayFmt = remember { DateTimeFormatter.ofPattern("EEEE, dd MMM yyyy") }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "Financial Calendar",
            subtitle = "Daily cashflow & task obligations",
            navigationIcon = {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.semantics { contentDescription = "Navigate back" },
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                }
            },
            actions = {
                TextButton(onClick = onJumpToToday) {
                    Text("Today")
                }
            },
        )

        when {
            state.isLoading -> LoadingStateView(message = "Building financial calendar...")
            state.errorMessage != null -> ErrorStateView(
                title = "Unable to load calendar",
                message = state.errorMessage,
                onRetry = {},
            )
            else -> {
                val monthSummary = state.monthSummary
                val selectedDay = state.selectedDaySummary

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
                        MoneyTaskCard {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = onPreviousMonth,
                                        modifier = Modifier.semantics { contentDescription = "Previous month" },
                                    ) {
                                        Icon(Icons.Outlined.ChevronLeft, contentDescription = null)
                                    }
                                    Text(
                                        text = state.selectedMonth.format(monthFmt),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    IconButton(
                                        onClick = onNextMonth,
                                        modifier = Modifier.semantics { contentDescription = "Next month" },
                                    ) {
                                        Icon(Icons.Outlined.ChevronRight, contentDescription = null)
                                    }
                                }

                                if (monthSummary != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            MoneyAmountText(monthSummary.monthIncomePaise, style = MoneyAmountTextStyles.listRow, color = semantic.income)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Expense", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            MoneyAmountText(monthSummary.monthExpensePaise, style = MoneyAmountTextStyles.listRow, color = semantic.expense)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Unpaid due", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            MoneyAmountText(monthSummary.scheduledObligationsRemainingPaise, style = MoneyAmountTextStyles.listRow)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        MoneyTaskCard {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { d ->
                                        Text(
                                            text = d,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                val firstDay = state.selectedMonth.atDay(1)
                                val leadingEmpty = (firstDay.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
                                val daysInMonth = state.selectedMonth.lengthOfMonth()
                                val totalCells = ((leadingEmpty + daysInMonth + 6) / 7) * 7
                                val rows = totalCells / 7

                                for (r in 0 until rows) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(spacing.xxs),
                                    ) {
                                        for (c in 0 until 7) {
                                            val cellIndex = r * 7 + c
                                            val dayNum = cellIndex - leadingEmpty + 1
                                            if (dayNum < 1 || dayNum > daysInMonth) {
                                                Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                                            } else {
                                                val date = state.selectedMonth.atDay(dayNum)
                                                val dayData = monthSummary?.daysByDate?.get(date)
                                                CalendarDayCell(
                                                    dayNumber = dayNum,
                                                    isToday = date == state.today,
                                                    isSelected = date == state.selectedDate,
                                                    dayData = dayData,
                                                    onClick = { onSelectDate(date) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader(title = state.selectedDate.format(dayFmt))
                        Spacer(modifier = Modifier.height(spacing.xs))
                        MoneyTaskCard {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Day income", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(selectedDay.incomePaise, style = MoneyAmountTextStyles.listRow, color = semantic.income)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Day expense", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(selectedDay.expensePaise, style = MoneyAmountTextStyles.listRow, color = semantic.expense)
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Unpaid due", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        MoneyAmountText(selectedDay.pendingObligationsPaise, style = MoneyAmountTextStyles.listRow)
                                    }
                                }

                                if (!selectedDay.hasActivity) {
                                    Text(
                                        text = "No transactions or task obligations recorded for this date.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                if (selectedDay.tasks.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text("Obligations & Tasks (${selectedDay.tasks.size})", style = MaterialTheme.typography.titleSmall)
                                    selectedDay.tasks.forEach { task ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(task.title, style = MaterialTheme.typography.bodyMedium)
                                                Text(
                                                    text = buildString {
                                                        append(
                                                            when (task.workflowStatus) {
                                                                TaskWorkflowStatus.COMPLETED -> "Completed"
                                                                TaskWorkflowStatus.CANCELLED -> "Cancelled"
                                                                TaskWorkflowStatus.PENDING -> "Pending"
                                                            },
                                                        )
                                                        if (task.paymentStatus != PaymentStatus.NOT_APPLICABLE) {
                                                            append(" · ")
                                                            append(task.paymentStatus.name.replace('_', ' '))
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            if (task.isMonetary) {
                                                MoneyAmountText(
                                                    amountPaise = task.remainingAmountPaise,
                                                    style = MoneyAmountTextStyles.listRow,
                                                )
                                            }
                                        }
                                    }
                                }

                                if (selectedDay.transactions.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text("Ledger Entries (${selectedDay.transactions.size})", style = MaterialTheme.typography.titleSmall)
                                    selectedDay.transactions.forEach { tx ->
                                        val label = when (tx.transactionType) {
                                            TransactionType.TRANSFER -> {
                                                val from = state.accountNames[tx.fromAccountId] ?: "Account"
                                                val to = state.accountNames[tx.toAccountId] ?: "Account"
                                                tx.description.ifBlank { "Transfer: $from → $to" }
                                            }
                                            TransactionType.OPENING_BALANCE -> "Opening balance"
                                            TransactionType.OPENING_LIABILITY -> "Opening liability"
                                            TransactionType.INCOME,
                                            TransactionType.EXPENSE,
                                            -> tx.description.ifBlank { state.categoryNames[tx.categoryId] ?: tx.transactionType.name }
                                        }
                                        val amountColor = when (tx.transactionType) {
                                            TransactionType.INCOME, TransactionType.OPENING_BALANCE -> semantic.income
                                            TransactionType.EXPENSE, TransactionType.OPENING_LIABILITY -> semantic.expense
                                            TransactionType.TRANSFER -> semantic.transfer
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(label, style = MaterialTheme.typography.bodyMedium)
                                                StatusBadge(
                                                    label = tx.transactionType.name.replace('_', ' '),
                                                    containerColor = amountColor.copy(alpha = 0.12f),
                                                    contentColor = amountColor,
                                                )
                                            }
                                            MoneyAmountText(
                                                amountPaise = tx.amountPaise,
                                                style = MoneyAmountTextStyles.listRow,
                                                color = amountColor,
                                                prefix = when (tx.transactionType) {
                                                    TransactionType.INCOME, TransactionType.OPENING_BALANCE -> "+"
                                                    TransactionType.EXPENSE, TransactionType.OPENING_LIABILITY -> "-"
                                                    TransactionType.TRANSFER -> "⇄ "
                                                },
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
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    isToday: Boolean,
    isSelected: Boolean,
    dayData: CalendarDaySummary?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = MoneyTaskThemeTokens.semantic
    val bg = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.outline
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    val desc = buildString {
        append("Day $dayNumber")
        if (dayData != null) {
            if (dayData.incomePaise > 0L) append(", income ${InrFormatter.format(dayData.incomePaise)}")
            if (dayData.expensePaise > 0L) append(", expense ${InrFormatter.format(dayData.expensePaise)}")
            if (dayData.pendingTasksCount > 0) append(", ${dayData.pendingTasksCount} pending tasks")
            if (dayData.completedUnpaidTasksCount > 0) append(", ${dayData.completedUnpaidTasksCount} completed unpaid")
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.small)
            .background(bg)
            .border(1.dp, borderColor, MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .semantics { contentDescription = desc }
            .padding(2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = dayNumber.toString(),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (isToday || isSelected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                if ((dayData?.incomePaise ?: 0L) > 0L) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(semantic.income))
                }
                if ((dayData?.expensePaise ?: 0L) > 0L) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(semantic.expense))
                }
                if (dayData?.hasUnpaidObligation == true) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(semantic.warning))
                }
            }
        }
    }
}
