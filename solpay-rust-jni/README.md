# `:solpay-rust-jni` — Rust JNI Cryptographic Core for Sol Pay

This Android library module moves Sol Pay's critical cryptographic and Solana transaction operations into a Rust `cdylib` (`libsolpay_rust_core.so`) accessed over Android JNI:

- **RFC 8032 Ed25519** keypair generation, public key derivation, signing, and verification (`ed25519-dalek`, `zeroize`)
- **Solana Legacy Transaction Compiler** for offline Durable Nonce transfers (`SystemProgram.nonceAdvance` + `SystemProgram.transfer`) and online withdrawals
- **Encrypted Vault** key derivation & AEAD encryption (`PBKDF2-HMAC-SHA256` 200,000 iterations + `AES-256-GCM` with automatic `Zeroizing` memory wiping)
- **Single-Use 5-Digit Code** SHA-256 hashing & constant-time verification (`sha2`, `subtle`)

## Building Native `.so` Libraries for Android

When you export the project locally with Rust + Android NDK installed:

```bash
rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk
./solpay-rust-jni/rust/build_android.sh
```

This runs `cargo test` and outputs compiled `.so` binaries directly into `solpay-rust-jni/src/main/jniLibs/{arm64-v8a,armeabi-v7a,x86_64}/libsolpay_rust_core.so`, which Gradle packages into the APK automatically.

When `libsolpay_rust_core.so` is not yet compiled (e.g., in cloud preview environments without `cargo-ndk`), `SolPayCryptoEngine` transparently falls back to its wire-identical JVM implementation so the app continues to build and run cleanly.
