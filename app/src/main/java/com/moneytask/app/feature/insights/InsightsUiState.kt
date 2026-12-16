package com.moneytask.app.feature.insights

import androidx.compose.runtime.Immutable
import com.moneytask.app.domain.model.InsightsPeriod
import com.moneytask.app.domain.model.InsightsSummary

@Immutable
data class InsightsUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val selectedPeriod: InsightsPeriod = InsightsPeriod.THIS_MONTH,
    val summary: InsightsSummary? = null,
    val budgetCategoryNames: Map<String, String> = emptyMap(),
)
