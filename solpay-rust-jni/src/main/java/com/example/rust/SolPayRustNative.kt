package com.example.rust

/**
 * Low-level Android JNI bridge to the Rust `solpay_rust_core` native library
 * (`libsolpay_rust_core.so`, built from `solpay-rust-jni/rust/`).
 *
 * Every `@JvmStatic external fun` maps 1-to-1 to a `#[no_mangle] pub extern "system" fn`
 * in `solpay-rust-jni/rust/src/jni_bridge.rs`.
 */
object SolPayRustNative {
    const val LIBRARY_NAME = "solpay_rust_core"

    @Volatile
    var isNativeLoaded: Boolean = false
        private set

    @Volatile
    var loadFailureReason: String? = null
        private set

    init {
        try {
            System.loadLibrary(LIBRARY_NAME)
            isNativeLoaded = true
            loadFailureReason = null
        } catch (t: Throwable) {
            isNativeLoaded = false
            loadFailureReason = t.message ?: t::class.java.simpleName
        }
    }

    val activeEngineLabel: String
        get() = if (isNativeLoaded) {
            "Rust JNI Native (lib$LIBRARY_NAME.so)"
        } else {
            "Rust JNI Module (JVM Fallback — compile .so with cargo-ndk)"
        }

    @JvmStatic
    external fun nativeGenerateKeypair(): ByteArray

    @JvmStatic
    external fun nativeDerivePublicKey(secretKey: ByteArray): ByteArray

    @JvmStatic
    external fun nativeSignEd25519(secretKey: ByteArray, message: ByteArray): ByteArray

    @JvmStatic
    external fun nativeVerifyEd25519(
        publicKey: ByteArray,
        message: ByteArray,
        signature: ByteArray
    ): Boolean

    @JvmStatic
    external fun nativeBuildOfflineDurableNonceTx(
        senderSecretKey: ByteArray,
        receiverAddress: String,
        lamports: Long,
        nonceAccountAddress: String,
        storedNonceValue: String
    ): String

    @JvmStatic
    external fun nativeBuildOnlineTransferTx(
        senderSecretKey: ByteArray,
        receiverAddress: String,
        lamports: Long,
        recentBlockhash: String
    ): String

    @JvmStatic
    external fun nativeEncryptVaultKey(
        secretKey: ByteArray,
        password: String,
        salt: ByteArray,
        iv: ByteArray,
        iterations: Int
    ): ByteArray

    @JvmStatic
    external fun nativeDecryptVaultKey(
        ciphertext: ByteArray,
        password: String,
        salt: ByteArray,
        iv: ByteArray,
        iterations: Int
    ): ByteArray

    @JvmStatic
    external fun nativeHashPaymentCode(
        paymentId: String,
        fiveDigitCode: String
    ): String
}
