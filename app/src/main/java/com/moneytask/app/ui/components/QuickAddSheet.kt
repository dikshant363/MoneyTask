package com.moneytask.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddTask
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytask.app.feature.transactions.EditorTransactionMode
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddSheet(
    onDismiss: () -> Unit,
    onSelectTransactionMode: (EditorTransactionMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val spacing = MoneyTaskThemeTokens.spacing
    val semantic = MoneyTaskThemeTokens.semantic
    var selectedNotice by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xl)
                .padding(bottom = spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            Text(
                text = "Quick Add",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = "Record income, expenses, or transfers locally. Tasks unlock in Phase 6.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(spacing.xs))

            QuickAddOptionRow(
                icon = Icons.Outlined.ArrowUpward,
                title = "Add Expense",
                subtitle = "Record an outflow from an account",
                tint = semantic.expense,
                tintContainer = semantic.expenseContainer,
                onClick = {
                    onDismiss()
                    onSelectTransactionMode(EditorTransactionMode.EXPENSE)
                },
            )
            QuickAddOptionRow(
                icon = Icons.Outlined.ArrowDownward,
                title = "Add Income",
                subtitle = "Record salary, freelance, or deposit",
                tint = semantic.income,
                tintContainer = semantic.incomeContainer,
                onClick = {
                    onDismiss()
                    onSelectTransactionMode(EditorTransactionMode.INCOME)
                },
            )
            QuickAddOptionRow(
                icon = Icons.Outlined.SwapHoriz,
                title = "Transfer Between Accounts",
                subtitle = "Move funds without affecting net worth",
                tint = semantic.transfer,
                tintContainer = semantic.transferContainer,
                onClick = {
                    onDismiss()
                    onSelectTransactionMode(EditorTransactionMode.TRANSFER)
                },
            )
            QuickAddOptionRow(
                icon = Icons.Outlined.AddTask,
                title = "New Money Task",
                subtitle = "Create a bill, payment obligation, or review task (Phase 6)",
                tint = MaterialTheme.colorScheme.primary,
                tintContainer = MaterialTheme.colorScheme.primaryContainer,
                onClick = { selectedNotice = "Money Task creation will be enabled in Phase 6." },
            )

            if (selectedNotice != null) {
                Spacer(modifier = Modifier.height(spacing.xs))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = selectedNotice!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(spacing.md),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickAddOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    tintContainer: Color,
    onClick: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = spacing.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Surface(
                color = tintContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.padding(8.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
