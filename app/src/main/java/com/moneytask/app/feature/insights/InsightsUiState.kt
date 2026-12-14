package com.moneytask.app.feature.insights

import androidx.compose.runtime.Immutable
import com.moneytask.app.ui.components.UiShellStateMode

enum class InsightsPeriodPreview(val label: String) {
    THIS_MONTH("This month"),
    LAST_MONTH("Last month"),
    THREE_MONTHS("3 months"),
}

@Immutable
data class InsightsUiState(
    val mode: UiShellStateMode = UiShellStateMode.EMPTY,
    val selectedPeriod: InsightsPeriodPreview = InsightsPeriodPreview.THIS_MONTH,
    val incomePaise: Long = 0L,
    val expensePaise: Long = 0L,
    val netPaise: Long = 0L,
)
