package com.moneytask.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.MoneyTaskViewModelFactory
import com.moneytask.app.feature.home.HomeViewModel
import com.moneytask.app.navigation.MoneyTaskAppShell
import com.moneytask.app.ui.theme.MoneyTaskTheme
import com.moneytask.app.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as MoneyTaskApplication).appContainer

        setContent {
            var themeMode by rememberSaveable { mutableStateOf(ThemeMode.SYSTEM) }
            val factory = remember(container) { MoneyTaskViewModelFactory(container) }
            val homeViewModel: HomeViewModel = viewModel(factory = factory)

            LaunchedEffect(Unit) {
                val status = when (val result = container.verifyEncryptedDatabaseReady()) {
                    is AppResult.Success -> result.value
                    is AppResult.Error -> result.message
                }
                homeViewModel.setStorageStatus(status)
            }

            MoneyTaskTheme(themeMode = themeMode) {
                MoneyTaskAppShell(
                    container = container,
                    themeMode = themeMode,
                    onSelectThemeMode = { themeMode = it },
                    homeViewModel = homeViewModel,
                )
            }
        }
    }
}
