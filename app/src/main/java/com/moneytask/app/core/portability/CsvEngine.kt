package com.moneytask.app.core.portability

import com.moneytask.app.core.formatting.PaiseParser
import com.moneytask.app.data.local.entity.AccountEntity
import com.moneytask.app.data.local.entity.CategoryEntity
import com.moneytask.app.data.local.entity.TransactionEntity
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.CsvAmountConvention
import com.moneytask.app.domain.model.CsvColumnMapping
import com.moneytask.app.domain.model.CsvDuplicateMatchType
import com.moneytask.app.domain.model.CsvFormatSpec
import com.moneytask.app.domain.model.CsvImportCandidate
import com.moneytask.app.domain.model.CsvImportPreview
import com.moneytask.app.domain.model.CsvParsedDocument
import com.moneytask.app.domain.model.CsvParsedRowPreview
import com.moneytask.app.domain.model.CsvRowStatus
import com.moneytask.app.domain.model.CsvTargetField
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.TransactionType
import net.codinux.csv.reader.CsvReader
import net.codinux.csv.reader.MalformedCsvException
import net.codinux.csv.reader.read
import net.codinux.csv.writer.CsvWriter
import net.codinux.csv.writer.LineDelimiter
import net.codinux.csv.writer.writer
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Pure RFC 4180 CSV parser, exporter, column-mapping detector, strict paise converter,
 * and composite duplicate detector powered by MIT-licensed kCSV 2.2.0.
 * Never uses Float or Double arithmetic.
 */
object CsvEngine {

    private const val MAX_CSV_ROWS = 50_000
    private val STRICT_DECIMAL_PATTERN = Regex("^[+-]?(?:\\d+(?:\\.\\d+)?|\\.\\d+)$")

    private val SUPPORTED_DATE_FORMATTERS: List<DateTimeFormatter> = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        strictFormatter("dd/MM/uuuu"),
        strictFormatter("dd-MM-uuuu"),
        strictFormatter("uuuu/MM/dd"),
        strictFormatter("d/M/uuuu"),
        strictFormatter("d-M-uuuu"),
        caseInsensitiveStrictFormatter("dd-MMM-uuuu"),
        caseInsensitiveStrictFormatter("dd MMM uuuu"),
        caseInsensitiveStrictFormatter("d-MMM-uuuu"),
        caseInsensitiveStrictFormatter("d MMM uuuu"),
    )

    private fun strictFormatter(pattern: String): DateTimeFormatter =
        DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT)

    private fun caseInsensitiveStrictFormatter(pattern: String): DateTimeFormatter =
        DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern(pattern)
            .toFormatter(Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.STRICT)

    fun formatExportDecimalInr(amountPaise: Long): String {
        val sign = if (amountPaise < 0L) "-" else ""
        val absPaise = if (amountPaise == Long.MIN_VALUE) {
            throw IllegalArgumentException("Long.MIN_VALUE paise cannot be exported safely")
        } else {
            abs(amountPaise)
        }
        val rupees = absPaise / 100L
        val paise = absPaise % 100L
        return "$sign$rupees.${paise.toString().padStart(2, '0')}"
    }

    fun formatTransactionExportRow(
        tx: TransactionEntity,
        accountsById: Map<String, AccountEntity>,
        categoriesById: Map<String, CategoryEntity>,
    ): List<String> = listOf(
        tx.id,
        tx.transactionType.name,
        formatExportDecimalInr(tx.amountPaise),
        tx.currencyCode,
        tx.accountId?.let { accountsById[it]?.name.orEmpty() }.orEmpty(),
        tx.fromAccountId?.let { accountsById[it]?.name.orEmpty() }.orEmpty(),
        tx.toAccountId?.let { accountsById[it]?.name.orEmpty() }.orEmpty(),
        tx.categoryId?.let { categoriesById[it]?.name.orEmpty() }.orEmpty(),
        tx.paymentMethod.name,
        tx.upiReference.orEmpty(),
        tx.description,
        tx.transactionDate.toString(),
        Instant.ofEpochMilli(tx.createdAt).toString(),
        Instant.ofEpochMilli(tx.updatedAt).toString(),
        tx.transferGroupId.orEmpty(),
        if (tx.voidedAt != null) "true" else "false",
        tx.voidedAt?.let { Instant.ofEpochMilli(it).toString() }.orEmpty(),
        tx.voidReason.orEmpty(),
        tx.replacedByTransactionId.orEmpty(),
        tx.importBatchId.orEmpty(),
    )

    fun writeExportHeader(outputStream: OutputStream): Pair<BufferedWriter, CsvWriter> {
        val bufferedWriter = BufferedWriter(OutputStreamWriter(outputStream, Charsets.UTF_8))
        val csvWriter = CsvWriter.builder()
            .lineDelimiter(LineDelimiter.LF)
            .writer(bufferedWriter)
        csvWriter.writeRow(CsvFormatSpec.EXPORT_HEADERS)
        return bufferedWriter to csvWriter
    }

    fun parseCsvStream(
        sourceName: String,
        inputStream: InputStream,
    ): Result<CsvParsedDocument> {
        return try {
            val reader = CsvReader.builder()
                .hasHeaderRow(false)
                .skipEmptyRows(true)
                .errorOnDifferentFieldCount(false)
                .ignoreInvalidQuoteChars(false)
                .build()

            val buffered = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8))
            var quoteCount = 0L
            var hasBinaryNull = false
            val countingReader = object : java.io.FilterReader(buffered) {
                override fun read(): Int {
                    val ch = super.read()
                    if (ch == 0) hasBinaryNull = true
                    if (ch == '"'.code) quoteCount++
                    return ch
                }

                override fun read(cbuf: CharArray, off: Int, len: Int): Int {
                    val n = super.read(cbuf, off, len)
                    if (n > 0) {
                        for (i in off until off + n) {
                            if (cbuf[i] == '\u0000') hasBinaryNull = true
                            if (cbuf[i] == '"') quoteCount++
                        }
                    }
                    return n
                }
            }
            val rawAllRows = mutableListOf<List<String>>()
            val iterator = reader.read(countingReader)
            try {
                while (iterator.hasNext()) {
                    val row = iterator.next()
                    if (hasBinaryNull) {
                        return Result.failure(IllegalArgumentException("Selected file appears to be binary rather than UTF-8 CSV"))
                    }
                    if (rawAllRows.size >= MAX_CSV_ROWS) {
                        return Result.failure(IllegalArgumentException("CSV exceeds maximum supported limit of $MAX_CSV_ROWS rows"))
                    }
                    val fields = row.fields.mapIndexed { idx, value ->
                        if (rawAllRows.isEmpty() && idx == 0) {
                            value.removePrefix("\uFEFF").trim()
                        } else {
                            value
                        }
                    }
                    if (fields.any { it.isNotBlank() }) {
                        rawAllRows += fields
                    }
                }
            } finally {
                runCatching { iterator.close() }
                runCatching { countingReader.close() }
            }

            if (hasBinaryNull) {
                return Result.failure(IllegalArgumentException("Selected file appears to be binary rather than UTF-8 CSV"))
            }
            if (quoteCount % 2L != 0L) {
                return Result.failure(IllegalArgumentException("Malformed CSV: unclosed quote before end of file"))
            }

            if (rawAllRows.isEmpty()) {
                return Result.failure(IllegalArgumentException("CSV file is empty"))
            }

            val headers = rawAllRows.first().mapIndexed { index, name ->
                name.trim().ifEmpty { "Column ${index + 1}" }
            }
            val dataRows = rawAllRows.drop(1)
            if (dataRows.isEmpty()) {
                return Result.failure(IllegalArgumentException("CSV contains headers only and no transaction rows"))
            }

            val (detectedMapping, presetLabel) = detectDefaultMapping(headers)
            Result.success(
                CsvParsedDocument(
                    sourceName = sourceName,
                    headers = headers,
                    rawRows = dataRows,
                    detectedMapping = detectedMapping,
                    formatPresetLabel = presetLabel,
                ),
            )
        } catch (e: MalformedCsvException) {
            Result.failure(IllegalArgumentException("Malformed CSV quoting or syntax: ${e.message ?: "invalid format"}", e))
        } catch (t: Throwable) {
            Result.failure(IllegalArgumentException(t.message ?: "Unable to read CSV file", t))
        }
    }

    fun detectDefaultMapping(headers: List<String>): Pair<CsvColumnMapping, String> {
        val normalized = headers.map { normalizeHeader(it) }
        val exactMoneyTask = headers.size >= 16 &&
            normalized.contains("transaction_id") &&
            normalized.contains("transaction_type") &&
            normalized.contains("amount_inr")

        val map = mutableMapOf<CsvTargetField, Int>()
        fun findCol(vararg candidates: String): Int? =
            normalized.indexOfFirst { col -> candidates.any { it == col } }.takeIf { it >= 0 }

        fun findContains(vararg tokens: String): Int? =
            normalized.indexOfFirst { col -> tokens.any { token -> col.contains(token) } }.takeIf { it >= 0 }

        (findCol("transaction_date", "txn_date", "txndate", "date", "value_date", "posting_date")
            ?: findContains("date"))?.let { map[CsvTargetField.DATE] = it }

        (findCol("transaction_type", "type", "txn_type", "dr_cr", "drcr", "cr_dr")
            ?: findContains("txntype"))?.let { map[CsvTargetField.TRANSACTION_TYPE] = it }

        (findCol("debit_amount", "withdrawal_amt", "withdrawal_amount", "debit", "withdrawal", "dr", "dr_amt", "paid_out")
            ?: findContains("withdrawal", "debit"))?.let { map[CsvTargetField.DEBIT_AMOUNT] = it }

        (findCol("credit_amount", "deposit_amt", "deposit_amount", "credit", "deposit", "cr", "cr_amt", "paid_in")
            ?: findContains("deposit", "credit"))?.let { map[CsvTargetField.CREDIT_AMOUNT] = it }

        (findCol("amount_inr", "amount", "txn_amount", "transaction_amount", "amt")
            ?: findContains("amount"))?.let { map[CsvTargetField.AMOUNT] = it }

        findCol("currency_code", "currency", "ccy")?.let { map[CsvTargetField.CURRENCY] = it }
        (findCol("account_name", "account", "account_id") ?: findContains("account"))?.let {
            map[CsvTargetField.ACCOUNT] = it
        }
        findCol("from_account_name", "from_account", "source_account")?.let { map[CsvTargetField.FROM_ACCOUNT] = it }
        findCol("to_account_name", "to_account", "destination_account")?.let { map[CsvTargetField.TO_ACCOUNT] = it }
        (findCol("category_name", "category") ?: findContains("category"))?.let { map[CsvTargetField.CATEGORY] = it }
        (findCol("payment_method", "method", "mode", "channel"))?.let { map[CsvTargetField.PAYMENT_METHOD] = it }
        (findCol("upi_reference", "reference", "ref_no", "chq_ref_no", "utr", "utr_no", "reference_no")
            ?: findContains("utr", "ref"))?.let { map[CsvTargetField.UPI_REFERENCE] = it }
        (findCol("description", "narration", "particulars", "remarks", "details", "memo")
            ?: findContains("narrat", "particular", "remark", "descript"))?.let {
            map[CsvTargetField.DESCRIPTION] = it
        }
        findCol("transaction_id", "txn_id", "id")?.let { map[CsvTargetField.TRANSACTION_ID] = it }
        findCol("transfer_group_id")?.let { map[CsvTargetField.TRANSFER_GROUP_ID] = it }
        findCol("is_voided", "voided")?.let { map[CsvTargetField.IS_VOIDED] = it }
        findCol("voided_at")?.let { map[CsvTargetField.VOIDED_AT] = it }
        findCol("void_reason")?.let { map[CsvTargetField.VOID_REASON] = it }
        findCol("created_at")?.let { map[CsvTargetField.CREATED_AT] = it }
        findCol("updated_at")?.let { map[CsvTargetField.UPDATED_AT] = it }

        val convention = when {
            map.containsKey(CsvTargetField.DEBIT_AMOUNT) || map.containsKey(CsvTargetField.CREDIT_AMOUNT) ->
                CsvAmountConvention.DEBIT_CREDIT_COLUMNS
            map.containsKey(CsvTargetField.TRANSACTION_TYPE) ->
                CsvAmountConvention.TYPE_COLUMN
            else ->
                CsvAmountConvention.SIGNED_AMOUNT
        }

        val presetLabel = when {
            exactMoneyTask -> "MoneyTask Export v1 (${CsvFormatSpec.CSV_FORMAT_VERSION})"
            convention == CsvAmountConvention.DEBIT_CREDIT_COLUMNS -> "Indian Bank Statement (Debit / Credit columns)"
            map.containsKey(CsvTargetField.TRANSACTION_TYPE) -> "Typed Ledger CSV"
            else -> "Generic Signed-Amount CSV"
        }

        return CsvColumnMapping(
            fieldToColumnIndex = map,
            amountConvention = convention,
        ) to presetLabel
    }

    fun evaluatePreview(
        document: CsvParsedDocument,
        mapping: CsvColumnMapping,
        accounts: List<AccountEntity>,
        categories: List<CategoryEntity>,
        existingTransactions: List<TransactionEntity>,
    ): CsvImportPreview {
        val accountsById = accounts.associateBy { it.id }
        val accountsByNormalizedName = accounts.groupBy { it.name.trim().lowercase(Locale.ENGLISH) }
        val categoriesById = categories.associateBy { it.id }
        val categoriesByTypeAndName = categories.groupBy {
            it.categoryType to it.name.trim().lowercase(Locale.ENGLISH)
        }

        val existingIds = existingTransactions.mapTo(HashSet()) { it.id }
        val existingFingerprints = existingTransactions
            .filter { it.voidedAt == null }
            .associateBy { buildCompositeFingerprint(it) }

        val seenIntraFileIds = HashMap<String, Int>()
        val seenIntraFileFingerprints = HashMap<String, Int>()

        val previews = document.rawRows.mapIndexed { idx, row ->
            val rowNum = idx + 2 // 1-based accounting for header on row 1
            val previewRow = evaluateSingleRow(
                rowNumber = rowNum,
                row = row,
                mapping = mapping,
                accountsById = accountsById,
                accountsByNormalizedName = accountsByNormalizedName,
                categoriesById = categoriesById,
                categoriesByTypeAndName = categoriesByTypeAndName,
                existingIds = existingIds,
                existingFingerprints = existingFingerprints,
                seenIntraFileIds = seenIntraFileIds,
                seenIntraFileFingerprints = seenIntraFileFingerprints,
            )
            val cand = previewRow.candidate
            if (cand != null && previewRow.status != CsvRowStatus.INVALID) {
                cand.originalTransactionId?.let { seenIntraFileIds.putIfAbsent(it, rowNum) }
                if (cand.voidedAtMillis == null) {
                    seenIntraFileFingerprints.putIfAbsent(buildCandidateFingerprint(cand), rowNum)
                }
            }
            previewRow
        }

        return CsvImportPreview(
            sourceName = document.sourceName,
            totalDataRows = previews.size,
            validCount = previews.count { it.status == CsvRowStatus.VALID },
            invalidCount = previews.count { it.status == CsvRowStatus.INVALID },
            exactDuplicateCount = previews.count { it.status == CsvRowStatus.EXACT_ID_DUPLICATE },
            potentialDuplicateCount = previews.count { it.status == CsvRowStatus.POTENTIAL_DUPLICATE },
            rows = previews,
        )
    }

    private fun evaluateSingleRow(
        rowNumber: Int,
        row: List<String>,
        mapping: CsvColumnMapping,
        accountsById: Map<String, AccountEntity>,
        accountsByNormalizedName: Map<String, List<AccountEntity>>,
        categoriesById: Map<String, CategoryEntity>,
        categoriesByTypeAndName: Map<Pair<CategoryType, String>, List<CategoryEntity>>,
        existingIds: Set<String>,
        existingFingerprints: Map<String, TransactionEntity>,
        seenIntraFileIds: Map<String, Int>,
        seenIntraFileFingerprints: Map<String, Int>,
    ): CsvParsedRowPreview {
        fun cell(field: CsvTargetField): String? {
            val colIdx = mapping.fieldToColumnIndex[field] ?: return null
            return row.getOrNull(colIdx)?.trim()
        }

        val summary = row.filter { it.isNotBlank() }.take(4).joinToString(" · ").ifEmpty { "Empty row" }
        fun invalid(reason: String) = CsvParsedRowPreview(
            rowNumber = rowNumber,
            rawSummary = summary,
            status = CsvRowStatus.INVALID,
            duplicateMatchType = CsvDuplicateMatchType.NONE,
            errorReason = reason,
        )

        val dateRaw = cell(CsvTargetField.DATE)
        if (dateRaw.isNullOrBlank()) {
            return invalid("Date column is empty or unmapped")
        }
        val date = parseFlexibleDate(dateRaw)
            ?: return invalid("Unrecognized date \"$dateRaw\"")

        val currencyRaw = cell(CsvTargetField.CURRENCY)?.uppercase(Locale.ENGLISH)
        val currencyCode = currencyRaw?.takeIf { it.isNotBlank() } ?: "INR"
        if (currencyCode != "INR") {
            return invalid("Unsupported currency \"$currencyCode\" (only INR is supported)")
        }

        val (txType, amountPaise) = when (mapping.amountConvention) {
            CsvAmountConvention.TYPE_COLUMN -> {
                val typeRaw = cell(CsvTargetField.TRANSACTION_TYPE)
                    ?: return invalid("Transaction Type column is unmapped")
                val parsedType = parseTransactionType(typeRaw)
                    ?: return invalid("Unknown transaction type \"$typeRaw\"")
                val amtRaw = cell(CsvTargetField.AMOUNT)
                    ?: return invalid("Amount column is unmapped")
                val paise = parseStrictCsvPaise(amtRaw, allowNegative = false)
                    .getOrElse { return invalid(it.message ?: "Invalid amount \"$amtRaw\"") }
                parsedType to paise
            }

            CsvAmountConvention.DEBIT_CREDIT_COLUMNS -> {
                val debitRaw = cell(CsvTargetField.DEBIT_AMOUNT).orEmpty()
                val creditRaw = cell(CsvTargetField.CREDIT_AMOUNT).orEmpty()
                val hasDebit = debitRaw.isNotBlank() && !isZeroToken(debitRaw)
                val hasCredit = creditRaw.isNotBlank() && !isZeroToken(creditRaw)
                if (hasDebit && hasCredit) {
                    return invalid("Both Debit and Credit columns have non-zero values")
                }
                if (!hasDebit && !hasCredit) {
                    return invalid("Both Debit and Credit columns are empty or zero")
                }
                val explicitType = cell(CsvTargetField.TRANSACTION_TYPE)?.let(::parseTransactionType)
                if (hasDebit) {
                    val paise = parseStrictCsvPaise(debitRaw, allowNegative = false)
                        .getOrElse { return invalid(it.message ?: "Invalid debit amount") }
                    (explicitType ?: TransactionType.EXPENSE) to paise
                } else {
                    val paise = parseStrictCsvPaise(creditRaw, allowNegative = false)
                        .getOrElse { return invalid(it.message ?: "Invalid credit amount") }
                    (explicitType ?: TransactionType.INCOME) to paise
                }
            }

            CsvAmountConvention.SIGNED_AMOUNT -> {
                val amtRaw = cell(CsvTargetField.AMOUNT)
                    ?: return invalid("Amount column is unmapped")
                val signedPaise = parseStrictCsvPaise(amtRaw, allowNegative = true)
                    .getOrElse { return invalid(it.message ?: "Invalid signed amount \"$amtRaw\"") }
                val explicitType = cell(CsvTargetField.TRANSACTION_TYPE)?.let(::parseTransactionType)
                if (signedPaise < 0L) {
                    val absVal = if (signedPaise == Long.MIN_VALUE) {
                        return invalid("Amount exceeds supported range")
                    } else {
                        -signedPaise
                    }
                    (explicitType ?: TransactionType.EXPENSE) to absVal
                } else {
                    (explicitType ?: TransactionType.INCOME) to signedPaise
                }
            }
        }

        // Resolve accounts & category strictly per TransactionType
        var accountId: String? = null
        var fromAccountId: String? = null
        var toAccountId: String? = null
        var categoryId: String? = null
        var accountLabel: String? = null
        var categoryLabel: String? = null

        when (txType) {
            TransactionType.TRANSFER -> {
                val fromName = cell(CsvTargetField.FROM_ACCOUNT)
                val toName = cell(CsvTargetField.TO_ACCOUNT)
                if (fromName.isNullOrBlank() || toName.isNullOrBlank()) {
                    return invalid("Transfer requires non-empty From Account and To Account")
                }
                val fromAcc = resolveUniqueAccount(fromName, accountsByNormalizedName)
                    ?: return invalid("Source account \"$fromName\" not found or ambiguous")
                val toAcc = resolveUniqueAccount(toName, accountsByNormalizedName)
                    ?: return invalid("Destination account \"$toName\" not found or ambiguous")
                if (fromAcc.id == toAcc.id) {
                    return invalid("Transfer source and destination accounts must differ")
                }
                fromAccountId = fromAcc.id
                toAccountId = toAcc.id
                accountLabel = "${fromAcc.name} -> ${toAcc.name}"
                categoryLabel = "Transfer"
            }

            TransactionType.OPENING_BALANCE, TransactionType.OPENING_LIABILITY -> {
                val accName = cell(CsvTargetField.ACCOUNT)
                val resolvedAcc = if (!accName.isNullOrBlank()) {
                    resolveUniqueAccount(accName, accountsByNormalizedName)
                        ?: return invalid("Account \"$accName\" not found or ambiguous")
                } else {
                    mapping.defaultAccountId?.let { accountsById[it] }
                        ?: return invalid("Account is required and no default account is selected")
                }
                accountId = resolvedAcc.id
                accountLabel = resolvedAcc.name
                categoryLabel = if (txType == TransactionType.OPENING_BALANCE) "Opening balance" else "Opening liability"
            }

            TransactionType.INCOME, TransactionType.EXPENSE -> {
                val accName = cell(CsvTargetField.ACCOUNT)
                val resolvedAcc = if (!accName.isNullOrBlank()) {
                    resolveUniqueAccount(accName, accountsByNormalizedName)
                        ?: return invalid("Account \"$accName\" not found or ambiguous")
                } else {
                    mapping.defaultAccountId?.let { accountsById[it] }
                        ?: return invalid("Account is required and no default account is selected")
                }
                accountId = resolvedAcc.id
                accountLabel = resolvedAcc.name

                val expectedCatType = if (txType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
                val catName = cell(CsvTargetField.CATEGORY)
                val resolvedCat = if (!catName.isNullOrBlank()) {
                    resolveUniqueCategory(catName, expectedCatType, categoriesByTypeAndName)
                        ?: return invalid("${expectedCatType.name} category \"$catName\" not found")
                } else {
                    val fallbackId = if (expectedCatType == CategoryType.INCOME) {
                        mapping.defaultIncomeCategoryId
                    } else {
                        mapping.defaultExpenseCategoryId
                    }
                    fallbackId?.let { categoriesById[it] }?.takeIf { it.categoryType == expectedCatType }
                        ?: return invalid("Category is missing and no fallback ${expectedCatType.name.lowercase()} category is set")
                }
                categoryId = resolvedCat.id
                categoryLabel = resolvedCat.name
            }
        }

        val description = cell(CsvTargetField.DESCRIPTION).orEmpty()
        val upiRef = cell(CsvTargetField.UPI_REFERENCE)?.takeIf { it.isNotBlank() }
        val paymentMethod = cell(CsvTargetField.PAYMENT_METHOD)?.let(::parsePaymentMethod)
            ?: inferPaymentMethod(description, upiRef)
        val originalId = cell(CsvTargetField.TRANSACTION_ID)?.takeIf { it.isNotBlank() }
        val transferGroupId = cell(CsvTargetField.TRANSFER_GROUP_ID)?.takeIf { it.isNotBlank() }
            ?: if (txType == TransactionType.TRANSFER) UUID.randomUUID().toString() else null

        val isVoided = parseBooleanFlag(cell(CsvTargetField.IS_VOIDED))
        val parsedVoidedAt = cell(CsvTargetField.VOIDED_AT)?.takeIf { it.isNotBlank() }?.let(::parseInstantMillis)
        if (isVoided && cell(CsvTargetField.VOIDED_AT)?.isNotBlank() == true && parsedVoidedAt == null) {
            return invalid("Invalid voided_at timestamp")
        }
        val voidedAtMillis = when {
            parsedVoidedAt != null -> parsedVoidedAt
            isVoided -> 1L
            else -> null
        }
        val voidReason = cell(CsvTargetField.VOID_REASON)?.takeIf { it.isNotBlank() }
            ?: if (voidedAtMillis != null) "Imported as voided" else null
        val createdAtMillis = cell(CsvTargetField.CREATED_AT)?.takeIf { it.isNotBlank() }?.let(::parseInstantMillis)
        val updatedAtMillis = cell(CsvTargetField.UPDATED_AT)?.takeIf { it.isNotBlank() }?.let(::parseInstantMillis)

        val candidate = CsvImportCandidate(
            originalTransactionId = originalId,
            transactionType = txType,
            amountPaise = amountPaise,
            currencyCode = currencyCode,
            accountId = accountId,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            categoryId = categoryId,
            paymentMethod = paymentMethod,
            upiReference = upiRef,
            description = description,
            transactionDate = date,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
            voidedAtMillis = voidedAtMillis,
            voidReason = voidReason,
            transferGroupId = transferGroupId,
        )

        // Duplicate detection hierarchy: Exact ID (DB or intra-file) -> Composite DB -> Composite intra-file
        if (originalId != null && originalId in existingIds) {
            return CsvParsedRowPreview(
                rowNumber = rowNumber,
                rawSummary = "${date} · ${txType.name} · ${formatExportDecimalInr(amountPaise)}",
                status = CsvRowStatus.EXACT_ID_DUPLICATE,
                duplicateMatchType = CsvDuplicateMatchType.EXACT_ID_IN_DB,
                duplicateDetail = "Matches existing MoneyTask transaction ID",
                candidate = candidate,
                resolvedAccountLabel = accountLabel,
                resolvedCategoryLabel = categoryLabel,
            )
        }
        if (originalId != null && seenIntraFileIds.containsKey(originalId)) {
            return CsvParsedRowPreview(
                rowNumber = rowNumber,
                rawSummary = "${date} · ${txType.name} · ${formatExportDecimalInr(amountPaise)}",
                status = CsvRowStatus.EXACT_ID_DUPLICATE,
                duplicateMatchType = CsvDuplicateMatchType.INTRA_FILE,
                duplicateDetail = "Duplicate transaction_id with row #${seenIntraFileIds[originalId]} in file",
                candidate = candidate,
                resolvedAccountLabel = accountLabel,
                resolvedCategoryLabel = categoryLabel,
            )
        }

        if (candidate.voidedAtMillis == null) {
            val fp = buildCandidateFingerprint(candidate)
            val dbMatch = existingFingerprints[fp]
            if (dbMatch != null) {
                return CsvParsedRowPreview(
                    rowNumber = rowNumber,
                    rawSummary = "${date} · ${txType.name} · ${formatExportDecimalInr(amountPaise)}",
                    status = CsvRowStatus.POTENTIAL_DUPLICATE,
                    duplicateMatchType = CsvDuplicateMatchType.COMPOSITE_IN_DB,
                    duplicateDetail = "Same account, date, type, amount & reference/note on ${dbMatch.transactionDate}",
                    candidate = candidate,
                    resolvedAccountLabel = accountLabel,
                    resolvedCategoryLabel = categoryLabel,
                )
            }
            val fileMatchRow = seenIntraFileFingerprints[fp]
            if (fileMatchRow != null) {
                return CsvParsedRowPreview(
                    rowNumber = rowNumber,
                    rawSummary = "${date} · ${txType.name} · ${formatExportDecimalInr(amountPaise)}",
                    status = CsvRowStatus.POTENTIAL_DUPLICATE,
                    duplicateMatchType = CsvDuplicateMatchType.INTRA_FILE,
                    duplicateDetail = "Matches row #$fileMatchRow in this CSV file",
                    candidate = candidate,
                    resolvedAccountLabel = accountLabel,
                    resolvedCategoryLabel = categoryLabel,
                )
            }
        }

        return CsvParsedRowPreview(
            rowNumber = rowNumber,
            rawSummary = "${date} · ${txType.name} · ${formatExportDecimalInr(amountPaise)}",
            status = CsvRowStatus.VALID,
            duplicateMatchType = CsvDuplicateMatchType.NONE,
            candidate = candidate,
            resolvedAccountLabel = accountLabel,
            resolvedCategoryLabel = categoryLabel,
        )
    }

    fun parseStrictCsvPaise(rawInput: String, allowNegative: Boolean): Result<Long> {
        val cleaned = rawInput
            .trim()
            .replace("₹", "")
            .replace(",", "")
            .replace(Regex("^(?i)(?:INR|RS\\.?)\\s*"), "")
            .trim()
        if (!STRICT_DECIMAL_PATTERN.matches(cleaned)) {
            return Result.failure(IllegalArgumentException("Malformed monetary value \"$rawInput\""))
        }
        return when (val parsed = PaiseParser.parse(cleaned, allowNegative = allowNegative, allowZero = false)) {
            is PaiseParser.ParseResult.Valid -> Result.success(parsed.paise)
            is PaiseParser.ParseResult.Invalid -> Result.failure(IllegalArgumentException(parsed.reason))
        }
    }

    fun parseFlexibleDate(raw: String): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        for (formatter in SUPPORTED_DATE_FORMATTERS) {
            try {
                return LocalDate.parse(trimmed, formatter)
            } catch (_: Throwable) {
            }
        }
        return null
    }

    private fun buildCompositeFingerprint(tx: TransactionEntity): String {
        val accountKey = if (tx.transactionType == TransactionType.TRANSFER) {
            "${tx.fromAccountId.orEmpty()}->${tx.toAccountId.orEmpty()}"
        } else {
            tx.accountId.orEmpty()
        }
        val refOrDesc = (tx.upiReference?.takeIf { it.isNotBlank() } ?: tx.description)
            .trim()
            .lowercase(Locale.ENGLISH)
            .replace(Regex("\\s+"), " ")
        return "${tx.transactionType.name}|$accountKey|${tx.transactionDate}|${tx.amountPaise}|$refOrDesc"
    }

    private fun buildCandidateFingerprint(candidate: CsvImportCandidate): String {
        val accountKey = if (candidate.transactionType == TransactionType.TRANSFER) {
            "${candidate.fromAccountId.orEmpty()}->${candidate.toAccountId.orEmpty()}"
        } else {
            candidate.accountId.orEmpty()
        }
        val refOrDesc = (candidate.upiReference?.takeIf { it.isNotBlank() } ?: candidate.description)
            .trim()
            .lowercase(Locale.ENGLISH)
            .replace(Regex("\\s+"), " ")
        return "${candidate.transactionType.name}|$accountKey|${candidate.transactionDate}|${candidate.amountPaise}|$refOrDesc"
    }

    private fun resolveUniqueAccount(
        rawName: String,
        byNormalizedName: Map<String, List<AccountEntity>>,
    ): AccountEntity? {
        val key = rawName.trim().lowercase(Locale.ENGLISH)
        val matches = byNormalizedName[key].orEmpty()
        return if (matches.size == 1) matches.first() else matches.firstOrNull { it.archivedAt == null }
    }

    private fun resolveUniqueCategory(
        rawName: String,
        type: CategoryType,
        byTypeAndName: Map<Pair<CategoryType, String>, List<CategoryEntity>>,
    ): CategoryEntity? {
        val matches = byTypeAndName[type to rawName.trim().lowercase(Locale.ENGLISH)].orEmpty()
        return if (matches.size == 1) matches.first() else matches.firstOrNull { it.archivedAt == null }
    }

    private fun parseTransactionType(raw: String): TransactionType? = when (raw.trim().uppercase(Locale.ENGLISH)) {
        "INCOME", "CR", "CREDIT", "DEPOSIT" -> TransactionType.INCOME
        "EXPENSE", "DR", "DEBIT", "WITHDRAWAL", "SPEND" -> TransactionType.EXPENSE
        "TRANSFER", "XFER" -> TransactionType.TRANSFER
        "OPENING_BALANCE", "OPENING" -> TransactionType.OPENING_BALANCE
        "OPENING_LIABILITY" -> TransactionType.OPENING_LIABILITY
        else -> null
    }

    private fun parsePaymentMethod(raw: String): PaymentMethod? = when (raw.trim().uppercase(Locale.ENGLISH)) {
        "UPI" -> PaymentMethod.UPI
        "CASH" -> PaymentMethod.CASH
        "BANK_TRANSFER", "BANK", "NEFT", "IMPS", "RTGS", "TRANSFER" -> PaymentMethod.BANK_TRANSFER
        "CARD", "DEBIT_CARD", "CREDIT_CARD" -> PaymentMethod.CARD
        "OTHER" -> PaymentMethod.OTHER
        else -> null
    }

    private fun inferPaymentMethod(description: String, upiRef: String?): PaymentMethod {
        val upper = "${description.uppercase(Locale.ENGLISH)} ${upiRef.orEmpty().uppercase(Locale.ENGLISH)}"
        return when {
            upper.contains("UPI") -> PaymentMethod.UPI
            upper.contains("NEFT") || upper.contains("IMPS") || upper.contains("RTGS") -> PaymentMethod.BANK_TRANSFER
            upper.contains("CARD") || upper.contains("POS") -> PaymentMethod.CARD
            upper.contains("ATM") || upper.contains("CASH") -> PaymentMethod.CASH
            else -> PaymentMethod.OTHER
        }
    }

    private fun parseBooleanFlag(raw: String?): Boolean = when (raw?.trim()?.lowercase(Locale.ENGLISH)) {
        "true", "1", "yes", "void", "voided" -> true
        else -> false
    }

    private fun parseInstantMillis(raw: String): Long? = try {
        Instant.parse(raw.trim()).toEpochMilli()
    } catch (_: Throwable) {
        raw.trim().toLongOrNull()
    }

    private fun isZeroToken(raw: String): Boolean {
        val cleaned = raw.trim().replace("₹", "").replace(",", "").trim()
        return cleaned == "0" || cleaned == "0.0" || cleaned == "0.00" || cleaned == "-"
    }

    private fun normalizeHeader(header: String): String =
        header.trim()
            .lowercase(Locale.ENGLISH)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
}
