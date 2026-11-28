package com.example.rust

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SolPayCryptoEngineTest {

    @Test
    fun `ed25519 keygen sign and verify roundtrip`() {
        val secret64 = SolPayCryptoEngine.generateKeypair64()
        assertEquals(64, secret64.size)

        val derivedPub = SolPayCryptoEngine.derivePublicKey(secret64)
        assertArrayEquals(secret64.copyOfRange(32, 64), derivedPub)

        val msg = "solpay-rust-jni-test-message".toByteArray()
        val sig = SolPayCryptoEngine.signEd25519(secret64, msg)
        assertEquals(64, sig.size)
        assertTrue(SolPayCryptoEngine.verifyEd25519(derivedPub, msg, sig))
        assertFalse(SolPayCryptoEngine.verifyEd25519(derivedPub, "tampered".toByteArray(), sig))
    }

    @Test
    fun `vault encrypt and decrypt roundtrip rejects wrong password`() {
        val secret64 = SolPayCryptoEngine.generateKeypair64()
        val salt = ByteArray(16) { 0x1A }
        val iv = ByteArray(12) { 0x2B }

        val ciphertext = SolPayCryptoEngine.encryptVaultKey(
            secretKey64 = secret64,
            password = "HackathonPass!2026",
            salt = salt,
            iv = iv,
            iterations = 200_000
        )
        val decrypted = SolPayCryptoEngine.decryptVaultKey(
            ciphertext = ciphertext,
            password = "HackathonPass!2026",
            salt = salt,
            iv = iv,
            iterations = 200_000
        )
        assertArrayEquals(secret64, decrypted)

        var rejected = false
        try {
            SolPayCryptoEngine.decryptVaultKey(
                ciphertext = ciphertext,
                password = "WrongPassword!",
                salt = salt,
                iv = iv,
                iterations = 200_000
            )
        } catch (_: Exception) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun `payment code sha256 hash matches expected format`() {
        val digest = SolPayCryptoEngine.hashPaymentCode("pay-100", "48291")
        assertEquals(64, digest.length)
        assertEquals(digest, SolPayCryptoEngine.hashPaymentCode("pay-100", " 48291 "))
    }
}
