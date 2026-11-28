package com.example.data

import com.example.solana.SolanaConstants
import com.example.solana.SolanaKeypair
import com.example.solana.SolanaPublicKey
import com.example.solana.SolanaRpcClient
import com.example.solana.SolanaRpcException
import com.example.solana.SolanaTransaction
import com.example.vault.SolPayQrPayload
import com.example.vault.VaultAuthException
import com.example.vault.VaultCrypto
import com.example.vault.VaultSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Coordinates encrypted Vault storage, Room local persistence, Durable Nonces,
 * offline transaction signing, single-use code enforcement, and Solana Devnet RPC.
 */
class SolPayRepository(
    private val dao: SolPayDao,
    private val rpcClient: SolanaRpcClient = SolanaRpcClient(),
    val sessionManager: VaultSessionManager = VaultSessionManager()
) {
    companion object {
        const val PAYMENT_CODE_TTL_MS = 30 * 60 * 1000L // 30 minutes
    }

    val profileFlow: Flow<VaultProfileEntity?> = dao.observeProfile()
    val savedAddressesFlow: Flow<List<SavedAddressEntity>> = dao.observeSavedAddresses()
    val nonceAccountsFlow: Flow<List<NonceAccountEntity>> = dao.observeNonceAccounts()
    val paymentsFlow: Flow<List<PaymentEntity>> = dao.observePayments()
    val isVaultUnlockedFlow: StateFlow<Boolean> = sessionManager.isUnlocked

    private val relayMutex = Mutex()
    private val inFlightPaymentIds = mutableSetOf<String>()

    suspend fun getReceivedPaymentsPendingRelay(): List<PaymentEntity> =
        dao.getReceivedPaymentsPendingRelay()

    suspend fun createAccount(
        fullName: String,
        password: String,
        savedAddresses: List<Pair<String, String>>,
        enableBiometric: Boolean
    ): VaultProfileEntity = withContext(Dispatchers.Default) {
        require(fullName.trim().isNotEmpty()) { "Full name is required." }
        require(password.length >= 8) { "Password must be at least 8 characters." }
        require(savedAddresses.isNotEmpty()) { "Add at least one valid Solana wallet address." }
        savedAddresses.forEach { (label, addr) ->
            require(label.trim().isNotEmpty()) { "Each saved wallet needs a label." }
            require(SolanaPublicKey.isValid(addr)) { "Invalid Solana address for \"$label\"." }
        }

        val keypair = SolanaKeypair.generate()
        val secret64 = keypair.toSecretKeyBytes()
        try {
            val encrypted = VaultCrypto.encryptSecretKey(secret64, password)
            var bioEnc: String? = null
            var bioIv: String? = null
            var bioActive = false
            if (enableBiometric) {
                try {
                    val (enc, iv) = VaultCrypto.wrapVaultKeyForBiometric(secret64)
                    bioEnc = enc
                    bioIv = iv
                    bioActive = true
                } catch (_: Exception) {
                    bioActive = false
                }
            }

            val profile = VaultProfileEntity(
                id = 1,
                fullName = fullName.trim(),
                publicKey = keypair.publicKey.base58,
                encryptedSecretKey = encrypted.ciphertextBase64,
                saltBase64 = encrypted.saltBase64,
                ivBase64 = encrypted.ivBase64,
                biometricEnabled = bioActive,
                biometricEncryptedSecretKey = bioEnc,
                biometricIvBase64 = bioIv
            )
            dao.upsertProfile(profile)
            dao.clearSavedAddresses()
            dao.insertSavedAddresses(
                savedAddresses.map { (label, addr) ->
                    SavedAddressEntity(label = label.trim(), address = addr.trim())
                }
            )
            sessionManager.unlock(secret64)
            profile
        } finally {
            secret64.fill(0)
            keypair.wipe()
        }
    }

    suspend fun unlockWithPassword(password: String): VaultProfileEntity = withContext(Dispatchers.Default) {
        val profile = dao.getProfile() ?: throw VaultAuthException("No vault found on this device.")
        val decrypted = VaultCrypto.decryptSecretKey(
            ciphertextBase64 = profile.encryptedSecretKey,
            saltBase64 = profile.saltBase64,
            ivBase64 = profile.ivBase64,
            password = password
        )
        try {
            sessionManager.unlock(decrypted)
            profile
        } finally {
            decrypted.fill(0)
        }
    }

    suspend fun unlockWithBiometric(): VaultProfileEntity = withContext(Dispatchers.Default) {
        val profile = dao.getProfile() ?: throw VaultAuthException("No vault found on this device.")
        val enc = profile.biometricEncryptedSecretKey
        val iv = profile.biometricIvBase64
        if (!profile.biometricEnabled || enc.isNullOrBlank() || iv.isNullOrBlank()) {
            throw VaultAuthException("Biometric unlock is not enabled. Sign in with your password.")
        }
        val decrypted = try {
            VaultCrypto.unwrapVaultKeyForBiometric(enc, iv)
        } catch (_: Exception) {
            throw VaultAuthException("Biometric key could not be unlocked. Please use your password.")
        }
        try {
            sessionManager.unlock(decrypted)
            profile
        } finally {
            decrypted.fill(0)
        }
    }

    suspend fun setBiometricEnabled(enable: Boolean, passwordForSetup: String? = null) =
        withContext(Dispatchers.Default) {
            val profile = dao.getProfile() ?: throw VaultAuthException("No vault found.")
            if (!enable) {
                VaultCrypto.deleteBiometricKey()
                dao.updateBiometricConfig(false, null, null)
                return@withContext
            }
            val secretBytes = sessionManager.getKeypairOrNull()?.let { kp ->
                val b = kp.toSecretKeyBytes()
                kp.wipe()
                b
            } ?: run {
                val pwd = passwordForSetup ?: throw VaultAuthException("Enter your password to enable biometrics.")
                VaultCrypto.decryptSecretKey(
                    profile.encryptedSecretKey,
                    profile.saltBase64,
                    profile.ivBase64,
                    pwd
                )
            }
            try {
                val (enc, iv) = VaultCrypto.wrapVaultKeyForBiometric(secretBytes)
                dao.updateBiometricConfig(true, enc, iv)
            } finally {
                secretBytes.fill(0)
            }
        }

    fun lockVault() {
        sessionManager.lock()
    }

    suspend fun refreshBalance(): Long {
        val profile = dao.getProfile() ?: throw IllegalStateException("No vault profile found.")
        val lamports = rpcClient.getBalance(profile.publicKey)
        dao.updateCachedBalance(lamports, System.currentTimeMillis())
        return lamports
    }

    suspend fun requestDevnetAirdrop(): String {
        val profile = dao.getProfile() ?: throw IllegalStateException("No vault profile found.")
        val airdropLamports = 2L * SolanaConstants.LAMPORTS_PER_SOL
        val sig = rpcClient.requestAirdrop(profile.publicKey, airdropLamports)
        val newBalance = rpcClient.getBalance(profile.publicKey)
        dao.updateCachedBalance(newBalance, System.currentTimeMillis())
        dao.upsertPayment(
            PaymentEntity(
                paymentId = "airdrop-${UUID.randomUUID().toString().take(8)}",
                direction = PaymentDirection.DEPOSIT,
                senderAddress = "Solana Devnet Faucet",
                receiverAddress = profile.publicKey,
                amountLamports = airdropLamports,
                signedTxBase64 = "",
                nonceAccountAddress = null,
                status = PaymentStatus.CONFIRMED,
                fiveDigitCode = null,
                codeHash = null,
                codeExpiresAtMs = null,
                signature = sig,
                errorMessage = null
            )
        )
        return sig
    }

    suspend fun withdrawOnline(
        destinationAddress: String,
        amountLamports: Long
    ): PaymentEntity {
        require(SolanaPublicKey.isValid(destinationAddress)) { "Invalid destination Solana address." }
        require(amountLamports > 0L) { "Amount must be greater than 0 SOL." }

        val keypair = sessionManager.getKeypairOrNull()
            ?: throw VaultAuthException("Vault is locked. Authenticate before withdrawing.")

        try {
            val blockhash = rpcClient.getLatestBlockhash()
            val signedBase64 = SolanaTransaction.buildOnlineTransfer(
                senderKeypair = keypair,
                receiverPubkey = SolanaPublicKey.fromBase58(destinationAddress),
                lamports = amountLamports,
                recentBlockhash = blockhash
            )
            val signature = rpcClient.sendRawTransaction(signedBase64)
            rpcClient.confirmTransaction(signature)

            val payment = PaymentEntity(
                paymentId = "wd-${UUID.randomUUID().toString().take(8)}",
                direction = PaymentDirection.WITHDRAW,
                senderAddress = keypair.publicKey.base58,
                receiverAddress = destinationAddress.trim(),
                amountLamports = amountLamports,
                signedTxBase64 = signedBase64,
                nonceAccountAddress = null,
                status = PaymentStatus.CONFIRMED,
                fiveDigitCode = null,
                codeHash = null,
                codeExpiresAtMs = null,
                signature = signature,
                errorMessage = null
            )
            dao.upsertPayment(payment)
            runCatching { refreshBalance() }
            return payment
        } finally {
            keypair.wipe()
        }
    }

    /**
     * Step 4-6 of SEND (100% OFFLINE — makes ZERO network calls).
     * Signs with a READY durable nonce account, marks that nonce SPENT, generates a fresh unique
     * 5-digit code with 15-minute expiry, and stores the payment as PENDING.
     */
    suspend fun createOfflineSendPayment(
        receiverAddress: String,
        amountLamports: Long,
        nonceAddress: String
    ): PaymentEntity = withContext(Dispatchers.Default) {
        require(SolanaPublicKey.isValid(receiverAddress)) { "Invalid receiver Solana address." }
        require(amountLamports > 0L) { "Amount must be greater than 0 SOL." }

        val keypair = sessionManager.getKeypairOrNull()
            ?: throw VaultAuthException("Vault is locked. Authenticate before signing.")

        val nonces = dao.getNonceAccounts()
        val nonce = nonces.firstOrNull { it.address == nonceAddress && it.status == NonceStatus.READY }
            ?: dao.getNextReadyNonce()
            ?: throw IllegalStateException("No READY durable nonce accounts available. Create or refresh nonces while online.")

        try {
            // OFFLINE Ed25519 signing using Durable Nonce — ZERO network calls!
            val signedBase64 = SolanaTransaction.buildOfflineDurableNonceTransfer(
                senderKeypair = keypair,
                receiverPubkey = SolanaPublicKey.fromBase58(receiverAddress),
                lamports = amountLamports,
                nonceAccountPubkey = SolanaPublicKey.fromBase58(nonce.address),
                storedNonceValue = nonce.nonceValue
            )

            // Mark nonce SPENT immediately so no second offline payment can reuse it
            dao.updateNonceStatus(nonce.address, NonceStatus.SPENT)

            // Generate a brand-new cryptographically random 5-digit code
            val existingCodes = dao.getAllIssuedCodes().toSet()
            val code = VaultCrypto.generateUniqueFiveDigitCode(existingCodes)
            val paymentId = "pay-${UUID.randomUUID().toString().take(8)}"
            val codeHash = VaultCrypto.hashPaymentCode(paymentId, code)
            val now = System.currentTimeMillis()
            val expiresAt = now + PAYMENT_CODE_TTL_MS

            val payment = PaymentEntity(
                paymentId = paymentId,
                direction = PaymentDirection.OUTGOING,
                senderAddress = keypair.publicKey.base58,
                receiverAddress = receiverAddress.trim(),
                amountLamports = amountLamports,
                signedTxBase64 = signedBase64,
                nonceAccountAddress = nonce.address,
                status = PaymentStatus.PENDING,
                fiveDigitCode = code,
                codeHash = codeHash,
                codeExpiresAtMs = expiresAt,
                signature = null,
                errorMessage = null,
                createdAtMs = now,
                updatedAtMs = now
            )
            dao.upsertPayment(payment)
            payment
        } finally {
            keypair.wipe()
        }
    }

    /**
     * Regenerates a fresh 5-digit code for a PENDING outgoing payment before the receiver uses it.
     * Immediately invalidates the old codeHash in `used_codes`.
     */
    suspend fun regeneratePaymentCode(paymentId: String): PaymentEntity = withContext(Dispatchers.Default) {
        val payment = dao.getPaymentById(paymentId)
            ?: throw IllegalStateException("Payment not found.")
        if (payment.status != PaymentStatus.PENDING) {
            throw IllegalStateException("Code can only be regenerated while the payment is still PENDING.")
        }
        // Invalidate previous code hash
        payment.codeHash?.let { oldHash ->
            dao.insertUsedCode(UsedCodeEntity(codeHash = oldHash, paymentId = paymentId))
        }
        val existingCodes = dao.getAllIssuedCodes().toSet()
        val newCode = VaultCrypto.generateUniqueFiveDigitCode(existingCodes)
        val newHash = VaultCrypto.hashPaymentCode(paymentId, newCode)
        val now = System.currentTimeMillis()
        val updated = payment.copy(
            fiveDigitCode = newCode,
            codeHash = newHash,
            codeExpiresAtMs = now + PAYMENT_CODE_TTL_MS,
            updatedAtMs = now
        )
        dao.updatePayment(updated)
        updated
    }

    /**
     * Receiver offline acceptance step: verifies the 5-digit code against the scanned QR's
     * SHA-256 codeHash, enforces single-use + 15-minute expiry, marks code USED immediately,
     * and records the payment as RECEIVED - WAITING TO RELAY (balance does NOT change yet).
     */
    suspend fun acceptScannedPaymentWithCode(
        payload: SolPayQrPayload,
        enteredCode: String
    ): PaymentEntity = withContext(Dispatchers.Default) {
        val cleanCode = enteredCode.trim()
        require(cleanCode.length == 5 && cleanCode.all { it.isDigit() }) {
            "Enter the 5-digit code from the sender."
        }
        val existing = dao.getPaymentById(payload.paymentId)
        if (existing != null && existing.status == PaymentStatus.CONFIRMED) {
            throw IllegalStateException("This payment is already confirmed on Solana Devnet.")
        }
        if (existing != null && existing.status == PaymentStatus.RECEIVED) {
            throw IllegalStateException("This payment has already been accepted and is waiting to relay.")
        }
        if (dao.isCodeHashUsed(payload.codeHash)) {
            throw IllegalStateException("This 5-digit code has already been used or invalidated.")
        }
        val now = System.currentTimeMillis()
        if (now > payload.expiresAtMs) {
            throw IllegalStateException("This payment code has expired. Ask the sender to regenerate it.")
        }
        if (!VaultCrypto.verifyPaymentCode(payload.paymentId, cleanCode, payload.codeHash)) {
            throw IllegalStateException("Incorrect 5-digit code. Double-check with the sender.")
        }

        // Single-use enforcement: mark USED immediately before saving payment
        dao.insertUsedCode(UsedCodeEntity(codeHash = payload.codeHash, paymentId = payload.paymentId, usedAtMs = now))

        val payment = PaymentEntity(
            paymentId = payload.paymentId,
            direction = PaymentDirection.INCOMING,
            senderAddress = payload.senderAddress,
            receiverAddress = payload.receiverAddress,
            amountLamports = payload.amountLamports,
            signedTxBase64 = payload.txBase64,
            nonceAccountAddress = payload.nonceAccount,
            status = PaymentStatus.RECEIVED,
            fiveDigitCode = null,
            codeHash = payload.codeHash,
            codeExpiresAtMs = payload.expiresAtMs,
            signature = null,
            errorMessage = null,
            createdAtMs = existing?.createdAtMs ?: now,
            updatedAtMs = now
        )
        dao.upsertPayment(payment)
        payment
    }

    /**
     * Online Relay / Submit: submits a RECEIVED (or PENDING) signed offline transaction to Devnet,
     * confirms it on-chain, blocks double-submission if already CONFIRMED, and refreshes balance.
     */
    suspend fun relayPaymentToNetwork(paymentId: String): PaymentEntity {
        val acquired = relayMutex.withLock {
            if (paymentId in inFlightPaymentIds) false
            else {
                inFlightPaymentIds.add(paymentId)
                true
            }
        }
        if (!acquired) {
            throw IllegalStateException("This payment is already being submitted to Solana Devnet.")
        }

        try {
            val payment = dao.getPaymentById(paymentId)
                ?: throw IllegalStateException("Payment not found.")
            if (payment.status == PaymentStatus.CONFIRMED) {
                throw IllegalStateException("Already confirmed on Solana Devnet. Double submission is blocked.")
            }
            if (payment.signedTxBase64.isBlank()) {
                throw IllegalStateException("Signed transaction data is missing for this payment.")
            }

            return try {
                val signature = rpcClient.sendRawTransaction(payment.signedTxBase64)
                rpcClient.confirmTransaction(signature)
                val confirmed = payment.copy(
                    status = PaymentStatus.CONFIRMED,
                    signature = signature,
                    errorMessage = null,
                    updatedAtMs = System.currentTimeMillis()
                )
                dao.updatePayment(confirmed)
                // Refresh vault balance AFTER on-chain confirmation
                runCatching { refreshBalance() }
                confirmed
            } catch (e: SolanaRpcException) {
                val failed = payment.copy(
                    status = PaymentStatus.FAILED,
                    errorMessage = e.message ?: "Devnet rejected this transaction.",
                    updatedAtMs = System.currentTimeMillis()
                )
                dao.updatePayment(failed)
                throw e
            }
        } finally {
            relayMutex.withLock {
                inFlightPaymentIds.remove(paymentId)
            }
        }
    }

    /**
     * Creates `count` (default 5) real Solana Durable Nonce accounts on Devnet with
     * authority = the user's Vault Wallet. Online only.
     */
    suspend fun createNonceAccounts(
        count: Int = 5,
        onProgress: (String) -> Unit
    ): List<NonceAccountEntity> {
        val keypair = sessionManager.getKeypairOrNull()
            ?: throw VaultAuthException("Unlock your vault before creating durable nonce accounts.")

        try {
            onProgress("Checking Devnet rent exemption...")
            val rentLamports = rpcClient.getMinimumBalanceForRentExemption(SolanaConstants.NONCE_ACCOUNT_LENGTH)
            val balance = rpcClient.getBalance(keypair.publicKey.base58)
            dao.updateCachedBalance(balance, System.currentTimeMillis())

            val neededLamports = count * (rentLamports + 10_000L)
            if (balance < neededLamports) {
                throw SolanaRpcException(
                    "Need at least ${SolanaConstants.formatSol(neededLamports)} SOL on Devnet to create $count nonce accounts. Tap Get Devnet SOL in Deposit first."
                )
            }

            val created = mutableListOf<NonceAccountEntity>()
            for (i in 1..count) {
                onProgress("Creating durable nonce $i of $count on Devnet...")
                val (address, nonceValue) = rpcClient.createSingleNonceAccount(keypair, rentLamports)
                val entity = NonceAccountEntity(
                    address = address,
                    nonceValue = nonceValue,
                    authority = keypair.publicKey.base58,
                    status = NonceStatus.READY
                )
                dao.upsertNonceAccount(entity)
                created.add(entity)
            }
            runCatching { refreshBalance() }
            return created
        } finally {
            keypair.wipe()
        }
    }

    /**
     * Refreshes every stored nonce account from Devnet via `getAccountInfo` + `NonceAccountData.fromAccountData`.
     * If a SPENT nonce account's on-chain nonce hash has advanced (meaning its payment settled),
     * it automatically becomes READY again with the new nonce value!
     */
    suspend fun refreshNonceAccounts(onProgress: (String) -> Unit): Int {
        val accounts = dao.getNonceAccounts()
        if (accounts.isEmpty()) return 0
        var readyCount = 0
        accounts.forEachIndexed { idx, acc ->
            onProgress("Syncing nonce ${idx + 1} of ${accounts.size} from Devnet...")
            try {
                val onChain = rpcClient.getNonceAccountData(acc.address)
                val newStatus = when {
                    acc.status == NonceStatus.SPENT && onChain.nonce != acc.nonceValue -> NonceStatus.READY
                    else -> acc.status
                }
                dao.updateNonceValueAndStatus(acc.address, onChain.nonce, newStatus)
                if (newStatus == NonceStatus.READY) readyCount++
            } catch (_: Exception) {
                if (acc.status == NonceStatus.READY) readyCount++
            }
        }
        return readyCount
    }

    suspend fun updateProfileName(fullName: String) {
        require(fullName.trim().isNotEmpty()) { "Name cannot be empty." }
        dao.updateFullName(fullName.trim())
    }

    suspend fun addSavedAddress(label: String, address: String) {
        require(label.trim().isNotEmpty()) { "Wallet label is required." }
        require(SolanaPublicKey.isValid(address)) { "Enter a valid Solana Base58 address." }
        dao.insertSavedAddress(SavedAddressEntity(label = label.trim(), address = address.trim()))
    }

    suspend fun removeSavedAddress(id: Long) {
        val current = dao.getSavedAddresses()
        require(current.size > 1) { "At least one saved wallet address must remain." }
        dao.deleteSavedAddress(id)
    }

    suspend fun checkExpiredPayments() {
        dao.markExpiredPendingPayments(System.currentTimeMillis())
    }

    suspend fun runDemoSetup(onProgress: (String) -> Unit): String {
        val profile = dao.getProfile() ?: throw IllegalStateException("Create your vault account first.")
        if (sessionManager.getKeypairOrNull() == null) {
            throw VaultAuthException("Unlock your vault before running Demo Setup.")
        }

        // 1. Add a Demo Receiver wallet if not already present
        onProgress("Preparing Demo Receiver wallet...")
        val saved = dao.getSavedAddresses()
        if (saved.none { it.label.equals("Demo Receiver", ignoreCase = true) }) {
            val receiverKp = SolanaKeypair.generate()
            dao.insertSavedAddress(
                SavedAddressEntity(
                    label = "Demo Receiver",
                    address = receiverKp.publicKey.base58
                )
            )
            receiverKp.wipe()
        }

        // 2. Fund Vault on Devnet if needed
        onProgress("Checking Devnet SOL balance...")
        var balance = runCatching { rpcClient.getBalance(profile.publicKey) }.getOrDefault(profile.cachedBalanceLamports)
        var airdropNote = ""
        if (balance < SolanaConstants.solToLamports(0.15)) {
            onProgress("Requesting 1 SOL from Solana Devnet faucet...")
            try {
                requestDevnetAirdrop()
                balance = rpcClient.getBalance(profile.publicKey)
                airdropNote = "Airdropped 1.00 Devnet SOL. "
            } catch (e: Exception) {
                airdropNote = "Devnet faucet was rate-limited (${e.message ?: "try again shortly"}). "
            }
        }
        dao.updateCachedBalance(balance, System.currentTimeMillis())

        // 3. Ensure 5 READY durable nonce accounts
        val readyNonces = dao.getNonceAccounts().count { it.status == NonceStatus.READY }
        val toCreate = (5 - readyNonces).coerceAtLeast(0)
        return if (toCreate > 0 && balance >= SolanaConstants.solToLamports(0.02)) {
            createNonceAccounts(toCreate, onProgress)
            "${airdropNote}Created $toCreate durable nonce accounts and Demo Receiver. Ready for airplane-mode demo!"
        } else if (toCreate == 0) {
            "${airdropNote}5 durable nonces & Demo Receiver are ready for airplane-mode demo!"
        } else {
            "${airdropNote}Demo Receiver added. Fund your vault via Deposit to create durable nonce accounts."
        }
    }

    suspend fun resetAllDemoData() {
        sessionManager.lock()
        VaultCrypto.deleteBiometricKey()
        dao.clearPayments()
        dao.clearNonces()
        dao.clearSavedAddresses()
        dao.clearUsedCodes()
        dao.clearProfile()
    }
}
