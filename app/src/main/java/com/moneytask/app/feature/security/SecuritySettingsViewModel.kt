package com.moneytask.app.feature.security

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.security.AppLockManager
import com.moneytask.app.core.security.AppLockTimeout
import com.moneytask.app.core.security.BiometricAuthenticator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SecuritySettingsViewModel(
    private val appLockManager: AppLockManager,
    private val biometricAuthenticator: BiometricAuthenticator,
    private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SecuritySettingsUiState())
    val uiState: StateFlow<SecuritySettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            appLockManager.initialize()
            appLockManager.state.collect { lockState ->
                val capability = biometricAuthenticator.checkCapability(appContext)
                _uiState.update { current ->
                    current.copy(
                        isInitialized = lockState.isInitialized,
                        appLockEnabled = lockState.isEnabled,
                        biometricEnabled = lockState.biometricEnabled,
                        biometricCapability = capability,
                        timeout = lockState.timeout,
                        flagSecureEnabled = lockState.flagSecureEnabled,
                    )
                }
            }
        }
    }

    fun enableAppLockWithPin(
        pin: String,
        confirmPin: String,
        enableBiometric: Boolean,
        enableFlagSecure: Boolean,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) {
        val pinChars = pin.toCharArray()
        val confirmChars = confirmPin.toCharArray()
        viewModelScope.launch {
            when (
                val res = appLockManager.setupPinAndEnable(
                    pin = pinChars,
                    confirmPin = confirmChars,
                    enableBiometric = enableBiometric,
                    enableFlagSecure = enableFlagSecure,
                )
            ) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            statusMessage = "App Lock enabled cleanly.",
                            statusIsError = false,
                        )
                    }
                    onSuccess()
                }
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun changePin(
        currentPin: String,
        newPin: String,
        confirmNewPin: String,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            when (
                val res = appLockManager.changePin(
                    currentPin = currentPin.toCharArray(),
                    newPin = newPin.toCharArray(),
                    confirmNewPin = confirmNewPin.toCharArray(),
                )
            ) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            statusMessage = "App Lock PIN updated without modifying database encryption.",
                            statusIsError = false,
                        )
                    }
                    onSuccess()
                }
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun disableAppLock(
        currentPin: String,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            when (val res = appLockManager.disableAppLock(currentPin.toCharArray())) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            statusMessage = "App Lock disabled. SQLCipher database encryption remains active.",
                            statusIsError = false,
                        )
                    }
                    onSuccess()
                }
                is AppResult.Error -> onError(res.message)
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        val capability = biometricAuthenticator.checkCapability(appContext)
        if (enabled && !capability.canPrompt) {
            _uiState.update {
                it.copy(
                    biometricCapability = capability,
                    statusMessage = capability.detail,
                    statusIsError = true,
                )
            }
            return
        }
        viewModelScope.launch {
            when (val res = appLockManager.setBiometricEnabled(enabled)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        biometricCapability = capability,
                        statusMessage = if (enabled) "Biometric unlock enabled." else "Biometric unlock disabled.",
                        statusIsError = false,
                    )
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(statusMessage = res.message, statusIsError = true)
                }
            }
        }
    }

    fun setTimeout(timeout: AppLockTimeout) {
        viewModelScope.launch {
            when (val res = appLockManager.setTimeout(timeout)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        statusMessage = "Lock timeout updated to ${timeout.label}.",
                        statusIsError = false,
                    )
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(statusMessage = res.message, statusIsError = true)
                }
            }
        }
    }

    fun setFlagSecureEnabled(enabled: Boolean) {
        viewModelScope.launch {
            when (val res = appLockManager.setFlagSecureEnabled(enabled)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        statusMessage = if (enabled) {
                            "Screen preview masking & screenshot protection enabled."
                        } else {
                            "Screen preview masking disabled."
                        },
                        statusIsError = false,
                    )
                }
                is AppResult.Error -> _uiState.update {
                    it.copy(statusMessage = res.message, statusIsError = true)
                }
            }
        }
    }

    fun lockNow() {
        appLockManager.lockNow()
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null, statusIsError = false) }
    }
}
