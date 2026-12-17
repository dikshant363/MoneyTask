package com.moneytask.app.core.formatting

import java.math.BigDecimal

/**
 * Converts decimal INR strings to exact Long integer paise using BigDecimal validation.
 * Rejects >2 decimal places, non-numeric input, and Long overflow.
 */
object PaiseParser {

    private val ONE_HUNDRED = BigDecimal(100)
    private val MAX_PAISE = BigDecimal(Long.MAX_VALUE)
    private val MIN_PAISE = BigDecimal(-Long.MAX_VALUE)

    sealed interface ParseResult {
        data class Valid(val paise: Long) : ParseResult
        data class Invalid(val reason: String) : ParseResult
    }

    fun parse(
        rawInput: String,
        allowNegative: Boolean = false,
        allowZero: Boolean = false,
    ): ParseResult {
        val cleaned = rawInput
            .trim()
            .replace("₹", "")
            .replace(",", "")
            .trim()

        if (cleaned.isEmpty()) {
            return ParseResult.Invalid("Amount is required")
        }
        if (cleaned.any { it == 'e' || it == 'E' }) {
            return ParseResult.Invalid("Invalid numeric amount")
        }

        val decimal = try {
            BigDecimal(cleaned)
        } catch (_: NumberFormatException) {
            return ParseResult.Invalid("Invalid numeric amount")
        }

        val normalized = decimal.stripTrailingZeros()
        if (normalized.scale() > 2) {
            return ParseResult.Invalid("Amount cannot have more than 2 decimal places")
        }

        val scaled = decimal.multiply(ONE_HUNDRED)
        if (scaled > MAX_PAISE || scaled < MIN_PAISE) {
            return ParseResult.Invalid("Amount exceeds supported range")
        }

        val paise = scaled.longValueExact()
        if (!allowNegative && paise < 0L) {
            return ParseResult.Invalid("Amount cannot be negative")
        }
        if (!allowZero && paise == 0L) {
            return ParseResult.Invalid("Amount must be greater than zero")
        }

        return ParseResult.Valid(paise)
    }
}
