package com.moneytask.app.feature.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.repository.CategoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CategoriesViewModel(
    private val categoryRepository: CategoryRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CategoriesUiState())
    val uiState: StateFlow<CategoriesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            categoryRepository.observeCategoriesWithUsage(type = null, includeArchived = true)
                .catch { t ->
                    _uiState.update { it.copy(isLoading = false, errorMessage = t.message ?: "Unable to load categories") }
                }
                .collect { items ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            items = items,
                            errorMessage = null,
                        )
                    }
                }
        }
    }

    fun selectType(type: CategoryType) = _uiState.update { it.copy(selectedType = type, feedbackMessage = null) }
    fun toggleShowArchived(show: Boolean) = _uiState.update { it.copy(showArchived = show) }
    fun clearFeedback() = _uiState.update { it.copy(feedbackMessage = null) }

    fun saveCategory(draft: CategoryFormDraft, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val trimmed = draft.name.trim()
        if (trimmed.isEmpty()) {
            onError("Category name is required")
            return
        }
        viewModelScope.launch {
            val result = if (draft.editingCategoryId == null) {
                categoryRepository.createCategory(
                    name = trimmed,
                    categoryType = draft.categoryType,
                    iconKey = draft.iconKey,
                    colorKey = draft.colorKey,
                )
            } else {
                categoryRepository.updateCategory(
                    categoryId = draft.editingCategoryId,
                    name = trimmed,
                    iconKey = draft.iconKey,
                    colorKey = draft.colorKey,
                )
            }
            when (result) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(feedbackMessage = if (draft.editingCategoryId == null) "Category added" else "Category updated")
                    }
                    onSuccess()
                }
                is AppResult.Error -> onError(result.message)
            }
        }
    }

    fun setArchived(categoryId: String, archived: Boolean) {
        viewModelScope.launch {
            when (val res = categoryRepository.setCategoryArchived(categoryId, archived)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(feedbackMessage = if (archived) "Category archived" else "Category restored")
                }
                is AppResult.Error -> _uiState.update { it.copy(feedbackMessage = res.message) }
            }
        }
    }

    fun deleteIfUnused(categoryId: String) {
        viewModelScope.launch {
            when (val res = categoryRepository.deleteCategoryIfUnused(categoryId)) {
                is AppResult.Success -> _uiState.update { it.copy(feedbackMessage = "Category deleted") }
                is AppResult.Error -> _uiState.update { it.copy(feedbackMessage = res.message) }
            }
        }
    }
}
