package com.moneytask.app.feature.security

import com.moneytask.app.core.security.AppLockTimeout
import com.moneytask.app.core.security.BiometricCapability

data class SecuritySettingsUiState(
    val isInitialized: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val biometricCapability: BiometricCapability = BiometricCapability.UNAVAILABLE,
    val timeout: AppLockTimeout = AppLockTimeout.IMMEDIATE,
    val flagSecureEnabled: Boolean = false,
    val statusMessage: String? = null,
    val statusIsError: Boolean = false,
)
