use aes_gcm::{
    aead::{Aead, KeyInit},
    Aes256Gcm, Nonce,
};
use pbkdf2::pbkdf2_hmac;
use sha2::{Digest, Sha256};
use subtle::ConstantTimeEq;
use zeroize::Zeroizing;

pub const DEFAULT_PBKDF2_ITERATIONS: u32 = 200_000;
const GCM_NONCE_LEN: usize = 12;

/// Derives a 256-bit AES key from `password` and `salt` via PBKDF2-HMAC-SHA256.
/// Key bytes are wrapped in `Zeroizing` so they are wiped from RAM on drop.
fn derive_aes256_key(password: &str, salt: &[u8], iterations: u32) -> Result<Zeroizing<[u8; 32]>, String> {
    if salt.is_empty() {
        return Err("Salt must not be empty".to_string());
    }
    if iterations < 10_000 {
        return Err("PBKDF2 iteration count too low".to_string());
    }
    let mut key = Zeroizing::new([0u8; 32]);
    pbkdf2_hmac::<Sha256>(password.as_bytes(), salt, iterations, &mut *key);
    Ok(key)
}

/// Encrypts a 64-byte Solana vault secret key using PBKDF2-HMAC-SHA256 + AES-256-GCM.
/// Returns `ciphertext || 16-byte GCM authentication tag` (wire-compatible with Android `AES/GCM/NoPadding`).
pub fn encrypt_vault_key(
    secret_key: &[u8],
    password: &str,
    salt: &[u8],
    iv: &[u8],
    iterations: u32,
) -> Result<Vec<u8>, String> {
    if iv.len() != GCM_NONCE_LEN {
        return Err(format!("AES-GCM IV must be 12 bytes (got {})", iv.len()));
    }
    let aes_key = derive_aes256_key(password, salt, iterations)?;
    let cipher = Aes256Gcm::new_from_slice(&*aes_key)
        .map_err(|_| "Failed to initialize AES-256-GCM cipher".to_string())?;
    let nonce = Nonce::from_slice(iv);
    cipher
        .encrypt(nonce, secret_key)
        .map_err(|_| "AES-256-GCM encryption failed".to_string())
}

/// Decrypts an AES-256-GCM encrypted Solana vault secret key.
/// Returns a `Zeroizing<Vec<u8>>` buffer or an error if the password/tag fails authentication.
pub fn decrypt_vault_key(
    ciphertext_with_tag: &[u8],
    password: &str,
    salt: &[u8],
    iv: &[u8],
    iterations: u32,
) -> Result<Zeroizing<Vec<u8>>, String> {
    if iv.len() != GCM_NONCE_LEN {
        return Err(format!("AES-GCM IV must be 12 bytes (got {})", iv.len()));
    }
    let aes_key = derive_aes256_key(password, salt, iterations)?;
    let cipher = Aes256Gcm::new_from_slice(&*aes_key)
        .map_err(|_| "Failed to initialize AES-256-GCM cipher".to_string())?;
    let nonce = Nonce::from_slice(iv);
    let plaintext = cipher
        .decrypt(nonce, ciphertext_with_tag)
        .map_err(|_| "Incorrect password or corrupted vault ciphertext".to_string())?;
    Ok(Zeroizing::new(plaintext))
}

/// Computes lowercase hex `SHA-256(payment_id + ":" + five_digit_code.trim())`.
pub fn hash_payment_code(payment_id: &str, five_digit_code: &str) -> String {
    let mut hasher = Sha256::new();
    hasher.update(payment_id.as_bytes());
    hasher.update(b":");
    hasher.update(five_digit_code.trim().as_bytes());
    let digest = hasher.finalize();
    let mut hex = String::with_capacity(64);
    for b in digest {
        use std::fmt::Write;
        let _ = write!(&mut hex, "{:02x}", b);
    }
    hex
}

/// Constant-time verification of a 5-digit payment code against its expected SHA-256 hex digest.
pub fn verify_payment_code(payment_id: &str, candidate_code: &str, expected_hex: &str) -> bool {
    let computed = hash_payment_code(payment_id, candidate_code);
    let expected = expected_hex.trim().to_ascii_lowercase();
    if computed.len() != expected.len() {
        return false;
    }
    computed.as_bytes().ct_eq(expected.as_bytes()).into()
}
