package com.moneytask.app.core.security

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import javax.crypto.AEADBadTagException

class BackupCryptoTest {

    @Test
    fun `encrypt and decrypt round trips with independent recovery passphrase`() {
        val payload = """{"schemaVersion":1,"accounts":[{"name":"HDFC","openingPaise":12500000}]}"""
            .encodeToByteArray()
        val passphrase = "correct-horse-battery-staple".toCharArray()

        val encrypted = BackupCrypto.encrypt(payload, passphrase, iterations = 100_000)
        assertFalse(encrypted.contentEquals(payload))

        val decrypted = BackupCrypto.decrypt(encrypted, passphrase)
        assertArrayEquals(payload, decrypted)
    }

    @Test
    fun `wrong passphrase fails GCM authentication`() {
        val payload = "sensitive-ledger-data".encodeToByteArray()
        val encrypted = BackupCrypto.encrypt(payload, "right-passphrase".toCharArray(), iterations = 100_000)

        assertThrows(AEADBadTagException::class.java) {
            BackupCrypto.decrypt(encrypted, "wrong-passphrase".toCharArray())
        }
    }

    @Test
    fun `tampered ciphertext fails GCM authentication`() {
        val payload = "sensitive-ledger-data".encodeToByteArray()
        val encrypted = BackupCrypto.encrypt(payload, "right-passphrase".toCharArray(), iterations = 100_000)
        encrypted[encrypted.lastIndex] = (encrypted[encrypted.lastIndex].toInt() xor 0xFF).toByte()

        assertThrows(AEADBadTagException::class.java) {
            BackupCrypto.decrypt(encrypted, "right-passphrase".toCharArray())
        }
    }
}
