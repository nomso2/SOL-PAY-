use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jboolean, jbyteArray, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use std::ptr;
use zeroize::Zeroizing;

use crate::solana;
use crate::vault;

fn throw_illegal_arg(env: &mut JNIEnv, msg: &str) {
    let _ = env.throw_new("java/lang/IllegalArgumentException", msg);
}

fn throw_security_err(env: &mut JNIEnv, msg: &str) {
    let _ = env.throw_new("java/lang/SecurityException", msg);
}

fn read_string(env: &mut JNIEnv, s: JString) -> Result<String, String> {
    env.get_string(&s)
        .map(|js| js.into())
        .map_err(|e| format!("Failed to read JNI string: {e}"))
}

fn read_bytes(env: &mut JNIEnv, arr: JByteArray) -> Result<Vec<u8>, String> {
    env.convert_byte_array(arr)
        .map_err(|e| format!("Failed to read JNI byte array: {e}"))
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_SolPayRustNative_nativeGenerateKeypair(
    mut env: JNIEnv,
    _class: JClass,
) -> jbyteArray {
    let kp = solana::generate_keypair64();
    match env.byte_array_from_slice(&*kp) {
        Ok(arr) => arr.into_raw(),
        Err(e) => {
            throw_illegal_arg(&mut env, &format!("JNI allocation error: {e}"));
            ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_SolPayRustNative_nativeDerivePublicKey(
    mut env: JNIEnv,
    _class: JClass,
    secret_key: JByteArray,
) -> jbyteArray {
    let secret = match read_bytes(&mut env, secret_key) {
        Ok(b) => Zeroizing::new(b),
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    match solana::derive_public_key(&secret) {
        Ok(pub_bytes) => match env.byte_array_from_slice(&pub_bytes) {
            Ok(arr) => arr.into_raw(),
            Err(e) => {
                throw_illegal_arg(&mut env, &format!("JNI error: {e}"));
                ptr::null_mut()
            }
        },
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_SolPayRustNative_nativeSignEd25519(
    mut env: JNIEnv,
    _class: JClass,
    secret_key: JByteArray,
    message: JByteArray,
) -> jbyteArray {
    let secret = match read_bytes(&mut env, secret_key) {
        Ok(b) => Zeroizing::new(b),
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let msg = match read_bytes(&mut env, message) {
        Ok(b) => b,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    match solana::sign_ed25519(&secret, &msg) {
        Ok(sig) => match env.byte_array_from_slice(&sig) {
            Ok(arr) => arr.into_raw(),
            Err(e) => {
                throw_illegal_arg(&mut env, &format!("JNI error: {e}"));
                ptr::null_mut()
            }
        },
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_SolPayRustNative_nativeVerifyEd25519(
    mut env: JNIEnv,
    _class: JClass,
    public_key: JByteArray,
    message: JByteArray,
    signature: JByteArray,
) -> jboolean {
    let pk = match read_bytes(&mut env, public_key) {
        Ok(b) => b,
        Err(_) => return JNI_FALSE,
    };
    let msg = match read_bytes(&mut env, message) {
        Ok(b) => b,
        Err(_) => return JNI_FALSE,
    };
    let sig = match read_bytes(&mut env, signature) {
        Ok(b) => b,
        Err(_) => return JNI_FALSE,
    };
    if solana::verify_ed25519(&pk, &msg, &sig) {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_SolPayRustNative_nativeBuildOfflineDurableNonceTx(
    mut env: JNIEnv,
    _class: JClass,
    sender_secret_key: JByteArray,
    receiver_address: JString,
    lamports: jlong,
    nonce_account_address: JString,
    stored_nonce_value: JString,
) -> jstring {
    if lamports <= 0 {
        throw_illegal_arg(&mut env, "Lamports must be positive");
        return ptr::null_mut();
    }
    let secret = match read_bytes(&mut env, sender_secret_key) {
        Ok(b) => Zeroizing::new(b),
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let receiver = match read_string(&mut env, receiver_address) {
        Ok(s) => s,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let nonce_acc = match read_string(&mut env, nonce_account_address) {
        Ok(s) => s,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let stored_nonce = match read_string(&mut env, stored_nonce_value) {
        Ok(s) => s,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };

    match solana::build_offline_durable_nonce_tx_base64(
        &secret,
        &receiver,
        lamports as u64,
        &nonce_acc,
        &stored_nonce,
    ) {
        Ok(tx_b64) => match env.new_string(tx_b64) {
            Ok(js) => js.into_raw(),
            Err(e) => {
                throw_illegal_arg(&mut env, &format!("JNI string error: {e}"));
                ptr::null_mut()
            }
        },
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_SolPayRustNative_nativeBuildOnlineTransferTx(
    mut env: JNIEnv,
    _class: JClass,
    sender_secret_key: JByteArray,
    receiver_address: JString,
    lamports: jlong,
    recent_blockhash: JString,
) -> jstring {
    if lamports <= 0 {
        throw_illegal_arg(&mut env, "Lamports must be positive");
        return ptr::null_mut();
    }
    let secret = match read_bytes(&mut env, sender_secret_key) {
        Ok(b) => Zeroizing::new(b),
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let receiver = match read_string(&mut env, receiver_address) {
        Ok(s) => s,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let blockhash = match read_string(&mut env, recent_blockhash) {
        Ok(s) => s,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };

    match solana::build_online_transfer_tx_base64(&secret, &receiver, lamports as u64, &blockhash) {
        Ok(tx_b64) => match env.new_string(tx_b64) {
            Ok(js) => js.into_raw(),
            Err(e) => {
                throw_illegal_arg(&mut env, &format!("JNI string error: {e}"));
                ptr::null_mut()
            }
        },
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_SolPayRustNative_nativeEncryptVaultKey(
    mut env: JNIEnv,
    _class: JClass,
    secret_key: JByteArray,
    password: JString,
    salt: JByteArray,
    iv: JByteArray,
    iterations: jint,
) -> jbyteArray {
    let secret = match read_bytes(&mut env, secret_key) {
        Ok(b) => Zeroizing::new(b),
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let pass = match read_string(&mut env, password) {
        Ok(s) => Zeroizing::new(s),
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let salt_bytes = match read_bytes(&mut env, salt) {
        Ok(b) => b,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let iv_bytes = match read_bytes(&mut env, iv) {
        Ok(b) => b,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let iter_u32 = if iterations > 0 {
        iterations as u32
    } else {
        vault::DEFAULT_PBKDF2_ITERATIONS
    };

    match vault::encrypt_vault_key(&secret, &pass, &salt_bytes, &iv_bytes, iter_u32) {
        Ok(ct) => match env.byte_array_from_slice(&ct) {
            Ok(arr) => arr.into_raw(),
            Err(e) => {
                throw_illegal_arg(&mut env, &format!("JNI error: {e}"));
                ptr::null_mut()
            }
        },
        Err(e) => {
            throw_security_err(&mut env, &e);
            ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_SolPayRustNative_nativeDecryptVaultKey(
    mut env: JNIEnv,
    _class: JClass,
    ciphertext: JByteArray,
    password: JString,
    salt: JByteArray,
    iv: JByteArray,
    iterations: jint,
) -> jbyteArray {
    let ct = match read_bytes(&mut env, ciphertext) {
        Ok(b) => b,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let pass = match read_string(&mut env, password) {
        Ok(s) => Zeroizing::new(s),
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let salt_bytes = match read_bytes(&mut env, salt) {
        Ok(b) => b,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let iv_bytes = match read_bytes(&mut env, iv) {
        Ok(b) => b,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let iter_u32 = if iterations > 0 {
        iterations as u32
    } else {
        vault::DEFAULT_PBKDF2_ITERATIONS
    };

    match vault::decrypt_vault_key(&ct, &pass, &salt_bytes, &iv_bytes, iter_u32) {
        Ok(plaintext) => match env.byte_array_from_slice(&plaintext) {
            Ok(arr) => arr.into_raw(),
            Err(e) => {
                throw_illegal_arg(&mut env, &format!("JNI error: {e}"));
                ptr::null_mut()
            }
        },
        Err(e) => {
            throw_security_err(&mut env, &e);
            ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_example_rust_SolPayRustNative_nativeHashPaymentCode(
    mut env: JNIEnv,
    _class: JClass,
    payment_id: JString,
    five_digit_code: JString,
) -> jstring {
    let pid = match read_string(&mut env, payment_id) {
        Ok(s) => s,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let code = match read_string(&mut env, five_digit_code) {
        Ok(s) => s,
        Err(e) => {
            throw_illegal_arg(&mut env, &e);
            return ptr::null_mut();
        }
    };
    let digest = vault::hash_payment_code(&pid, &code);
    match env.new_string(digest) {
        Ok(js) => js.into_raw(),
        Err(e) => {
            throw_illegal_arg(&mut env, &format!("JNI error: {e}"));
            ptr::null_mut()
        }
    }
}
