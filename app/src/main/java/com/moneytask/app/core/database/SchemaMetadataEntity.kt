package com.moneytask.app.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Minimal bootstrap metadata table for Room schema v1 verification.
 * Full financial entities (Account, Category, Transaction, MoneyTask, etc.) are added in Phase 4.
 */
@Entity(tableName = "schema_metadata")
data class SchemaMetadataEntity(
    @PrimaryKey
    @ColumnInfo(name = "meta_key")
    val metaKey: String,
    @ColumnInfo(name = "meta_value")
    val metaValue: String,
    @ColumnInfo(name = "updated_at_millis")
    val updatedAtMillis: Long,
)
