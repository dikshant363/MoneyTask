package com.moneytask.app.core.security

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase-based AES-256-GCM authenticated encryption for user-controlled local backups.
 * Completely independent of Android Keystore so backups can restore onto any device.
 */
object BackupCrypto {

    private const val MAGIC = 0x4D54424B // "MTBK"
    private const val FORMAT_VERSION = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val DEFAULT_ITERATIONS = 210_000
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"

    private val secureRandom = SecureRandom()

    fun encrypt(
        plaintext: ByteArray,
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
    ): ByteArray {
        require(passphrase.isNotEmpty()) { "Recovery passphrase must not be empty" }
        require(iterations >= 100_000) { "KDF iterations too low" }

        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val keyBytes = deriveKey(passphrase, salt, iterations)

        return try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            val ciphertext = cipher.doFinal(plaintext)

            ByteBuffer.allocate(4 + 1 + 4 + SALT_BYTES + IV_BYTES + ciphertext.size)
                .putInt(MAGIC)
                .put(FORMAT_VERSION.toByte())
                .putInt(iterations)
                .put(salt)
                .put(iv)
                .put(ciphertext)
                .array()
        } finally {
            keyBytes.fill(0)
        }
    }

    fun decrypt(
        encryptedContainer: ByteArray,
        passphrase: CharArray,
    ): ByteArray {
        require(passphrase.isNotEmpty()) { "Recovery passphrase must not be empty" }
        val headerSize = 4 + 1 + 4 + SALT_BYTES + IV_BYTES
        require(encryptedContainer.size > headerSize) { "Backup file is too short or corrupted" }

        val buffer = ByteBuffer.wrap(encryptedContainer)
        val magic = buffer.getInt()
        require(magic == MAGIC) { "Invalid backup file magic header" }

        val version = buffer.get().toInt()
        require(version == FORMAT_VERSION) { "Unsupported backup format version: $version" }

        val iterations = buffer.getInt()
        require(iterations in 100_000..5_000_000) { "Unsupported KDF iteration count" }

        val salt = ByteArray(SALT_BYTES).also { buffer.get(it) }
        val iv = ByteArray(IV_BYTES).also { buffer.get(it) }
        val ciphertext = ByteArray(buffer.remaining()).also { buffer.get(it) }

        val keyBytes = deriveKey(passphrase, salt, iterations)
        return try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ciphertext)
        } finally {
            keyBytes.fill(0)
        }
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
