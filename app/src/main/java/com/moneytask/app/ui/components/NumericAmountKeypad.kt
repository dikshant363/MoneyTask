package com.moneytask.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens

/**
 * Pure helper handling deterministic decimal-string input mutations for INR amount entry.
 * Keeps up to 2 decimal places and prevents malformed multi-dot strings.
 */
object AmountKeypadInput {
    private const val MAX_INTEGER_DIGITS = 11

    fun appendDigit(current: String, digit: Char): String {
        require(digit in '0'..'9')
        val dotIndex = current.indexOf('.')
        if (dotIndex >= 0) {
            val decimals = current.substring(dotIndex + 1)
            if (decimals.length >= 2) return current
            return current + digit
        }
        if (current == "0") {
            return if (digit == '0') "0" else digit.toString()
        }
        if (current.length >= MAX_INTEGER_DIGITS) return current
        return current + digit
    }

    fun appendDecimalPoint(current: String): String {
        if (current.contains('.')) return current
        return if (current.isEmpty()) "0." else "$current."
    }

    fun backspace(current: String): String =
        if (current.isEmpty()) "" else current.dropLast(1)
}

@Composable
fun NumericAmountKeypad(
    onDigitClick: (Char) -> Unit,
    onDecimalClick: () -> Unit,
    onBackspaceClick: () -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        rows.forEach { rowDigits ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                rowDigits.forEach { label ->
                    KeypadButton(
                        label = label,
                        enabled = enabled,
                        onClick = { onDigitClick(label.first()) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            KeypadButton(
                label = ".",
                enabled = enabled,
                contentDesc = "Decimal point",
                onClick = onDecimalClick,
                modifier = Modifier.weight(1f),
            )
            KeypadButton(
                label = "0",
                enabled = enabled,
                onClick = { onDigitClick('0') },
                modifier = Modifier.weight(1f),
            )
            FilledTonalButton(
                onClick = onBackspaceClick,
                enabled = enabled,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .semantics { contentDescription = "Backspace" },
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Backspace,
                    contentDescription = null,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            FilledTonalButton(
                onClick = onClearClick,
                enabled = enabled,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Clear", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun KeypadButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDesc: String = "Digit $label",
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        modifier = modifier
            .heightIn(min = 52.dp)
            .semantics { contentDescription = contentDesc },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}
