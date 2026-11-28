package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SolPayDao {
    // Vault Profile
    @Query("SELECT * FROM vault_profile WHERE id = 1")
    fun observeProfile(): Flow<VaultProfileEntity?>

    @Query("SELECT * FROM vault_profile WHERE id = 1")
    suspend fun getProfile(): VaultProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: VaultProfileEntity)

    @Query("UPDATE vault_profile SET cachedBalanceLamports = :lamports, lastBalanceSyncMs = :syncMs WHERE id = 1")
    suspend fun updateCachedBalance(lamports: Long, syncMs: Long)

    @Query("UPDATE vault_profile SET fullName = :fullName WHERE id = 1")
    suspend fun updateFullName(fullName: String)

    @Query(
        "UPDATE vault_profile SET biometricEnabled = :enabled, " +
            "biometricEncryptedSecretKey = :encKey, biometricIvBase64 = :iv WHERE id = 1"
    )
    suspend fun updateBiometricConfig(enabled: Boolean, encKey: String?, iv: String?)

    // Saved Wallet Addresses
    @Query("SELECT * FROM saved_addresses ORDER BY createdAtMs ASC")
    fun observeSavedAddresses(): Flow<List<SavedAddressEntity>>

    @Query("SELECT * FROM saved_addresses ORDER BY createdAtMs ASC")
    suspend fun getSavedAddresses(): List<SavedAddressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedAddress(address: SavedAddressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedAddresses(addresses: List<SavedAddressEntity>)

    @Query("DELETE FROM saved_addresses WHERE id = :id")
    suspend fun deleteSavedAddress(id: Long)

    @Query("DELETE FROM saved_addresses")
    suspend fun clearSavedAddresses()

    // Durable Nonce Accounts
    @Query("SELECT * FROM nonce_accounts ORDER BY createdAtMs DESC")
    fun observeNonceAccounts(): Flow<List<NonceAccountEntity>>

    @Query("SELECT * FROM nonce_accounts ORDER BY createdAtMs ASC")
    suspend fun getNonceAccounts(): List<NonceAccountEntity>

    @Query("SELECT * FROM nonce_accounts WHERE status = 'READY' ORDER BY createdAtMs ASC LIMIT 1")
    suspend fun getNextReadyNonce(): NonceAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNonceAccount(nonce: NonceAccountEntity)

    @Query("UPDATE nonce_accounts SET status = :status, updatedAtMs = :now WHERE address = :address")
    suspend fun updateNonceStatus(address: String, status: String, now: Long = System.currentTimeMillis())

    @Query(
        "UPDATE nonce_accounts SET nonceValue = :nonceValue, status = :status, updatedAtMs = :now WHERE address = :address"
    )
    suspend fun updateNonceValueAndStatus(
        address: String,
        nonceValue: String,
        status: String,
        now: Long = System.currentTimeMillis()
    )

    // Payments
    @Query("SELECT * FROM payments ORDER BY createdAtMs DESC")
    fun observePayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE paymentId = :paymentId")
    suspend fun getPaymentById(paymentId: String): PaymentEntity?

    @Query("SELECT * FROM payments WHERE status = 'RECEIVED' ORDER BY createdAtMs ASC")
    suspend fun getReceivedPaymentsPendingRelay(): List<PaymentEntity>

    @Query("SELECT fiveDigitCode FROM payments WHERE fiveDigitCode IS NOT NULL")
    suspend fun getAllIssuedCodes(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayment(payment: PaymentEntity)

    @Update
    suspend fun updatePayment(payment: PaymentEntity)

    @Query(
        "UPDATE payments SET status = 'EXPIRED', updatedAtMs = :now " +
            "WHERE status = 'PENDING' AND codeExpiresAtMs IS NOT NULL AND codeExpiresAtMs < :now"
    )
    suspend fun markExpiredPendingPayments(now: Long = System.currentTimeMillis())

    // Used Single-Use Codes
    @Query("SELECT EXISTS(SELECT 1 FROM used_codes WHERE codeHash = :codeHash)")
    suspend fun isCodeHashUsed(codeHash: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUsedCode(usedCode: UsedCodeEntity)

    // Full Reset (Demo Reset)
    @Query("DELETE FROM vault_profile")
    suspend fun clearProfile()

    @Query("DELETE FROM nonce_accounts")
    suspend fun clearNonces()

    @Query("DELETE FROM payments")
    suspend fun clearPayments()

    @Query("DELETE FROM used_codes")
    suspend fun clearUsedCodes()
}
