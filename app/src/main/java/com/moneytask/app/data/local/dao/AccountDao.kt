package com.moneytask.app.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.moneytask.app.data.local.entity.AccountEntity
import com.moneytask.app.domain.model.AccountType
import kotlinx.coroutines.flow.Flow

data class AccountWithDerivedBalanceRow(
    @ColumnInfo(name = "id") val id: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "account_type") val accountType: AccountType,
    @ColumnInfo(name = "currency_code") val currencyCode: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "archived_at") val archivedAt: Long?,
    @ColumnInfo(name = "derived_balance_paise") val derivedBalancePaise: Long,
)

@Dao
interface AccountDao {

    @Query(
        """
        SELECT a.id, a.name, a.account_type, a.currency_code, a.created_at, a.updated_at, a.archived_at,
               COALESCE(SUM(CASE
                   WHEN t.voided_at IS NULL AND t.transaction_type IN ('OPENING_BALANCE', 'INCOME') AND t.account_id = a.id THEN t.amount_paise
                   WHEN t.voided_at IS NULL AND t.transaction_type IN ('OPENING_LIABILITY', 'EXPENSE') AND t.account_id = a.id THEN -t.amount_paise
                   WHEN t.voided_at IS NULL AND t.transaction_type = 'TRANSFER' AND t.to_account_id = a.id THEN t.amount_paise
                   WHEN t.voided_at IS NULL AND t.transaction_type = 'TRANSFER' AND t.from_account_id = a.id THEN -t.amount_paise
                   ELSE 0
               END), 0) AS derived_balance_paise
        FROM accounts a
        LEFT JOIN transactions t
            ON (t.account_id = a.id OR t.from_account_id = a.id OR t.to_account_id = a.id)
        WHERE (:includeArchived = 1 OR a.archived_at IS NULL)
        GROUP BY a.id
        ORDER BY (a.archived_at IS NOT NULL) ASC, a.created_at ASC
        """,
    )
    fun observeAccountsWithBalances(includeArchived: Boolean = false): Flow<List<AccountWithDerivedBalanceRow>>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: AccountEntity)

    @Query("UPDATE accounts SET name = :name, account_type = :accountType, updated_at = :updatedAt WHERE id = :id")
    suspend fun updateMetadata(id: String, name: String, accountType: AccountType, updatedAt: Long): Int

    @Query("UPDATE accounts SET archived_at = :archivedAt, updated_at = :updatedAt WHERE id = :id")
    suspend fun setArchived(id: String, archivedAt: Long?, updatedAt: Long): Int

    @Query(
        """
        SELECT COUNT(*) FROM transactions
        WHERE account_id = :accountId OR from_account_id = :accountId OR to_account_id = :accountId
        """,
    )
    suspend fun countReferencingTransactions(accountId: String): Int

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("SELECT * FROM accounts ORDER BY created_at ASC, id ASC")
    suspend fun getAllRaw(): List<AccountEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(items: List<AccountEntity>)

    @Query("DELETE FROM accounts")
    suspend fun deleteAll()
}
