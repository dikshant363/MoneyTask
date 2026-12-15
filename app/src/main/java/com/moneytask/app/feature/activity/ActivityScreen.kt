package com.moneytask.app.feature.activity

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
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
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
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.moneytask.app.domain.model.TransactionType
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
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ActivityScreen(
    state: ActivityUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectType: (ActivityFilterType) -> Unit,
    onSelectDatePreset: (ActivityDateRangePreset) -> Unit,
    onSelectCustomDateRange: (java.time.LocalDate?, java.time.LocalDate?) -> Unit,
    onSelectAccountFilter: (String?) -> Unit,
    onSelectCategoryFilter: (String?) -> Unit,
    onSetIncludeVoided: (Boolean) -> Unit,
    onClearFilters: () -> Unit,
    onSelectTransaction: (String) -> Unit,
    onDismissTransaction: () -> Unit,
    onEditTransaction: (String) -> Unit,
    onVoidTransaction: (String) -> Unit,
    onOpenQuickAdd: () -> Unit,
    onClearActionMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    var showVoidDialog by remember { mutableStateOf(false) }
    var voidReason by remember { mutableStateOf("Voided by owner") }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "Activity",
            subtitle = "Auditable local ledger history",
            actions = {
                IconButton(
                    onClick = { showFiltersSheet = true },
                    modifier = Modifier.semantics {
                        contentDescription = "Open ledger filters"
                    },
                ) {
                    Icon(Icons.Outlined.FilterList, contentDescription = null)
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
                                color = MaterialTheme.colorScheme.onSurface,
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
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Outlined.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.semantics {
                                        contentDescription = "Clear search"
                                    },
                                ) {
                                    Icon(Icons.Outlined.Close, contentDescription = null)
                                }
                            }
                            IconButton(
                                onClick = { showFiltersSheet = true },
                                modifier = Modifier.semantics {
                                    contentDescription = "Filter transactions"
                                },
                            ) {
                                Icon(Icons.Outlined.FilterList, contentDescription = null)
                            }
                        }
                    },
                    placeholder = {
                        Text("Search note or UPI reference")
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    ActivityFilterType.entries.forEach { filterType ->
                        FilterChip(
                            selected = state.selectedType == filterType,
                            onClick = { onSelectType(filterType) },
                            label = { Text(filterType.label) },
                        )
                    }
                }
            }

            if (state.hasActiveFilters) {
                item {
                    ActivityActiveFilterSummary(
                        state = state,
                        onOpenFilters = { showFiltersSheet = true },
                        onClearFilters = onClearFilters,
                    )
                }
            }

            when {
                state.isLoading -> {
                    item {
                        LoadingStateView(message = "Loading ledger entries...")
                    }
                }

                state.errorMessage != null -> {
                    item {
                        ErrorStateView(
                            title = "Could not load transactions",
                            message = state.errorMessage,
                            onRetry = onClearFilters,
                        )
                    }
                }

                state.groups.isEmpty() -> {
                    item {
                        EmptyStateView(
                            icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                            title = if (state.hasActiveFilters) {
                                "No matching transactions"
                            } else {
                                "No ledger activity yet"
                            },
                            description = if (state.hasActiveFilters) {
                                "Adjust your search query, date range, account, or category filters."
                            } else {
                                "Record an expense, income, or transfer to begin tracking your ledger."
                            },
                            actionLabel = if (state.hasActiveFilters) "Clear filters" else "Add transaction",
                            onActionClick = if (state.hasActiveFilters) onClearFilters else onOpenQuickAdd,
                        )
                    }
                }

                else -> {
                    item {
                        MoneyTaskCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        text = "${state.totalVisibleCount} matching entries",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = if (state.includeVoided) {
                                            "Voided entries excluded from totals"
                                        } else {
                                            state.datePreset.label
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "Inflow",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        MoneyAmountText(
                                            amountPaise = state.filteredIncomePaise,
                                            style = MoneyAmountTextStyles.listRow,
                                            color = semantic.income,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "Outflow",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        MoneyAmountText(
                                            amountPaise = state.filteredExpensePaise,
                                            style = MoneyAmountTextStyles.listRow,
                                            color = semantic.expense,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(state.groups, key = { it.date.toString() }) { group ->
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            SectionHeader(title = group.dateLabel)
                            MoneyTaskCard {
                                group.items.forEachIndexed { index, row ->
                                    ActivityTransactionItem(
                                        row = row,
                                        onClick = { onSelectTransaction(row.id) },
                                    )
                                    if (index < group.items.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = spacing.xs),
                                            color = MaterialTheme.colorScheme.outlineVariant,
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

    if (showFiltersSheet) {
        ModalBottomSheet(onDismissRequest = { showFiltersSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.screenHorizontal, vertical = spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Text("Filter Ledger", style = MaterialTheme.typography.titleLarge)

                SectionHeader(title = "Date Range")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    ActivityDateRangePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = state.datePreset == preset,
                            onClick = {
                                if (preset == ActivityDateRangePreset.CUSTOM) {
                                    showDateRangePicker = true
                                } else {
                                    onSelectDatePreset(preset)
                                }
                            },
                            label = { Text(preset.label) },
                        )
                    }
                }
                if (state.datePreset == ActivityDateRangePreset.CUSTOM &&
                    (state.customStartDate != null || state.customEndDate != null)
                ) {
                    val fmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
                    OutlinedButton(onClick = { showDateRangePicker = true }) {
                        Icon(Icons.Outlined.CalendarToday, contentDescription = null)
                        Spacer(modifier = Modifier.size(spacing.xs))
                        Text(
                            "${state.customStartDate?.format(fmt) ?: "Start"} – " +
                                (state.customEndDate?.format(fmt) ?: "End"),
                        )
                    }
                }

                if (state.accounts.isNotEmpty()) {
                    SectionHeader(title = "Account")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                    ) {
                        FilterChip(
                            selected = state.selectedAccountId == null,
                            onClick = { onSelectAccountFilter(null) },
                            label = { Text("All accounts") },
                        )
                        state.accounts.forEach { account ->
                            FilterChip(
                                selected = state.selectedAccountId == account.id,
                                onClick = { onSelectAccountFilter(account.id) },
                                label = { Text(account.name) },
                            )
                        }
                    }
                }

                if (state.categories.isNotEmpty()) {
                    SectionHeader(title = "Category")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                    ) {
                        FilterChip(
                            selected = state.selectedCategoryId == null,
                            onClick = { onSelectCategoryFilter(null) },
                            label = { Text("All categories") },
                        )
                        state.categories.forEach { category ->
                            FilterChip(
                                selected = state.selectedCategoryId == category.id,
                                onClick = { onSelectCategoryFilter(category.id) },
                                label = { Text(category.name) },
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSetIncludeVoided(!state.includeVoided) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Include voided entries", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Voided entries stay visible for audit but do not count toward balances.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.includeVoided,
                        onCheckedChange = onSetIncludeVoided,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    OutlinedButton(
                        onClick = {
                            onClearFilters()
                            showFiltersSheet = false
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Reset")
                    }
                    Button(
                        onClick = { showFiltersSheet = false },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Apply")
                    }
                }
                Spacer(modifier = Modifier.height(spacing.md))
            }
        }
    }

    if (showDateRangePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = state.customStartDate
                ?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            initialSelectedEndDateMillis = state.customEndDate
                ?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val start = pickerState.selectedStartDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        val end = pickerState.selectedEndDateMillis?.let {
                            Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        onSelectCustomDateRange(start, end)
                        showDateRangePicker = false
                    },
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangePicker = false }) {
                    Text("Cancel")
                }
            },
        ) {
            DateRangePicker(state = pickerState, modifier = Modifier.weight(1f, fill = false))
        }
    }

    state.selectedTransaction?.let { selected ->
        val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
        val tx = selected.transaction
        ModalBottomSheet(onDismissRequest = onDismissTransaction) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.screenHorizontal, vertical = spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selected.title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f),
                    )
                    StatusBadge(
                        label = if (tx.isVoided) "Voided" else tx.transactionType.name.replace('_', ' '),
                        containerColor = if (tx.isVoided) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = if (tx.isVoided) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }

                MoneyAmountText(
                    amountPaise = tx.amountPaise,
                    style = MoneyAmountTextStyles.heroBalance,
                    color = when {
                        tx.isVoided -> MaterialTheme.colorScheme.onSurfaceVariant
                        tx.transactionType == TransactionType.INCOME -> semantic.income
                        tx.transactionType == TransactionType.EXPENSE -> semantic.expense
                        tx.transactionType == TransactionType.TRANSFER -> semantic.transfer
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                )

                MoneyTaskCard {
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        DetailMetaRow("Date", tx.transactionDate.format(dateFmt))
                        DetailMetaRow("Account", selected.accountSummary)
                        selected.categoryName?.let { DetailMetaRow("Category", it) }
                        if (tx.transactionType != TransactionType.OPENING_BALANCE &&
                            tx.transactionType != TransactionType.OPENING_LIABILITY
                        ) {
                            DetailMetaRow("Method", tx.paymentMethod.label)
                        }
                        tx.upiReference?.takeIf { it.isNotBlank() }?.let {
                            DetailMetaRow("UPI Reference", it)
                        }
                        if (tx.description.isNotBlank()) {
                            DetailMetaRow("Note", tx.description)
                        }
                        if (tx.isVoided) {
                            DetailMetaRow("Void reason", tx.voidReason ?: "Voided")
                            tx.replacedByTransactionId?.let {
                                DetailMetaRow("Replacement entry", "Audited edit posted")
                            }
                        }
                    }
                }

                if (selected.canEditOrVoid) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        OutlinedButton(
                            onClick = {
                                val id = tx.id
                                onDismissTransaction()
                                onEditTransaction(id)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Edit, contentDescription = null)
                            Spacer(modifier = Modifier.size(spacing.xs))
                            Text("Edit")
                        }
                        Button(
                            onClick = {
                                voidReason = "Voided by owner"
                                showVoidDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.Block, contentDescription = null)
                            Spacer(modifier = Modifier.size(spacing.xs))
                            Text("Void")
                        }
                    }
                } else {
                    Text(
                        text = if (tx.isVoided) {
                            "Voided transactions are immutable audit records and cannot be edited."
                        } else {
                            "Opening balance entries are immutable audit records."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(spacing.md))
            }
        }
    }

    if (showVoidDialog && state.selectedTransaction != null) {
        AlertDialog(
            onDismissRequest = { showVoidDialog = false },
            title = { Text("Void Transaction?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(
                        "Voiding keeps this record in the audit trail while removing its effect from account balances and reports.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = voidReason,
                        onValueChange = { voidReason = it },
                        label = { Text("Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !state.isVoidSubmitting,
                    onClick = {
                        showVoidDialog = false
                        onVoidTransaction(voidReason)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(if (state.isVoidSubmitting) "Voiding..." else "Confirm Void")
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoidDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivityActiveFilterSummary(
    state: ActivityUiState,
    onOpenFilters: () -> Unit,
    onClearFilters: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (state.datePreset != ActivityDateRangePreset.ALL_TIME) {
            StatusBadge(
                label = state.datePreset.label,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        state.selectedAccountId?.let { accId ->
            val name = state.accounts.firstOrNull { it.id == accId }?.name ?: "Account"
            StatusBadge(
                label = name,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        state.selectedCategoryId?.let { catId ->
            val name = state.categories.firstOrNull { it.id == catId }?.name ?: "Category"
            StatusBadge(
                label = name,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        if (state.includeVoided) {
            StatusBadge(
                label = "Including voided",
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
        TextButton(onClick = onOpenFilters) {
            Text("Filters")
        }
        TextButton(onClick = onClearFilters) {
            Text("Clear all")
        }
    }
}

@Composable
private fun DetailMetaRow(label: String, value: String) {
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

@Composable
private fun ActivityTransactionItem(
    row: ActivityTransactionRow,
    onClick: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val tx = row.transaction

    val (icon, tint, containerTint, sign) = when (tx.transactionType) {
        TransactionType.INCOME -> ActivityVisual(
            icon = Icons.Outlined.ArrowDownward,
            tint = semantic.income,
            container = semantic.incomeContainer,
            sign = "+",
        )

        TransactionType.EXPENSE -> ActivityVisual(
            icon = Icons.Outlined.ArrowUpward,
            tint = semantic.expense,
            container = semantic.expenseContainer,
            sign = "-",
        )

        TransactionType.TRANSFER -> ActivityVisual(
            icon = Icons.Outlined.SwapHoriz,
            tint = semantic.transfer,
            container = semantic.transferContainer,
            sign = "",
        )

        TransactionType.OPENING_BALANCE,
        TransactionType.OPENING_LIABILITY,
        -> ActivityVisual(
            icon = Icons.Outlined.AccountBalance,
            tint = MaterialTheme.colorScheme.primary,
            container = MaterialTheme.colorScheme.primaryContainer,
            sign = if (tx.transactionType == TransactionType.OPENING_LIABILITY) "-" else "+",
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Surface(
            color = if (row.isVoided) MaterialTheme.colorScheme.surfaceVariant else containerTint,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = if (row.isVoided) Icons.Outlined.Block else icon,
                contentDescription = null,
                tint = if (row.isVoided) MaterialTheme.colorScheme.onSurfaceVariant else tint,
                modifier = Modifier.padding(8.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            ) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        textDecoration = if (row.isVoided) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (row.isVoided) {
                    StatusBadge(
                        label = "Voided",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            Text(
                text = row.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!tx.upiReference.isNullOrBlank()) {
                Text(
                    text = "UPI Ref: ${tx.upiReference}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        MoneyAmountText(
            amountPaise = tx.amountPaise,
            style = MoneyAmountTextStyles.listRow,
            color = if (row.isVoided) MaterialTheme.colorScheme.onSurfaceVariant else tint,
            prefix = sign,
        )
    }
}

private data class ActivityVisual(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val tint: androidx.compose.ui.graphics.Color,
    val container: androidx.compose.ui.graphics.Color,
    val sign: String,
)
