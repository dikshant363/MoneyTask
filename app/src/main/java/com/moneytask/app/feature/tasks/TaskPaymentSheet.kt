package com.moneytask.app.feature.tasks

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.unit.dp
import com.moneytask.app.core.formatting.InrFormatter
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.TaskType
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.NumericAmountKeypad
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.theme.MoneyAmountTextStyles
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskPaymentSheet(
    draft: TaskPaymentDraftState,
    onDismiss: () -> Unit,
    onDigit: (Char) -> Unit,
    onDecimal: () -> Unit,
    onBackspace: () -> Unit,
    onClearAmount: () -> Unit,
    onQuickFraction: (Long, Long) -> Unit,
    onSelectAccount: (String) -> Unit,
    onSelectToAccount: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectPaymentMethod: (PaymentMethod) -> Unit,
    onUpdateUpiReference: (String) -> Unit,
    onUpdateDescription: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSubmit: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    var showDatePicker by remember { mutableStateOf(false) }
    val isSavings = draft.task.taskType == TaskType.SAVINGS

    ModalBottomSheet(
        onDismissRequest = { if (!draft.isSubmitting) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text(
                text = if (isSavings) "Record Savings Transfer" else "Record Task Payment",
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "${draft.task.title} · Remaining ${InrFormatter.format(draft.task.remainingAmountPaise)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            MoneyTaskCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                Text(
                    text = draft.parsedPaise?.let { InrFormatter.format(it) }
                        ?: "₹${draft.amountInput.ifEmpty { "0" }}",
                    style = MoneyAmountTextStyles.heroBalance,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    FilterChip(
                        selected = draft.parsedPaise == draft.task.remainingAmountPaise,
                        onClick = { onQuickFraction(1L, 1L) },
                        label = { Text("Full remaining") },
                    )
                    if (draft.task.remainingAmountPaise >= 200L) {
                        FilterChip(
                            selected = draft.parsedPaise == draft.task.remainingAmountPaise / 2L,
                            onClick = { onQuickFraction(1L, 2L) },
                            label = { Text("Half") },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(spacing.sm))
                NumericAmountKeypad(
                    enabled = !draft.isSubmitting,
                    onDigitClick = onDigit,
                    onDecimalClick = onDecimal,
                    onBackspaceClick = onBackspace,
                    onClearClick = onClearAmount,
                )
            }

            SectionHeader(title = if (isSavings) "From Account" else "Pay From Account")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                draft.accounts.forEach { acc ->
                    FilterChip(
                        selected = draft.accountId == acc.id,
                        onClick = { onSelectAccount(acc.id) },
                        label = { Text("${acc.name} (${InrFormatter.format(acc.derivedBalancePaise)})") },
                    )
                }
            }

            if (isSavings) {
                SectionHeader(title = "To Savings Account")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    draft.accounts.forEach { acc ->
                        FilterChip(
                            selected = draft.toAccountId == acc.id,
                            onClick = { onSelectToAccount(acc.id) },
                            label = { Text(acc.name) },
                        )
                    }
                }
            } else if (draft.expenseCategories.isNotEmpty()) {
                SectionHeader(title = "Expense Category")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    draft.expenseCategories.forEach { cat ->
                        FilterChip(
                            selected = draft.categoryId == cat.id,
                            onClick = { onSelectCategory(cat.id) },
                            label = { Text(cat.name) },
                        )
                    }
                }
            }

            SectionHeader(title = "Payment Method & Date")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        selected = draft.paymentMethod == method,
                        onClick = { onSelectPaymentMethod(method) },
                        label = { Text(method.label) },
                    )
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                enabled = !draft.isSubmitting,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                Spacer(modifier = Modifier.padding(horizontal = spacing.xs))
                Text(draft.transactionDate.format(dateFmt))
            }

            OutlinedTextField(
                value = draft.upiReference,
                onValueChange = onUpdateUpiReference,
                enabled = !draft.isSubmitting,
                singleLine = true,
                label = { Text("UPI / transaction reference (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = draft.description,
                onValueChange = onUpdateDescription,
                enabled = !draft.isSubmitting,
                singleLine = true,
                label = { Text("Payment note") },
                modifier = Modifier.fillMaxWidth(),
            )

            if (draft.errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = draft.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(spacing.md),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !draft.isSubmitting,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = spacing.minTouchTarget),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = onSubmit,
                    enabled = !draft.isSubmitting,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = spacing.minTouchTarget),
                ) {
                    Text(if (draft.isSubmitting) "Recording..." else "Confirm Payment")
                }
            }
            Spacer(modifier = Modifier.height(spacing.lg))
        }
    }

    if (showDatePicker) {
        val initialMillis = draft.transactionDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let {
                            onSelectDate(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                        }
                        showDatePicker = false
                    },
                ) { Text("Select") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
