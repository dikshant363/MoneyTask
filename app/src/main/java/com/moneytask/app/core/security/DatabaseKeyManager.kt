package com.moneytask.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Manages the SQLCipher database key using Android Keystore AES-256-GCM wrapping.
 *
 * Security invariants:
 * - Never stores database keys/passwords in DataStore or SharedPreferences.
 * - Wrapped key material lives exclusively in app-private noBackupFilesDir.
 * - Keystore wrapping key is NOT tied to BiometricPrompt authentication so biometric
 *   enrollment changes never lock out the owner's financial database.
 */
class DatabaseKeyManager(
    private val context: Context,
) {
    private val secureRandom = SecureRandom()

    fun getOrCreateDatabasePassphrase(): ByteArray = synchronized(processLock) {
        val keyFile = File(context.noBackupFilesDir, KEY_FILE_NAME)
        if (keyFile.exists()) {
            return@synchronized unwrapKeyFile(keyFile)
        }

        val rawDbKey = ByteArray(DB_KEY_BYTES)
        secureRandom.nextBytes(rawDbKey)
        try {
            val secretKey = getOrCreateWrappingKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(rawDbKey)
            writeWrappedKeyAtomically(keyFile, iv, ciphertext)
            return@synchronized rawDbKey.copyOf()
        } finally {
            rawDbKey.fill(0)
        }
    }

    private fun unwrapKeyFile(keyFile: File): ByteArray {
        val (version, iv, ciphertext) = DataInputStream(keyFile.inputStream().buffered()).use { input ->
            val formatVersion = input.readByte().toInt()
            val ivLength = input.readUnsignedByte()
            val ivBytes = ByteArray(ivLength)
            input.readFully(ivBytes)
            val cipherLength = input.readInt()
            require(cipherLength > 0 && cipherLength <= MAX_CIPHERTEXT_BYTES) {
                "Corrupt wrapped key length"
            }
            val cipherBytes = ByteArray(cipherLength)
            input.readFully(cipherBytes)
            Triple(formatVersion, ivBytes, cipherBytes)
        }

        require(version == FORMAT_VERSION) { "Unsupported wrapped key format version: $version" }
        val secretKey = getOrCreateWrappingKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun writeWrappedKeyAtomically(target: File, iv: ByteArray, ciphertext: ByteArray) {
        val parent = target.parentFile ?: context.noBackupFilesDir
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val payload = ByteArrayOutputStream().use { baos ->
            DataOutputStream(baos).use { out ->
                out.writeByte(FORMAT_VERSION)
                out.writeByte(iv.size)
                out.write(iv)
                out.writeInt(ciphertext.size)
                out.write(ciphertext)
            }
            baos.toByteArray()
        }
        val tempFile = File.createTempFile(KEY_FILE_NAME, ".tmp", parent)
        try {
            FileOutputStream(tempFile).use { fos ->
                fos.write(payload)
                fos.flush()
                fos.fd.sync()
            }
            if (!tempFile.renameTo(target)) {
                throw IOException("Failed to atomically persist wrapped database key")
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private fun getOrCreateWrappingKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) {
            return existing
        }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE,
        )
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUserAuthenticationRequired(false)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private val processLock = Any()
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "moneytask_db_wrapping_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_FILE_NAME = "moneytask_db_key.bin"
        private const val FORMAT_VERSION = 1
        private const val DB_KEY_BYTES = 32
        private const val GCM_TAG_BITS = 128
        private const val MAX_CIPHERTEXT_BYTES = 1024
    }
}
