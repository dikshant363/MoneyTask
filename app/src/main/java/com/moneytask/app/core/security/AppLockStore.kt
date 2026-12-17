package com.moneytask.app.core.security

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.appLockDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "moneytask_applock_prefs",
)

enum class AppLockTimeout(
    val durationMillis: Long,
    val label: String,
    val subtitle: String,
) {
    IMMEDIATE(0L, "Immediately", "Lock as soon as MoneyTask leaves the screen"),
    THIRTY_SECONDS(30_000L, "After 30 seconds", "Relock if backgrounded for more than 30 seconds"),
    ONE_MINUTE(60_000L, "After 1 minute", "Relock if backgrounded for more than 1 minute"),
    FIVE_MINUTES(300_000L, "After 5 minutes", "Relock if backgrounded for more than 5 minutes"),
    ;

    companion object {
        fun fromName(raw: String?): AppLockTimeout =
            entries.firstOrNull { it.name == raw } ?: IMMEDIATE
    }
}

data class AppLockSettings(
    val isEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val timeout: AppLockTimeout = AppLockTimeout.IMMEDIATE,
    val flagSecureEnabled: Boolean = false,
    val pinHashBase64: String? = null,
    val pinSaltBase64: String? = null,
    val kdfIterations: Int = PinHasher.DEFAULT_ITERATIONS,
    val failedAttempts: Int = 0,
    val lockoutUntilEpochMillis: Long = 0L,
) {
    val hasConfiguredPin: Boolean
        get() = !pinHashBase64.isNullOrBlank() && !pinSaltBase64.isNullOrBlank()
}

interface AppLockRepository {
    fun observeSettings(): Flow<AppLockSettings>
    suspend fun getSettings(): AppLockSettings
    suspend fun saveEnabledWithPin(
        verifier: PinHasher.DerivedPinVerifier,
        biometricEnabled: Boolean,
        timeout: AppLockTimeout,
        flagSecureEnabled: Boolean,
    )
    suspend fun updatePin(verifier: PinHasher.DerivedPinVerifier)
    suspend fun disableAppLock()
    suspend fun setBiometricEnabled(enabled: Boolean)
    suspend fun setTimeout(timeout: AppLockTimeout)
    suspend fun setFlagSecureEnabled(enabled: Boolean)
    suspend fun recordFailedAttempt(failedAttempts: Int, lockoutUntilEpochMillis: Long)
    suspend fun resetFailedAttempts()
}

class DataStoreAppLockRepository(
    context: Context,
    overrideDataStore: DataStore<Preferences>? = null,
) : AppLockRepository {

    private val dataStore = overrideDataStore ?: context.applicationContext.appLockDataStore

    override fun observeSettings(): Flow<AppLockSettings> =
        dataStore.data.map { prefs ->
            val rawEnabled = prefs[KEY_ENABLED] ?: false
            val hash = prefs[KEY_PIN_HASH]
            val salt = prefs[KEY_PIN_SALT]
            val hasValidPin = !hash.isNullOrBlank() && !salt.isNullOrBlank()
            AppLockSettings(
                isEnabled = rawEnabled && hasValidPin,
                biometricEnabled = prefs[KEY_BIOMETRIC_ENABLED] ?: false,
                timeout = AppLockTimeout.fromName(prefs[KEY_TIMEOUT]),
                flagSecureEnabled = prefs[KEY_FLAG_SECURE] ?: false,
                pinHashBase64 = hash,
                pinSaltBase64 = salt,
                kdfIterations = prefs[KEY_KDF_ITERATIONS] ?: PinHasher.DEFAULT_ITERATIONS,
                failedAttempts = prefs[KEY_FAILED_ATTEMPTS] ?: 0,
                lockoutUntilEpochMillis = prefs[KEY_LOCKOUT_UNTIL] ?: 0L,
            )
        }

    override suspend fun getSettings(): AppLockSettings = observeSettings().first()

    override suspend fun saveEnabledWithPin(
        verifier: PinHasher.DerivedPinVerifier,
        biometricEnabled: Boolean,
        timeout: AppLockTimeout,
        flagSecureEnabled: Boolean,
    ) {
        dataStore.edit { prefs ->
            prefs[KEY_ENABLED] = true
            prefs[KEY_PIN_HASH] = verifier.hashBase64
            prefs[KEY_PIN_SALT] = verifier.saltBase64
            prefs[KEY_KDF_ITERATIONS] = verifier.iterations
            prefs[KEY_BIOMETRIC_ENABLED] = biometricEnabled
            prefs[KEY_TIMEOUT] = timeout.name
            prefs[KEY_FLAG_SECURE] = flagSecureEnabled
            prefs[KEY_FAILED_ATTEMPTS] = 0
            prefs[KEY_LOCKOUT_UNTIL] = 0L
        }
    }

    override suspend fun updatePin(verifier: PinHasher.DerivedPinVerifier) {
        dataStore.edit { prefs ->
            prefs[KEY_PIN_HASH] = verifier.hashBase64
            prefs[KEY_PIN_SALT] = verifier.saltBase64
            prefs[KEY_KDF_ITERATIONS] = verifier.iterations
            prefs[KEY_FAILED_ATTEMPTS] = 0
            prefs[KEY_LOCKOUT_UNTIL] = 0L
        }
    }

    override suspend fun disableAppLock() {
        dataStore.edit { prefs ->
            prefs[KEY_ENABLED] = false
            prefs.remove(KEY_PIN_HASH)
            prefs.remove(KEY_PIN_SALT)
            prefs.remove(KEY_KDF_ITERATIONS)
            prefs[KEY_BIOMETRIC_ENABLED] = false
            prefs[KEY_FAILED_ATTEMPTS] = 0
            prefs[KEY_LOCKOUT_UNTIL] = 0L
        }
    }

    override suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_BIOMETRIC_ENABLED] = enabled }
    }

    override suspend fun setTimeout(timeout: AppLockTimeout) {
        dataStore.edit { it[KEY_TIMEOUT] = timeout.name }
    }

    override suspend fun setFlagSecureEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_FLAG_SECURE] = enabled }
    }

    override suspend fun recordFailedAttempt(failedAttempts: Int, lockoutUntilEpochMillis: Long) {
        dataStore.edit { prefs ->
            prefs[KEY_FAILED_ATTEMPTS] = failedAttempts
            prefs[KEY_LOCKOUT_UNTIL] = lockoutUntilEpochMillis
        }
    }

    override suspend fun resetFailedAttempts() {
        dataStore.edit { prefs ->
            prefs[KEY_FAILED_ATTEMPTS] = 0
            prefs[KEY_LOCKOUT_UNTIL] = 0L
        }
    }

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val KEY_BIOMETRIC_ENABLED = booleanPreferencesKey("app_lock_biometric_enabled")
        val KEY_TIMEOUT = stringPreferencesKey("app_lock_timeout")
        val KEY_FLAG_SECURE = booleanPreferencesKey("app_lock_flag_secure")
        val KEY_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        val KEY_PIN_SALT = stringPreferencesKey("app_lock_pin_salt")
        val KEY_KDF_ITERATIONS = intPreferencesKey("app_lock_kdf_iterations")
        val KEY_FAILED_ATTEMPTS = intPreferencesKey("app_lock_failed_attempts")
        val KEY_LOCKOUT_UNTIL = longPreferencesKey("app_lock_lockout_until")
    }
}
