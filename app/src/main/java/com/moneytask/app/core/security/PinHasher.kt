package com.moneytask.app.core.security

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Salted PBKDF2-HMAC-SHA256 verifier for MoneyTask App Lock PINs.
 *
 * Security invariants:
 * - Never stores raw PINs or derives SQLCipher database keys from PINs.
 * - Requires 6-to-8 numeric digits (100x-10,000x larger keyspace than a 4-digit PIN).
 * - Uses fresh 16-byte SecureRandom salt per PIN setup/change and constant-time comparison.
 */
object PinHasher {

    const val MIN_PIN_LENGTH = 6
    const val MAX_PIN_LENGTH = 8
    const val DEFAULT_ITERATIONS = 210_000

    private const val SALT_BYTES = 16
    private const val HASH_BITS = 256
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private val secureRandom = SecureRandom()

    data class DerivedPinVerifier(
        val hashBase64: String,
        val saltBase64: String,
        val iterations: Int,
    )

    fun validateNewPin(pin: CharArray, confirmPin: CharArray): String? = when {
        pin.isEmpty() -> "PIN is required"
        pin.any { !it.isDigit() } -> "PIN must contain digits only"
        pin.size !in MIN_PIN_LENGTH..MAX_PIN_LENGTH ->
            "PIN must be $MIN_PIN_LENGTH to $MAX_PIN_LENGTH digits for strong protection"
        !pin.contentEquals(confirmPin) -> "PINs do not match"
        else -> null
    }

    fun hashPin(
        pin: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
    ): DerivedPinVerifier {
        require(pin.size in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }) {
            "PIN must be $MIN_PIN_LENGTH to $MAX_PIN_LENGTH numeric digits"
        }
        require(iterations in 100_000..5_000_000) { "KDF iterations out of safe bounds" }

        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val hash = pbkdf2(pin, salt, iterations)
        return try {
            DerivedPinVerifier(
                hashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP),
                saltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
                iterations = iterations,
            )
        } finally {
            hash.fill(0)
        }
    }

    fun verifyPin(
        candidatePin: CharArray,
        storedHashBase64: String?,
        storedSaltBase64: String?,
        iterations: Int,
    ): Boolean {
        if (candidatePin.isEmpty() || storedHashBase64.isNullOrBlank() || storedSaltBase64.isNullOrBlank()) {
            return false
        }
        if (candidatePin.any { !it.isDigit() } || candidatePin.size !in MIN_PIN_LENGTH..MAX_PIN_LENGTH) {
            return false
        }
        if (iterations !in 100_000..5_000_000) {
            return false
        }

        val expectedHash = try {
            Base64.decode(storedHashBase64, Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            return false
        }
        val salt = try {
            Base64.decode(storedSaltBase64, Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            return false
        }
        if (salt.size != SALT_BYTES || expectedHash.size != HASH_BITS / 8) {
            return false
        }

        val candidateHash = pbkdf2(candidatePin, salt, iterations)
        return try {
            MessageDigest.isEqual(expectedHash, candidateHash)
        } finally {
            candidateHash.fill(0)
        }
    }

    private fun pbkdf2(pin: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin, salt, iterations, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
