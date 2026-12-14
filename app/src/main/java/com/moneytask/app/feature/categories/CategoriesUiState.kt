package com.moneytask.app.feature.categories

import androidx.compose.runtime.Immutable
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.repository.CategoryWithUsage

@Immutable
data class CategoriesUiState(
    val isLoading: Boolean = true,
    val selectedType: CategoryType = CategoryType.EXPENSE,
    val showArchived: Boolean = false,
    val items: List<CategoryWithUsage> = emptyList(),
    val feedbackMessage: String? = null,
    val errorMessage: String? = null,
) {
    val visibleItems: List<CategoryWithUsage>
        get() = items.filter {
            it.category.categoryType == selectedType && (showArchived || !it.category.isArchived)
        }
}

data class CategoryFormDraft(
    val editingCategoryId: String? = null,
    val name: String = "",
    val categoryType: CategoryType = CategoryType.EXPENSE,
    val iconKey: String = "category",
    val colorKey: String = "emerald",
)
