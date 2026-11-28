use base64::{engine::general_purpose::STANDARD, Engine as _};
use ed25519_dalek::{Signature, Signer, SigningKey, Verifier, VerifyingKey};
use rand::rngs::OsRng;
use zeroize::Zeroizing;

/// SystemProgram ID: 11111111111111111111111111111111 (32 zero bytes)
pub const SYSTEM_PROGRAM_ID: [u8; 32] = [0u8; 32];
const SYSVAR_RECENT_BLOCKHASHES_B58: &str = "SysvarRecentB1ockHashes11111111111111111111";

const IX_TRANSFER: u32 = 2;
const IX_ADVANCE_NONCE_ACCOUNT: u32 = 4;

#[derive(Clone, Debug)]
struct AccountMeta {
    pubkey: [u8; 32],
    is_signer: bool,
    is_writable: bool,
}

#[derive(Clone, Debug)]
struct Instruction {
    program_id: [u8; 32],
    keys: Vec<AccountMeta>,
    data: Vec<u8>,
}

/// Generates a fresh 64-byte Solana Ed25519 keypair: `[32-byte seed || 32-byte pubkey]`.
pub fn generate_keypair64() -> Zeroizing<[u8; 64]> {
    let signing_key = SigningKey::generate(&mut OsRng);
    let seed = signing_key.to_bytes();
    let pubkey = signing_key.verifying_key().to_bytes();

    let mut out = Zeroizing::new([0u8; 64]);
    out[..32].copy_from_slice(&seed);
    out[32..].copy_from_slice(&pubkey);
    out
}

/// Derives the 32-byte Ed25519 public key from a 32-byte seed or 64-byte Solana secret key.
pub fn derive_public_key(secret_key: &[u8]) -> Result<[u8; 32], String> {
    if secret_key.len() != 32 && secret_key.len() != 64 {
        return Err(format!(
            "Secret key must be 32 or 64 bytes (got {})",
            secret_key.len()
        ));
    }
    let mut seed = Zeroizing::new([0u8; 32]);
    seed.copy_from_slice(&secret_key[..32]);
    let signing_key = SigningKey::from_bytes(&seed);
    Ok(signing_key.verifying_key().to_bytes())
}

/// Signs an arbitrary Solana transaction message using RFC 8032 Ed25519.
pub fn sign_ed25519(secret_key: &[u8], message: &[u8]) -> Result<[u8; 64], String> {
    if secret_key.len() != 32 && secret_key.len() != 64 {
        return Err(format!(
            "Secret key must be 32 or 64 bytes (got {})",
            secret_key.len()
        ));
    }
    let mut seed = Zeroizing::new([0u8; 32]);
    seed.copy_from_slice(&secret_key[..32]);
    let signing_key = SigningKey::from_bytes(&seed);
    Ok(signing_key.sign(message).to_bytes())
}

/// Verifies an RFC 8032 Ed25519 signature against a 32-byte public key.
pub fn verify_ed25519(public_key: &[u8], message: &[u8], signature: &[u8]) -> bool {
    if public_key.len() != 32 || signature.len() != 64 {
        return false;
    }
    let pk_arr: [u8; 32] = match public_key.try_into() {
        Ok(arr) => arr,
        Err(_) => return false,
    };
    let sig_arr: [u8; 64] = match signature.try_into() {
        Ok(arr) => arr,
        Err(_) => return false,
    };
    let verifying_key = match VerifyingKey::from_bytes(&pk_arr) {
        Ok(vk) => vk,
        Err(_) => return false,
    };
    let sig = Signature::from_bytes(&sig_arr);
    verifying_key.verify(message, &sig).is_ok()
}

/// Builds and signs a 100% OFFLINE Solana Durable Nonce SOL transfer transaction.
/// Instruction #0 is strictly `SystemProgram.nonceAdvance`, Instruction #1 is `SystemProgram.transfer`.
/// Returns the serialized legacy wire transaction encoded in Base64.
pub fn build_offline_durable_nonce_tx_base64(
    sender_secret_key: &[u8],
    receiver_b58: &str,
    lamports: u64,
    nonce_account_b58: &str,
    stored_nonce_b58: &str,
) -> Result<String, String> {
    if lamports == 0 {
        return Err("Transfer amount must be greater than zero".to_string());
    }
    let sender_pub = derive_public_key(sender_secret_key)?;
    let receiver_pub = decode_pubkey_b58(receiver_b58, "receiver address")?;
    let nonce_pub = decode_pubkey_b58(nonce_account_b58, "nonce account address")?;
    let recent_blockhash = decode_pubkey_b58(stored_nonce_b58, "durable nonce hash")?;
    let sysvar_recent = decode_pubkey_b58(SYSVAR_RECENT_BLOCKHASHES_B58, "sysvar")?;

    // Instruction #0: SystemProgram.nonceAdvance
    let ix_advance = Instruction {
        program_id: SYSTEM_PROGRAM_ID,
        keys: vec![
            AccountMeta {
                pubkey: nonce_pub,
                is_signer: false,
                is_writable: true,
            },
            AccountMeta {
                pubkey: sysvar_recent,
                is_signer: false,
                is_writable: false,
            },
            AccountMeta {
                pubkey: sender_pub,
                is_signer: true,
                is_writable: false,
            },
        ],
        data: IX_ADVANCE_NONCE_ACCOUNT.to_le_bytes().to_vec(),
    };

    // Instruction #1: SystemProgram.transfer
    let mut transfer_data = Vec::with_capacity(12);
    transfer_data.extend_from_slice(&IX_TRANSFER.to_le_bytes());
    transfer_data.extend_from_slice(&lamports.to_le_bytes());

    let ix_transfer = Instruction {
        program_id: SYSTEM_PROGRAM_ID,
        keys: vec![
            AccountMeta {
                pubkey: sender_pub,
                is_signer: true,
                is_writable: true,
            },
            AccountMeta {
                pubkey: receiver_pub,
                is_signer: false,
                is_writable: true,
            },
        ],
        data: transfer_data,
    };

    let wire = compile_and_sign_single_signer(
        sender_secret_key,
        sender_pub,
        recent_blockhash,
        &[ix_advance, ix_transfer],
    )?;
    Ok(STANDARD.encode(wire))
}

/// Builds and signs a standard online Solana Devnet transfer transaction using a recent blockhash.
/// Returns the serialized legacy wire transaction encoded in Base64.
pub fn build_online_transfer_tx_base64(
    sender_secret_key: &[u8],
    receiver_b58: &str,
    lamports: u64,
    recent_blockhash_b58: &str,
) -> Result<String, String> {
    if lamports == 0 {
        return Err("Transfer amount must be greater than zero".to_string());
    }
    let sender_pub = derive_public_key(sender_secret_key)?;
    let receiver_pub = decode_pubkey_b58(receiver_b58, "receiver address")?;
    let recent_blockhash = decode_pubkey_b58(recent_blockhash_b58, "recent blockhash")?;

    let mut transfer_data = Vec::with_capacity(12);
    transfer_data.extend_from_slice(&IX_TRANSFER.to_le_bytes());
    transfer_data.extend_from_slice(&lamports.to_le_bytes());

    let ix_transfer = Instruction {
        program_id: SYSTEM_PROGRAM_ID,
        keys: vec![
            AccountMeta {
                pubkey: sender_pub,
                is_signer: true,
                is_writable: true,
            },
            AccountMeta {
                pubkey: receiver_pub,
                is_signer: false,
                is_writable: true,
            },
        ],
        data: transfer_data,
    };

    let wire = compile_and_sign_single_signer(
        sender_secret_key,
        sender_pub,
        recent_blockhash,
        &[ix_transfer],
    )?;
    Ok(STANDARD.encode(wire))
}

fn compile_and_sign_single_signer(
    sender_secret_key: &[u8],
    fee_payer: [u8; 32],
    recent_blockhash: [u8; 32],
    instructions: &[Instruction],
) -> Result<Vec<u8>, String> {
    // Preserve insertion order while deduplicating & merging highest privileges
    let mut merged: Vec<AccountMeta> = Vec::new();
    let upsert = |list: &mut Vec<AccountMeta>, pubkey: [u8; 32], is_signer: bool, is_writable: bool| {
        if let Some(existing) = list.iter_mut().find(|m| m.pubkey == pubkey) {
            existing.is_signer |= is_signer;
            existing.is_writable |= is_writable;
        } else {
            list.push(AccountMeta {
                pubkey,
                is_signer,
                is_writable,
            });
        }
    };

    upsert(&mut merged, fee_payer, true, true);
    for ix in instructions {
        for meta in &ix.keys {
            upsert(&mut merged, meta.pubkey, meta.is_signer, meta.is_writable);
        }
        upsert(&mut merged, ix.program_id, false, false);
    }

    let mut writable_signers = Vec::new();
    let mut readonly_signers = Vec::new();
    let mut writable_non_signers = Vec::new();
    let mut readonly_non_signers = Vec::new();

    if let Some(fp) = merged.iter().find(|m| m.pubkey == fee_payer).cloned() {
        writable_signers.push(fp);
    }
    for meta in &merged {
        if meta.pubkey == fee_payer {
            continue;
        }
        match (meta.is_signer, meta.is_writable) {
            (true, true) => writable_signers.push(meta.clone()),
            (true, false) => readonly_signers.push(meta.clone()),
            (false, true) => writable_non_signers.push(meta.clone()),
            (false, false) => readonly_non_signers.push(meta.clone()),
        }
    }

    let num_required_signatures = (writable_signers.len() + readonly_signers.len()) as u8;
    let num_readonly_signed = readonly_signers.len() as u8;
    let num_readonly_unsigned = readonly_non_signers.len() as u8;

    let mut ordered = Vec::with_capacity(merged.len());
    ordered.extend(writable_signers);
    ordered.extend(readonly_signers);
    ordered.extend(writable_non_signers);
    ordered.extend(readonly_non_signers);

    let index_of = |pk: &[u8; 32]| -> Result<u8, String> {
        ordered
            .iter()
            .position(|m| &m.pubkey == pk)
            .map(|i| i as u8)
            .ok_or_else(|| "Account index missing during compile".to_string())
    };

    // Build legacy Solana Message
    let mut message = Vec::with_capacity(256);
    message.push(num_required_signatures);
    message.push(num_readonly_signed);
    message.push(num_readonly_unsigned);

    write_compact_u16(&mut message, ordered.len() as u16);
    for meta in &ordered {
        message.extend_from_slice(&meta.pubkey);
    }
    message.extend_from_slice(&recent_blockhash);

    write_compact_u16(&mut message, instructions.len() as u16);
    for ix in instructions {
        message.push(index_of(&ix.program_id)?);
        write_compact_u16(&mut message, ix.keys.len() as u16);
        for meta in &ix.keys {
            message.push(index_of(&meta.pubkey)?);
        }
        write_compact_u16(&mut message, ix.data.len() as u16);
        message.extend_from_slice(&ix.data);
    }

    let signature = sign_ed25519(sender_secret_key, &message)?;

    // Wire format: [compact-u16 sig_count][64-byte sig][message]
    let mut wire = Vec::with_capacity(1 + 64 + message.len());
    write_compact_u16(&mut wire, 1);
    wire.extend_from_slice(&signature);
    wire.extend_from_slice(&message);
    Ok(wire)
}

fn decode_pubkey_b58(input: &str, label: &str) -> Result<[u8; 32], String> {
    let bytes = bs58::decode(input.trim())
        .into_vec()
        .map_err(|_| format!("Invalid Base58 {label}"))?;
    if bytes.len() != 32 {
        return Err(format!("Invalid {label} length: expected 32 bytes"));
    }
    let mut out = [0u8; 32];
    out.copy_from_slice(&bytes);
    Ok(out)
}

fn write_compact_u16(out: &mut Vec<u8>, mut val: u16) {
    loop {
        let mut elem = (val & 0x7F) as u8;
        val >>= 7;
        if val == 0 {
            out.push(elem);
            break;
        } else {
            elem |= 0x80;
            out.push(elem);
        }
    }
}
