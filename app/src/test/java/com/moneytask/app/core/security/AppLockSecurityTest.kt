package com.moneytask.app.core.security

import com.moneytask.app.core.common.AppResult
import com.moneytask.app.core.common.ClockProvider
import com.moneytask.app.core.common.DispatcherProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppLockSecurityTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }

    private class MutableClock(var millis: Long = 1_766_000_000_000L) : ClockProvider {
        override fun nowInstant(): Instant = Instant.ofEpochMilli(millis)
        override fun today(): LocalDate = LocalDate.of(2026, 12, 17)
        override fun zoneId(): ZoneId = ZoneId.of("Asia/Kolkata")
    }

    private class InMemoryAppLockRepo(initial: AppLockSettings = AppLockSettings()) : AppLockRepository {
        private val flow = MutableStateFlow(initial)
        override fun observeSettings(): Flow<AppLockSettings> = flow
        override suspend fun getSettings(): AppLockSettings = flow.value
        override suspend fun saveEnabledWithPin(
            verifier: PinHasher.DerivedPinVerifier,
            biometricEnabled: Boolean,
            timeout: AppLockTimeout,
            flagSecureEnabled: Boolean,
        ) {
            flow.value = flow.value.copy(
                isEnabled = true,
                biometricEnabled = biometricEnabled,
                timeout = timeout,
                flagSecureEnabled = flagSecureEnabled,
                pinHashBase64 = verifier.hashBase64,
                pinSaltBase64 = verifier.saltBase64,
                kdfIterations = verifier.iterations,
                failedAttempts = 0,
                lockoutUntilEpochMillis = 0L,
            )
        }

        override suspend fun updatePin(verifier: PinHasher.DerivedPinVerifier) {
            flow.value = flow.value.copy(
                pinHashBase64 = verifier.hashBase64,
                pinSaltBase64 = verifier.saltBase64,
                kdfIterations = verifier.iterations,
                failedAttempts = 0,
                lockoutUntilEpochMillis = 0L,
            )
        }

        override suspend fun disableAppLock() {
            flow.value = flow.value.copy(
                isEnabled = false,
                biometricEnabled = false,
                pinHashBase64 = null,
                pinSaltBase64 = null,
                failedAttempts = 0,
                lockoutUntilEpochMillis = 0L,
            )
        }

        override suspend fun setBiometricEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(biometricEnabled = enabled)
        }

        override suspend fun setTimeout(timeout: AppLockTimeout) {
            flow.value = flow.value.copy(timeout = timeout)
        }

        override suspend fun setFlagSecureEnabled(enabled: Boolean) {
            flow.value = flow.value.copy(flagSecureEnabled = enabled)
        }

        override suspend fun recordFailedAttempt(failedAttempts: Int, lockoutUntilEpochMillis: Long) {
            flow.value = flow.value.copy(failedAttempts = failedAttempts, lockoutUntilEpochMillis = lockoutUntilEpochMillis)
        }

        override suspend fun resetFailedAttempts() {
            flow.value = flow.value.copy(failedAttempts = 0, lockoutUntilEpochMillis = 0L)
        }
    }

    @Test
    fun `pin hasher validates length generates unique salts and verifies constant time`() {
        assertNotNull(PinHasher.validateNewPin("1234".toCharArray(), "1234".toCharArray()))
        assertNotNull(PinHasher.validateNewPin("123456789".toCharArray(), "123456789".toCharArray()))
        assertNotNull(PinHasher.validateNewPin("12ab56".toCharArray(), "12ab56".toCharArray()))
        assertNotNull(PinHasher.validateNewPin("123456".toCharArray(), "654321".toCharArray()))
        assertNull(PinHasher.validateNewPin("135790".toCharArray(), "135790".toCharArray()))

        val v1 = PinHasher.hashPin("135790".toCharArray(), iterations = 100_000)
        val v2 = PinHasher.hashPin("135790".toCharArray(), iterations = 100_000)
        assertNotEquals(v1.saltBase64, v2.saltBase64)
        assertNotEquals(v1.hashBase64, v2.hashBase64)
        assertFalse(v1.hashBase64.contains("135790"))

        assertTrue(PinHasher.verifyPin("135790".toCharArray(), v1.hashBase64, v1.saltBase64, v1.iterations))
        assertFalse(PinHasher.verifyPin("135791".toCharArray(), v1.hashBase64, v1.saltBase64, v1.iterations))
        assertFalse(PinHasher.verifyPin("135790".toCharArray(), "not-base64!", v1.saltBase64, v1.iterations))
    }

    @Test
    fun `applock manager enforces startup lock throttling backoff across restarts pin change and disable`() = runTest {
        val clock = MutableClock()
        val repo = InMemoryAppLockRepo()
        val manager = AppLockManager(repo, clock, dispatchers, kdfIterations = 100_000)
        manager.initialize()
        assertFalse(manager.state.value.isEnabled)
        assertFalse(manager.state.value.isLocked)

        assertTrue(
            manager.setupPinAndEnable("135790".toCharArray(), "135790".toCharArray(), enableBiometric = true) is AppResult.Success,
        )
        assertTrue(manager.state.value.isEnabled)
        assertFalse(manager.state.value.isLocked)

        // Fresh manager instance simulates process restart: must boot locked
        val restarted = AppLockManager(repo, clock, dispatchers, kdfIterations = 100_000)
        restarted.initialize()
        assertTrue(restarted.state.value.isEnabled)
        assertTrue(restarted.state.value.isLocked)

        // 4 failed attempts -> still allowed; 5th failed attempt triggers 30s lockout
        repeat(4) {
            val res = restarted.verifyPin("000000".toCharArray())
            assertEquals(false, (res as AppResult.Success).value)
        }
        val fifth = restarted.verifyPin("000000".toCharArray())
        assertEquals(false, (fifth as AppResult.Success).value)
        assertEquals(5, restarted.state.value.failedAttempts)
        assertEquals(30L, restarted.state.value.lockoutRemainingSeconds(clock.nowEpochMillis()))

        // Valid PIN blocked during cooldown even after another restart
        val restartedDuringLockout = AppLockManager(repo, clock, dispatchers, kdfIterations = 100_000)
        restartedDuringLockout.initialize()
        assertTrue(restartedDuringLockout.verifyPin("135790".toCharArray()) is AppResult.Error)
        assertTrue(restartedDuringLockout.state.value.isLocked)

        // Advance past 30s cooldown -> valid PIN unlocks and resets failure counter
        clock.millis += 31_000L
        val unlocked = restartedDuringLockout.verifyPin("135790".toCharArray())
        assertEquals(true, (unlocked as AppResult.Success).value)
        assertFalse(restartedDuringLockout.state.value.isLocked)
        assertEquals(0, restartedDuringLockout.state.value.failedAttempts)

        // Change PIN requires current PIN; old PIN rejected afterward
        assertTrue(
            restartedDuringLockout.changePin("999999".toCharArray(), "246810".toCharArray(), "246810".toCharArray()) is AppResult.Error,
        )
        assertTrue(
            restartedDuringLockout.changePin("135790".toCharArray(), "246810".toCharArray(), "246810".toCharArray()) is AppResult.Success,
        )
        restartedDuringLockout.lockNow()
        assertEquals(false, (restartedDuringLockout.verifyPin("135790".toCharArray()) as AppResult.Success).value)
        assertEquals(true, (restartedDuringLockout.verifyPin("246810".toCharArray()) as AppResult.Success).value)

        // Disable requires current PIN and removes stored PIN verifier
        assertTrue(restartedDuringLockout.disableAppLock("135790".toCharArray()) is AppResult.Error)
        assertTrue(restartedDuringLockout.disableAppLock("246810".toCharArray()) is AppResult.Success)
        assertFalse(restartedDuringLockout.state.value.isEnabled)
        assertNull(repo.getSettings().pinHashBase64)
        assertNull(repo.getSettings().pinSaltBase64)
    }

    @Test
    fun `lifecycle timeout config change and stale biometric callbacks behave securely`() = runTest {
        val clock = MutableClock()
        val repo = InMemoryAppLockRepo()
        val manager = AppLockManager(repo, clock, dispatchers, kdfIterations = 100_000)
        manager.initialize()
        manager.setupPinAndEnable("135790".toCharArray(), "135790".toCharArray(), enableBiometric = true)
        manager.setTimeout(AppLockTimeout.THIRTY_SECONDS)

        // Configuration change (rotation) must not lock
        manager.onAppBackgrounded(isChangingConfigurations = true)
        clock.millis += 120_000L
        manager.onAppForegrounded()
        assertFalse(manager.state.value.isLocked)

        // Real background < 30s stays unlocked
        manager.onAppBackgrounded(isChangingConfigurations = false)
        clock.millis += 15_000L
        manager.onAppForegrounded()
        assertFalse(manager.state.value.isLocked)

        // Real background >= 30s locks cleanly
        manager.onAppBackgrounded(isChangingConfigurations = false)
        clock.millis += 30_000L
        manager.onAppForegrounded()
        assertTrue(manager.state.value.isLocked)

        // Stale biometric challenge must be rejected after session invalidation
        val staleChallenge = manager.beginBiometricChallenge()!!
        manager.onBiometricOutcome(staleChallenge, BiometricAuthOutcome.FallbackToPin("User cancelled"))
        assertTrue(manager.state.value.isLocked)

        // New lock invalidates staleChallenge
        manager.lockNow()
        manager.onBiometricOutcome(staleChallenge, BiometricAuthOutcome.Succeeded)
        assertTrue(manager.state.value.isLocked)

        val validChallenge = manager.beginBiometricChallenge()!!
        manager.onBiometricOutcome(validChallenge, BiometricAuthOutcome.Succeeded)
        assertFalse(manager.state.value.isLocked)
    }
}
