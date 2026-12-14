package com.moneytask.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "task_payments",
    foreignKeys = [
        ForeignKey(
            entity = MoneyTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["task_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transaction_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["task_id"]),
        Index(value = ["transaction_id"]),
        Index(value = ["task_id", "transaction_id"], unique = true),
    ],
)
data class TaskPaymentEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "task_id")
    val taskId: String,
    @ColumnInfo(name = "transaction_id")
    val transactionId: String,
    @ColumnInfo(name = "allocated_amount_paise")
    val allocatedAmountPaise: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)
