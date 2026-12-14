package com.moneytask.app.core.database

import com.moneytask.app.data.local.entity.CategoryEntity
import com.moneytask.app.domain.model.CategoryType

/**
 * India-specific default categories seeded idempotently via deterministic IDs.
 * Never inserts fabricated accounts or transactions.
 */
object IndiaDefaultSeedData {

    fun defaultCategories(): List<CategoryEntity> = listOf(
        // Expense defaults (12)
        expense("cat_exp_food", "Food", "restaurant", "amber"),
        expense("cat_exp_groceries", "Groceries", "shopping_basket", "emerald"),
        expense("cat_exp_transport", "Transport", "directions_bus", "slate"),
        expense("cat_exp_education", "Education", "school", "indigo"),
        expense("cat_exp_rent", "Rent", "home", "terracotta"),
        expense("cat_exp_utilities", "Utilities", "bolt", "gold"),
        expense("cat_exp_shopping", "Shopping", "shopping_bag", "plum"),
        expense("cat_exp_healthcare", "Healthcare", "local_hospital", "coral"),
        expense("cat_exp_entertainment", "Entertainment", "movie", "teal"),
        expense("cat_exp_travel", "Travel", "flight", "sky"),
        expense("cat_exp_subscriptions", "Subscriptions", "autorenew", "steel"),
        expense("cat_exp_other", "Other", "category", "neutral"),
        // Income defaults (6)
        income("cat_inc_salary", "Salary", "payments", "emerald"),
        income("cat_inc_freelance", "Freelance", "work", "teal"),
        income("cat_inc_business", "Business", "store", "slate"),
        income("cat_inc_interest", "Interest", "savings", "mint"),
        income("cat_inc_gifts", "Gifts", "card_giftcard", "amber"),
        income("cat_inc_other", "Other", "attach_money", "neutral"),
    )

    private fun expense(id: String, name: String, iconKey: String, colorKey: String) = CategoryEntity(
        id = id,
        name = name,
        categoryType = CategoryType.EXPENSE,
        iconKey = iconKey,
        colorKey = colorKey,
        isDefault = true,
        archivedAt = null,
    )

    private fun income(id: String, name: String, iconKey: String, colorKey: String) = CategoryEntity(
        id = id,
        name = name,
        categoryType = CategoryType.INCOME,
        iconKey = iconKey,
        colorKey = colorKey,
        isDefault = true,
        archivedAt = null,
    )
}
