package com.moneytask.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.TransactionType
import java.time.LocalDate

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["from_account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["to_account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = ImportBatchEntity::class,
            parentColumns = ["id"],
            childColumns = ["import_batch_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["transaction_date"]),
        Index(value = ["account_id", "voided_at"]),
        Index(value = ["from_account_id", "voided_at"]),
        Index(value = ["to_account_id", "voided_at"]),
        Index(value = ["category_id", "voided_at"]),
        Index(value = ["transfer_group_id"]),
        Index(value = ["import_batch_id"]),
        Index(value = ["replaced_by_transaction_id"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "transaction_type")
    val transactionType: TransactionType,
    @ColumnInfo(name = "amount_paise")
    val amountPaise: Long,
    @ColumnInfo(name = "currency_code", defaultValue = "'INR'")
    val currencyCode: String = "INR",
    @ColumnInfo(name = "account_id")
    val accountId: String? = null,
    @ColumnInfo(name = "from_account_id")
    val fromAccountId: String? = null,
    @ColumnInfo(name = "to_account_id")
    val toAccountId: String? = null,
    @ColumnInfo(name = "category_id")
    val categoryId: String? = null,
    @ColumnInfo(name = "payment_method", defaultValue = "'OTHER'")
    val paymentMethod: PaymentMethod = PaymentMethod.OTHER,
    @ColumnInfo(name = "upi_reference")
    val upiReference: String? = null,
    @ColumnInfo(name = "description", defaultValue = "''")
    val description: String = "",
    @ColumnInfo(name = "transaction_date")
    val transactionDate: LocalDate,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "voided_at")
    val voidedAt: Long? = null,
    @ColumnInfo(name = "void_reason")
    val voidReason: String? = null,
    @ColumnInfo(name = "replaced_by_transaction_id")
    val replacedByTransactionId: String? = null,
    @ColumnInfo(name = "transfer_group_id")
    val transferGroupId: String? = null,
    @ColumnInfo(name = "import_batch_id")
    val importBatchId: String? = null,
)
