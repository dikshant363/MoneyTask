package com.moneytask.app.core.security

import com.moneytask.app.domain.model.BackupContainerHeader
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase-based AES-256-GCM authenticated encryption for user-controlled local `.mtbackup` files.
 * Completely independent of Android Keystore so encrypted backups can restore onto any device.
 *
 * Container v2 binds the entire unencrypted metadata header + salt + IV via GCM AAD
 * so header/version/KDF tampering fails authentication cleanly.
 */
object BackupCrypto {

    const val MAGIC = 0x4D54424B // "MTBK"
    const val FORMAT_VERSION_V1 = 1
    const val FORMAT_VERSION_V2 = 2
    const val MAX_CONTAINER_BYTES = 50 * 1024 * 1024 // 50 MiB safety cap
    const val MIN_PASSPHRASE_LENGTH = 8
    const val CIPHER_IDENTIFIER = "AES-256-GCM"
    const val KDF_IDENTIFIER = "PBKDF2-HMAC-SHA256"

    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = 16
    private const val DEFAULT_ITERATIONS = 210_000
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    private const val MAX_HEADER_JSON_BYTES = 16_384

    private val secureRandom = SecureRandom()
    private val headerJson = Json { ignoreUnknownKeys = false }

    data class EncryptedContainer(
        val bytes: ByteArray,
        val header: BackupContainerHeader,
    )

    fun validateCreationPassphrase(
        passphrase: CharArray,
        confirmPassphrase: CharArray,
    ): String? = when {
        passphrase.isEmpty() -> "Recovery passphrase is required"
        passphrase.size < MIN_PASSPHRASE_LENGTH ->
            "Recovery passphrase must be at least $MIN_PASSPHRASE_LENGTH characters"
        !passphrase.contentEquals(confirmPassphrase) -> "Recovery passphrases do not match"
        else -> null
    }

    fun encrypt(
        plaintext: ByteArray,
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS,
    ): ByteArray = encryptWithMetadata(
        plaintext = plaintext,
        passphrase = passphrase,
        createdAtEpochMillis = 0L,
        appVersionName = "0.1.0-alpha",
        appVersionCode = 1,
        schemaVersion = 4,
        iterations = iterations,
    ).bytes

    fun encryptWithMetadata(
        plaintext: ByteArray,
        passphrase: CharArray,
        createdAtEpochMillis: Long,
        appVersionName: String,
        appVersionCode: Int,
        schemaVersion: Int,
        iterations: Int = DEFAULT_ITERATIONS,
    ): EncryptedContainer {
        require(passphrase.isNotEmpty()) { "Recovery passphrase must not be empty" }
        require(iterations in 100_000..5_000_000) { "KDF iterations out of safe bounds" }

        val header = BackupContainerHeader(
            formatVersion = FORMAT_VERSION_V2,
            createdAtEpochMillis = createdAtEpochMillis,
            appVersionName = appVersionName,
            appVersionCode = appVersionCode,
            schemaVersion = schemaVersion,
            cipherAlgorithm = CIPHER_IDENTIFIER,
            kdfAlgorithm = KDF_IDENTIFIER,
            kdfIterations = iterations,
        )

        val metaBytes = buildJsonObject {
            put("formatVersion", header.formatVersion)
            put("createdAtEpochMillis", header.createdAtEpochMillis)
            put("appVersionName", header.appVersionName)
            put("appVersionCode", header.appVersionCode)
            put("schemaVersion", header.schemaVersion)
            put("cipherAlgorithm", header.cipherAlgorithm)
            put("kdfAlgorithm", header.kdfAlgorithm)
            put("kdfIterations", header.kdfIterations)
        }.toString().encodeToByteArray()
        require(metaBytes.size in 1..MAX_HEADER_JSON_BYTES) { "Header metadata size out of bounds" }

        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }

        val prefixSize = 4 + 1 + 4 + metaBytes.size + SALT_BYTES + IV_BYTES
        val aad = ByteBuffer.allocate(prefixSize)
            .putInt(MAGIC)
            .put(FORMAT_VERSION_V2.toByte())
            .putInt(metaBytes.size)
            .put(metaBytes)
            .put(salt)
            .put(iv)
            .array()

        val keyBytes = deriveKey(passphrase, salt, iterations)
        return try {
            val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            val ciphertext = cipher.doFinal(plaintext)
            val containerBytes = ByteArray(aad.size + ciphertext.size)
            System.arraycopy(aad, 0, containerBytes, 0, aad.size)
            System.arraycopy(ciphertext, 0, containerBytes, aad.size, ciphertext.size)
            require(containerBytes.size <= MAX_CONTAINER_BYTES) { "Backup container exceeds maximum allowed size" }
            EncryptedContainer(bytes = containerBytes, header = header)
        } finally {
            keyBytes.fill(0)
        }
    }

    fun inspectHeader(encryptedContainer: ByteArray): BackupContainerHeader {
        require(encryptedContainer.isNotEmpty() && encryptedContainer.size <= MAX_CONTAINER_BYTES) {
            "Backup file size is empty or exceeds ${MAX_CONTAINER_BYTES / (1024 * 1024)} MiB limit"
        }
        require(encryptedContainer.size >= 5) { "Backup file is too short or corrupted" }

        val buffer = ByteBuffer.wrap(encryptedContainer)
        val magic = buffer.getInt()
        require(magic == MAGIC) { "Invalid backup file signature (not an .mtbackup archive)" }

        val version = buffer.get().toInt() and 0xFF
        return when (version) {
            FORMAT_VERSION_V1 -> {
                val minV1Size = 4 + 1 + 4 + SALT_BYTES + IV_BYTES + GCM_TAG_BYTES
                require(encryptedContainer.size > minV1Size) { "Backup file is truncated or corrupted" }
                val iterations = buffer.getInt()
                require(iterations in 100_000..5_000_000) { "Unsupported KDF iteration count: $iterations" }
                BackupContainerHeader(
                    formatVersion = FORMAT_VERSION_V1,
                    createdAtEpochMillis = 0L,
                    appVersionName = "legacy",
                    appVersionCode = 1,
                    schemaVersion = 4,
                    cipherAlgorithm = CIPHER_IDENTIFIER,
                    kdfAlgorithm = KDF_IDENTIFIER,
                    kdfIterations = iterations,
                )
            }

            FORMAT_VERSION_V2 -> {
                require(buffer.remaining() >= 4) { "Corrupted v2 backup header" }
                val metaLength = buffer.getInt()
                require(metaLength in 1..MAX_HEADER_JSON_BYTES) { "Invalid backup metadata length: $metaLength" }
                val minV2Total = 4 + 1 + 4 + metaLength + SALT_BYTES + IV_BYTES + GCM_TAG_BYTES
                require(encryptedContainer.size > minV2Total) { "Backup file is truncated or corrupted" }
                val metaBytes = ByteArray(metaLength).also { buffer.get(it) }
                val root = headerJson.parseToJsonElement(metaBytes.decodeToString()).jsonObject
                val parsedFormatVersion = root.getValue("formatVersion").jsonPrimitive.int
                val createdAt = root.getValue("createdAtEpochMillis").jsonPrimitive.long
                val appVersionName = root.getValue("appVersionName").jsonPrimitive.content
                val appVersionCode = root.getValue("appVersionCode").jsonPrimitive.int
                val schemaVersion = root.getValue("schemaVersion").jsonPrimitive.int
                val cipherAlg = root.getValue("cipherAlgorithm").jsonPrimitive.content
                val kdfAlg = root.getValue("kdfAlgorithm").jsonPrimitive.content
                val kdfIterations = root.getValue("kdfIterations").jsonPrimitive.int

                require(parsedFormatVersion == FORMAT_VERSION_V2) { "Mismatched backup header version" }
                require(cipherAlg == CIPHER_IDENTIFIER) { "Unsupported cipher algorithm: $cipherAlg" }
                require(kdfAlg == KDF_IDENTIFIER) { "Unsupported key derivation algorithm: $kdfAlg" }
                require(kdfIterations in 100_000..5_000_000) { "Unsupported KDF iteration count: $kdfIterations" }
                require(schemaVersion > 0) { "Invalid backup schema version: $schemaVersion" }

                BackupContainerHeader(
                    formatVersion = parsedFormatVersion,
                    createdAtEpochMillis = createdAt,
                    appVersionName = appVersionName,
                    appVersionCode = appVersionCode,
                    schemaVersion = schemaVersion,
                    cipherAlgorithm = cipherAlg,
                    kdfAlgorithm = kdfAlg,
                    kdfIterations = kdfIterations,
                )
            }

            else -> throw IllegalArgumentException("Unsupported backup format version: $version")
        }
    }

    fun decrypt(
        encryptedContainer: ByteArray,
        passphrase: CharArray,
    ): ByteArray = decryptWithHeader(encryptedContainer, passphrase).second

    fun decryptWithHeader(
        encryptedContainer: ByteArray,
        passphrase: CharArray,
    ): Pair<BackupContainerHeader, ByteArray> {
        require(passphrase.isNotEmpty()) { "Recovery passphrase must not be empty" }
        val header = inspectHeader(encryptedContainer)
        val buffer = ByteBuffer.wrap(encryptedContainer)
        buffer.getInt() // magic
        val version = buffer.get().toInt() and 0xFF

        return when (version) {
            FORMAT_VERSION_V1 -> {
                val iterations = buffer.getInt()
                val salt = ByteArray(SALT_BYTES).also { buffer.get(it) }
                val iv = ByteArray(IV_BYTES).also { buffer.get(it) }
                val ciphertext = ByteArray(buffer.remaining()).also { buffer.get(it) }
                val keyBytes = deriveKey(passphrase, salt, iterations)
                try {
                    val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
                    header to cipher.doFinal(ciphertext)
                } finally {
                    keyBytes.fill(0)
                }
            }

            FORMAT_VERSION_V2 -> {
                val metaLength = buffer.getInt()
                buffer.position(buffer.position() + metaLength)
                val salt = ByteArray(SALT_BYTES).also { buffer.get(it) }
                val iv = ByteArray(IV_BYTES).also { buffer.get(it) }
                val aadLength = 4 + 1 + 4 + metaLength + SALT_BYTES + IV_BYTES
                val aad = encryptedContainer.copyOfRange(0, aadLength)
                val ciphertext = ByteArray(buffer.remaining()).also { buffer.get(it) }
                val keyBytes = deriveKey(passphrase, salt, header.kdfIterations)
                try {
                    val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
                    cipher.updateAAD(aad)
                    header to cipher.doFinal(ciphertext)
                } finally {
                    keyBytes.fill(0)
                }
            }

            else -> throw IllegalArgumentException("Unsupported backup format version: $version")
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
