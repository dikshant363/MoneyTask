package com.moneytask.app.core.portability

import com.moneytask.app.data.local.entity.AccountEntity
import com.moneytask.app.data.local.entity.CategoryEntity
import com.moneytask.app.data.local.entity.TransactionEntity
import com.moneytask.app.domain.model.AccountType
import com.moneytask.app.domain.model.CategoryType
import com.moneytask.app.domain.model.CsvAmountConvention
import com.moneytask.app.domain.model.CsvColumnMapping
import com.moneytask.app.domain.model.CsvDuplicateMatchType
import com.moneytask.app.domain.model.CsvFormatSpec
import com.moneytask.app.domain.model.CsvParsedDocument
import com.moneytask.app.domain.model.CsvRowStatus
import com.moneytask.app.domain.model.CsvTargetField
import com.moneytask.app.domain.model.PaymentMethod
import com.moneytask.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate

class CsvEngineTest {

    private val bank = AccountEntity("acc_hdfc", "HDFC Bank", AccountType.BANK, "INR", 1L, 1L)
    private val cash = AccountEntity("acc_cash", "Cash Wallet", AccountType.CASH, "INR", 1L, 1L)
    private val food = CategoryEntity("cat_exp_food", "Food", CategoryType.EXPENSE, "restaurant", "amber", true)
    private val salary = CategoryEntity("cat_inc_salary", "Salary", CategoryType.INCOME, "payments", "emerald", true)

    @Test
    fun `paise formatting and strict conversion reject excess precision nan infinity and overflow`() {
        assertEquals("100.00", CsvEngine.formatExportDecimalInr(10_000L))
        assertEquals("125.50", CsvEngine.formatExportDecimalInr(12_550L))
        assertEquals("0.01", CsvEngine.formatExportDecimalInr(1L))

        assertEquals(10_000L, CsvEngine.parseStrictCsvPaise("100", allowNegative = false).getOrThrow())
        assertEquals(12_550L, CsvEngine.parseStrictCsvPaise("125.50", allowNegative = false).getOrThrow())
        assertEquals(1L, CsvEngine.parseStrictCsvPaise("0.01", allowNegative = false).getOrThrow())
        assertEquals(12_500_050L, CsvEngine.parseStrictCsvPaise("₹1,25,000.50", allowNegative = false).getOrThrow())
        assertEquals(50_000L, CsvEngine.parseStrictCsvPaise("Rs. 500", allowNegative = false).getOrThrow())

        assertTrue(CsvEngine.parseStrictCsvPaise("12.345", allowNegative = false).isFailure)
        assertTrue(CsvEngine.parseStrictCsvPaise("-10.00", allowNegative = false).isFailure)
        assertTrue(CsvEngine.parseStrictCsvPaise("0.00", allowNegative = false).isFailure)
        assertTrue(CsvEngine.parseStrictCsvPaise("NaN", allowNegative = false).isFailure)
        assertTrue(CsvEngine.parseStrictCsvPaise("Infinity", allowNegative = false).isFailure)
        assertTrue(CsvEngine.parseStrictCsvPaise("1e5", allowNegative = false).isFailure)
        assertTrue(CsvEngine.parseStrictCsvPaise("999999999999999999", allowNegative = false).isFailure)
        assertTrue(CsvEngine.parseStrictCsvPaise("", allowNegative = false).isFailure)
    }

    @Test
    fun `rfc4180 export and parse preserves commas quotes multiline utf8 and bom`() {
        val tx = TransactionEntity(
            id = "tx_utf8",
            transactionType = TransactionType.EXPENSE,
            amountPaise = 12_550L,
            currencyCode = "INR",
            accountId = bank.id,
            categoryId = food.id,
            paymentMethod = PaymentMethod.UPI,
            upiReference = "UTR/\"123\",456",
            description = "Dinner, \"Special\"\nLine 2 · चाट ₹",
            transactionDate = LocalDate.of(2026, 12, 16),
            createdAt = 1_765_880_000_000L,
            updatedAt = 1_765_880_000_000L,
        )

        val baos = ByteArrayOutputStream()
        val (_, writer) = CsvEngine.writeExportHeader(baos)
        try {
            writer.writeRow(
                CsvEngine.formatTransactionExportRow(
                    tx = tx,
                    accountsById = mapOf(bank.id to bank),
                    categoriesById = mapOf(food.id to food),
                ),
            )
        } finally {
            writer.close()
        }

        val csvBytes = baos.toByteArray()
        // Re-parse with UTF-8 BOM prepended
        val withBom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + csvBytes
        val parsed = CsvEngine.parseCsvStream("export.csv", ByteArrayInputStream(withBom)).getOrThrow()

        assertEquals(CsvFormatSpec.EXPORT_HEADERS, parsed.headers)
        assertEquals(1, parsed.rawRows.size)
        val preview = CsvEngine.evaluatePreview(
            document = parsed,
            mapping = parsed.detectedMapping,
            accounts = listOf(bank, cash),
            categories = listOf(food, salary),
            existingTransactions = emptyList(),
        )
        assertEquals(1, preview.validCount)
        val cand = preview.rows.single().candidate!!
        assertEquals(12_550L, cand.amountPaise)
        assertEquals("Dinner, \"Special\"\nLine 2 · चाट ₹", cand.description)
        assertEquals("UTR/\"123\",456", cand.upiReference)
        assertEquals("tx_utf8", cand.originalTransactionId)
    }

    @Test
    fun `empty header-only malformed syntax missing columns and large 5000 row csv behave safely`() {
        assertTrue(CsvEngine.parseCsvStream("empty.csv", ByteArrayInputStream(ByteArray(0))).isFailure)
        assertTrue(
            CsvEngine.parseCsvStream("hdr.csv", ByteArrayInputStream("Date,Amount\n".encodeToByteArray())).isFailure,
        )
        assertTrue(
            CsvEngine.parseCsvStream(
                "bad_quote.csv",
                ByteArrayInputStream("Date,Description,Amount\n2026-12-01,\"unclosed,100\n".encodeToByteArray()),
            ).isFailure,
        )
        assertTrue(
            CsvEngine.parseCsvStream(
                "binary.bin",
                ByteArrayInputStream(byteArrayOf(0x4D, 0x54, 0x42, 0x4B, 0x00, 0x02)),
            ).isFailure,
        )

        val largeCsv = StringBuilder("Txn Date,Narration,Withdrawal Amt.,Deposit Amt.\n")
        repeat(5_000) { idx ->
            largeCsv.append("16/12/2026,Item #$idx,10.05,\n")
        }
        val doc = CsvEngine.parseCsvStream(
            "bank_5000.csv",
            ByteArrayInputStream(largeCsv.toString().encodeToByteArray()),
        ).getOrThrow()
        assertEquals(CsvAmountConvention.DEBIT_CREDIT_COLUMNS, doc.detectedMapping.amountConvention)

        val mapping = doc.detectedMapping.copy(
            defaultAccountId = bank.id,
            defaultExpenseCategoryId = food.id,
            defaultIncomeCategoryId = salary.id,
        )
        val preview = CsvEngine.evaluatePreview(
            document = doc,
            mapping = mapping,
            accounts = listOf(bank),
            categories = listOf(food, salary),
            existingTransactions = emptyList(),
        )
        assertEquals(5_000, preview.totalDataRows)
        assertEquals(5_000, preview.validCount)
        assertEquals(0, preview.invalidCount)

        // Missing Date column mapping marks rows INVALID explicitly
        val missingDateMapping = CsvColumnMapping(
            fieldToColumnIndex = mapOf(CsvTargetField.DEBIT_AMOUNT to 2),
            amountConvention = CsvAmountConvention.DEBIT_CREDIT_COLUMNS,
            defaultAccountId = bank.id,
            defaultExpenseCategoryId = food.id,
        )
        val invalidPreview = CsvEngine.evaluatePreview(
            document = CsvParsedDocument("x.csv", doc.headers, doc.rawRows.take(3), missingDateMapping, "Test"),
            mapping = missingDateMapping,
            accounts = listOf(bank),
            categories = listOf(food),
            existingTransactions = emptyList(),
        )
        assertEquals(3, invalidPreview.invalidCount)
        assertTrue(invalidPreview.rows.all { it.errorReason?.contains("Date") == true })
    }

    @Test
    fun `bank statement edge cases detect exact and potential duplicates plus invalid dates and currencies`() {
        val existing = TransactionEntity(
            id = "tx_existing_1",
            transactionType = TransactionType.EXPENSE,
            amountPaise = 45_000L,
            currencyCode = "INR",
            accountId = bank.id,
            categoryId = food.id,
            paymentMethod = PaymentMethod.UPI,
            upiReference = "UTR9988",
            description = "Swiggy lunch",
            transactionDate = LocalDate.of(2026, 12, 10),
            createdAt = 1L,
            updatedAt = 1L,
        )

        val csv = """
            Date,Type,Amount,Currency,Account,Category,Description,Reference,Transaction ID
            10/12/2026,EXPENSE,450.00,INR,HDFC Bank,Food,Swiggy lunch,UTR9988,tx_existing_1
            10-Dec-2026,DR,450.00,INR,HDFC Bank,Food,Swiggy lunch,UTR9988,
            11/12/2026,CR,1000.00,INR,HDFC Bank,Salary,Freelance,UTR77,
            11/12/2026,CR,1000.00,INR,HDFC Bank,Salary,Freelance,UTR77,
            31/02/2026,EXPENSE,100.00,INR,HDFC Bank,Food,Invalid leap day,,
            12/12/2026,EXPENSE,100.00,USD,HDFC Bank,Food,Foreign currency,,
            12/12/2026,TRANSFER,500.00,INR,HDFC Bank,,Self?,,
        """.trimIndent()

        val doc = CsvEngine.parseCsvStream("mix.csv", ByteArrayInputStream(csv.encodeToByteArray())).getOrThrow()
        val preview = CsvEngine.evaluatePreview(
            document = doc,
            mapping = doc.detectedMapping,
            accounts = listOf(bank, cash),
            categories = listOf(food, salary),
            existingTransactions = listOf(existing),
        )
        assertEquals(7, preview.totalDataRows)
        assertEquals(1, preview.exactDuplicateCount)
        assertEquals(2, preview.potentialDuplicateCount) // row 2 matches DB, row 4 matches row 3 intra-file
        assertEquals(1, preview.validCount)
        assertEquals(3, preview.invalidCount)

        assertEquals(CsvRowStatus.EXACT_ID_DUPLICATE, preview.rows[0].status)
        assertEquals(CsvDuplicateMatchType.EXACT_ID_IN_DB, preview.rows[0].duplicateMatchType)
        assertEquals(CsvRowStatus.POTENTIAL_DUPLICATE, preview.rows[1].status)
        assertEquals(CsvDuplicateMatchType.COMPOSITE_IN_DB, preview.rows[1].duplicateMatchType)
        assertEquals(CsvRowStatus.VALID, preview.rows[2].status)
        assertEquals(CsvRowStatus.POTENTIAL_DUPLICATE, preview.rows[3].status)
        assertEquals(CsvDuplicateMatchType.INTRA_FILE, preview.rows[3].duplicateMatchType)
        assertEquals(CsvRowStatus.INVALID, preview.rows[4].status) // 31/02/2026
        assertEquals(CsvRowStatus.INVALID, preview.rows[5].status) // USD
        assertEquals(CsvRowStatus.INVALID, preview.rows[6].status) // Transfer missing From/To

        assertNotNull(CsvEngine.parseFlexibleDate("16-DEC-2026"))
        assertNull(CsvEngine.parseFlexibleDate("31/02/2026"))
    }
}
