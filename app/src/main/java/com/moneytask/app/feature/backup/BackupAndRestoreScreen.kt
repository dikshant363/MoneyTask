package com.moneytask.app.feature.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EnhancedEncryption
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.moneytask.app.core.formatting.InrFormatter
import com.moneytask.app.core.security.BackupCrypto
import com.moneytask.app.domain.model.CsvAmountConvention
import com.moneytask.app.domain.model.CsvDuplicateResolution
import com.moneytask.app.domain.model.CsvFormatSpec
import com.moneytask.app.domain.model.CsvRowStatus
import com.moneytask.app.domain.model.CsvTargetField
import com.moneytask.app.ui.components.MoneyTaskCard
import com.moneytask.app.ui.components.MoneyTaskTopBar
import com.moneytask.app.ui.components.SectionHeader
import com.moneytask.app.ui.components.StatusBadge
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupAndRestoreScreen(
    state: BackupAndRestoreUiState,
    onNavigateBack: () -> Unit,
    onSelectTab: (BackupSectionTab) -> Unit,
    onClearStatusMessage: () -> Unit,
    suggestedCsvExportFileName: () -> String,
    suggestedBackupFileName: () -> String,
    onExportCsv: (OutputStream) -> Unit,
    onLoadCsvDocument: (String, InputStream) -> Unit,
    onUpdateCsvFieldMapping: (CsvTargetField, Int?) -> Unit,
    onUpdateAmountConvention: (CsvAmountConvention) -> Unit,
    onUpdateDefaultImportAccount: (String?) -> Unit,
    onUpdateDefaultExpenseCategory: (String?) -> Unit,
    onUpdateDefaultIncomeCategory: (String?) -> Unit,
    onPreviewCsvImport: () -> Unit,
    onSetDuplicateResolution: (Int, CsvDuplicateResolution) -> Unit,
    onSetAllPotentialDuplicateResolutions: (CsvDuplicateResolution) -> Unit,
    onConfirmCsvImport: () -> Unit,
    onCreateEncryptedBackup: (passphrase: String, confirmPassphrase: String, OutputStream, onComplete: () -> Unit) -> Unit,
    onLoadEncryptedBackup: (String, InputStream) -> Unit,
    onDecryptAndValidateRestore: (passphrase: String, onSuccess: () -> Unit) -> Unit,
    onConfirmAndApplyRestore: () -> Unit,
    onCancelPendingRestore: () -> Unit,
    modifier: Modifier = Modifier,
    onCustomPickCsvExport: (((OutputStream) -> Unit) -> Unit)? = null,
    onCustomPickCsvImport: (((String, InputStream) -> Unit) -> Unit)? = null,
    onCustomPickBackupCreate: (((OutputStream) -> Unit) -> Unit)? = null,
    onCustomPickBackupOpen: (((String, InputStream) -> Unit) -> Unit)? = null,
) {
    val context = LocalContext.current
    val spacing = MoneyTaskThemeTokens.spacing

    // Held transiently in memory ONLY (never rememberSaveable) so passphrases never serialize to disk.
    var backupPassphrase by remember { mutableStateOf("") }
    var backupConfirmPassphrase by remember { mutableStateOf("") }
    var showBackupPassphrase by remember { mutableStateOf(false) }

    var restorePassphrase by remember { mutableStateOf("") }
    var showRestorePassphrase by remember { mutableStateOf(false) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.let(onExportCsv)
        }
    }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri)
            context.contentResolver.openInputStream(uri)?.let { stream ->
                onLoadCsvDocument(fileName, stream)
            }
        }
    }

    val backupCreateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.let { stream ->
                onCreateEncryptedBackup(backupPassphrase, backupConfirmPassphrase, stream) {
                    backupPassphrase = ""
                    backupConfirmPassphrase = ""
                }
            }
        }
    }

    val backupOpenLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri)
            context.contentResolver.openInputStream(uri)?.let { stream ->
                onLoadEncryptedBackup(fileName, stream)
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        MoneyTaskTopBar(
            title = "Backup and restore",
            subtitle = "Local CSV portability & AES-256-GCM archives",
            navigationIcon = {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.semantics { contentDescription = "Navigate back" },
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = null,
                    )
                }
            },
        )

        if (state.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            state.busyMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = spacing.screenHorizontal, vertical = spacing.xs),
                )
            }
        }

        state.statusMessage?.let { message ->
            StatusMessageBanner(
                message = message,
                isError = state.statusIsError,
                onDismiss = onClearStatusMessage,
                modifier = Modifier.padding(horizontal = spacing.screenHorizontal, vertical = spacing.xs),
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = spacing.screenHorizontal,
                end = spacing.screenHorizontal,
                top = spacing.sm,
                bottom = spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.sectionGap),
        ) {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    BackupSectionTab.entries.forEach { tab ->
                        FilterChip(
                            selected = tab == state.activeTab,
                            onClick = { onSelectTab(tab) },
                            label = { Text(tab.label) },
                            modifier = Modifier.semantics {
                                contentDescription = "Switch to ${tab.label} tab"
                            },
                        )
                    }
                }
            }

            when (state.activeTab) {
                BackupSectionTab.EXPORT_CSV -> {
                    item {
                        CsvExportSection(
                            state = state,
                            onStartExport = {
                                if (onCustomPickCsvExport != null) {
                                    onCustomPickCsvExport(onExportCsv)
                                } else {
                                    csvExportLauncher.launch(suggestedCsvExportFileName())
                                }
                            },
                        )
                    }
                }

                BackupSectionTab.IMPORT_CSV -> {
                    item {
                        CsvImportControlCard(
                            state = state,
                            onChooseCsv = {
                                if (onCustomPickCsvImport != null) {
                                    onCustomPickCsvImport(onLoadCsvDocument)
                                } else {
                                    csvImportLauncher.launch(
                                        arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*"),
                                    )
                                }
                            },
                            onUpdateCsvFieldMapping = onUpdateCsvFieldMapping,
                            onUpdateAmountConvention = onUpdateAmountConvention,
                            onUpdateDefaultImportAccount = onUpdateDefaultImportAccount,
                            onUpdateDefaultExpenseCategory = onUpdateDefaultExpenseCategory,
                            onUpdateDefaultIncomeCategory = onUpdateDefaultIncomeCategory,
                            onPreviewCsvImport = onPreviewCsvImport,
                        )
                    }

                    state.csvPreview?.let { preview ->
                        item {
                            CsvPreviewSummaryCard(
                                preview = preview,
                                importableCount = state.importableRowCount,
                                isBusy = state.isBusy,
                                onSkipAllDuplicates = { onSetAllPotentialDuplicateResolutions(CsvDuplicateResolution.SKIP) },
                                onImportAllDuplicates = { onSetAllPotentialDuplicateResolutions(CsvDuplicateResolution.IMPORT_ANYWAY) },
                                onConfirmImport = onConfirmCsvImport,
                            )
                        }

                        items(preview.rows.take(100), key = { it.rowNumber }) { row ->
                            CsvPreviewRowCard(
                                row = row,
                                duplicateResolution = state.duplicateResolutions[row.rowNumber] ?: CsvDuplicateResolution.SKIP,
                                onSetDuplicateResolution = { res -> onSetDuplicateResolution(row.rowNumber, res) },
                            )
                        }
                    }

                    if (state.importBatches.isNotEmpty()) {
                        item {
                            SectionHeader(title = "Recent CSV import batches")
                        }
                        items(state.importBatches.take(5), key = { it.id }) { batch ->
                            MoneyTaskCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = batch.source,
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                        Text(
                                            text = "${batch.recordCount} records · ${formatTimestamp(batch.importedAtMillis)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    StatusBadge(
                                        label = batch.importStatus.name,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }

                BackupSectionTab.BACKUP -> {
                    item {
                        EncryptedBackupSection(
                            state = state,
                            passphrase = backupPassphrase,
                            confirmPassphrase = backupConfirmPassphrase,
                            showPassphrase = showBackupPassphrase,
                            onPassphraseChange = { backupPassphrase = it },
                            onConfirmPassphraseChange = { backupConfirmPassphrase = it },
                            onToggleShowPassphrase = { showBackupPassphrase = !showBackupPassphrase },
                            onCreateBackup = {
                                val chars = backupPassphrase.toCharArray()
                                val confirmChars = backupConfirmPassphrase.toCharArray()
                                val error = BackupCrypto.validateCreationPassphrase(chars, confirmChars)
                                chars.fill('\u0000')
                                confirmChars.fill('\u0000')
                                if (error != null) {
                                    onCreateEncryptedBackup(
                                        backupPassphrase,
                                        backupConfirmPassphrase,
                                        java.io.ByteArrayOutputStream(),
                                    ) {}
                                } else if (onCustomPickBackupCreate != null) {
                                    onCustomPickBackupCreate { out ->
                                        onCreateEncryptedBackup(backupPassphrase, backupConfirmPassphrase, out) {
                                            backupPassphrase = ""
                                            backupConfirmPassphrase = ""
                                        }
                                    }
                                } else {
                                    backupCreateLauncher.launch(suggestedBackupFileName())
                                }
                            },
                        )
                    }
                }

                BackupSectionTab.RESTORE -> {
                    item {
                        EncryptedRestoreSection(
                            state = state,
                            passphrase = restorePassphrase,
                            showPassphrase = showRestorePassphrase,
                            onPassphraseChange = { restorePassphrase = it },
                            onToggleShowPassphrase = { showRestorePassphrase = !showRestorePassphrase },
                            onSelectBackupFile = {
                                restorePassphrase = ""
                                if (onCustomPickBackupOpen != null) {
                                    onCustomPickBackupOpen(onLoadEncryptedBackup)
                                } else {
                                    backupOpenLauncher.launch(arrayOf("*/*"))
                                }
                            },
                            onDecryptAndInspect = {
                                onDecryptAndValidateRestore(restorePassphrase) {
                                    restorePassphrase = ""
                                }
                            },
                            onRequestApplyRestore = { showRestoreConfirmDialog = true },
                            onCancelPending = {
                                restorePassphrase = ""
                                onCancelPendingRestore()
                            },
                        )
                    }
                }
            }
        }
    }

    if (showRestoreConfirmDialog && state.restorePreview != null) {
        val snap = state.restorePreview.snapshot
        AlertDialog(
            onDismissRequest = { showRestoreConfirmDialog = false },
            title = { Text("Replace all current data?") },
            text = {
                Text(
                    "Restoring ${state.restorePreview.sourceName} will replace your current accounts, transactions, tasks, budgets, goals, and reminder settings with ${snap.transactionCount} transactions across ${snap.accountCount} accounts (Net worth ${InrFormatter.format(snap.netWorthPaise)}). An automatic internal recovery safeguard rolls back cleanly if any error occurs.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestoreConfirmDialog = false
                        onConfirmAndApplyRestore()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Confirm & Replace")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun StatusMessageBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isError) Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(modifier = Modifier.width(spacing.sm))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.semantics { contentDescription = "Dismiss status message" },
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = null,
                    tint = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun CsvExportSection(
    state: BackupAndRestoreUiState,
    onStartExport: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        MoneyTaskCard {
            StatusBadge(
                label = CsvFormatSpec.CSV_FORMAT_VERSION,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            Text(
                text = "Export transactions to CSV",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = "Streams all ${state.transactionCount} Room ledger records (income, expenses, transfers, opening entries, and voided audit history) in UTF-8 RFC 4180 format with exact INR paise decimals.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(spacing.md))
            Button(
                onClick = onStartExport,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Export transactions to CSV file" },
            ) {
                Icon(imageVector = Icons.Outlined.Download, contentDescription = null)
                Spacer(modifier = Modifier.width(spacing.xs))
                Text("Choose Destination & Export CSV")
            }
        }

        state.lastCsvExportResult?.let { result ->
            MoneyTaskCard {
                Text("Last export completed", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(spacing.xs))
                Text(
                    text = "${result.exportedCount} total rows (${result.voidedCount} voided records preserved) · ${result.formatVersion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CsvImportControlCard(
    state: BackupAndRestoreUiState,
    onChooseCsv: () -> Unit,
    onUpdateCsvFieldMapping: (CsvTargetField, Int?) -> Unit,
    onUpdateAmountConvention: (CsvAmountConvention) -> Unit,
    onUpdateDefaultImportAccount: (String?) -> Unit,
    onUpdateDefaultExpenseCategory: (String?) -> Unit,
    onUpdateDefaultIncomeCategory: (String?) -> Unit,
    onPreviewCsvImport: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        MoneyTaskCard {
            Text("Import bank or ledger CSV", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = "Supports MoneyTask exports and Indian bank statements with configurable column mapping, duplicate detection, and atomic transactional import.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(spacing.md))
            Button(
                onClick = onChooseCsv,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Select CSV file to import" },
            ) {
                Icon(imageVector = Icons.Outlined.UploadFile, contentDescription = null)
                Spacer(modifier = Modifier.width(spacing.xs))
                Text(if (state.parsedCsvDocument == null) "Select CSV File" else "Choose Different CSV")
            }
        }

        state.parsedCsvDocument?.let { doc ->
            MoneyTaskCard {
                StatusBadge(
                    label = doc.formatPresetLabel,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.height(spacing.sm))
                Text(
                    text = "${doc.sourceName} · ${doc.rawRows.size} data rows · ${doc.headers.size} columns",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.height(spacing.md))

                Text("Amount column format", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(spacing.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    CsvAmountConvention.entries.forEach { conv ->
                        FilterChip(
                            selected = state.csvMapping.amountConvention == conv,
                            onClick = { onUpdateAmountConvention(conv) },
                            label = { Text(conv.label) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(spacing.md))
                Text("Column mapping", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(spacing.xs))

                val relevantFields = buildList {
                    add(CsvTargetField.DATE)
                    when (state.csvMapping.amountConvention) {
                        CsvAmountConvention.TYPE_COLUMN -> {
                            add(CsvTargetField.TRANSACTION_TYPE)
                            add(CsvTargetField.AMOUNT)
                        }
                        CsvAmountConvention.DEBIT_CREDIT_COLUMNS -> {
                            add(CsvTargetField.DEBIT_AMOUNT)
                            add(CsvTargetField.CREDIT_AMOUNT)
                        }
                        CsvAmountConvention.SIGNED_AMOUNT -> {
                            add(CsvTargetField.AMOUNT)
                        }
                    }
                    add(CsvTargetField.ACCOUNT)
                    add(CsvTargetField.FROM_ACCOUNT)
                    add(CsvTargetField.TO_ACCOUNT)
                    add(CsvTargetField.CATEGORY)
                    add(CsvTargetField.DESCRIPTION)
                    add(CsvTargetField.UPI_REFERENCE)
                    add(CsvTargetField.PAYMENT_METHOD)
                    add(CsvTargetField.TRANSACTION_ID)
                }

                Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    relevantFields.forEach { field ->
                        val selectedIdx = state.csvMapping.fieldToColumnIndex[field]
                        ColumnSelectorRow(
                            label = field.label + if (field.required) " *" else "",
                            selectedLabel = selectedIdx?.let { idx -> doc.headers.getOrNull(idx) ?: "Column ${idx + 1}" }
                                ?: "Not mapped",
                            options = listOf(null to "Not mapped") + doc.headers.mapIndexed { idx, h -> idx to h },
                            onSelect = { colIdx -> onUpdateCsvFieldMapping(field, colIdx) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(spacing.md))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(spacing.md))
                Text("Fallback defaults (when CSV omits columns)", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(spacing.xs))

                val activeAccounts = state.accounts.filter { !it.isArchived }
                ColumnSelectorRow(
                    label = "Default account",
                    selectedLabel = activeAccounts.firstOrNull { it.id == state.csvMapping.defaultAccountId }?.name ?: "None",
                    options = listOf(null to "None") + activeAccounts.map { it.id to it.name },
                    onSelect = onUpdateDefaultImportAccount,
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                ColumnSelectorRow(
                    label = "Fallback expense category",
                    selectedLabel = state.expenseCategories.firstOrNull { it.id == state.csvMapping.defaultExpenseCategoryId }?.name ?: "None",
                    options = listOf(null to "None") + state.expenseCategories.map { it.id to it.name },
                    onSelect = onUpdateDefaultExpenseCategory,
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                ColumnSelectorRow(
                    label = "Fallback income category",
                    selectedLabel = state.incomeCategories.firstOrNull { it.id == state.csvMapping.defaultIncomeCategoryId }?.name ?: "None",
                    options = listOf(null to "None") + state.incomeCategories.map { it.id to it.name },
                    onSelect = onUpdateDefaultIncomeCategory,
                )

                Spacer(modifier = Modifier.height(spacing.md))
                Button(
                    onClick = onPreviewCsvImport,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Validate and preview CSV rows" },
                ) {
                    Text("Validate & Preview Rows")
                }
            }
        }
    }
}

@Composable
private fun CsvPreviewSummaryCard(
    preview: com.moneytask.app.domain.model.CsvImportPreview,
    importableCount: Int,
    isBusy: Boolean,
    onSkipAllDuplicates: () -> Unit,
    onImportAllDuplicates: () -> Unit,
    onConfirmImport: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    MoneyTaskCard {
        Text("Validation & Duplicate Preview", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(spacing.xs))
        Text(
            text = "Valid: ${preview.validCount} · Potential duplicates: ${preview.potentialDuplicateCount} · Exact ID duplicates (skipped): ${preview.exactDuplicateCount} · Invalid: ${preview.invalidCount}",
            style = MaterialTheme.typography.bodySmall,
        )
        if (preview.potentialDuplicateCount > 0) {
            Spacer(modifier = Modifier.height(spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                OutlinedButton(onClick = onSkipAllDuplicates) {
                    Text("Skip All Duplicates")
                }
                OutlinedButton(onClick = onImportAllDuplicates) {
                    Text("Import All Duplicates")
                }
            }
        }
        Spacer(modifier = Modifier.height(spacing.md))
        Button(
            onClick = onConfirmImport,
            enabled = !isBusy && importableCount > 0,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Confirm CSV import" },
        ) {
            Text("Confirm & Import $importableCount Row(s)")
        }
    }
}

@Composable
private fun CsvPreviewRowCard(
    row: com.moneytask.app.domain.model.CsvParsedRowPreview,
    duplicateResolution: CsvDuplicateResolution,
    onSetDuplicateResolution: (CsvDuplicateResolution) -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val (badgeLabel, badgeContainer, badgeContent) = when (row.status) {
        CsvRowStatus.VALID -> Triple("VALID", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        CsvRowStatus.INVALID -> Triple("INVALID", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
        CsvRowStatus.EXACT_ID_DUPLICATE -> Triple("EXACT DUPLICATE", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        CsvRowStatus.POTENTIAL_DUPLICATE -> Triple("DUPLICATE?", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
    }

    MoneyTaskCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Row #${row.rowNumber}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            StatusBadge(label = badgeLabel, containerColor = badgeContainer, contentColor = badgeContent)
        }
        Spacer(modifier = Modifier.height(spacing.xs))
        Text(text = row.rawSummary, style = MaterialTheme.typography.bodyMedium)
        row.resolvedAccountLabel?.let { acc ->
            Text(
                text = "$acc${row.resolvedCategoryLabel?.let { " · $it" }.orEmpty()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        row.errorReason?.let { err ->
            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        row.duplicateDetail?.let { detail ->
            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (row.status == CsvRowStatus.POTENTIAL_DUPLICATE) {
            Spacer(modifier = Modifier.height(spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                CsvDuplicateResolution.entries.forEach { res ->
                    FilterChip(
                        selected = duplicateResolution == res,
                        onClick = { onSetDuplicateResolution(res) },
                        label = { Text(res.label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun EncryptedBackupSection(
    state: BackupAndRestoreUiState,
    passphrase: String,
    confirmPassphrase: String,
    showPassphrase: Boolean,
    onPassphraseChange: (String) -> Unit,
    onConfirmPassphraseChange: (String) -> Unit,
    onToggleShowPassphrase: () -> Unit,
    onCreateBackup: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        MoneyTaskCard {
            StatusBadge(
                label = "AES-256-GCM · PBKDF2-SHA256",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            Text("Create encrypted .mtbackup archive", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = "Includes all ${state.accounts.size} accounts, categories, ${state.transactionCount} transactions (including voided audit history), tasks, payments, recurring rules, budgets, savings goals, allocations, import history, and reminder privacy settings.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = "Your recovery passphrase encrypts the archive directly so it restores on another Android device. MoneyTask never stores or recovers forgotten passphrases.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(spacing.md))

            OutlinedTextField(
                value = passphrase,
                onValueChange = onPassphraseChange,
                label = { Text("Recovery passphrase (min ${BackupCrypto.MIN_PASSPHRASE_LENGTH} chars)") },
                singleLine = true,
                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                trailingIcon = {
                    IconButton(
                        onClick = onToggleShowPassphrase,
                        modifier = Modifier.semantics { contentDescription = "Toggle backup passphrase visibility" },
                    ) {
                        Icon(
                            imageVector = if (showPassphrase) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = null,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            OutlinedTextField(
                value = confirmPassphrase,
                onValueChange = onConfirmPassphraseChange,
                label = { Text("Confirm recovery passphrase") },
                singleLine = true,
                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(spacing.md))
            Button(
                onClick = onCreateBackup,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Create encrypted backup archive" },
            ) {
                Icon(imageVector = Icons.Outlined.EnhancedEncryption, contentDescription = null)
                Spacer(modifier = Modifier.width(spacing.xs))
                Text("Create Encrypted Backup")
            }
        }

        state.lastBackupCreateResult?.let { created ->
            MoneyTaskCard {
                Text("Verified backup created", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(spacing.xs))
                Text(
                    text = "Container v${created.header.formatVersion} · Schema v${created.header.schemaVersion} · ${created.snapshot.transactionCount} transactions · ${created.containerByteSize} bytes · Round-trip verified: ${created.verifiedRoundTrip}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EncryptedRestoreSection(
    state: BackupAndRestoreUiState,
    passphrase: String,
    showPassphrase: Boolean,
    onPassphraseChange: (String) -> Unit,
    onToggleShowPassphrase: () -> Unit,
    onSelectBackupFile: () -> Unit,
    onDecryptAndInspect: () -> Unit,
    onRequestApplyRestore: () -> Unit,
    onCancelPending: () -> Unit,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
        MoneyTaskCard {
            Text("Restore encrypted .mtbackup archive", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(spacing.xs))
            Text(
                text = "Every archive is verified inside an isolated staging database before touching your active ledger. Failed decryption or corruption never modifies existing records.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(spacing.md))
            Button(
                onClick = onSelectBackupFile,
                enabled = !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = "Select .mtbackup file to restore" },
            ) {
                Icon(imageVector = Icons.Outlined.Restore, contentDescription = null)
                Spacer(modifier = Modifier.width(spacing.xs))
                Text(if (state.selectedRestoreFileName == null) "Select .mtbackup File" else "Choose Another .mtbackup")
            }
        }

        state.inspectedRestoreHeader?.let { header ->
            MoneyTaskCard {
                Text(
                    text = state.selectedRestoreFileName ?: "Selected backup",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.height(spacing.xs))
                Text(
                    text = "Container v${header.formatVersion} · DB Schema v${header.schemaVersion} · ${header.cipherAlgorithm} · ${header.kdfIterations} iterations",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (header.createdAtEpochMillis > 0L) {
                    Text(
                        text = "Created: ${formatTimestamp(header.createdAtEpochMillis)} · App v${header.appVersionName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(spacing.md))
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = onPassphraseChange,
                    label = { Text("Enter recovery passphrase") },
                    singleLine = true,
                    visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                    trailingIcon = {
                        IconButton(
                            onClick = onToggleShowPassphrase,
                            modifier = Modifier.semantics { contentDescription = "Toggle restore passphrase visibility" },
                        ) {
                            Icon(
                                imageVector = if (showPassphrase) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = null,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(spacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    OutlinedButton(onClick = onCancelPending, enabled = !state.isBusy) {
                        Text("Clear")
                    }
                    Button(
                        onClick = onDecryptAndInspect,
                        enabled = !state.isBusy && passphrase.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = "Decrypt and validate backup archive" },
                    ) {
                        Text("Decrypt & Inspect")
                    }
                }
            }
        }

        state.restorePreview?.let { preview ->
            val snap = preview.snapshot
            MoneyTaskCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.width(spacing.xs))
                    Text("Verified archive ready to restore", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(spacing.sm))
                Text(
                    text = "Accounts: ${snap.accountCount} · Categories: ${snap.categoryCount} · Transactions: ${snap.transactionCount}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Tasks: ${snap.taskCount} · Payments: ${snap.taskPaymentCount} · Budgets: ${snap.budgetCount} · Goals: ${snap.goalCount}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Restored Net Worth: ${InrFormatter.format(snap.netWorthPaise)}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.height(spacing.md))
                Button(
                    onClick = onRequestApplyRestore,
                    enabled = !state.isBusy && state.hasPendingDecryptedArchive,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = "Replace current database with restored backup" },
                ) {
                    Text("Replace Current Data & Restore")
                }
            }
        }

        state.lastRestoreResult?.let { restored ->
            MoneyTaskCard {
                Text("Restore completed safely", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(spacing.xs))
                Text(
                    text = "Restored ${restored.restoredSnapshot.transactionCount} transactions across ${restored.restoredSnapshot.accountCount} accounts (Net worth ${InrFormatter.format(restored.restoredSnapshot.netWorthPaise)}). Reminder schedule reconciled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun <T> ColumnSelectorRow(
    label: String,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
        )
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text(selectedLabel, maxLines = 1)
                Icon(imageVector = Icons.Outlined.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(
                        text = { Text(text) },
                        onClick = {
                            expanded = false
                            onSelect(value)
                        },
                    )
                }
            }
        }
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    return cursor.getString(idx)
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "selected_file"
}

private fun formatTimestamp(epochMillis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd MMM uuuu, HH:mm")
    return Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDateTime()
        .format(formatter)
}
