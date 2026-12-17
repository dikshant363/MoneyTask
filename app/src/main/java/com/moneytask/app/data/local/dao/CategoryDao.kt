package com.moneytask.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.moneytask.app.data.local.entity.CategoryEntity
import com.moneytask.app.domain.model.CategoryType
import kotlinx.coroutines.flow.Flow

data class CategoryWithUsageRow(
    @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "category_type") val categoryType: CategoryType,
    @ColumnInfo(name = "icon_key") val iconKey: String,
    @ColumnInfo(name = "color_key") val colorKey: String,
    @ColumnInfo(name = "is_default") val isDefault: Boolean,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
    @ColumnInfo(name = "usage_count") val usageCount: Int,
)

@Dao
interface CategoryDao {

    @Query(
        """
        SELECT * FROM categories
        WHERE archived_at IS NULL
          AND (:type IS NULL OR category_type = :type)
        ORDER BY is_default DESC, name ASC
        """,
    )
    fun observeActive(type: CategoryType?): Flow<List<CategoryEntity>>

    @Query(
        """
        SELECT c.*,
               (
                   (SELECT COUNT(*) FROM transactions t WHERE t.category_id = c.id) +
                   (SELECT COUNT(*) FROM budgets b WHERE b.category_id = c.id) +
                   (SELECT COUNT(*) FROM recurring_rules r WHERE r.default_category_id = c.id) +
                   (SELECT COUNT(*) FROM money_tasks m WHERE m.default_category_id = c.id)
               ) AS usage_count
        FROM categories c
        WHERE (:includeArchived = 1 OR c.archived_at IS NULL)
          AND (:type IS NULL OR c.category_type = :type)
        ORDER BY (c.archived_at IS NOT NULL) ASC, c.is_default DESC, c.name ASC
        """,
    )
    fun observeWithUsage(type: CategoryType?, includeArchived: Boolean): Flow<List<CategoryWithUsageRow>>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Query(
        """
        SELECT (
            (SELECT COUNT(*) FROM transactions WHERE category_id = :categoryId) +
            (SELECT COUNT(*) FROM budgets WHERE category_id = :categoryId) +
            (SELECT COUNT(*) FROM recurring_rules WHERE default_category_id = :categoryId) +
            (SELECT COUNT(*) FROM money_tasks WHERE default_category_id = :categoryId)
        )
        """,
    )
    suspend fun countUsage(categoryId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity)

    @Query("UPDATE categories SET name = :name, icon_key = :iconKey, color_key = :colorKey WHERE id = :id")
    suspend fun updateMetadata(id: String, name: String, iconKey: String, colorKey: String): Int

    @Query("UPDATE categories SET archived_at = :archivedAt WHERE id = :id")
    suspend fun setArchived(id: String, archivedAt: Long?): Int

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("SELECT * FROM categories ORDER BY is_default DESC, name ASC, id ASC")
    suspend fun getAllRaw(): List<CategoryEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllAbort(categories: List<CategoryEntity>)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}
