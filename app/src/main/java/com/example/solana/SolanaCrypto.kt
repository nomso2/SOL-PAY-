package com.example.solana

import com.example.rust.SolPayCryptoEngine

/**
 * Pure Kotlin Bitcoin/Solana Base58 encoder & decoder.
 */
object Base58 {
    private const val ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
    private val INDEXES = IntArray(128) { -1 }.apply {
        ALPHABET.forEachIndexed { idx, ch -> this[ch.code] = idx }
    }

    fun encode(input: ByteArray): String {
        if (input.isEmpty()) return ""
        val copy = input.copyOf()
        var zeros = 0
        while (zeros < copy.size && copy[zeros].toInt() == 0) {
            zeros++
        }
        val encoded = CharArray(copy.size * 2)
        var outputStart = encoded.size
        var inputStart = zeros
        while (inputStart < copy.size) {
            encoded[--outputStart] = ALPHABET[divmod(copy, inputStart, 256, 58).toInt()]
            if (copy[inputStart].toInt() == 0) {
                inputStart++
            }
        }
        while (outputStart < encoded.size && encoded[outputStart] == ALPHABET[0]) {
            outputStart++
        }
        while (--zeros >= 0) {
            encoded[--outputStart] = ALPHABET[0]
        }
        return String(encoded, outputStart, encoded.size - outputStart)
    }

    fun decode(input: String): ByteArray {
        if (input.isEmpty()) return ByteArray(0)
        val input58 = ByteArray(input.length)
        for (i in input.indices) {
            val c = input[i]
            val digit = if (c.code < 128) INDEXES[c.code] else -1
            if (digit < 0) {
                throw IllegalArgumentException("Invalid Base58 character '$c' at index $i")
            }
            input58[i] = digit.toByte()
        }
        var zeros = 0
        while (zeros < input58.size && input58[zeros].toInt() == 0) {
            zeros++
        }
        val decoded = ByteArray(input.length)
        var outputStart = decoded.size
        var inputStart = zeros
        while (inputStart < input58.size) {
            decoded[--outputStart] = divmod(input58, inputStart, 58, 256)
            if (input58[inputStart].toInt() == 0) {
                inputStart++
            }
        }
        while (outputStart < decoded.size && decoded[outputStart].toInt() == 0) {
            outputStart++
        }
        return decoded.copyOfRange(outputStart - zeros, decoded.size)
    }

    private fun divmod(number: ByteArray, firstDigit: Int, base: Int, divisor: Int): Byte {
        var remainder = 0
        for (i in firstDigit until number.size) {
            val digit = number[i].toInt() and 0xFF
            val temp = remainder * base + digit
            number[i] = (temp / divisor).toByte()
            remainder = temp % divisor
        }
        return remainder.toByte()
    }
}

/**
 * Strongly typed 32-byte Solana PublicKey with Base58 validation.
 */
class SolanaPublicKey(val bytes: ByteArray) {
    init {
        require(bytes.size == 32) { "Solana public key must be exactly 32 bytes (got ${bytes.size})" }
    }

    val base58: String by lazy { Base58.encode(bytes) }

    fun shortAddress(): String {
        val s = base58
        return if (s.length > 12) "${s.take(6)}...${s.takeLast(4)}" else s
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SolanaPublicKey) return false
        return bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = bytes.contentHashCode()
    override fun toString(): String = base58

    companion object {
        val SYSTEM_PROGRAM = SolanaPublicKey(ByteArray(32)) // 11111111111111111111111111111111
        val SYSVAR_RECENT_BLOCKHASHES = fromBase58("SysvarRecentB1ockHashes11111111111111111111")
        val SYSVAR_RENT = fromBase58("SysvarRent111111111111111111111111111111111")

        fun fromBase58(address: String): SolanaPublicKey {
            val trimmed = address.trim()
            val decoded = Base58.decode(trimmed)
            require(decoded.size == 32) { "Invalid Solana address length" }
            return SolanaPublicKey(decoded)
        }

        fun isValid(address: String): Boolean {
            val trimmed = address.trim()
            if (trimmed.length !in 32..44) return false
            return try {
                Base58.decode(trimmed).size == 32
            } catch (_: Exception) {
                false
            }
        }
    }
}

/**
 * RFC 8032 Ed25519 Solana Keypair backed by the `:solpay-rust-jni` cryptographic engine.
 * Secret key is stored in the standard 64-byte Solana format: [32-byte seed || 32-byte pubkey].
 */
class SolanaKeypair private constructor(
    private val secretKey64: ByteArray,
    val publicKey: SolanaPublicKey
) {
    /** Returns a copy of the 64-byte Solana secret key ([seed || pubkey]). */
    fun toSecretKeyBytes(): ByteArray = secretKey64.copyOf()

    /** Signs a serialized Solana transaction message using RFC 8032 Ed25519 (Rust JNI when loaded). */
    fun sign(message: ByteArray): ByteArray =
        SolPayCryptoEngine.signEd25519(secretKey64, message)

    /** Zeroes the internal secret key buffer when wiping sensitive session state. */
    fun wipe() {
        secretKey64.fill(0)
    }

    companion object {
        fun generate(): SolanaKeypair {
            val secret64 = SolPayCryptoEngine.generateKeypair64()
            val pub = secret64.copyOfRange(32, 64)
            return SolanaKeypair(secret64, SolanaPublicKey(pub))
        }

        fun fromSecretKey(secretKey: ByteArray): SolanaKeypair {
            require(secretKey.size == 64 || secretKey.size == 32) {
                "Secret key must be 32 or 64 bytes"
            }
            val pubBytes = SolPayCryptoEngine.derivePublicKey(secretKey)
            val secret64 = ByteArray(64)
            System.arraycopy(secretKey, 0, secret64, 0, 32)
            System.arraycopy(pubBytes, 0, secret64, 32, 32)
            return SolanaKeypair(secret64, SolanaPublicKey(pubBytes))
        }

        fun verify(publicKey: SolanaPublicKey, message: ByteArray, signature: ByteArray): Boolean =
            SolPayCryptoEngine.verifyEd25519(publicKey.bytes, message, signature)
    }
}
