package com.moneytask.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.moneytask.app.domain.model.CategoryType

@Entity(
    tableName = "categories",
    indices = [Index(value = ["category_type", "archived_at"])],
)
data class CategoryEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "category_type")
    val categoryType: CategoryType,
    @ColumnInfo(name = "icon_key")
    val iconKey: String,
    @ColumnInfo(name = "color_key")
    val colorKey: String,
    @ColumnInfo(name = "is_default")
    val isDefault: Boolean,
    @ColumnInfo(name = "archived_at")
    val archivedAt: Long? = null,
)
