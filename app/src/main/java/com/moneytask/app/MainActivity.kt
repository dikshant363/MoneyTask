package com.moneytask.app

import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.MoneyTaskViewModelFactory
import com.moneytask.app.core.notifications.TaskNotificationDisplayer
import com.moneytask.app.feature.home.HomeViewModel
import com.moneytask.app.feature.security.AppLockGate
import com.moneytask.app.navigation.MoneyTaskAppShell
import com.moneytask.app.navigation.TopLevelDestination
import com.moneytask.app.ui.theme.MoneyTaskTheme
import com.moneytask.app.ui.theme.ThemeMode

class MainActivity : FragmentActivity() {

    private val container by lazy {
        (application as MoneyTaskApplication).appContainer
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_MoneyTask)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val contentView = findViewById<View>(android.R.id.content)
        contentView.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    return if (container.appLockManager.state.value.isInitialized) {
                        contentView.viewTreeObserver.removeOnPreDrawListener(this)
                        true
                    } else {
                        false
                    }
                }
            },
        )
        lifecycleScope.launch {
            try {
                container.appLockManager.initialize()
            } finally {
                contentView.postInvalidate()
            }
        }

        lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    container.appLockManager.onAppForegrounded()
                }

                override fun onStop(owner: LifecycleOwner) {
                    container.appLockManager.onAppBackgrounded(isChangingConfigurations)
                }
            },
        )

        val startRoute = when (intent?.getStringExtra(TaskNotificationDisplayer.EXTRA_OPEN_ROUTE)) {
            TopLevelDestination.TASKS.route -> TopLevelDestination.TASKS.route
            else -> TopLevelDestination.HOME.route
        }

        setContent {
            var themeMode by rememberSaveable { mutableStateOf(ThemeMode.SYSTEM) }
            val factory = remember(container) { MoneyTaskViewModelFactory(container) }
            val homeViewModel: HomeViewModel = viewModel(factory = factory)
            val lockState by container.appLockManager.state.collectAsStateWithLifecycle()

            LaunchedEffect(lockState.flagSecureEnabled) {
                if (lockState.flagSecureEnabled) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE,
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            LaunchedEffect(Unit) {
                container.appLockManager.initialize()
                val status = when (val result = container.verifyEncryptedDatabaseReady()) {
                    is AppResult.Success -> result.value
                    is AppResult.Error -> result.message
                }
                homeViewModel.setStorageStatus(status)
                container.reminderScheduler.triggerImmediateReconciliation()
            }

            MoneyTaskTheme(themeMode = themeMode) {
                AppLockGate(
                    appLockManager = container.appLockManager,
                    biometricAuthenticator = container.biometricAuthenticator,
                    clock = container.clock,
                ) {
                    MoneyTaskAppShell(
                        container = container,
                        themeMode = themeMode,
                        onSelectThemeMode = { themeMode = it },
                        startDestinationRoute = startRoute,
                        homeViewModel = homeViewModel,
                    )
                }
            }
        }
    }
}
