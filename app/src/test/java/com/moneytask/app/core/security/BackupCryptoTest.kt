package com.moneytask.app.core.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import javax.crypto.AEADBadTagException

class BackupCryptoTest {

    @Test
    fun `v2 encryptWithMetadata and decryptWithHeader round trips with independent passphrase`() {
        val payload = """{"schemaVersion":4,"accounts":[{"name":"HDFC","balancePaise":12500000}]}"""
            .encodeToByteArray()
        val passphrase = "correct-horse-battery-staple".toCharArray()

        val encrypted = BackupCrypto.encryptWithMetadata(
            plaintext = payload,
            passphrase = passphrase,
            createdAtEpochMillis = 1_765_000_000_000L,
            appVersionName = "0.1.0-alpha",
            appVersionCode = 1,
            schemaVersion = 4,
            iterations = 100_000,
        )
        assertFalse(encrypted.bytes.contentEquals(payload))

        val headerOnly = BackupCrypto.inspectHeader(encrypted.bytes)
        assertEquals(BackupCrypto.FORMAT_VERSION_V2, headerOnly.formatVersion)
        assertEquals(4, headerOnly.schemaVersion)
        assertEquals(1_765_000_000_000L, headerOnly.createdAtEpochMillis)
        assertEquals("0.1.0-alpha", headerOnly.appVersionName)
        assertEquals(100_000, headerOnly.kdfIterations)

        val (decodedHeader, decrypted) = BackupCrypto.decryptWithHeader(encrypted.bytes, passphrase)
        assertEquals(headerOnly, decodedHeader)
        assertArrayEquals(payload, decrypted)
    }

    @Test
    fun `legacy v1 container remains decryptable for backward compatibility`() {
        val payload = "legacy-v1-payload".encodeToByteArray()
        val passphrase = "legacy-passphrase-123".toCharArray()
        val iterations = 100_000
        val salt = ByteArray(16) { (it + 1).toByte() }
        val iv = ByteArray(12) { (it + 2).toByte() }

        val spec = javax.crypto.spec.PBEKeySpec(passphrase, salt, iterations, 256)
        val key = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            javax.crypto.Cipher.ENCRYPT_MODE,
            javax.crypto.spec.SecretKeySpec(key, "AES"),
            javax.crypto.spec.GCMParameterSpec(128, iv),
        )
        val ciphertext = cipher.doFinal(payload)
        val v1Bytes = ByteBuffer.allocate(4 + 1 + 4 + 16 + 12 + ciphertext.size)
            .putInt(BackupCrypto.MAGIC)
            .put(BackupCrypto.FORMAT_VERSION_V1.toByte())
            .putInt(iterations)
            .put(salt)
            .put(iv)
            .put(ciphertext)
            .array()

        val (header, decrypted) = BackupCrypto.decryptWithHeader(v1Bytes, passphrase)
        assertEquals(BackupCrypto.FORMAT_VERSION_V1, header.formatVersion)
        assertArrayEquals(payload, decrypted)
    }

    @Test
    fun `wrong passphrase and empty passphrase are rejected`() {
        val payload = "sensitive-ledger-data".encodeToByteArray()
        val encrypted = BackupCrypto.encrypt(payload, "right-passphrase".toCharArray(), iterations = 100_000)

        assertThrows(AEADBadTagException::class.java) {
            BackupCrypto.decrypt(encrypted, "wrong-passphrase".toCharArray())
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.decrypt(encrypted, CharArray(0))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupCrypto.encrypt(payload, CharArray(0), iterations = 100_000)
        }
        assertNotNull(BackupCrypto.validateCreationPassphrase("short".toCharArray(), "short".toCharArray()))
        assertNotNull(BackupCrypto.validateCreationPassphrase("longenough1".toCharArray(), "longenough2".toCharArray()))
        assertNull(BackupCrypto.validateCreationPassphrase("longenough1".toCharArray(), "longenough1".toCharArray()))
    }

    @Test
    fun `tampered ciphertext tag header metadata salt or nonce fail authentication`() {
        val payload = "sensitive-ledger-data-payload".encodeToByteArray()
        val passphrase = "right-passphrase".toCharArray()
        val base = BackupCrypto.encryptWithMetadata(
            plaintext = payload,
            passphrase = passphrase,
            createdAtEpochMillis = 1_765_000_000_000L,
            appVersionName = "0.1.0-alpha",
            appVersionCode = 1,
            schemaVersion = 4,
            iterations = 100_000,
        ).bytes

        // 1. Tamper GCM auth tag (last byte)
        val badTag = base.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 0xFF).toByte() }
        assertThrows(AEADBadTagException::class.java) { BackupCrypto.decrypt(badTag, passphrase) }

        // 2. Tamper ciphertext body
        val badCipher = base.copyOf().apply { this[size - 20] = (this[size - 20].toInt() xor 0x01).toByte() }
        assertThrows(AEADBadTagException::class.java) { BackupCrypto.decrypt(badCipher, passphrase) }

        // 3. Tamper unencrypted JSON metadata covered by GCM AAD (schemaVersion digit)
        val badHeader = base.copyOf()
        val metaLen = ByteBuffer.wrap(badHeader).apply { position(5) }.int
        val metaStr = badHeader.copyOfRange(9, 9 + metaLen).decodeToString()
        val mutatedMeta = metaStr.replace("\"schemaVersion\":4", "\"schemaVersion\":3").encodeToByteArray()
        assertEquals(metaLen, mutatedMeta.size)
        System.arraycopy(mutatedMeta, 0, badHeader, 9, metaLen)
        assertThrows(AEADBadTagException::class.java) { BackupCrypto.decrypt(badHeader, passphrase) }

        // 4. Tamper salt / IV bytes covered by GCM AAD
        val badSalt = base.copyOf().apply { this[9 + metaLen + 1] = (this[9 + metaLen + 1].toInt() xor 0x55).toByte() }
        assertThrows(AEADBadTagException::class.java) { BackupCrypto.decrypt(badSalt, passphrase) }
        val badIv = base.copyOf().apply { this[9 + metaLen + 16 + 1] = (this[9 + metaLen + 16 + 1].toInt() xor 0x55).toByte() }
        assertThrows(AEADBadTagException::class.java) { BackupCrypto.decrypt(badIv, passphrase) }
    }

    @Test
    fun `invalid signature truncated oversized and unsupported future version fail safely`() {
        val valid = BackupCrypto.encrypt("data".encodeToByteArray(), "right-passphrase".toCharArray(), iterations = 100_000)

        // Wrong magic signature
        val badMagic = valid.copyOf().apply { this[0] = 'X'.code.toByte() }
        assertThrows(IllegalArgumentException::class.java) { BackupCrypto.inspectHeader(badMagic) }

        // Unsupported future version
        val futureVersion = valid.copyOf().apply { this[4] = 99.toByte() }
        assertThrows(IllegalArgumentException::class.java) { BackupCrypto.inspectHeader(futureVersion) }

        // Truncated container
        val truncated = valid.copyOfRange(0, 12)
        assertThrows(IllegalArgumentException::class.java) { BackupCrypto.inspectHeader(truncated) }

        // Empty container
        assertThrows(IllegalArgumentException::class.java) { BackupCrypto.inspectHeader(ByteArray(0)) }

        // Repeated backup encryption produces unique salt + IV + container bytes
        val second = BackupCrypto.encrypt("data".encodeToByteArray(), "right-passphrase".toCharArray(), iterations = 100_000)
        assertFalse(valid.contentEquals(second))
        assertTrue(BackupCrypto.decrypt(second, "right-passphrase".toCharArray()).contentEquals("data".encodeToByteArray()))
    }
}
