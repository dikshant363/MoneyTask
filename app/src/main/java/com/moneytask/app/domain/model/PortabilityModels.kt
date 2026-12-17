package com.moneytask.app.domain.model

import java.time.LocalDate

object CsvFormatSpec {
    const val CSV_FORMAT_VERSION = "moneytask-csv-v1"

    val EXPORT_HEADERS: List<String> = listOf(
        "transaction_id",
        "transaction_type",
        "amount_inr",
        "currency_code",
        "account_name",
        "from_account_name",
        "to_account_name",
        "category_name",
        "payment_method",
        "upi_reference",
        "description",
        "transaction_date",
        "created_at",
        "updated_at",
        "transfer_group_id",
        "is_voided",
        "voided_at",
        "void_reason",
        "replaced_by_transaction_id",
        "import_batch_id",
    )
}

enum class CsvTargetField(val label: String, val required: Boolean = false) {
    DATE("Date", required = true),
    TRANSACTION_TYPE("Transaction Type"),
    AMOUNT("Amount"),
    DEBIT_AMOUNT("Debit / Withdrawal Amount"),
    CREDIT_AMOUNT("Credit / Deposit Amount"),
    CURRENCY("Currency"),
    ACCOUNT("Account"),
    FROM_ACCOUNT("From Account (Transfers)"),
    TO_ACCOUNT("To Account (Transfers)"),
    CATEGORY("Category"),
    PAYMENT_METHOD("Payment Method"),
    UPI_REFERENCE("Reference / UTR"),
    DESCRIPTION("Description / Narration"),
    TRANSACTION_ID("Transaction ID"),
    TRANSFER_GROUP_ID("Transfer Group ID"),
    IS_VOIDED("Is Voided"),
    VOIDED_AT("Voided Timestamp"),
    VOID_REASON("Void Reason"),
    CREATED_AT("Created Timestamp"),
    UPDATED_AT("Updated Timestamp"),
}

enum class CsvAmountConvention(val label: String, val description: String) {
    TYPE_COLUMN("Type + Amount", "Uses a transaction type column alongside a positive amount column."),
    DEBIT_CREDIT_COLUMNS("Debit & Credit columns", "Separate withdrawal (Debit) and deposit (Credit) columns."),
    SIGNED_AMOUNT("Signed Amount (+/-)", "Negative numbers map to Expense; positive numbers map to Income."),
}

data class CsvColumnMapping(
    val fieldToColumnIndex: Map<CsvTargetField, Int> = emptyMap(),
    val amountConvention: CsvAmountConvention = CsvAmountConvention.TYPE_COLUMN,
    val defaultAccountId: String? = null,
    val defaultExpenseCategoryId: String? = null,
    val defaultIncomeCategoryId: String? = null,
)

data class CsvParsedDocument(
    val sourceName: String,
    val headers: List<String>,
    val rawRows: List<List<String>>,
    val detectedMapping: CsvColumnMapping,
    val formatPresetLabel: String,
)

enum class CsvRowStatus {
    VALID,
    INVALID,
    EXACT_ID_DUPLICATE,
    POTENTIAL_DUPLICATE,
}

enum class CsvDuplicateMatchType {
    NONE,
    EXACT_ID_IN_DB,
    COMPOSITE_IN_DB,
    INTRA_FILE,
}

enum class CsvDuplicateResolution(val label: String) {
    SKIP("Skip"),
    IMPORT_ANYWAY("Import anyway"),
}

data class CsvImportCandidate(
    val originalTransactionId: String?,
    val transactionType: TransactionType,
    val amountPaise: Long,
    val currencyCode: String,
    val accountId: String?,
    val fromAccountId: String?,
    val toAccountId: String?,
    val categoryId: String?,
    val paymentMethod: PaymentMethod,
    val upiReference: String?,
    val description: String,
    val transactionDate: LocalDate,
    val createdAtMillis: Long?,
    val updatedAtMillis: Long?,
    val voidedAtMillis: Long?,
    val voidReason: String?,
    val transferGroupId: String?,
)

data class CsvParsedRowPreview(
    val rowNumber: Int,
    val rawSummary: String,
    val status: CsvRowStatus,
    val duplicateMatchType: CsvDuplicateMatchType,
    val duplicateDetail: String? = null,
    val errorReason: String? = null,
    val candidate: CsvImportCandidate? = null,
    val resolvedAccountLabel: String? = null,
    val resolvedCategoryLabel: String? = null,
)

data class CsvImportPreview(
    val sourceName: String,
    val totalDataRows: Int,
    val validCount: Int,
    val invalidCount: Int,
    val exactDuplicateCount: Int,
    val potentialDuplicateCount: Int,
    val rows: List<CsvParsedRowPreview>,
)

data class CsvExportResult(
    val formatVersion: String,
    val exportedCount: Int,
    val voidedCount: Int,
)

data class CsvImportResult(
    val batchId: String,
    val importedCount: Int,
    val skippedDuplicateCount: Int,
    val skippedInvalidCount: Int,
)

data class BackupContainerHeader(
    val formatVersion: Int,
    val createdAtEpochMillis: Long,
    val appVersionName: String,
    val appVersionCode: Int,
    val schemaVersion: Int,
    val cipherAlgorithm: String,
    val kdfAlgorithm: String,
    val kdfIterations: Int,
)

data class DatabaseIntegritySnapshot(
    val accountCount: Int,
    val categoryCount: Int,
    val transactionCount: Int,
    val recurringRuleCount: Int,
    val taskCount: Int,
    val taskPaymentCount: Int,
    val budgetCount: Int,
    val goalCount: Int,
    val goalAllocationCount: Int,
    val importBatchCount: Int,
    val schemaMetadataCount: Int,
    val netWorthPaise: Long,
    val nonVoidIncomePaise: Long,
    val nonVoidExpensePaise: Long,
    val nonVoidTransferPaise: Long,
    val totalGoalAllocatedPaise: Long,
    val accountBalancesById: Map<String, Long>,
    val budgetSpentById: Map<String, Long>,
    val goalAllocatedById: Map<String, Long>,
    val remindersEnabled: Boolean,
    val overdueRemindersEnabled: Boolean,
    val hideAmountsInNotifications: Boolean,
)

data class BackupCreateResult(
    val header: BackupContainerHeader,
    val snapshot: DatabaseIntegritySnapshot,
    val containerByteSize: Long,
    val verifiedRoundTrip: Boolean,
)

data class BackupRestorePreview(
    val sourceName: String,
    val header: BackupContainerHeader,
    val snapshot: DatabaseIntegritySnapshot,
)

data class BackupRestoreResult(
    val restoredSnapshot: DatabaseIntegritySnapshot,
    val remindersReconciled: Boolean,
)
