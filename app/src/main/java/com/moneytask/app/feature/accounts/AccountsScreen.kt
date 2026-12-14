package com.moneytask.app.feature.accounts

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.ui.components.EmptyStateView
import com.moneytask.app.ui.components.ErrorStateView
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.StatusBadge
import com.moneytask.app.ui.theme.MoneyAmountTextStyles
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens

@Composable
fun AccountsScreen(
    state: AccountsUiState,
    onToggleShowArchived: (Boolean) -> Unit,
    onSaveAccount: (AccountFormDraft, () -> Unit, (String) -> Unit) -> Unit,
    onOpenAccountDetail: (String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    var editingDraft by remember { mutableStateOf<AccountFormDraft?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MoneyTaskTopBar(
                title = "Accounts",
                subtitle = "Derived balances from local ledger",
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.semantics { contentDescription = "Back" },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingDraft = AccountFormDraft() },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.semantics { contentDescription = "Add account" },
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null)
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = spacing.screenHorizontal,
                end = spacing.screenHorizontal,
                top = spacing.sm,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            item {
                MoneyTaskCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Text(
                        text = "Active accounts net worth",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(spacing.xs))
                    MoneyAmountText(
                        amountPaise = state.netWorthPaise,
                        style = MoneyAmountTextStyles.heroBalance,
                        semanticLabelPrefix = "Active accounts net worth",
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Show archived accounts",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = state.showArchived,
                        onCheckedChange = onToggleShowArchived,
                    )
                }
            }

            when {
                state.isLoading -> item { LoadingStateView("Loading accounts...") }
                state.errorMessage != null -> item {
                    ErrorStateView(
                        title = "Unable to load accounts",
                        message = state.errorMessage,
                        onRetry = {},
                    )
                }
                state.visibleAccounts.isEmpty() -> item {
                    EmptyStateView(
                        icon = Icons.Outlined.AccountBalanceWallet,
                        title = "No accounts yet",
                        description = "Add your Bank, Cash, Savings, Wallet, or Credit Card account to start tracking.",
                        actionLabel = "Add account",
                        onActionClick = { editingDraft = AccountFormDraft() },
                    )
                }
                else -> {
                    items(state.visibleAccounts, key = { it.id }) { account ->
                        MoneyTaskCard(
                            modifier = Modifier.clickable(role = Role.Button) {
                                onOpenAccountDetail(account.id)
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = account.name,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Spacer(modifier = Modifier.height(spacing.xxs))
                                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                        StatusBadge(
                                            label = account.accountType.name.replace('_', ' '),
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (account.isArchived) {
                                            StatusBadge(
                                                label = "Archived",
                                                containerColor = MoneyTaskThemeTokens.semantic.warningContainer,
                                                contentColor = MoneyTaskThemeTokens.semantic.onWarningContainer,
                                            )
                                        }
                                    }
                                }
                                MoneyAmountText(
                                    amountPaise = account.derivedBalancePaise,
                                    style = MoneyAmountTextStyles.summaryMetric,
                                    semanticLabelPrefix = account.name,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    editingDraft?.let { draft ->
        AccountFormDialog(
            initialDraft = draft,
            onDismiss = { editingDraft = null },
            onSave = { updatedDraft, onError ->
                onSaveAccount(updatedDraft, { editingDraft = null }, onError)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountFormDialog(
    initialDraft: AccountFormDraft,
    onDismiss: () -> Unit,
    onSave: (AccountFormDraft, (String) -> Unit) -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    var name by remember { mutableStateOf(initialDraft.name) }
    var accountType by remember { mutableStateOf(initialDraft.accountType) }
    var openingAmountText by remember { mutableStateOf(initialDraft.openingAmountText) }
    var openingIsLiability by remember { mutableStateOf(initialDraft.openingIsLiability) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initialDraft.editingAccountId == null) "New Account" else "Edit Account")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    singleLine = true,
                    label = { Text("Account name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    AccountType.entries.forEach { type ->
                        FilterChip(
                            selected = type == accountType,
                            onClick = {
                                accountType = type
                                if (type == AccountType.CREDIT_CARD) {
                                    openingIsLiability = true
                                }
                            },
                            label = { Text(type.name.replace('_', ' ')) },
                        )
                    }
                }
                if (initialDraft.editingAccountId == null) {
                    OutlinedTextField(
                        value = openingAmountText,
                        onValueChange = { openingAmountText = it; errorText = null },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        label = { Text("Opening balance (₹, optional)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = openingIsLiability,
                            onCheckedChange = { openingIsLiability = it },
                        )
                        Text(
                            text = "Opening amount is owed liability (e.g. card due)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        initialDraft.copy(
                            name = name,
                            accountType = accountType,
                            openingAmountText = openingAmountText,
                            openingIsLiability = openingIsLiability,
                        ),
                    ) { msg -> errorText = msg }
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
