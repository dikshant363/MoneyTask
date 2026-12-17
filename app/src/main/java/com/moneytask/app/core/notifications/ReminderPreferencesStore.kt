package com.moneytask.app.core.notifications

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.reminderPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "moneytask_reminder_prefs",
)

data class ReminderPreferences(
    val remindersEnabled: Boolean = true,
    val overdueRemindersEnabled: Boolean = true,
    val hideAmountsInNotifications: Boolean = true,
)

interface ReminderPreferencesRepository {
    fun observePreferences(): Flow<ReminderPreferences>
    suspend fun getPreferences(): ReminderPreferences
    suspend fun setRemindersEnabled(enabled: Boolean)
    suspend fun setOverdueRemindersEnabled(enabled: Boolean)
    suspend fun setHideAmountsInNotifications(hide: Boolean)
    suspend fun setAllPreferences(preferences: ReminderPreferences)
}

class DataStoreReminderPreferencesRepository(
    context: Context,
) : ReminderPreferencesRepository {

    private val dataStore = context.applicationContext.reminderPrefsDataStore

    override fun observePreferences(): Flow<ReminderPreferences> =
        dataStore.data.map { prefs ->
            ReminderPreferences(
                remindersEnabled = prefs[KEY_REMINDERS_ENABLED] ?: true,
                overdueRemindersEnabled = prefs[KEY_OVERDUE_ENABLED] ?: true,
                hideAmountsInNotifications = prefs[KEY_HIDE_AMOUNTS] ?: true,
            )
        }

    override suspend fun getPreferences(): ReminderPreferences = observePreferences().first()

    override suspend fun setRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_REMINDERS_ENABLED] = enabled }
    }

    override suspend fun setOverdueRemindersEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_OVERDUE_ENABLED] = enabled }
    }

    override suspend fun setHideAmountsInNotifications(hide: Boolean) {
        dataStore.edit { it[KEY_HIDE_AMOUNTS] = hide }
    }

    override suspend fun setAllPreferences(preferences: ReminderPreferences) {
        dataStore.edit { prefs ->
            prefs[KEY_REMINDERS_ENABLED] = preferences.remindersEnabled
            prefs[KEY_OVERDUE_ENABLED] = preferences.overdueRemindersEnabled
            prefs[KEY_HIDE_AMOUNTS] = preferences.hideAmountsInNotifications
        }
    }

    private companion object {
        val KEY_REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val KEY_OVERDUE_ENABLED = booleanPreferencesKey("overdue_reminders_enabled")
        val KEY_HIDE_AMOUNTS = booleanPreferencesKey("hide_amounts_in_notifications")
    }
}
