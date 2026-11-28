package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Single-row encrypted vault profile stored locally in Room.
 * Never holds raw secret keys or plaintext passwords.
 */
@Entity(tableName = "vault_profile")
data class VaultProfileEntity(
    @PrimaryKey val id: Int = 1,
    val fullName: String,
    val publicKey: String,
    val encryptedSecretKey: String,
    val saltBase64: String,
    val ivBase64: String,
    val biometricEnabled: Boolean = false,
    val biometricEncryptedSecretKey: String? = null,
    val biometricIvBase64: String? = null,
    val cachedBalanceLamports: Long = 0L,
    val lastBalanceSyncMs: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_addresses")
data class SavedAddressEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val address: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

object NonceStatus {
    const val READY = "READY"
    const val SPENT = "SPENT"
}

@Entity(tableName = "nonce_accounts")
data class NonceAccountEntity(
    @PrimaryKey val address: String,
    val nonceValue: String,
    val authority: String,
    val status: String = NonceStatus.READY,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

object PaymentStatus {
    const val PENDING = "PENDING"
    const val RECEIVED = "RECEIVED"
    const val CONFIRMED = "CONFIRMED"
    const val FAILED = "FAILED"
    const val EXPIRED = "EXPIRED"
}

object PaymentDirection {
    const val OUTGOING = "OUTGOING"
    const val INCOMING = "INCOMING"
    const val WITHDRAW = "WITHDRAW"
    const val DEPOSIT = "DEPOSIT"
}

@Entity(tableName = "payments")
data class PaymentEntity(
    @PrimaryKey val paymentId: String,
    val direction: String,
    val senderAddress: String,
    val receiverAddress: String,
    val amountLamports: Long,
    val signedTxBase64: String,
    val nonceAccountAddress: String?,
    val status: String,
    val fiveDigitCode: String?,      // Populated only on Sender device for display/regeneration
    val codeHash: String?,           // SHA-256(paymentId:code) embedded in QR
    val codeExpiresAtMs: Long?,      // 15-minute expiry window
    val signature: String?,          // Devnet transaction signature once relayed/confirmed
    val errorMessage: String?,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Tracks every single-use 5-digit code (by paymentId + codeHash) that has been accepted
 * or invalidated via regeneration so no code can ever be accepted twice.
 */
@Entity(tableName = "used_codes")
data class UsedCodeEntity(
    @PrimaryKey val codeHash: String,
    val paymentId: String,
    val usedAtMs: Long = System.currentTimeMillis()
)
