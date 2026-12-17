package com.moneytask.app.core.security

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricCapability(
    val label: String,
    val detail: String,
    val canPrompt: Boolean,
) {
    AVAILABLE("Ready", "Strong device biometrics (fingerprint or face) available.", true),
    NONE_ENROLLED("Not enrolled", "No biometrics enrolled in Android Settings yet.", false),
    NO_HARDWARE("Unavailable", "This device does not support biometric hardware.", false),
    UNAVAILABLE("Temporarily unavailable", "Biometric hardware is unavailable or locked out.", false),
}

sealed interface BiometricAuthOutcome {
    data object Succeeded : BiometricAuthOutcome
    data class FallbackToPin(val reason: String?) : BiometricAuthOutcome
    data class UnavailableOrLockedOut(val reason: String) : BiometricAuthOutcome
}

interface BiometricAuthenticator {
    fun checkCapability(context: Context): BiometricCapability
    fun authenticate(
        activity: ComponentActivity,
        title: String = "Unlock MoneyTask",
        subtitle: String = "Verify with strong biometrics or use your PIN",
        negativeButtonText: String = "Use PIN",
        onOutcome: (BiometricAuthOutcome) -> Unit,
    ): () -> Unit
}

object AndroidBiometricAuthenticator : BiometricAuthenticator {

    override fun checkCapability(context: Context): BiometricCapability =
        when (BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricCapability.NONE_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED,
            -> BiometricCapability.NO_HARDWARE
            else -> BiometricCapability.UNAVAILABLE
        }

    override fun authenticate(
        activity: ComponentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        onOutcome: (BiometricAuthOutcome) -> Unit,
    ): () -> Unit {
        val fragmentActivity = activity as? FragmentActivity ?: run {
            onOutcome(BiometricAuthOutcome.UnavailableOrLockedOut("Biometric prompt unavailable in current host; enter your PIN."))
            return {}
        }
        val executor = ContextCompat.getMainExecutor(fragmentActivity)
        val prompt = BiometricPrompt(
            fragmentActivity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onOutcome(BiometricAuthOutcome.Succeeded)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val text = errString.toString().takeIf { it.isNotBlank() }
                    when (errorCode) {
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED,
                        -> onOutcome(BiometricAuthOutcome.FallbackToPin(text ?: "Biometric cancelled; enter PIN."))

                        BiometricPrompt.ERROR_LOCKOUT,
                        BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
                        -> onOutcome(BiometricAuthOutcome.UnavailableOrLockedOut("Biometric locked out. Enter your PIN to unlock."))

                        else -> onOutcome(BiometricAuthOutcome.UnavailableOrLockedOut(text ?: "Biometric unavailable. Enter your PIN."))
                    }
                }

                override fun onAuthenticationFailed() {
                    // Android BiometricPrompt manages retry UI internally until success or error callback.
                }
            },
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .setNegativeButtonText(negativeButtonText)
            .build()

        prompt.authenticate(promptInfo)
        return { runCatching { prompt.cancelAuthentication() } }
    }
}
