package com.moneytask.app.feature.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.security.BackupCrypto
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.CsvAmountConvention
import com.moneytask.app.domain.model.CsvDuplicateResolution
import com.moneytask.app.domain.model.CsvRowStatus
import com.moneytask.app.domain.model.CsvTargetField
import com.moneytask.app.domain.repository.AccountRepository
import com.moneytask.app.domain.repository.CategoryRepository
import com.moneytask.app.domain.repository.ImportBatchRepository
import com.moneytask.app.domain.repository.LedgerRepository
import com.moneytask.app.domain.repository.PortabilityRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

class BackupAndRestoreViewModel(
    private val portabilityRepository: PortabilityRepository,
    accountRepository: AccountRepository,
    categoryRepository: CategoryRepository,
    ledgerRepository: LedgerRepository,
    importBatchRepository: ImportBatchRepository,
    private val clock: ClockProvider,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupAndRestoreUiState())
    val uiState: StateFlow<BackupAndRestoreUiState> = _uiState.asStateFlow()

    // Held transiently in memory only during active backup/restore flows; never persisted to SavedState.
    private var pendingRestoreContainerBytes: ByteArray? = null
    private var pendingDecryptedArchiveJson: ByteArray? = null

    init {
        viewModelScope.launch {
            combine(
                accountRepository.observeAllAccounts(),
                categoryRepository.observeActiveCategories(CategoryType.EXPENSE),
                categoryRepository.observeActiveCategories(CategoryType.INCOME),
                ledgerRepository.observeTransactions(includeVoided = true),
                importBatchRepository.observeBatches(),
            ) { accounts, expCats, incCats, transactions, batches ->
                FiveTuple(accounts, expCats, incCats, transactions.size, batches)
            }.collect { (accounts, expCats, incCats, txCount, batches) ->
                _uiState.update { current ->
                    val defaultAcc = current.csvMapping.defaultAccountId
                        ?: accounts.firstOrNull { !it.isArchived }?.id
                    val defaultExpCat = current.csvMapping.defaultExpenseCategoryId
                        ?: expCats.firstOrNull { it.id == "cat_exp_other" }?.id
                        ?: expCats.firstOrNull()?.id
                    val defaultIncCat = current.csvMapping.defaultIncomeCategoryId
                        ?: incCats.firstOrNull { it.id == "cat_inc_other" }?.id
                        ?: incCats.firstOrNull()?.id

                    current.copy(
                        accounts = accounts,
                        expenseCategories = expCats,
                        incomeCategories = incCats,
                        transactionCount = txCount,
                        importBatches = batches,
                        csvMapping = current.csvMapping.copy(
                            defaultAccountId = defaultAcc,
                            defaultExpenseCategoryId = defaultExpCat,
                            defaultIncomeCategoryId = defaultIncCat,
                        ),
                    )
                }
            }
        }
    }

    fun selectTab(tab: BackupSectionTab) {
        _uiState.update { it.copy(activeTab = tab, statusMessage = null, statusIsError = false) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, statusIsError = false) }
    }

    fun suggestedCsvExportFileName(): String = "moneytask-transactions-${clock.today()}.csv"
    fun suggestedBackupFileName(): String = "moneytask-backup-${clock.today()}.mtbackup"

    fun todayDate(): LocalDate = clock.today()

    fun exportCsv(outputStream: OutputStream) {
        viewModelScope.launch {
            setBusy("Exporting transactions CSV...")
            when (val res = portabilityRepository.exportTransactionsCsv(outputStream)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        lastCsvExportResult = res.value,
                        statusMessage = "Exported ${res.value.exportedCount} transactions (${res.value.formatVersion}).",
                        statusIsError = false,
                    )
                }
                is AppResult.Error -> reportError(res.message)
            }
        }
    }

    fun loadCsvDocument(sourceName: String, inputStream: InputStream) {
        viewModelScope.launch {
            setBusy("Reading CSV columns...")
            when (val res = portabilityRepository.parseCsvDocument(sourceName, inputStream)) {
                is AppResult.Success -> {
                    val doc = res.value
                    val currentMapping = _uiState.value.csvMapping
                    val mergedMapping = doc.detectedMapping.copy(
                        defaultAccountId = currentMapping.defaultAccountId,
                        defaultExpenseCategoryId = currentMapping.defaultExpenseCategoryId,
                        defaultIncomeCategoryId = currentMapping.defaultIncomeCategoryId,
                    )
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            parsedCsvDocument = doc,
                            csvMapping = mergedMapping,
                            csvPreview = null,
                            duplicateResolutions = emptyMap(),
                            lastCsvImportResult = null,
                            statusMessage = "Loaded ${doc.rawRows.size} data rows (${doc.formatPresetLabel}). Review mapping and preview.",
                            statusIsError = false,
                        )
                    }
                }
                is AppResult.Error -> reportError(res.message)
            }
        }
    }

    fun updateCsvFieldMapping(field: CsvTargetField, columnIndex: Int?) {
        _uiState.update { current ->
            val updatedMap = current.csvMapping.fieldToColumnIndex.toMutableMap()
            if (columnIndex == null) updatedMap.remove(field) else updatedMap[field] = columnIndex
            current.copy(
                csvMapping = current.csvMapping.copy(fieldToColumnIndex = updatedMap),
                csvPreview = null,
                duplicateResolutions = emptyMap(),
            )
        }
    }

    fun updateAmountConvention(convention: CsvAmountConvention) {
        _uiState.update { current ->
            current.copy(
                csvMapping = current.csvMapping.copy(amountConvention = convention),
                csvPreview = null,
                duplicateResolutions = emptyMap(),
            )
        }
    }

    fun updateDefaultImportAccount(accountId: String?) {
        _uiState.update { current ->
            current.copy(
                csvMapping = current.csvMapping.copy(defaultAccountId = accountId),
                csvPreview = null,
            )
        }
    }

    fun updateDefaultExpenseCategory(categoryId: String?) {
        _uiState.update { current ->
            current.copy(
                csvMapping = current.csvMapping.copy(defaultExpenseCategoryId = categoryId),
                csvPreview = null,
            )
        }
    }

    fun updateDefaultIncomeCategory(categoryId: String?) {
        _uiState.update { current ->
            current.copy(
                csvMapping = current.csvMapping.copy(defaultIncomeCategoryId = categoryId),
                csvPreview = null,
            )
        }
    }

    fun previewCsvImport() {
        val doc = _uiState.value.parsedCsvDocument ?: return
        val mapping = _uiState.value.csvMapping
        viewModelScope.launch {
            setBusy("Validating rows and detecting duplicates...")
            when (val res = portabilityRepository.previewCsvImport(doc, mapping)) {
                is AppResult.Success -> {
                    val preview = res.value
                    val defaultResolutions = preview.rows
                        .filter { it.status == CsvRowStatus.POTENTIAL_DUPLICATE }
                        .associate { it.rowNumber to CsvDuplicateResolution.SKIP }
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            csvPreview = preview,
                            duplicateResolutions = defaultResolutions,
                            statusMessage = "Preview ready: ${preview.validCount} valid, ${preview.potentialDuplicateCount} potential duplicates, ${preview.exactDuplicateCount} exact duplicates, ${preview.invalidCount} invalid.",
                            statusIsError = false,
                        )
                    }
                }
                is AppResult.Error -> reportError(res.message)
            }
        }
    }

    fun setDuplicateResolution(rowNumber: Int, resolution: CsvDuplicateResolution) {
        _uiState.update { current ->
            current.copy(
                duplicateResolutions = current.duplicateResolutions + (rowNumber to resolution),
            )
        }
    }

    fun setAllPotentialDuplicateResolutions(resolution: CsvDuplicateResolution) {
        val preview = _uiState.value.csvPreview ?: return
        val updated = preview.rows
            .filter { it.status == CsvRowStatus.POTENTIAL_DUPLICATE }
            .associate { it.rowNumber to resolution }
        _uiState.update { it.copy(duplicateResolutions = updated) }
    }

    fun confirmCsvImport() {
        val preview = _uiState.value.csvPreview ?: return
        val resolutions = _uiState.value.duplicateResolutions
        viewModelScope.launch {
            setBusy("Importing valid transactions atomically...")
            when (val res = portabilityRepository.commitCsvImport(preview, resolutions)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            lastCsvImportResult = res.value,
                            parsedCsvDocument = null,
                            csvPreview = null,
                            duplicateResolutions = emptyMap(),
                            statusMessage = "Imported ${res.value.importedCount} transactions (skipped ${res.value.skippedDuplicateCount} duplicates, ${res.value.skippedInvalidCount} invalid).",
                            statusIsError = false,
                        )
                    }
                }
                is AppResult.Error -> reportError(res.message)
            }
        }
    }

    fun createEncryptedBackup(
        passphrase: String,
        confirmPassphrase: String,
        outputStream: OutputStream,
        onComplete: () -> Unit = {},
    ) {
        val passChars = passphrase.toCharArray()
        val confirmChars = confirmPassphrase.toCharArray()
        viewModelScope.launch {
            setBusy("Creating & verifying AES-256-GCM encrypted backup...")
            try {
                when (val res = portabilityRepository.createEncryptedBackup(passChars, confirmChars, outputStream)) {
                    is AppResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                busyMessage = null,
                                lastBackupCreateResult = res.value,
                                statusMessage = "Encrypted backup created & verified (${res.value.snapshot.transactionCount} transactions, ${res.value.containerByteSize} bytes).",
                                statusIsError = false,
                            )
                        }
                        onComplete()
                    }
                    is AppResult.Error -> reportError(res.message)
                }
            } finally {
                passChars.fill('\u0000')
                confirmChars.fill('\u0000')
            }
        }
    }

    fun loadEncryptedBackupForInspection(sourceName: String, inputStream: InputStream) {
        viewModelScope.launch {
            setBusy("Inspecting backup container header...")
            clearPendingRestoreBuffers()
            val bytes = try {
                readBoundedBytes(inputStream, BackupCrypto.MAX_CONTAINER_BYTES + 1)
            } catch (t: Throwable) {
                reportError(t.message ?: "Unable to read backup file")
                return@launch
            }

            if (bytes.size > BackupCrypto.MAX_CONTAINER_BYTES) {
                reportError("Backup file exceeds maximum supported ${BackupCrypto.MAX_CONTAINER_BYTES / (1024 * 1024)} MiB limit")
                return@launch
            }

            when (val res = portabilityRepository.inspectEncryptedBackupHeader(bytes)) {
                is AppResult.Success -> {
                    pendingRestoreContainerBytes = bytes
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            selectedRestoreFileName = sourceName,
                            inspectedRestoreHeader = res.value,
                            restorePreview = null,
                            hasPendingDecryptedArchive = false,
                            lastRestoreResult = null,
                            statusMessage = "Verified .mtbackup header (Format v${res.value.formatVersion}, Schema v${res.value.schemaVersion}). Enter recovery passphrase to decrypt.",
                            statusIsError = false,
                        )
                    }
                }
                is AppResult.Error -> reportError(res.message)
            }
        }
    }

    fun decryptAndValidateRestoreBackup(passphrase: String, onSuccess: () -> Unit = {}) {
        val container = pendingRestoreContainerBytes ?: return
        val fileName = _uiState.value.selectedRestoreFileName ?: "backup.mtbackup"
        val passChars = passphrase.toCharArray()
        viewModelScope.launch {
            setBusy("Decrypting and validating backup in staging database...")
            try {
                when (val res = portabilityRepository.decryptAndValidateBackupForRestore(fileName, container, passChars)) {
                    is AppResult.Success -> {
                        val (preview, archiveJson) = res.value
                        pendingDecryptedArchiveJson?.fill(0)
                        pendingDecryptedArchiveJson = archiveJson
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                busyMessage = null,
                                restorePreview = preview,
                                hasPendingDecryptedArchive = true,
                                statusMessage = "Archive decrypted and passed staging integrity checks. Confirm replacement below.",
                                statusIsError = false,
                            )
                        }
                        onSuccess()
                    }
                    is AppResult.Error -> reportError(res.message)
                }
            } finally {
                passChars.fill('\u0000')
            }
        }
    }

    fun confirmAndApplyBackupRestore() {
        val archiveJson = pendingDecryptedArchiveJson ?: return
        viewModelScope.launch {
            setBusy("Creating recovery point and restoring verified data...")
            when (val res = portabilityRepository.applyValidatedBackupRestore(archiveJson)) {
                is AppResult.Success -> {
                    clearPendingRestoreBuffers()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            busyMessage = null,
                            lastRestoreResult = res.value,
                            restorePreview = null,
                            inspectedRestoreHeader = null,
                            selectedRestoreFileName = null,
                            hasPendingDecryptedArchive = false,
                            statusMessage = "Database restored cleanly (${res.value.restoredSnapshot.transactionCount} transactions, ${res.value.restoredSnapshot.accountCount} accounts) and reminders reconciled.",
                            statusIsError = false,
                        )
                    }
                }
                is AppResult.Error -> reportError(res.message)
            }
        }
    }

    fun cancelPendingRestore() {
        clearPendingRestoreBuffers()
        _uiState.update {
            it.copy(
                selectedRestoreFileName = null,
                inspectedRestoreHeader = null,
                restorePreview = null,
                hasPendingDecryptedArchive = false,
                statusMessage = null,
                statusIsError = false,
            )
        }
    }

    override fun onCleared() {
        clearPendingRestoreBuffers()
        super.onCleared()
    }

    private fun clearPendingRestoreBuffers() {
        pendingRestoreContainerBytes?.fill(0)
        pendingRestoreContainerBytes = null
        pendingDecryptedArchiveJson?.fill(0)
        pendingDecryptedArchiveJson = null
    }

    private fun setBusy(message: String) {
        _uiState.update { it.copy(isBusy = true, busyMessage = message, statusMessage = null, statusIsError = false) }
    }

    private fun reportError(message: String) {
        _uiState.update {
            it.copy(
                isBusy = false,
                busyMessage = null,
                statusMessage = message,
                statusIsError = true,
            )
        }
    }

    private fun readBoundedBytes(inputStream: InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        inputStream.use { stream ->
            while (true) {
                val read = stream.read(buf)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    return out.toByteArray() + ByteArray(maxBytes + 1 - out.size())
                }
                out.write(buf, 0, read)
            }
        }
        return out.toByteArray()
    }

    private data class FiveTuple<A, B, C, D, E>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
        val fifth: E,
    )
}
