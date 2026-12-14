package com.moneytask.app

import android.app.Application
import com.moneytask.app.core.common.AppContainer

class MoneyTaskApplication : Application() {

    val appContainer: AppContainer by lazy {
        AppContainer(applicationContext)
    }
}
