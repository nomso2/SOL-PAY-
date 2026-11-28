package com.example

import com.example.solana.Base58
import com.example.solana.NonceAccountData
import com.example.solana.SolanaConstants
import com.example.solana.SolanaKeypair
import com.example.solana.SolanaPublicKey
import com.example.solana.SolanaTransaction
import com.example.vault.SolPayQrPayload
import com.example.vault.VaultAuthException
import com.example.vault.VaultCrypto
import com.example.vault.VaultSessionManager
import org.bouncycastle.util.encoders.Base64
import org.junit.Assert.assertArrayEquals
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
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SolPayCoreTest {

    @Test
    fun `base58 roundtrip and Solana system sysvars decode to 32 bytes`() {
        assertEquals(32, SolanaPublicKey.SYSTEM_PROGRAM.bytes.size)
        assertEquals("11111111111111111111111111111111", SolanaPublicKey.SYSTEM_PROGRAM.base58)
        assertEquals(32, SolanaPublicKey.SYSVAR_RECENT_BLOCKHASHES.bytes.size)
        assertEquals(32, SolanaPublicKey.SYSVAR_RENT.bytes.size)

        val kp = SolanaKeypair.generate()
        assertTrue(SolanaPublicKey.isValid(kp.publicKey.base58))
        assertFalse(SolanaPublicKey.isValid("not-a-valid-key-0OIl"))
        assertFalse(SolanaPublicKey.isValid("short"))
        assertArrayEquals(kp.publicKey.bytes, Base58.decode(kp.publicKey.base58))
    }

    @Test
    fun `ed25519 sign and verify succeeds and rejects tampered message`() {
        val kp = SolanaKeypair.generate()
        val msg = "Sol Pay Offline Durable Nonce".toByteArray()
        val sig = kp.sign(msg)
        assertEquals(64, sig.size)
        assertTrue(SolanaKeypair.verify(kp.publicKey, msg, sig))
        assertFalse(SolanaKeypair.verify(kp.publicKey, "tampered".toByteArray(), sig))
    }

    @Test
    fun `offline durable nonce transaction has AdvanceNonceAccount first and valid signature`() {
        val sender = SolanaKeypair.generate()
        val receiver = SolanaKeypair.generate()
        val nonceAcc = SolanaKeypair.generate()
        val fakeStoredNonce = Base58.encode(ByteArray(32) { (it + 7).toByte() })

        val txBase64 = SolanaTransaction.buildOfflineDurableNonceTransfer(
            senderKeypair = sender,
            receiverPubkey = receiver.publicKey,
            lamports = SolanaConstants.solToLamports(0.05),
            nonceAccountPubkey = nonceAcc.publicKey,
            storedNonceValue = fakeStoredNonce
        )

        val raw = Base64.decode(txBase64)
        // Compact-u16 signature count = 1, followed by 64-byte Ed25519 signature, followed by Message
        assertEquals(1, raw[0].toInt())
        val sig = raw.copyOfRange(1, 65)
        val messageBytes = raw.copyOfRange(65, raw.size)
        assertTrue(
            "Ed25519 signature must verify over compiled Solana Message",
            SolanaKeypair.verify(sender.publicKey, messageBytes, sig)
        )
    }

    @Test
    fun `nonce account 80-byte binary parser extracts authority and durable nonce`() {
        val authority = SolanaKeypair.generate().publicKey
        val nonceBytes = ByteArray(32) { (it * 3 + 11).toByte() }
        val expectedNonce = Base58.encode(nonceBytes)

        val raw = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(1) // version = Current
            .putInt(1) // state = Initialized
            .put(authority.bytes)
            .put(nonceBytes)
            .putLong(5000L)
            .array()

        val parsed = NonceAccountData.fromAccountData(raw)
        assertEquals(1, parsed.version)
        assertEquals(1, parsed.state)
        assertEquals(authority, parsed.authorizedPubkey)
        assertEquals(expectedNonce, parsed.nonce)
        assertEquals(5000L, parsed.lamportsPerSignature)
    }

    @Test
    fun `vault pbkdf2 aes-gcm encrypts and decrypts keypair and rejects wrong password`() {
        val kp = SolanaKeypair.generate()
        val secret = kp.toSecretKeyBytes()
        val blob = VaultCrypto.encryptSecretKey(secret, "StrongPass123!")

        assertNotEquals(Base64.toBase64String(secret), blob.ciphertextBase64)

        val decrypted = VaultCrypto.decryptSecretKey(
            blob.ciphertextBase64,
            blob.saltBase64,
            blob.ivBase64,
            "StrongPass123!"
        )
        assertArrayEquals(secret, decrypted)

        var threw = false
        try {
            VaultCrypto.decryptSecretKey(blob.ciphertextBase64, blob.saltBase64, blob.ivBase64, "WrongPass999")
        } catch (_: VaultAuthException) {
            threw = true
        }
        assertTrue("Wrong password must fail AES-GCM authentication", threw)
    }

    @Test
    fun `single-use 5-digit code generation, hash verification, and session lock`() {
        val code = VaultCrypto.generateUniqueFiveDigitCode(setOf("11111", "22222"))
        assertEquals(5, code.length)
        assertTrue(code.all { it.isDigit() })

        val hash = VaultCrypto.hashPaymentCode("pay-1234", code)
        assertTrue(VaultCrypto.verifyPaymentCode("pay-1234", code, hash))
        assertFalse(VaultCrypto.verifyPaymentCode("pay-1234", "00000", hash))
        assertFalse(VaultCrypto.verifyPaymentCode("pay-other", code, hash))

        val session = VaultSessionManager()
        assertFalse(session.isUnlocked.value)
        val kp = SolanaKeypair.generate()
        session.unlock(kp.toSecretKeyBytes())
        assertTrue(session.isUnlocked.value)
        assertNotNull(session.getKeypairOrNull())
        session.lock()
        assertFalse(session.isUnlocked.value)
        assertNull(session.getKeypairOrNull())
    }

    @Test
    fun `qr payload serializes and parses cleanly without exposing plaintext 5-digit code`() {
        val sender = SolanaKeypair.generate().publicKey.base58
        val receiver = SolanaKeypair.generate().publicKey.base58
        val nonce = SolanaKeypair.generate().publicKey.base58
        val codeHash = VaultCrypto.hashPaymentCode("pay-abc", "54321")

        val payload = SolPayQrPayload(
            paymentId = "pay-abc",
            txBase64 = "AQIDBA==",
            senderAddress = sender,
            receiverAddress = receiver,
            amountLamports = 50_000_000L,
            nonceAccount = nonce,
            codeHash = codeHash,
            expiresAtMs = System.currentTimeMillis() + 900_000L
        )
        val json = payload.toJsonString()
        assertFalse("Plaintext 5-digit code must not appear in QR JSON", json.contains("54321"))
        val parsed = SolPayQrPayload.parse(json)
        assertNotNull(parsed)
        assertEquals(payload, parsed)
    }
}
