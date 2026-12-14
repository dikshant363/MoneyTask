package com.moneytask.app.domain.model

enum class AccountType {
    CASH,
    BANK,
    SAVINGS,
    WALLET,
    CREDIT_CARD,
    CUSTOM,
}

data class Account(
    val id: String,
    val name: String,
    val accountType: AccountType,
    val currencyCode: String = "INR",
    val derivedBalancePaise: Long = 0L,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val archivedAtMillis: Long? = null,
) {
    val isArchived: Boolean get() = archivedAtMillis != null
}
