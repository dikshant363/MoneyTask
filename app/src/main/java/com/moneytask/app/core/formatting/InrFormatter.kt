package com.moneytask.app.core.formatting

import kotlin.math.abs

/**
 * Formats integer paise values into Indian Rupee display strings using lakh/crore grouping.
 * Never uses Float or Double arithmetic.
 */
object InrFormatter {

    private const val PAISE_PER_RUPEE = 100L
    private const val RUPEE_SYMBOL = "₹"

    fun format(amountPaise: Long, showZeroDecimals: Boolean = false): String {
        val isNegative = amountPaise < 0L
        val absPaise = if (amountPaise == Long.MIN_VALUE) {
            throw IllegalArgumentException("Long.MIN_VALUE paise cannot be formatted safely")
        } else {
            abs(amountPaise)
        }

        val rupees = absPaise / PAISE_PER_RUPEE
        val paise = absPaise % PAISE_PER_RUPEE
        val groupedRupees = formatIndianGrouping(rupees)

        val decimalPart = when {
            paise == 0L && !showZeroDecimals -> ""
            else -> "." + paise.toString().padStart(2, '0')
        }

        val sign = if (isNegative) "-" else ""
        return "$sign$RUPEE_SYMBOL$groupedRupees$decimalPart"
    }

    private fun formatIndianGrouping(rupees: Long): String {
        val raw = rupees.toString()
        if (raw.length <= 3) return raw

        val lastThree = raw.substring(raw.length - 3)
        val remaining = raw.substring(0, raw.length - 3)
        val sb = StringBuilder()
        var index = remaining.length
        while (index > 0) {
            val start = maxOf(0, index - 2)
            if (sb.isNotEmpty()) {
                sb.insert(0, ',')
            }
            sb.insert(0, remaining.substring(start, index))
            index = start
        }
        sb.append(',').append(lastThree)
        return sb.toString()
    }
}
