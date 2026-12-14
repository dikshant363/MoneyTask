package com.moneytask.app.feature.accounts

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.TransactionType
import com.moneytask.app.ui.components.EmptyStateView
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyAmountText
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.components.StatusBadge
import com.moneytask.app.ui.theme.MoneyAmountTextStyles
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountDetailScreen(
    state: AccountDetailUiState,
    onEditMetadata: (String, AccountType, () -> Unit) -> Unit,
    onToggleArchive: (Boolean) -> Unit,
    onDeleteIfUnused: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    val dateFmt = remember { DateTimeFormatter.ofPattern("dd MMM yyyy") }
    var showEditDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(state.deleted) {
        if (state.deleted) onNavigateBack()
    }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = state.account?.name ?: "Account",
            subtitle = state.account?.accountType?.name?.replace('_', ' '),
            navigationIcon = {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.semantics { contentDescription = "Back to accounts" },
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                }
            },
        )

        if (state.isLoading) {
            Column(modifier = Modifier.padding(spacing.screenHorizontal)) {
                LoadingStateView("Loading account ledger...")
            }
            return@Column
        }

        val account = state.account ?: return@Column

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
                MoneyTaskCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Derived ledger balance", style = MaterialTheme.typography.labelLarge)
                        if (account.isArchived) {
                            StatusBadge(
                                label = "Archived",
                                containerColor = semantic.warningContainer,
                                contentColor = semantic.onWarningContainer,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(spacing.xs))
                    MoneyAmountText(
                        amountPaise = account.derivedBalancePaise,
                        style = MoneyAmountTextStyles.heroBalance,
                        semanticLabelPrefix = "${account.name} balance",
                    )
                    Spacer(modifier = Modifier.height(spacing.md))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        OutlinedButton(onClick = { showEditDialog = true }) {
                            Icon(Icons.Outlined.Edit, contentDescription = null)
                            Spacer(modifier = Modifier.padding(horizontal = 2.dp))
                            Text("Edit")
                        }
                        OutlinedButton(onClick = { onToggleArchive(!account.isArchived) }) {
                            Icon(
                                if (account.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                contentDescription = null,
                            )
                            Spacer(modifier = Modifier.padding(horizontal = 2.dp))
                            Text(if (account.isArchived) "Unarchive" else "Archive")
                        }
                        OutlinedButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                            Spacer(modifier = Modifier.padding(horizontal = 2.dp))
                            Text("Delete")
                        }
                    }
                }
            }

            if (state.actionError != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.actionError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(spacing.md),
                        )
                    }
                }
            }

            item {
                SectionHeader(title = "Account activity (${state.transactions.size})")
            }

            if (state.transactions.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Outlined.ReceiptLong,
                        title = "No ledger activity for this account",
                        description = "Recorded income, expenses, transfers, and opening balances appear here.",
                    )
                }
            } else {
                items(state.transactions, key = { it.id }) { tx ->
                    MoneyTaskCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.description.ifEmpty { tx.transactionType.name.replace('_', ' ') },
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = tx.transactionDate.format(dateFmt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (tx.isVoided) {
                                    StatusBadge(
                                        label = "Voided: ${tx.voidReason ?: "Voided"}",
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            val isCredit = tx.transactionType == TransactionType.INCOME ||
                                tx.transactionType == TransactionType.OPENING_BALANCE ||
                                (tx.transactionType == TransactionType.TRANSFER && tx.toAccountId == account.id)
                            MoneyAmountText(
                                amountPaise = tx.amountPaise,
                                style = MoneyAmountTextStyles.listRow,
                                color = if (tx.isVoided) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else if (isCredit) {
                                    semantic.income
                                } else {
                                    semantic.expense
                                },
                                prefix = if (isCredit) "+" else "-",
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog && state.account != null) {
        AccountFormDialog(
            initialDraft = AccountFormDraft(
                editingAccountId = state.account.id,
                name = state.account.name,
                accountType = state.account.accountType,
            ),
            onDismiss = { showEditDialog = false },
            onSave = { draft, onErr ->
                if (draft.name.trim().isEmpty()) {
                    onErr("Account name is required")
                } else {
                    onEditMetadata(draft.name.trim(), draft.accountType) { showEditDialog = false }
                }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete account?") },
            text = {
                Text("Accounts with historical transactions cannot be deleted to preserve ledger integrity. Unused accounts will be permanently removed.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDeleteIfUnused()
                    },
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}
