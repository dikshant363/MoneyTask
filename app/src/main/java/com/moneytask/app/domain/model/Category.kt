package com.moneytask.app.domain.model

enum class CategoryType {
    INCOME,
    EXPENSE,
}

data class Category(
    val id: String,
    val name: String,
    val categoryType: CategoryType,
    val iconKey: String,
    val colorKey: String,
    val isDefault: Boolean,
    val archivedAtMillis: Long? = null,
) {
    val isArchived: Boolean get() = archivedAtMillis != null
}
