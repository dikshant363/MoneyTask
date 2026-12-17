package com.moneytask.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.moneytask.app.BuildConfig
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import com.moneytask.app.core.database.MoneyTaskDatabase
import com.moneytask.app.core.database.SqlCipherDatabaseFactory
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.core.notifications.ReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderScheduler
import com.moneytask.app.core.portability.BackupSerializer
import com.moneytask.app.core.portability.CsvEngine
import com.moneytask.app.core.portability.FinancialIntegrityValidator
import com.moneytask.app.core.portability.MoneyTaskBackupPayload
import com.moneytask.app.core.security.BackupCrypto
import com.moneytask.app.data.local.entity.ImportBatchEntity
import com.moneytask.app.data.local.entity.TransactionEntity
import com.moneytask.app.domain.model.BackupContainerHeader
import com.moneytask.app.domain.model.BackupCreateResult
import com.moneytask.app.domain.model.BackupRestorePreview
import com.moneytask.app.domain.model.BackupRestoreResult
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.CsvColumnMapping
import com.moneytask.app.domain.model.CsvDuplicateResolution
import com.moneytask.app.domain.model.CsvExportResult
import com.moneytask.app.domain.model.CsvFormatSpec
import com.moneytask.app.domain.model.CsvImportCandidate
import com.moneytask.app.domain.model.CsvImportPreview
import com.moneytask.app.domain.model.CsvImportResult
import com.moneytask.app.domain.model.CsvParsedDocument
import com.moneytask.app.domain.model.CsvRowStatus
import com.moneytask.app.domain.model.DatabaseIntegritySnapshot
import com.moneytask.app.domain.model.ImportStatus
import com.moneytask.app.domain.model.TransactionType
import com.moneytask.app.domain.repository.PortabilityRepository
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.UUID

class RoomPortabilityRepository(
    private val appContext: Context,
    private val database: MoneyTaskDatabase,
    private val useSqlCipherForStaging: Boolean,
    private val reminderPreferencesRepository: ReminderPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
    private val clock: ClockProvider,
    private val dispatchers: DispatcherProvider,
    private val beforeCommitRestoreHook: (() -> Unit)? = null,
    private val beforeCommitImportHook: (() -> Unit)? = null,
) : PortabilityRepository {

    override suspend fun exportTransactionsCsv(outputStream: OutputStream): AppResult<CsvExportResult> =
        withContext(dispatchers.io) {
            try {
                var exportedCount = 0
                var voidedCount = 0
                database.withTransaction {
                    val accountsById = database.accountDao().getAllRaw().associateBy { it.id }
                    val categoriesById = database.categoryDao().getAllRaw().associateBy { it.id }
                    val (_, csvWriter) = CsvEngine.writeExportHeader(outputStream)
                    try {
                        var offset = 0
                        while (true) {
                            val page = database.transactionDao().getTransactionsPage(
                                limit = EXPORT_PAGE_SIZE,
                                offset = offset,
                            )
                            if (page.isEmpty()) break
                            for (tx in page) {
                                csvWriter.writeRow(
                                    CsvEngine.formatTransactionExportRow(
                                        tx = tx,
                                        accountsById = accountsById,
                                        categoriesById = categoriesById,
                                    ),
                                )
                                exportedCount++
                                if (tx.voidedAt != null) {
                                    voidedCount++
                                }
                            }
                            offset += page.size
                        }
                    } finally {
                        csvWriter.close()
                    }
                }
                AppResult.Success(
                    CsvExportResult(
                        formatVersion = CsvFormatSpec.CSV_FORMAT_VERSION,
                        exportedCount = exportedCount,
                        voidedCount = voidedCount,
                    ),
                )
            } catch (t: Throwable) {
                AppResult.Error(t.message ?: "Unable to export transactions CSV", t)
            }
        }

    override suspend fun parseCsvDocument(
        sourceName: String,
        inputStream: InputStream,
    ): AppResult<CsvParsedDocument> = withContext(dispatchers.io) {
        val result = CsvEngine.parseCsvStream(sourceName = sourceName, inputStream = inputStream)
        result.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(it.message ?: "Unable to parse CSV file", it) },
        )
    }

    override suspend fun previewCsvImport(
        document: CsvParsedDocument,
        mapping: CsvColumnMapping,
    ): AppResult<CsvImportPreview> = withContext(dispatchers.io) {
        try {
            val preview = database.withTransaction {
                val accounts = database.accountDao().getAllRaw()
                val categories = database.categoryDao().getAllRaw()
                val existingTransactions = database.transactionDao().getAllRaw()
                CsvEngine.evaluatePreview(
                    document = document,
                    mapping = mapping,
                    accounts = accounts,
                    categories = categories,
                    existingTransactions = existingTransactions,
                )
            }
            AppResult.Success(preview)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to validate CSV rows", t)
        }
    }

    override suspend fun commitCsvImport(
        preview: CsvImportPreview,
        potentialDuplicateResolutions: Map<Int, CsvDuplicateResolution>,
    ): AppResult<CsvImportResult> = withContext(dispatchers.io) {
        try {
            val selectedCandidates = mutableListOf<CsvImportCandidate>()
            var skippedDuplicates = 0
            var skippedInvalid = 0

            for (row in preview.rows) {
                when (row.status) {
                    CsvRowStatus.INVALID -> skippedInvalid++
                    CsvRowStatus.EXACT_ID_DUPLICATE -> skippedDuplicates++
                    CsvRowStatus.POTENTIAL_DUPLICATE -> {
                        val resolution = potentialDuplicateResolutions[row.rowNumber] ?: CsvDuplicateResolution.SKIP
                        if (resolution == CsvDuplicateResolution.IMPORT_ANYWAY && row.candidate != null) {
                            selectedCandidates += row.candidate
                        } else {
                            skippedDuplicates++
                        }
                    }
                    CsvRowStatus.VALID -> {
                        if (row.candidate != null) {
                            selectedCandidates += row.candidate
                        }
                    }
                }
            }

            if (selectedCandidates.isEmpty()) {
                return@withContext AppResult.Error("No valid rows selected for import")
            }

            val batchId = UUID.randomUUID().toString()
            val now = clock.nowEpochMillis()
            val prefs = reminderPreferencesRepository.getPreferences()

            database.withTransaction {
                val accountsById = database.accountDao().getAllRaw().associateBy { it.id }
                val categoriesById = database.categoryDao().getAllRaw().associateBy { it.id }
                val batch = ImportBatchEntity(
                    id = batchId,
                    source = preview.sourceName,
                    importedAt = now,
                    recordCount = selectedCandidates.size,
                    importStatus = ImportStatus.COMPLETED,
                )
                database.importBatchDao().insert(batch)

                val seenIdsInBatch = HashSet<String>()
                val entities = selectedCandidates.map { candidate ->
                    validateCandidateInsideTransaction(candidate, accountsById, categoriesById)
                    val txId = candidate.originalTransactionId
                        ?.takeIf { it.isNotBlank() && it.length <= 128 && it !in seenIdsInBatch && database.transactionDao().getById(it) == null }
                        ?: UUID.randomUUID().toString()
                    seenIdsInBatch += txId

                    TransactionEntity(
                        id = txId,
                        transactionType = candidate.transactionType,
                        amountPaise = candidate.amountPaise,
                        currencyCode = candidate.currencyCode,
                        accountId = candidate.accountId,
                        fromAccountId = candidate.fromAccountId,
                        toAccountId = candidate.toAccountId,
                        categoryId = candidate.categoryId,
                        paymentMethod = candidate.paymentMethod,
                        upiReference = candidate.upiReference,
                        description = candidate.description,
                        transactionDate = candidate.transactionDate,
                        createdAt = candidate.createdAtMillis ?: now,
                        updatedAt = candidate.updatedAtMillis ?: now,
                        voidedAt = candidate.voidedAtMillis,
                        voidReason = candidate.voidReason,
                        replacedByTransactionId = null,
                        transferGroupId = candidate.transferGroupId,
                        importBatchId = batchId,
                    )
                }

                database.transactionDao().insertAll(entities)
                beforeCommitImportHook?.invoke()
                FinancialIntegrityValidator.validateAndSnapshot(database, prefs).getOrThrow()
            }

            AppResult.Success(
                CsvImportResult(
                    batchId = batchId,
                    importedCount = selectedCandidates.size,
                    skippedDuplicateCount = skippedDuplicates,
                    skippedInvalidCount = skippedInvalid,
                ),
            )
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "CSV import failed and was rolled back", t)
        }
    }

    override suspend fun createEncryptedBackup(
        passphrase: CharArray,
        confirmPassphrase: CharArray,
        outputStream: OutputStream,
    ): AppResult<BackupCreateResult> = withContext(dispatchers.io) {
        val policyError = BackupCrypto.validateCreationPassphrase(passphrase, confirmPassphrase)
        if (policyError != null) {
            return@withContext AppResult.Error(policyError)
        }
        try {
            val now = clock.nowEpochMillis()
            val prefs = reminderPreferencesRepository.getPreferences()
            val (payload, snapshot) = database.withTransaction {
                val snap = FinancialIntegrityValidator.validateAndSnapshot(database, prefs).getOrThrow()
                val pl = capturePayloadSnapshot(database, prefs, now)
                pl to snap
            }

            val encoded = BackupSerializer.encode(payload)
            val encrypted = BackupCrypto.encryptWithMetadata(
                plaintext = encoded,
                passphrase = passphrase,
                createdAtEpochMillis = now,
                appVersionName = BuildConfig.VERSION_NAME,
                appVersionCode = BuildConfig.VERSION_CODE,
                schemaVersion = BackupSerializer.SUPPORTED_SCHEMA_VERSION,
            )

            // Validate generated backup in memory before writing to external destination
            val (_, verifiedPlaintext) = BackupCrypto.decryptWithHeader(encrypted.bytes, passphrase)
            BackupSerializer.decode(verifiedPlaintext).getOrThrow()

            outputStream.use { out ->
                out.write(encrypted.bytes)
                out.flush()
            }

            AppResult.Success(
                BackupCreateResult(
                    header = encrypted.header,
                    snapshot = snapshot,
                    containerByteSize = encrypted.bytes.size.toLong(),
                    verifiedRoundTrip = true,
                ),
            )
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Failed to create encrypted backup", t)
        }
    }

    override suspend fun inspectEncryptedBackupHeader(
        containerBytes: ByteArray,
    ): AppResult<BackupContainerHeader> = withContext(dispatchers.io) {
        try {
            AppResult.Success(BackupCrypto.inspectHeader(containerBytes))
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Invalid encrypted backup file", t)
        }
    }

    override suspend fun decryptAndValidateBackupForRestore(
        sourceName: String,
        containerBytes: ByteArray,
        passphrase: CharArray,
    ): AppResult<Pair<BackupRestorePreview, ByteArray>> = withContext(dispatchers.io) {
        if (passphrase.isEmpty()) {
            return@withContext AppResult.Error("Recovery passphrase is required")
        }
        try {
            val (header, decryptedJson) = BackupCrypto.decryptWithHeader(containerBytes, passphrase)
            val payload = BackupSerializer.decode(decryptedJson).getOrThrow()
            val validatedSnapshot = validateInStagingDatabase(payload)
            AppResult.Success(
                BackupRestorePreview(
                    sourceName = sourceName,
                    header = header,
                    snapshot = validatedSnapshot,
                ) to decryptedJson,
            )
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to decrypt or validate backup archive", t)
        }
    }

    override suspend fun applyValidatedBackupRestore(
        decryptedArchiveJson: ByteArray,
    ): AppResult<BackupRestoreResult> = withContext(dispatchers.io) {
        var recoveryFile: File? = null
        try {
            val payload = BackupSerializer.decode(decryptedArchiveJson).getOrThrow()
            val expectedSnapshot = validateInStagingDatabase(payload)

            // Create an encrypted internal recovery point before mutating the active database.
            val currentPrefs = reminderPreferencesRepository.getPreferences()
            val currentPayload = database.withTransaction {
                capturePayloadSnapshot(database, currentPrefs, clock.nowEpochMillis())
            }
            val ephemeralKey = CharArray(32).also { chars ->
                val rand = SecureRandom()
                val alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
                for (i in chars.indices) {
                    chars[i] = alphabet[rand.nextInt(alphabet.length)]
                }
            }
            recoveryFile = File(appContext.noBackupFilesDir, "moneytask_recovery_${UUID.randomUUID()}.mtbak")
            try {
                recoveryFile.parentFile?.mkdirs()
                val recoveryBytes = BackupCrypto.encryptWithMetadata(
                    plaintext = BackupSerializer.encode(currentPayload),
                    passphrase = ephemeralKey,
                    createdAtEpochMillis = clock.nowEpochMillis(),
                    appVersionName = BuildConfig.VERSION_NAME,
                    appVersionCode = BuildConfig.VERSION_CODE,
                    schemaVersion = BackupSerializer.SUPPORTED_SCHEMA_VERSION,
                    iterations = 100_000,
                ).bytes
                recoveryFile.writeBytes(recoveryBytes)
            } finally {
                ephemeralKey.fill('\u0000')
            }

            val restoredSnapshot = database.withTransaction {
                clearAllTablesInOrder(database)
                insertAllTablesInOrder(database, payload)
                beforeCommitRestoreHook?.invoke()
                val actual = FinancialIntegrityValidator.validateAndSnapshot(
                    database = database,
                    reminderPreferences = payload.reminderPreferences,
                ).getOrThrow()
                require(actual == expectedSnapshot) {
                    "Post-restore reconciliation mismatch"
                }
                actual
            }

            reminderPreferencesRepository.setAllPreferences(payload.reminderPreferences)
            reminderScheduler.ensurePeriodicReconciliation()
            reminderScheduler.triggerImmediateReconciliation()

            AppResult.Success(
                BackupRestoreResult(
                    restoredSnapshot = restoredSnapshot,
                    remindersReconciled = true,
                ),
            )
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Backup restore failed; existing data preserved", t)
        } finally {
            recoveryFile?.let { file ->
                if (file.exists()) {
                    runCatching {
                        file.writeBytes(ByteArray(file.length().toInt().coerceAtMost(65_536)))
                    }
                    file.delete()
                }
            }
        }
    }

    private suspend fun validateInStagingDatabase(payload: MoneyTaskBackupPayload): DatabaseIntegritySnapshot {
        val stagingFile = File(appContext.noBackupFilesDir, "restore_staging_${UUID.randomUUID()}.db")
        stagingFile.parentFile?.mkdirs()
        deleteSqliteFiles(stagingFile)
        var stagingDb: MoneyTaskDatabase? = null
        val tempKey = ByteArray(32)
        return try {
            val builder = Room.databaseBuilder(
                appContext.applicationContext,
                MoneyTaskDatabase::class.java,
                stagingFile.absolutePath,
            )
            if (useSqlCipherForStaging) {
                SecureRandom().nextBytes(tempKey)
                builder.openHelperFactory(SqlCipherDatabaseFactory.createOpenHelperFactory(tempKey))
            }
            stagingDb = builder.build()
            val db = stagingDb
            db.withTransaction {
                insertAllTablesInOrder(db, payload)
                FinancialIntegrityValidator.validateAndSnapshot(db, payload.reminderPreferences).getOrThrow()
            }
        } finally {
            tempKey.fill(0)
            runCatching { stagingDb?.close() }
            deleteSqliteFiles(stagingFile)
        }
    }

    private suspend fun capturePayloadSnapshot(
        db: MoneyTaskDatabase,
        prefs: ReminderPreferences,
        timestampMillis: Long,
    ): MoneyTaskBackupPayload = MoneyTaskBackupPayload(
        archiveVersion = BackupSerializer.ARCHIVE_VERSION,
        schemaVersion = BackupSerializer.SUPPORTED_SCHEMA_VERSION,
        createdAtEpochMillis = timestampMillis,
        schemaMetadata = db.schemaMetadataDao().getAllRaw(),
        accounts = db.accountDao().getAllRaw(),
        categories = db.categoryDao().getAllRaw(),
        importBatches = db.importBatchDao().getAllRaw(),
        transactions = db.transactionDao().getAllRaw(),
        recurringRules = db.recurringRuleDao().getAllRaw(),
        moneyTasks = db.moneyTaskDao().getAllRaw(),
        taskPayments = db.taskPaymentDao().getAllRaw(),
        budgets = db.budgetDao().getAllRaw(),
        savingsGoals = db.savingsGoalDao().getAllGoalsRaw(),
        goalAllocations = db.savingsGoalDao().getAllAllocationsRaw(),
        reminderPreferences = prefs,
    )

    private suspend fun clearAllTablesInOrder(db: MoneyTaskDatabase) {
        db.savingsGoalDao().deleteAllAllocations()
        db.taskPaymentDao().deleteAll()
        db.budgetDao().deleteAll()
        db.moneyTaskDao().deleteAll()
        db.recurringRuleDao().deleteAll()
        db.transactionDao().deleteAll()
        db.savingsGoalDao().deleteAllGoals()
        db.importBatchDao().deleteAll()
        db.categoryDao().deleteAll()
        db.accountDao().deleteAll()
        db.schemaMetadataDao().deleteAll()
    }

    private suspend fun insertAllTablesInOrder(db: MoneyTaskDatabase, payload: MoneyTaskBackupPayload) {
        if (payload.schemaMetadata.isNotEmpty()) db.schemaMetadataDao().insertAll(payload.schemaMetadata)
        if (payload.accounts.isNotEmpty()) db.accountDao().insertAll(payload.accounts)
        if (payload.categories.isNotEmpty()) db.categoryDao().insertAllAbort(payload.categories)
        if (payload.importBatches.isNotEmpty()) db.importBatchDao().insertAll(payload.importBatches)
        if (payload.savingsGoals.isNotEmpty()) db.savingsGoalDao().insertAllGoals(payload.savingsGoals)
        if (payload.transactions.isNotEmpty()) db.transactionDao().insertAll(payload.transactions)
        if (payload.recurringRules.isNotEmpty()) db.recurringRuleDao().insertAll(payload.recurringRules)
        if (payload.moneyTasks.isNotEmpty()) db.moneyTaskDao().insertAll(payload.moneyTasks)
        if (payload.budgets.isNotEmpty()) db.budgetDao().insertAll(payload.budgets)
        if (payload.taskPayments.isNotEmpty()) db.taskPaymentDao().insertAll(payload.taskPayments)
        if (payload.goalAllocations.isNotEmpty()) db.savingsGoalDao().insertAllAllocations(payload.goalAllocations)
    }

    private fun validateCandidateInsideTransaction(
        candidate: CsvImportCandidate,
        accountsById: Map<String, com.moneytask.app.data.local.entity.AccountEntity>,
        categoriesById: Map<String, com.moneytask.app.data.local.entity.CategoryEntity>,
    ) {
        require(candidate.amountPaise > 0L) { "Imported amount must be greater than zero" }
        when (candidate.transactionType) {
            TransactionType.TRANSFER -> {
                val fromId = candidate.fromAccountId ?: error("Transfer missing source account")
                val toId = candidate.toAccountId ?: error("Transfer missing destination account")
                require(fromId != toId) { "Transfer accounts must differ" }
                require(fromId in accountsById && toId in accountsById) { "Referenced transfer account missing" }
            }

            TransactionType.INCOME -> {
                val accId = candidate.accountId ?: error("Income missing account")
                val catId = candidate.categoryId ?: error("Income missing category")
                require(accId in accountsById) { "Referenced account missing" }
                val cat = categoriesById[catId] ?: error("Referenced category missing")
                require(cat.categoryType == CategoryType.INCOME) { "Income row references non-income category" }
            }

            TransactionType.EXPENSE -> {
                val accId = candidate.accountId ?: error("Expense missing account")
                val catId = candidate.categoryId ?: error("Expense missing category")
                require(accId in accountsById) { "Referenced account missing" }
                val cat = categoriesById[catId] ?: error("Referenced category missing")
                require(cat.categoryType == CategoryType.EXPENSE) { "Expense row references non-expense category" }
            }

            TransactionType.OPENING_BALANCE, TransactionType.OPENING_LIABILITY -> {
                val accId = candidate.accountId ?: error("Opening row missing account")
                require(accId in accountsById) { "Referenced account missing" }
            }
        }
    }

    private fun deleteSqliteFiles(dbFile: File) {
        listOf(
            dbFile,
            File("${dbFile.absolutePath}-wal"),
            File("${dbFile.absolutePath}-shm"),
            File("${dbFile.absolutePath}-journal"),
        ).forEach { file ->
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private companion object {
        const val EXPORT_PAGE_SIZE = 250
    }
}
