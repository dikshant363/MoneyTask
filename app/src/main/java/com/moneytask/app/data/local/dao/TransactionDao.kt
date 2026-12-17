package com.moneytask.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.moneytask.app.data.local.entity.TransactionEntity
import com.moneytask.app.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class PeriodIncomeExpenseRow(
    @ColumnInfo(name = "income_paise") val incomePaise: Long,
    @ColumnInfo(name = "expense_paise") val expensePaise: Long,
)

@Dao
interface TransactionDao {

    @Query(
        """
        SELECT * FROM transactions
        WHERE (:includeVoided = 1 OR voided_at IS NULL)
          AND (:startDate IS NULL OR transaction_date >= :startDate)
          AND (:endDate IS NULL OR transaction_date <= :endDate)
          AND (:accountId IS NULL OR account_id = :accountId OR from_account_id = :accountId OR to_account_id = :accountId)
          AND (:categoryId IS NULL OR category_id = :categoryId)
          AND (:transactionType IS NULL OR transaction_type = :transactionType)
          AND (:searchPattern IS NULL OR description LIKE :searchPattern OR COALESCE(upi_reference, '') LIKE :searchPattern)
        ORDER BY transaction_date DESC, created_at DESC
        """,
    )
    fun observeFiltered(
        startDate: LocalDate?,
        endDate: LocalDate?,
        accountId: String?,
        categoryId: String?,
        transactionType: TransactionType?,
        searchPattern: String?,
        includeVoided: Boolean,
    ): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN transaction_type = 'INCOME' THEN amount_paise ELSE 0 END), 0) AS income_paise,
            COALESCE(SUM(CASE WHEN transaction_type = 'EXPENSE' THEN amount_paise ELSE 0 END), 0) AS expense_paise
        FROM transactions
        WHERE voided_at IS NULL
          AND transaction_date >= :startDate
          AND transaction_date <= :endDate
        """,
    )
    fun observePeriodIncomeExpense(
        startDate: LocalDate,
        endDate: LocalDate,
    ): Flow<PeriodIncomeExpenseRow>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT COUNT(*) FROM task_payments WHERE transaction_id = :transactionId")
    suspend fun countLinkedTaskPayments(transactionId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: TransactionEntity)

    @Query(
        """
        UPDATE transactions
        SET voided_at = :voidedAt,
            void_reason = :voidReason,
            replaced_by_transaction_id = :replacedByTransactionId,
            updated_at = :updatedAt
        WHERE id = :id AND voided_at IS NULL
        """,
    )
    suspend fun markVoided(
        id: String,
        voidedAt: Long,
        voidReason: String?,
        replacedByTransactionId: String?,
        updatedAt: Long,
    ): Int

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun countAll(): Int

    @Query("SELECT * FROM transactions ORDER BY transaction_date ASC, created_at ASC, id ASC LIMIT :limit OFFSET :offset")
    suspend fun getTransactionsPage(limit: Int, offset: Int): List<TransactionEntity>

    @Query("SELECT * FROM transactions ORDER BY transaction_date ASC, created_at ASC, id ASC")
    suspend fun getAllRaw(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<TransactionEntity>)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()
}
