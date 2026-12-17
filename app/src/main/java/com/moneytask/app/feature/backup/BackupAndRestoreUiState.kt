package com.moneytask.app.feature.backup

import com.moneytask.app.domain.model.Account
import com.moneytask.app.domain.model.BackupContainerHeader
import com.moneytask.app.domain.model.BackupCreateResult
import com.moneytask.app.domain.model.BackupRestorePreview
import com.moneytask.app.domain.model.BackupRestoreResult
import com.moneytask.app.domain.model.Category
import com.moneytask.app.domain.model.CsvColumnMapping
import com.moneytask.app.domain.model.CsvDuplicateResolution
import com.moneytask.app.domain.model.CsvExportResult
import com.moneytask.app.domain.model.CsvImportPreview
import com.moneytask.app.domain.model.CsvImportResult
import com.moneytask.app.domain.model.CsvParsedDocument
import com.moneytask.app.domain.model.ImportBatch

enum class BackupSectionTab(val label: String) {
    EXPORT_CSV("Export CSV"),
    IMPORT_CSV("Import CSV"),
    BACKUP("Backup"),
    RESTORE("Restore"),
}

data class BackupAndRestoreUiState(
    val activeTab: BackupSectionTab = BackupSectionTab.EXPORT_CSV,
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val statusMessage: String? = null,
    val statusIsError: Boolean = false,
    val accounts: List<Account> = emptyList(),
    val expenseCategories: List<Category> = emptyList(),
    val incomeCategories: List<Category> = emptyList(),
    val transactionCount: Int = 0,
    val importBatches: List<ImportBatch> = emptyList(),
    val lastCsvExportResult: CsvExportResult? = null,
    val parsedCsvDocument: CsvParsedDocument? = null,
    val csvMapping: CsvColumnMapping = CsvColumnMapping(),
    val csvPreview: CsvImportPreview? = null,
    val duplicateResolutions: Map<Int, CsvDuplicateResolution> = emptyMap(),
    val lastCsvImportResult: CsvImportResult? = null,
    val lastBackupCreateResult: BackupCreateResult? = null,
    val selectedRestoreFileName: String? = null,
    val inspectedRestoreHeader: BackupContainerHeader? = null,
    val restorePreview: BackupRestorePreview? = null,
    val lastRestoreResult: BackupRestoreResult? = null,
    val hasPendingDecryptedArchive: Boolean = false,
) {
    val importableRowCount: Int
        get() {
            val preview = csvPreview ?: return 0
            val resolvedPotentials = preview.rows.count { row ->
                row.status == com.moneytask.app.domain.model.CsvRowStatus.POTENTIAL_DUPLICATE &&
                    duplicateResolutions[row.rowNumber] == CsvDuplicateResolution.IMPORT_ANYWAY
            }
            return preview.validCount + resolvedPotentials
        }
}
