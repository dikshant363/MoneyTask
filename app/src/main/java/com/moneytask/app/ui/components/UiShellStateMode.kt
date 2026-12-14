package com.moneytask.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.moneytask.app.ui.theme.MoneyTaskThemeTokens

/**
 * Deterministic UI shell preview states for Phase 3 visual validation without DB writes.
 */
enum class UiShellStateMode(val label: String) {
    EMPTY("Empty"),
    SAMPLE_PREVIEW("Sample"),
    LOADING("Loading"),
    ERROR("Error"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreviewStateModeBar(
    selectedMode: UiShellStateMode,
    onSelectMode: (UiShellStateMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MoneyTaskThemeTokens.spacing
    Column(modifier = modifier.fillMaxWidth()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            UiShellStateMode.entries.forEach { mode ->
                FilterChip(
                    selected = mode == selectedMode,
                    onClick = { onSelectMode(mode) },
                    label = {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    modifier = Modifier.semantics {
                        contentDescription = "Preview ${mode.label} UI state"
                    },
                )
            }
        }
        if (selectedMode == UiShellStateMode.SAMPLE_PREVIEW) {
            Spacer(modifier = Modifier.height(spacing.sm))
            Surface(
                color = MoneyTaskThemeTokens.semantic.warningContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Sample layout preview only — not saved financial records",
                    style = MaterialTheme.typography.labelMedium,
                    color = MoneyTaskThemeTokens.semantic.onWarningContainer,
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                )
            }
        }
    }
}
