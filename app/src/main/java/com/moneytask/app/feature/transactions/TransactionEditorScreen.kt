package com.moneytask.app.feature.transactions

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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.moneytask.app.core.formatting.InrFormatter
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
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
fun TransactionEditorScreen(
    state: TransactionEditorUiState,
    onSelectMode: (EditorTransactionMode) -> Unit,
    onDigit: (Char) -> Unit,
    onDecimal: () -> Unit,
    onBackspace: () -> Unit,
    onClearAmount: () -> Unit,
    onSelectAccount: (String) -> Unit,
    onSelectFromAccount: (String) -> Unit,
    onSelectToAccount: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    onSelectPaymentMethod: (PaymentMethod) -> Unit,
    onUpdateUpiReference: (String) -> Unit,
    onUpdateDescription: (String) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onNavigateToAccounts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    var showDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(state.savedSuccessfully) {
        if (state.savedSuccessfully) {
            onCancel()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = if (state.isEditMode) "Edit Transaction" else "Record ${state.mode.label}",
            subtitle = if (state.isEditMode) {
                "Voids original and posts replacement entry"
            } else {
                "Stored locally in paise (INR)"
            },
            navigationIcon = {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.semantics { contentDescription = "Cancel transaction entry" },
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
            },
        )

        if (state.isLoading) {
            Column(modifier = Modifier.padding(spacing.screenHorizontal)) {
                LoadingStateView(message = "Loading accounts and categories...")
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
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    EditorTransactionMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = state.mode == mode,
                            onClick = { onSelectMode(mode) },
                            enabled = !state.isEditMode && !state.isSaving,
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = EditorTransactionMode.entries.size,
                            ),
                        ) {
                            Text(mode.label)
                        }
                    }
                }
            }

            item {
                MoneyTaskCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        text = "Amount (INR)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(spacing.xs))
                    val displayAmount = if (state.amountInput.isEmpty()) "₹0" else "₹${state.amountInput}"
                    Text(
                        text = displayAmount,
                        style = MoneyAmountTextStyles.heroBalance,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics {
                            contentDescription = "Entered amount $displayAmount"
                        },
                    )
                    if (state.parsedPaise != null) {
                        Text(
                            text = "Formatted: ${InrFormatter.format(state.parsedPaise, showZeroDecimals = true)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.amountError != null) {
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Text(
                            text = state.amountError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Spacer(modifier = Modifier.height(spacing.md))
                    NumericAmountKeypad(
                        onDigitClick = onDigit,
                        onDecimalClick = onDecimal,
                        onBackspaceClick = onBackspace,
                        onClearClick = onClearAmount,
                        enabled = !state.isSaving,
                    )
                }
            }

            if (state.accounts.isEmpty()) {
                item {
                    MoneyTaskCard {
                        Text(
                            text = "No active accounts found",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Spacer(modifier = Modifier.height(spacing.xs))
                        Text(
                            text = "Create an account (e.g., Bank or Cash) before posting transactions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(spacing.sm))
                        OutlinedButton(onClick = onNavigateToAccounts) {
                            Text("Go to Accounts")
                        }
                    }
                }
            } else if (state.mode == EditorTransactionMode.TRANSFER) {
                item {
                    SectionHeader(title = "From account")
                    Spacer(modifier = Modifier.height(spacing.xs))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        state.accounts.forEach { acc ->
                            FilterChip(
                                selected = acc.id == state.fromAccountId,
                                onClick = { onSelectFromAccount(acc.id) },
                                enabled = !state.isSaving,
                                label = {
                                    Text("${acc.name} (${InrFormatter.format(acc.derivedBalancePaise)})")
                                },
                            )
                        }
                    }
                }
                item {
                    SectionHeader(title = "To account")
                    Spacer(modifier = Modifier.height(spacing.xs))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        state.accounts.forEach { acc ->
                            FilterChip(
                                selected = acc.id == state.toAccountId,
                                onClick = { onSelectToAccount(acc.id) },
                                enabled = !state.isSaving,
                                label = {
                                    Text("${acc.name} (${InrFormatter.format(acc.derivedBalancePaise)})")
                                },
                            )
                        }
                    }
                }
            } else {
                item {
                    SectionHeader(title = "Account")
                    Spacer(modifier = Modifier.height(spacing.xs))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        state.accounts.forEach { acc ->
                            FilterChip(
                                selected = acc.id == state.selectedAccountId,
                                onClick = { onSelectAccount(acc.id) },
                                enabled = !state.isSaving,
                                label = {
                                    Text("${acc.name} (${InrFormatter.format(acc.derivedBalancePaise)})")
                                },
                            )
                        }
                    }
                }

                item {
                    val expectedType = if (state.mode == EditorTransactionMode.INCOME) {
                        CategoryType.INCOME
                    } else {
                        CategoryType.EXPENSE
                    }
                    val matchingCategories = state.categories.filter { it.categoryType == expectedType }
                    SectionHeader(title = "Category")
                    Spacer(modifier = Modifier.height(spacing.xs))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        matchingCategories.forEach { cat ->
                            FilterChip(
                                selected = cat.id == state.selectedCategoryId,
                                onClick = { onSelectCategory(cat.id) },
                                enabled = !state.isSaving,
                                label = { Text(cat.name) },
                            )
                        }
                    }
                }
            }

            item {
                SectionHeader(title = "Payment method")
                Spacer(modifier = Modifier.height(spacing.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    PaymentMethod.entries.forEach { method ->
                        FilterChip(
                            selected = method == state.paymentMethod,
                            onClick = { onSelectPaymentMethod(method) },
                            enabled = !state.isSaving,
                            label = { Text(method.label) },
                        )
                    }
                }
                if (state.paymentMethod == PaymentMethod.UPI) {
                    Spacer(modifier = Modifier.height(spacing.sm))
                    OutlinedTextField(
                        value = state.upiReference,
                        onValueChange = onUpdateUpiReference,
                        enabled = !state.isSaving,
                        singleLine = true,
                        label = { Text("UPI reference / handle (optional, manual)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            item {
                SectionHeader(title = "Date & note")
                Spacer(modifier = Modifier.height(spacing.xs))
                val today = LocalDate.now()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    verticalArrangement = Arrangement.Center,
                ) {
                    FilterChip(
                        selected = state.transactionDate == today,
                        onClick = { onSelectDate(today) },
                        enabled = !state.isSaving,
                        label = { Text("Today") },
                    )
                    FilterChip(
                        selected = state.transactionDate == today.minusDays(1),
                        onClick = { onSelectDate(today.minusDays(1)) },
                        enabled = !state.isSaving,
                        label = { Text("Yesterday") },
                    )
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        enabled = !state.isSaving,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                        Spacer(modifier = Modifier.padding(horizontal = spacing.xs))
                        Text(state.transactionDate.format(dateFormatter))
                    }
                }
                Spacer(modifier = Modifier.height(spacing.sm))
                OutlinedTextField(
                    value = state.description,
                    onValueChange = onUpdateDescription,
                    enabled = !state.isSaving,
                    singleLine = true,
                    label = { Text("Description or note (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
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
                    verticalAlignment = Alignment.CenterVertically,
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
                        enabled = !state.isSaving && state.accounts.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = spacing.minTouchTarget),
                    ) {
                        Text(
                            text = when {
                                state.isSaving -> "Saving..."
                                state.isEditMode -> "Save Edit"
                                else -> "Save ${state.mode.label}"
                            },
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = state.transactionDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            onSelectDate(picked)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}
