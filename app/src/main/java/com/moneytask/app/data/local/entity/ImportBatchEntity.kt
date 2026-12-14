package com.moneytask.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.moneytask.app.domain.model.ImportStatus

@Entity(tableName = "import_batches")
data class ImportBatchEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "source")
    val source: String,
    @ColumnInfo(name = "imported_at")
    val importedAt: Long,
    @ColumnInfo(name = "record_count")
    val recordCount: Int,
    @ColumnInfo(name = "import_status")
    val importStatus: ImportStatus,
)
