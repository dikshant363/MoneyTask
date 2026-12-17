package com.moneytask.app.core.security

import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

data class AppLockState(
    val isInitialized: Boolean = false,
    val isEnabled: Boolean = false,
    val isLocked: Boolean = true,
    val biometricEnabled: Boolean = false,
    val timeout: AppLockTimeout = AppLockTimeout.IMMEDIATE,
    val flagSecureEnabled: Boolean = false,
    val failedAttempts: Int = 0,
    val lockoutUntilEpochMillis: Long = 0L,
    val errorMessage: String? = null,
    val biometricMessage: String? = null,
    val activeChallengeId: Long = 0L,
) {
    fun lockoutRemainingSeconds(nowEpochMillis: Long): Long {
        if (lockoutUntilEpochMillis <= nowEpochMillis) return 0L
        return ((lockoutUntilEpochMillis - nowEpochMillis + 999L) / 1000L).coerceAtLeast(1L)
    }
}

/**
 * Centralized application-lock state controller.
 *
 * Security boundaries:
 * - Independent from SQLCipher key management (DatabaseKeyManager) and `.mtbackup` passphrases.
 * - Starts locked whenever App Lock is enabled so process death / cold startup cannot bypass lock.
 * - Persists failed-attempt throttling across restarts in DataStore; clears PINs from memory.
 */
class AppLockManager(
    private val repository: AppLockRepository,
    private val clock: ClockProvider,
    private val dispatchers: DispatcherProvider,
    private val kdfIterations: Int = PinHasher.DEFAULT_ITERATIONS,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(AppLockState())
    val state: StateFlow<AppLockState> = _state.asStateFlow()

    private var cachedSettings: AppLockSettings = AppLockSettings()
    private var lastBackgroundEpochMillis: Long? = null
    private val challengeCounter = AtomicLong(1L)

    suspend fun initialize(): Unit = mutex.withLock {
        if (_state.value.isInitialized) return@withLock
        val loaded = withContext(dispatchers.io) { repository.getSettings() }
        cachedSettings = loaded
        lastBackgroundEpochMillis = null
        val shouldStartLocked = loaded.isEnabled
        _state.value = AppLockState(
            isInitialized = true,
            isEnabled = loaded.isEnabled,
            isLocked = shouldStartLocked,
            biometricEnabled = loaded.biometricEnabled,
            timeout = loaded.timeout,
            flagSecureEnabled = loaded.flagSecureEnabled,
            failedAttempts = loaded.failedAttempts,
            lockoutUntilEpochMillis = clampLockoutDeadline(loaded.lockoutUntilEpochMillis),
            activeChallengeId = challengeCounter.incrementAndGet(),
        )
    }

    fun onAppBackgrounded(isChangingConfigurations: Boolean) {
        if (isChangingConfigurations) return
        val current = _state.value
        if (!current.isInitialized || !current.isEnabled) return

        val now = clock.nowEpochMillis()
        lastBackgroundEpochMillis = now
        if (!current.isLocked && current.timeout == AppLockTimeout.IMMEDIATE) {
            _state.update {
                it.copy(
                    isLocked = true,
                    errorMessage = null,
                    biometricMessage = null,
                    activeChallengeId = challengeCounter.incrementAndGet(),
                )
            }
        }
    }

    fun onAppForegrounded() {
        val current = _state.value
        if (!current.isInitialized || !current.isEnabled) return
        val bgTime = lastBackgroundEpochMillis ?: return
        val now = clock.nowEpochMillis()
        val elapsed = now - bgTime
        // Lock if timeout elapsed OR if wall clock jumped backward while backgrounded.
        if (!current.isLocked && (elapsed < 0L || elapsed >= current.timeout.durationMillis)) {
            _state.update {
                it.copy(
                    isLocked = true,
                    errorMessage = null,
                    biometricMessage = null,
                    activeChallengeId = challengeCounter.incrementAndGet(),
                )
            }
        }
        lastBackgroundEpochMillis = null
    }

    fun lockNow() {
        val current = _state.value
        if (!current.isInitialized || !current.isEnabled) return
        lastBackgroundEpochMillis = null
        _state.update {
            it.copy(
                isLocked = true,
                errorMessage = null,
                biometricMessage = null,
                activeChallengeId = challengeCounter.incrementAndGet(),
            )
        }
    }

    suspend fun setupPinAndEnable(
        pin: CharArray,
        confirmPin: CharArray,
        enableBiometric: Boolean,
        enableFlagSecure: Boolean = true,
    ): AppResult<Unit> = mutex.withLock {
        try {
            ensureInitializedLocked()
            val error = PinHasher.validateNewPin(pin, confirmPin)
            if (error != null) return@withLock AppResult.Error(error)

            val verifier = withContext(dispatchers.default) {
                PinHasher.hashPin(pin, kdfIterations)
            }
            val currentTimeout = cachedSettings.timeout
            withContext(dispatchers.io) {
                repository.saveEnabledWithPin(
                    verifier = verifier,
                    biometricEnabled = enableBiometric,
                    timeout = currentTimeout,
                    flagSecureEnabled = enableFlagSecure,
                )
                cachedSettings = repository.getSettings()
            }
            lastBackgroundEpochMillis = null
            _state.update {
                it.copy(
                    isInitialized = true,
                    isEnabled = true,
                    isLocked = false,
                    biometricEnabled = cachedSettings.biometricEnabled,
                    timeout = cachedSettings.timeout,
                    flagSecureEnabled = cachedSettings.flagSecureEnabled,
                    failedAttempts = 0,
                    lockoutUntilEpochMillis = 0L,
                    errorMessage = null,
                    biometricMessage = null,
                    activeChallengeId = challengeCounter.incrementAndGet(),
                )
            }
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to enable App Lock", t)
        } finally {
            pin.fill('\u0000')
            confirmPin.fill('\u0000')
        }
    }

    suspend fun verifyPin(pin: CharArray): AppResult<Boolean> = mutex.withLock {
        try {
            ensureInitializedLocked()
            if (!cachedSettings.isEnabled) {
                _state.update { it.copy(isLocked = false, errorMessage = null) }
                return@withLock AppResult.Success(true)
            }

            val now = clock.nowEpochMillis()
            val effectiveLockoutUntil = clampLockoutDeadline(cachedSettings.lockoutUntilEpochMillis)
            if (effectiveLockoutUntil > now) {
                val secs = ((effectiveLockoutUntil - now + 999L) / 1000L).coerceAtLeast(1L)
                val msg = "Too many failed attempts. Try again in ${secs}s."
                _state.update { it.copy(errorMessage = msg, lockoutUntilEpochMillis = effectiveLockoutUntil) }
                return@withLock AppResult.Error(msg)
            }

            if (pin.size !in PinHasher.MIN_PIN_LENGTH..PinHasher.MAX_PIN_LENGTH || pin.any { !it.isDigit() }) {
                val msg = "Enter your ${PinHasher.MIN_PIN_LENGTH}–${PinHasher.MAX_PIN_LENGTH} digit PIN"
                _state.update { it.copy(errorMessage = msg) }
                return@withLock AppResult.Error(msg)
            }

            val matched = withContext(dispatchers.default) {
                PinHasher.verifyPin(
                    candidatePin = pin,
                    storedHashBase64 = cachedSettings.pinHashBase64,
                    storedSaltBase64 = cachedSettings.pinSaltBase64,
                    iterations = cachedSettings.kdfIterations,
                )
            }

            if (matched) {
                withContext(dispatchers.io) {
                    repository.resetFailedAttempts()
                    cachedSettings = repository.getSettings()
                }
                lastBackgroundEpochMillis = null
                _state.update {
                    it.copy(
                        isLocked = false,
                        failedAttempts = 0,
                        lockoutUntilEpochMillis = 0L,
                        errorMessage = null,
                        biometricMessage = null,
                        activeChallengeId = challengeCounter.incrementAndGet(),
                    )
                }
                AppResult.Success(true)
            } else {
                val newAttempts = cachedSettings.failedAttempts + 1
                val cooldownMillis = computeLockoutMillis(newAttempts)
                val nextLockoutUntil = if (cooldownMillis > 0L) now + cooldownMillis else 0L
                withContext(dispatchers.io) {
                    repository.recordFailedAttempt(newAttempts, nextLockoutUntil)
                    cachedSettings = repository.getSettings()
                }
                val msg = if (cooldownMillis > 0L) {
                    val secs = (cooldownMillis / 1000L)
                    "Incorrect PIN. Locked for ${secs}s before next attempt."
                } else {
                    val left = MAX_ATTEMPTS_BEFORE_COOLDOWN - newAttempts
                    "Incorrect PIN. $left attempt(s) remaining before cooldown."
                }
                _state.update {
                    it.copy(
                        isLocked = true,
                        failedAttempts = newAttempts,
                        lockoutUntilEpochMillis = nextLockoutUntil,
                        errorMessage = msg,
                    )
                }
                AppResult.Success(false)
            }
        } finally {
            pin.fill('\u0000')
        }
    }

    suspend fun changePin(
        currentPin: CharArray,
        newPin: CharArray,
        confirmNewPin: CharArray,
    ): AppResult<Unit> = mutex.withLock {
        try {
            ensureInitializedLocked()
            if (!cachedSettings.isEnabled) {
                return@withLock AppResult.Error("Enable App Lock before changing PIN")
            }
            val now = clock.nowEpochMillis()
            val effectiveLockoutUntil = clampLockoutDeadline(cachedSettings.lockoutUntilEpochMillis)
            if (effectiveLockoutUntil > now) {
                val secs = ((effectiveLockoutUntil - now + 999L) / 1000L).coerceAtLeast(1L)
                return@withLock AppResult.Error("PIN verification temporarily locked. Try again in ${secs}s.")
            }
            val matched = withContext(dispatchers.default) {
                PinHasher.verifyPin(
                    candidatePin = currentPin,
                    storedHashBase64 = cachedSettings.pinHashBase64,
                    storedSaltBase64 = cachedSettings.pinSaltBase64,
                    iterations = cachedSettings.kdfIterations,
                )
            }
            if (!matched) {
                val newAttempts = cachedSettings.failedAttempts + 1
                val cooldownMillis = computeLockoutMillis(newAttempts)
                val nextLockoutUntil = if (cooldownMillis > 0L) now + cooldownMillis else 0L
                withContext(dispatchers.io) {
                    repository.recordFailedAttempt(newAttempts, nextLockoutUntil)
                    cachedSettings = repository.getSettings()
                }
                _state.update {
                    it.copy(
                        failedAttempts = newAttempts,
                        lockoutUntilEpochMillis = nextLockoutUntil,
                    )
                }
                return@withLock AppResult.Error("Current PIN is incorrect")
            }

            val validation = PinHasher.validateNewPin(newPin, confirmNewPin)
            if (validation != null) return@withLock AppResult.Error(validation)

            val newVerifier = withContext(dispatchers.default) {
                PinHasher.hashPin(newPin, kdfIterations)
            }
            withContext(dispatchers.io) {
                repository.updatePin(newVerifier)
                cachedSettings = repository.getSettings()
            }
            _state.update {
                it.copy(
                    failedAttempts = 0,
                    lockoutUntilEpochMillis = 0L,
                    errorMessage = null,
                )
            }
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to update PIN", t)
        } finally {
            currentPin.fill('\u0000')
            newPin.fill('\u0000')
            confirmNewPin.fill('\u0000')
        }
    }

    suspend fun disableAppLock(currentPin: CharArray): AppResult<Unit> = mutex.withLock {
        try {
            ensureInitializedLocked()
            if (!cachedSettings.isEnabled) {
                return@withLock AppResult.Success(Unit)
            }
            val now = clock.nowEpochMillis()
            val effectiveLockoutUntil = clampLockoutDeadline(cachedSettings.lockoutUntilEpochMillis)
            if (effectiveLockoutUntil > now) {
                val secs = ((effectiveLockoutUntil - now + 999L) / 1000L).coerceAtLeast(1L)
                return@withLock AppResult.Error("PIN verification temporarily locked. Try again in ${secs}s.")
            }
            val matched = withContext(dispatchers.default) {
                PinHasher.verifyPin(
                    candidatePin = currentPin,
                    storedHashBase64 = cachedSettings.pinHashBase64,
                    storedSaltBase64 = cachedSettings.pinSaltBase64,
                    iterations = cachedSettings.kdfIterations,
                )
            }
            if (!matched) {
                val newAttempts = cachedSettings.failedAttempts + 1
                val cooldownMillis = computeLockoutMillis(newAttempts)
                val nextLockoutUntil = if (cooldownMillis > 0L) now + cooldownMillis else 0L
                withContext(dispatchers.io) {
                    repository.recordFailedAttempt(newAttempts, nextLockoutUntil)
                    cachedSettings = repository.getSettings()
                }
                _state.update {
                    it.copy(
                        failedAttempts = newAttempts,
                        lockoutUntilEpochMillis = nextLockoutUntil,
                    )
                }
                return@withLock AppResult.Error("Current PIN is incorrect")
            }

            withContext(dispatchers.io) {
                repository.disableAppLock()
                cachedSettings = repository.getSettings()
            }
            lastBackgroundEpochMillis = null
            _state.update {
                it.copy(
                    isEnabled = false,
                    isLocked = false,
                    biometricEnabled = false,
                    failedAttempts = 0,
                    lockoutUntilEpochMillis = 0L,
                    errorMessage = null,
                    biometricMessage = null,
                    activeChallengeId = challengeCounter.incrementAndGet(),
                )
            }
            AppResult.Success(Unit)
        } catch (t: Throwable) {
            AppResult.Error(t.message ?: "Unable to disable App Lock", t)
        } finally {
            currentPin.fill('\u0000')
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean): AppResult<Unit> = mutex.withLock {
        ensureInitializedLocked()
        if (!cachedSettings.isEnabled) {
            return@withLock AppResult.Error("Enable App Lock with a PIN first")
        }
        withContext(dispatchers.io) {
            repository.setBiometricEnabled(enabled)
            cachedSettings = repository.getSettings()
        }
        _state.update { it.copy(biometricEnabled = cachedSettings.biometricEnabled) }
        AppResult.Success(Unit)
    }

    suspend fun setTimeout(timeout: AppLockTimeout): AppResult<Unit> = mutex.withLock {
        ensureInitializedLocked()
        withContext(dispatchers.io) {
            repository.setTimeout(timeout)
            cachedSettings = repository.getSettings()
        }
        _state.update { it.copy(timeout = cachedSettings.timeout) }
        AppResult.Success(Unit)
    }

    suspend fun setFlagSecureEnabled(enabled: Boolean): AppResult<Unit> = mutex.withLock {
        ensureInitializedLocked()
        withContext(dispatchers.io) {
            repository.setFlagSecureEnabled(enabled)
            cachedSettings = repository.getSettings()
        }
        _state.update { it.copy(flagSecureEnabled = cachedSettings.flagSecureEnabled) }
        AppResult.Success(Unit)
    }

    fun beginBiometricChallenge(): Long? {
        val current = _state.value
        if (!current.isInitialized || !current.isEnabled || !current.isLocked || !current.biometricEnabled) {
            return null
        }
        val challengeId = challengeCounter.incrementAndGet()
        _state.update { it.copy(activeChallengeId = challengeId, biometricMessage = null) }
        return challengeId
    }

    suspend fun onBiometricOutcome(challengeId: Long, outcome: BiometricAuthOutcome) = mutex.withLock {
        val current = _state.value
        // Reject stale callbacks from prior sessions or already-unlocked states.
        if (!current.isInitialized || !current.isEnabled || !current.isLocked || challengeId != current.activeChallengeId) {
            return@withLock
        }
        when (outcome) {
            BiometricAuthOutcome.Succeeded -> {
                withContext(dispatchers.io) {
                    repository.resetFailedAttempts()
                    cachedSettings = repository.getSettings()
                }
                lastBackgroundEpochMillis = null
                _state.update {
                    it.copy(
                        isLocked = false,
                        failedAttempts = 0,
                        lockoutUntilEpochMillis = 0L,
                        errorMessage = null,
                        biometricMessage = null,
                        activeChallengeId = challengeCounter.incrementAndGet(),
                    )
                }
            }
            is BiometricAuthOutcome.FallbackToPin -> {
                _state.update {
                    it.copy(
                        isLocked = true,
                        biometricMessage = outcome.reason ?: "Enter your PIN to unlock.",
                    )
                }
            }
            is BiometricAuthOutcome.UnavailableOrLockedOut -> {
                _state.update {
                    it.copy(
                        isLocked = true,
                        biometricMessage = outcome.reason,
                    )
                }
            }
        }
    }

    fun clearLockError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private suspend fun ensureInitializedLocked() {
        if (!_state.value.isInitialized) {
            val loaded = withContext(dispatchers.io) { repository.getSettings() }
            cachedSettings = loaded
            _state.update {
                it.copy(
                    isInitialized = true,
                    isEnabled = loaded.isEnabled,
                    isLocked = loaded.isEnabled,
                    biometricEnabled = loaded.biometricEnabled,
                    timeout = loaded.timeout,
                    flagSecureEnabled = loaded.flagSecureEnabled,
                    failedAttempts = loaded.failedAttempts,
                    lockoutUntilEpochMillis = clampLockoutDeadline(loaded.lockoutUntilEpochMillis),
                    activeChallengeId = challengeCounter.incrementAndGet(),
                )
            }
        }
    }

    private fun clampLockoutDeadline(deadline: Long): Long {
        if (deadline <= 0L) return 0L
        val now = clock.nowEpochMillis()
        val maxDeadline = now + MAX_LOCKOUT_MILLIS
        return if (deadline > maxDeadline) maxDeadline else deadline
    }

    private fun computeLockoutMillis(failedAttempts: Int): Long = when {
        failedAttempts < MAX_ATTEMPTS_BEFORE_COOLDOWN -> 0L
        failedAttempts == 5 -> 30_000L
        failedAttempts == 6 -> 60_000L
        failedAttempts == 7 -> 120_000L
        else -> MAX_LOCKOUT_MILLIS
    }

    companion object {
        const val MAX_ATTEMPTS_BEFORE_COOLDOWN = 5
        const val MAX_LOCKOUT_MILLIS = 300_000L
    }
}
