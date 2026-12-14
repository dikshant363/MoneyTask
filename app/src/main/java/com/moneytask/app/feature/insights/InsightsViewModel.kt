package com.moneytask.app.feature.insights

import androidx.lifecycle.ViewModel
import com.moneytask.app.ui.components.UiShellStateMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class InsightsViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(InsightsUiState())
    val uiState: StateFlow<InsightsUiState> = _uiState.asStateFlow()

    fun selectPeriod(period: InsightsPeriodPreview) {
        _uiState.update { it.copy(selectedPeriod = period) }
    }

    fun selectMode(mode: UiShellStateMode) {
        _uiState.update { current ->
            when (mode) {
                UiShellStateMode.EMPTY -> current.copy(
                    mode = mode,
                    incomePaise = 0L,
                    expensePaise = 0L,
                    netPaise = 0L,
                )
                UiShellStateMode.SAMPLE_PREVIEW -> current.copy(
                    mode = mode,
                    incomePaise = 8_500_000L,
                    expensePaise = 3_245_000L,
                    netPaise = 5_255_000L,
                )
                UiShellStateMode.LOADING,
                UiShellStateMode.ERROR,
                -> current.copy(mode = mode)
            }
        }
    }
}
