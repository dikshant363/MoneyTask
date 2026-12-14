package com.moneytask.app.feature.categories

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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.ui.components.EmptyStateView
import com.moneytask.app.ui.components.ErrorStateView
import com.moneytask.app.ui.components.LoadingStateView
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.StatusBadge
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoriesScreen(
    state: CategoriesUiState,
    onSelectType: (CategoryType) -> Unit,
    onToggleShowArchived: (Boolean) -> Unit,
    onSaveCategory: (CategoryFormDraft, () -> Unit, (String) -> Unit) -> Unit,
    onSetArchived: (String, Boolean) -> Unit,
    onDeleteIfUnused: (String) -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    var editingDraft by remember { mutableStateOf<CategoryFormDraft?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            MoneyTaskTopBar(
                title = "Categories",
                subtitle = "India-ready defaults & custom categories",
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
                onClick = { editingDraft = CategoryFormDraft(categoryType = state.selectedType) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.semantics { contentDescription = "Add category" },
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
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    CategoryType.entries.forEachIndexed { idx, type ->
                        SegmentedButton(
                            selected = type == state.selectedType,
                            onClick = { onSelectType(type) },
                            shape = SegmentedButtonDefaults.itemShape(idx, CategoryType.entries.size),
                        ) {
                            Text(if (type == CategoryType.EXPENSE) "Expense" else "Income")
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Show archived", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = state.showArchived, onCheckedChange = onToggleShowArchived)
                }
            }

            if (state.feedbackMessage != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.feedbackMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(spacing.md),
                        )
                    }
                }
            }

            when {
                state.isLoading -> item { LoadingStateView("Loading categories...") }
                state.errorMessage != null -> item {
                    ErrorStateView("Unable to load categories", state.errorMessage, onRetry = {})
                }
                state.visibleItems.isEmpty() -> item {
                    EmptyStateView(
                        icon = Icons.Outlined.Category,
                        title = "No categories visible",
                        description = "Create a custom category or show archived categories.",
                        actionLabel = "Add category",
                        onActionClick = { editingDraft = CategoryFormDraft(categoryType = state.selectedType) },
                    )
                }
                else -> {
                    items(state.visibleItems, key = { it.category.id }) { item ->
                        val cat = item.category
                        MoneyTaskCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.name, style = MaterialTheme.typography.titleMedium)
                                    Spacer(modifier = Modifier.height(spacing.xs))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                                        StatusBadge(
                                            label = if (cat.isDefault) "Default" else "Custom",
                                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        StatusBadge(
                                            label = "${item.usageCount} record(s)",
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        if (cat.isArchived) {
                                            StatusBadge(
                                                label = "Archived",
                                                containerColor = MoneyTaskThemeTokens.semantic.warningContainer,
                                                contentColor = MoneyTaskThemeTokens.semantic.onWarningContainer,
                                            )
                                        }
                                    }
                                }
                                Row {
                                    IconButton(
                                        onClick = {
                                            editingDraft = CategoryFormDraft(
                                                editingCategoryId = cat.id,
                                                name = cat.name,
                                                categoryType = cat.categoryType,
                                                iconKey = cat.iconKey,
                                                colorKey = cat.colorKey,
                                            )
                                        },
                                        modifier = Modifier.semantics { contentDescription = "Edit ${cat.name}" },
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = null)
                                    }
                                    IconButton(
                                        onClick = { onSetArchived(cat.id, !cat.isArchived) },
                                        modifier = Modifier.semantics {
                                            contentDescription = if (cat.isArchived) "Restore ${cat.name}" else "Archive ${cat.name}"
                                        },
                                    ) {
                                        Icon(
                                            if (cat.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                            contentDescription = null,
                                        )
                                    }
                                    if (!cat.isDefault && item.usageCount == 0) {
                                        IconButton(
                                            onClick = { onDeleteIfUnused(cat.id) },
                                            modifier = Modifier.semantics { contentDescription = "Delete ${cat.name}" },
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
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

    editingDraft?.let { draft ->
        var name by remember { mutableStateOf(draft.name) }
        var colorKey by remember { mutableStateOf(draft.colorKey) }
        var err by remember { mutableStateOf<String?>(null) }
        val colors = listOf("emerald", "amber", "slate", "terracotta", "teal", "indigo")

        AlertDialog(
            onDismissRequest = { editingDraft = null },
            title = { Text(if (draft.editingCategoryId == null) "New Category" else "Edit Category") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it; err = null },
                        singleLine = true,
                        label = { Text("Category name") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Color token", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                        colors.forEach { key ->
                            FilterChip(
                                selected = key == colorKey,
                                onClick = { colorKey = key },
                                label = { Text(key.replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                    if (err != null) {
                        Text(err!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveCategory(
                            draft.copy(name = name, colorKey = colorKey),
                            { editingDraft = null },
                            { msg -> err = msg },
                        )
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingDraft = null }) { Text("Cancel") }
            },
        )
    }
}
