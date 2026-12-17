package com.moneytask.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.moneytask.app.data.local.entity.BudgetEntity
import com.moneytask.app.data.local.entity.GoalAllocationEntity
import com.moneytask.app.data.local.entity.ImportBatchEntity
import com.moneytask.app.data.local.entity.SavingsGoalEntity
import com.moneytask.app.domain.model.BudgetPeriod
import com.moneytask.app.domain.model.GoalStatus
import com.moneytask.app.domain.model.RolloverPolicy
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class BudgetWithSpentRow(
    @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "category_id") val categoryId: String,
    @ColumnInfo(name = "limit_paise") val limitPaise: Long,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "period") val period: BudgetPeriod,
    @ColumnInfo(name = "start_date") val startDate: LocalDate,
    @ColumnInfo(name = "rollover_policy") val rolloverPolicy: RolloverPolicy,
    @ColumnInfo(name = "spent_paise") val spentPaise: Long,
)

@Dao
interface BudgetDao {

    @Query("SELECT * FROM budgets ORDER BY start_date DESC, category_id ASC")
    fun observeAllRaw(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): BudgetEntity?

    @Query(
        """
        SELECT * FROM budgets
        WHERE category_id = :categoryId AND period = :period AND start_date = :startDate
        LIMIT 1
        """,
    )
    suspend fun getByKey(
        categoryId: String,
        period: BudgetPeriod,
        startDate: LocalDate,
    ): BudgetEntity?

    @Query(
        """
        SELECT b.id, b.category_id, b.limit_paise, b.currency_code, b.period, b.start_date, b.rollover_policy,
               COALESCE(SUM(CASE
                   WHEN t.voided_at IS NULL
                    AND t.transaction_type = 'EXPENSE'
                    AND t.transaction_date >= :rangeStart
                    AND t.transaction_date <= :rangeEnd
                   THEN t.amount_paise ELSE 0
               END), 0) AS spent_paise
        FROM budgets b
        LEFT JOIN transactions t ON t.category_id = b.category_id
        GROUP BY b.id
        ORDER BY b.start_date DESC
        """,
    )
    fun observeBudgetsWithSpent(
        rangeStart: LocalDate,
        rangeEnd: LocalDate,
    ): Flow<List<BudgetWithSpentRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BudgetEntity)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("SELECT * FROM budgets ORDER BY start_date ASC, id ASC")
    suspend fun getAllRaw(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<BudgetEntity>)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

data class SavingsGoalWithAllocatedRow(
    @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "target_paise") val targetPaise: Long,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "deadline") val deadline: LocalDate?,
    @ColumnInfo(name = "status") val status: GoalStatus,
    @ColumnInfo(name = "allocated_paise") val allocatedPaise: Long,
)

@Dao
interface SavingsGoalDao {

    @Query(
        """
        SELECT g.*,
               COALESCE(SUM(CASE
                   WHEN a.id IS NOT NULL AND (a.linked_transaction_id IS NULL OR t.voided_at IS NULL)
                   THEN a.amount_paise ELSE 0
               END), 0) AS allocated_paise
        FROM savings_goals g
        LEFT JOIN goal_allocations a ON a.goal_id = g.id
        LEFT JOIN transactions t ON a.linked_transaction_id = t.id
        GROUP BY g.id
        ORDER BY g.title ASC
        """,
    )
    fun observeGoalsWithAllocated(): Flow<List<SavingsGoalWithAllocatedRow>>

    @Query(
        """
        SELECT a.*
        FROM goal_allocations a
        LEFT JOIN transactions t ON a.linked_transaction_id = t.id
        WHERE a.goal_id = :goalId
          AND (a.linked_transaction_id IS NULL OR t.voided_at IS NULL)
        ORDER BY a.created_at DESC
        """,
    )
    fun observeActiveAllocationsForGoal(goalId: String): Flow<List<GoalAllocationEntity>>

    @Query(
        """
        SELECT COALESCE(SUM(CASE
            WHEN a.id IS NOT NULL AND (a.linked_transaction_id IS NULL OR t.voided_at IS NULL)
            THEN a.amount_paise ELSE 0
        END), 0)
        FROM goal_allocations a
        LEFT JOIN transactions t ON a.linked_transaction_id = t.id
        WHERE a.goal_id = :goalId
        """,
    )
    suspend fun getAllocatedSum(goalId: String): Long

    @Query("SELECT * FROM savings_goals WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): SavingsGoalEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGoal(goal: SavingsGoalEntity)

    @Query(
        """
        UPDATE savings_goals
        SET title = :title,
            target_paise = :targetPaise,
            deadline = :deadline,
            status = :status
        WHERE id = :id
        """,
    )
    suspend fun updateGoalFields(
        id: String,
        title: String,
        targetPaise: Long,
        deadline: LocalDate?,
        status: GoalStatus,
    ): Int

    @Query("UPDATE savings_goals SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: GoalStatus): Int

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllocation(allocation: GoalAllocationEntity)

    @Query("SELECT * FROM savings_goals ORDER BY title ASC, id ASC")
    suspend fun getAllGoalsRaw(): List<SavingsGoalEntity>

    @Query("SELECT * FROM goal_allocations ORDER BY created_at ASC, id ASC")
    suspend fun getAllAllocationsRaw(): List<GoalAllocationEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllGoals(items: List<SavingsGoalEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllAllocations(items: List<GoalAllocationEntity>)

    @Query("DELETE FROM goal_allocations")
    suspend fun deleteAllAllocations()

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAllGoals()
}

@Dao
interface ImportBatchDao {

    @Query("SELECT * FROM import_batches ORDER BY imported_at DESC")
    fun observeAll(): Flow<List<ImportBatchEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(batch: ImportBatchEntity)

    @Query("SELECT * FROM import_batches ORDER BY imported_at ASC, id ASC")
    suspend fun getAllRaw(): List<ImportBatchEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<ImportBatchEntity>)

    @Query("DELETE FROM import_batches")
    suspend fun deleteAll()
}
