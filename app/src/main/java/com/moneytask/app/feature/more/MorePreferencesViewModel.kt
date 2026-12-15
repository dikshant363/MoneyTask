package com.moneytask.app.feature.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.notifications.ReminderPreferences
import com.moneytask.app.core.notifications.ReminderPreferencesRepository
import com.moneytask.app.core.notifications.ReminderScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MorePreferencesViewModel(
    private val reminderPreferencesRepository: ReminderPreferencesRepository,
    private val reminderScheduler: ReminderScheduler,
) : ViewModel() {

    val reminderPreferences: StateFlow<ReminderPreferences> = reminderPreferencesRepository
        .observePreferences()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = ReminderPreferences(),
        )

    fun setRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            reminderPreferencesRepository.setRemindersEnabled(enabled)
            reminderScheduler.triggerImmediateReconciliation()
        }
    }

    fun setOverdueRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch {
            reminderPreferencesRepository.setOverdueRemindersEnabled(enabled)
            reminderScheduler.triggerImmediateReconciliation()
        }
    }

    fun setHideAmountsInNotifications(hide: Boolean) {
        viewModelScope.launch {
            reminderPreferencesRepository.setHideAmountsInNotifications(hide)
        }
    }
}
