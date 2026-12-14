package com.moneytask.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.moneytask.app.domain.model.AccountType

/**
 * Represents a personal money account (Cash, Bank, Savings, Wallet, Credit Card, Custom).
 * Does NOT store a mutable currentBalance column; balances are always derived from LedgerTransaction rows.
 */
@Entity(
    tableName = "accounts",
    indices = [Index(value = ["archived_at"])],
)
data class AccountEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "name")
    val name: String,
    @ColumnInfo(name = "account_type")
    val accountType: AccountType,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'")
    val currencyCode: String = "INR",
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "archived_at")
    val archivedAt: Long? = null,
)
