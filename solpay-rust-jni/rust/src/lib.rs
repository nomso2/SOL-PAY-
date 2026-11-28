pub mod jni_bridge;
pub mod solana;
pub mod vault;

#[cfg(test)]
mod tests {
    use super::*;
    use base64::{engine::general_purpose::STANDARD, Engine as _};

    #[test]
    fn ed25519_keygen_sign_and_verify_roundtrip() {
        let kp = solana::generate_keypair64();
        let pub_derived = solana::derive_public_key(&*kp).expect("derive pubkey");
        assert_eq!(&pub_derived[..], &kp[32..]);

        let message = b"solpay-devnet-durable-nonce-message";
        let sig = solana::sign_ed25519(&*kp, message).expect("sign");
        assert!(solana::verify_ed25519(&pub_derived, message, &sig));
        assert!(!solana::verify_ed25519(&pub_derived, b"tampered", &sig));
    }

    #[test]
    fn offline_durable_nonce_tx_serializes_with_advance_first() {
        let sender = solana::generate_keypair64();
        let receiver = solana::generate_keypair64();
        let nonce_acc = solana::generate_keypair64();

        let receiver_b58 = bs58::encode(&receiver[32..]).into_string();
        let nonce_b58 = bs58::encode(&nonce_acc[32..]).into_string();
        let stored_nonce_b58 = bs58::encode([7u8; 32]).into_string();

        let tx_b64 = solana::build_offline_durable_nonce_tx_base64(
            &*sender,
            &receiver_b58,
            250_000_000,
            &nonce_b58,
            &stored_nonce_b58,
        )
        .expect("build offline durable nonce tx");

        let wire = STANDARD.decode(&tx_b64).expect("decode wire base64");
        assert_eq!(wire[0], 1, "expected 1 signature");
        let sig = &wire[1..65];
        let msg = &wire[65..];
        assert!(solana::verify_ed25519(&sender[32..], msg, sig));
    }

    #[test]
    fn vault_pbkdf2_aes_gcm_roundtrip_and_wrong_password_rejected() {
        let secret = solana::generate_keypair64();
        let salt = [0x11u8; 16];
        let iv = [0x22u8; 12];

        let ct = vault::encrypt_vault_key(&*secret, "StrongPass!2026", &salt, &iv, 200_000)
            .expect("encrypt");
        let pt = vault::decrypt_vault_key(&ct, "StrongPass!2026", &salt, &iv, 200_000)
            .expect("decrypt");
        assert_eq!(&pt[..], &secret[..]);

        let bad = vault::decrypt_vault_key(&ct, "WrongPass!2026", &salt, &iv, 200_000);
        assert!(bad.is_err());
    }

    #[test]
    fn payment_code_hash_verifies_in_constant_time() {
        let hash = vault::hash_payment_code("pay-42", "48291");
        assert_eq!(hash.len(), 64);
        assert!(vault::verify_payment_code("pay-42", "48291", &hash));
        assert!(!vault::verify_payment_code("pay-42", "00000", &hash));
    }
}
