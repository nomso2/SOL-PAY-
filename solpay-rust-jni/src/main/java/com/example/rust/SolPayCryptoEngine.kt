package com.example.rust

import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic engine facade for Sol Pay.
 *
 * Delegates all critical Solana Ed25519 signing, durable-nonce transaction compilation,
 * PBKDF2-HMAC-SHA256 + AES-256-GCM vault encryption/decryption, and SHA-256 code hashing
 * to the Rust JNI library (`libsolpay_rust_core.so`) whenever present in `jniLibs/`, with
 * wire-compatible JVM/BouncyCastle fallback when running in environments without compiled `.so`
 * artifacts (such as JVM unit tests or cloud builds without Android NDK).
 */
object SolPayCryptoEngine {
    const val DEFAULT_PBKDF2_ITERATIONS = 200_000
    private const val PBKDF2_KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    private val secureRandom = SecureRandom()

    val isUsingRustNative: Boolean
        get() = SolPayRustNative.isNativeLoaded

    val activeEngineLabel: String
        get() = SolPayRustNative.activeEngineLabel

    fun generateKeypair64(): ByteArray {
        if (SolPayRustNative.isNativeLoaded) {
            return SolPayRustNative.nativeGenerateKeypair()
        }
        val generator = Ed25519KeyPairGenerator()
        generator.init(Ed25519KeyGenerationParameters(secureRandom))
        val pair = generator.generateKeyPair()
        val priv = (pair.private as Ed25519PrivateKeyParameters).encoded
        val pub = (pair.public as Ed25519PublicKeyParameters).encoded
        val secret64 = ByteArray(64)
        System.arraycopy(priv, 0, secret64, 0, 32)
        System.arraycopy(pub, 0, secret64, 32, 32)
        priv.fill(0)
        return secret64
    }

    fun derivePublicKey(secretKey: ByteArray): ByteArray {
        require(secretKey.size == 32 || secretKey.size == 64) {
            "Secret key must be 32 or 64 bytes"
        }
        if (SolPayRustNative.isNativeLoaded) {
            return SolPayRustNative.nativeDerivePublicKey(secretKey)
        }
        val privParams = Ed25519PrivateKeyParameters(secretKey, 0)
        return privParams.generatePublicKey().encoded
    }

    fun signEd25519(secretKey: ByteArray, message: ByteArray): ByteArray {
        require(secretKey.size == 32 || secretKey.size == 64) {
            "Secret key must be 32 or 64 bytes"
        }
        if (SolPayRustNative.isNativeLoaded) {
            return SolPayRustNative.nativeSignEd25519(secretKey, message)
        }
        val privParams = Ed25519PrivateKeyParameters(secretKey, 0)
        val signer = Ed25519Signer()
        signer.init(true, privParams)
        signer.update(message, 0, message.size)
        return signer.generateSignature()
    }

    fun verifyEd25519(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        if (publicKey.size != 32 || signature.size != 64) return false
        if (SolPayRustNative.isNativeLoaded) {
            return SolPayRustNative.nativeVerifyEd25519(publicKey, message, signature)
        }
        val verifier = Ed25519Signer()
        verifier.init(false, Ed25519PublicKeyParameters(publicKey, 0))
        verifier.update(message, 0, message.size)
        return verifier.verifySignature(signature)
    }

    /**
     * When Rust JNI is loaded, compiles and signs the entire offline durable-nonce transfer
     * transaction inside Rust (`solpay_rust_core::solana::build_offline_durable_nonce_tx_base64`).
     * Returns `null` when native `.so` is unavailable so the caller can use its local fallback.
     */
    fun buildOfflineDurableNonceTxNativeOrNull(
        senderSecretKey: ByteArray,
        receiverAddress: String,
        lamports: Long,
        nonceAccountAddress: String,
        storedNonceValue: String
    ): String? {
        if (!SolPayRustNative.isNativeLoaded) return null
        return SolPayRustNative.nativeBuildOfflineDurableNonceTx(
            senderSecretKey = senderSecretKey,
            receiverAddress = receiverAddress,
            lamports = lamports,
            nonceAccountAddress = nonceAccountAddress,
            storedNonceValue = storedNonceValue
        )
    }

    /**
     * When Rust JNI is loaded, compiles and signs an online transfer inside Rust.
     * Returns `null` when native `.so` is unavailable so the caller can use its local fallback.
     */
    fun buildOnlineTransferTxNativeOrNull(
        senderSecretKey: ByteArray,
        receiverAddress: String,
        lamports: Long,
        recentBlockhash: String
    ): String? {
        if (!SolPayRustNative.isNativeLoaded) return null
        return SolPayRustNative.nativeBuildOnlineTransferTx(
            senderSecretKey = senderSecretKey,
            receiverAddress = receiverAddress,
            lamports = lamports,
            recentBlockhash = recentBlockhash
        )
    }

    fun encryptVaultKey(
        secretKey64: ByteArray,
        password: String,
        salt: ByteArray,
        iv: ByteArray,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS
    ): ByteArray {
        if (SolPayRustNative.isNativeLoaded) {
            return SolPayRustNative.nativeEncryptVaultKey(secretKey64, password, salt, iv, iterations)
        }
        val aesKey = deriveAesKeyJvm(password, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(secretKey64)
    }

    fun decryptVaultKey(
        ciphertext: ByteArray,
        password: String,
        salt: ByteArray,
        iv: ByteArray,
        iterations: Int = DEFAULT_PBKDF2_ITERATIONS
    ): ByteArray {
        if (SolPayRustNative.isNativeLoaded) {
            return SolPayRustNative.nativeDecryptVaultKey(ciphertext, password, salt, iv, iterations)
        }
        val aesKey = deriveAesKeyJvm(password, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    fun hashPaymentCode(paymentId: String, fiveDigitCode: String): String {
        if (SolPayRustNative.isNativeLoaded) {
            return SolPayRustNative.nativeHashPaymentCode(paymentId, fiveDigitCode)
        }
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest("$paymentId:${fiveDigitCode.trim()}".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun deriveAesKeyJvm(password: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val chars = password.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, PBKDF2_KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val keyBytes = factory.generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }
}
