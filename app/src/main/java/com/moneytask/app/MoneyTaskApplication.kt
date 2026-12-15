package com.moneytask.app

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkManager
import com.moneytask.app.core.common.AppContainer
import com.moneytask.app.core.notifications.TaskNotificationDisplayer

class MoneyTaskApplication : Application() {

    val appContainer: AppContainer by lazy {
        AppContainer(applicationContext)
    }

    override fun onCreate() {
        super.onCreate()
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(this, Configuration.Builder().build())
        }
        TaskNotificationDisplayer.ensureChannels(this)
        appContainer.reminderScheduler.ensurePeriodicReconciliation()
    }
}
