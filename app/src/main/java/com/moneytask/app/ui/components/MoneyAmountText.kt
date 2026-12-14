package com.moneytask.app.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import com.moneytask.app.core.formatting.InrFormatter

/**
 * Renders integer paise amounts using InrFormatter with tabular figures and optional privacy mask.
 */
@Composable
fun MoneyAmountText(
    amountPaise: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = MaterialTheme.colorScheme.onSurface,
    isMasked: Boolean = false,
    prefix: String = "",
    showZeroDecimals: Boolean = false,
    semanticLabelPrefix: String? = null,
) {
    val formatted = InrFormatter.format(amountPaise, showZeroDecimals = showZeroDecimals)
    val displayText = if (isMasked) "₹ ••••••" else "$prefix$formatted"
    val accessibilityText = if (isMasked) {
        "${semanticLabelPrefix.orEmpty()} hidden balance".trim()
    } else {
        "${semanticLabelPrefix.orEmpty()} $prefix$formatted".trim()
    }

    Text(
        text = displayText,
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.semantics {
            contentDescription = accessibilityText
        },
    )
}
