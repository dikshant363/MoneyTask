package com.moneytask.app.domain.model

import java.time.LocalDate

enum class TransactionType {
    INCOME,
    EXPENSE,
    TRANSFER,
    OPENING_BALANCE,
    OPENING_LIABILITY,
}

enum class PaymentMethod(val label: String) {
    UPI("UPI"),
    CASH("Cash"),
    CARD("Card"),
    BANK_TRANSFER("Bank Transfer"),
    OTHER("Other"),
}

data class LedgerTransaction(
    val id: String,
    val transactionType: TransactionType,
    val amountPaise: Long,
    val currencyCode: String = "INR",
    val accountId: String? = null,
    val fromAccountId: String? = null,
    val toAccountId: String? = null,
    val categoryId: String? = null,
    val paymentMethod: PaymentMethod = PaymentMethod.OTHER,
    val upiReference: String? = null,
    val description: String = "",
    val transactionDate: LocalDate,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val voidedAtMillis: Long? = null,
    val voidReason: String? = null,
    val replacedByTransactionId: String? = null,
    val transferGroupId: String? = null,
    val importBatchId: String? = null,
) {
    val isVoided: Boolean get() = voidedAtMillis != null
}
