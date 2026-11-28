package com.example.solana

import com.example.rust.SolPayCryptoEngine
import org.bouncycastle.util.encoders.Base64
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Solana protocol constants and binary transaction builder for SOL PAY.
 *
 * DURABLE NONCE FLOW (MANDATORY FOR OFFLINE PAYMENTS):
 * Standard Solana transactions expire ~60-90 seconds after their recentBlockhash is fetched.
 * That makes offline phone-to-phone payments impossible if either device is offline for minutes or hours.
 *
 * Instead, Sol Pay uses Solana Durable Nonce Accounts:
 *  1. While online, the user creates 5 on-chain Nonce Accounts (80 bytes each) owned by SystemProgram,
 *     with `authorizedPubkey` set to the user's Vault Wallet.
 *  2. Each Nonce Account stores a 32-byte durable nonce hash on-chain. Sol Pay caches both the
 *     Nonce Account address and its current nonce hash locally in Room.
 *  3. When SENDING OFFLINE (zero network calls):
 *     - Sol Pay picks an unused READY Nonce Account.
 *     - Instruction #0 MUST be `SystemProgram.nonceAdvance(noncePubkey, authorityPubkey)`.
 *     - Instruction #1 is `SystemProgram.transfer(fromPubkey, toPubkey, lamports)`.
 *     - `recentBlockhash` of the transaction message is set to the Nonce Account's stored nonce hash.
 *     - The Vault Wallet signs the serialized message offline with Ed25519.
 *     - That Nonce Account is immediately marked SPENT locally so no second payment can reuse it.
 *  4. When ANY phone later reaches the internet and relays the signed transaction:
 *     - Solana validators verify that Instruction #0 advances the nonce and that `recentBlockhash`
 *       matches the on-chain stored nonce hash.
 *     - Execution advances the on-chain nonce hash to a new blockhash AND executes the SOL transfer
 *       atomically, making replay / double-submission cryptographically impossible on-chain.
 */
object SolanaConstants {
    const val DEVNET_RPC_URL = "https://api.devnet.solana.com"
    const val DEVNET_EXPLORER_TX_BASE = "https://explorer.solana.com/tx/"
    const val DEVNET_CLUSTER_QUERY = "?cluster=devnet"
    const val LAMPORTS_PER_SOL = 1_000_000_000L
    const val ESTIMATED_FEE_LAMPORTS = 5_000L
    const val NONCE_ACCOUNT_LENGTH = 80L

    fun explorerTxUrl(signature: String): String =
        "$DEVNET_EXPLORER_TX_BASE$signature$DEVNET_CLUSTER_QUERY"

    fun lamportsToSol(lamports: Long): Double = lamports.toDouble() / LAMPORTS_PER_SOL.toDouble()

    fun solToLamports(sol: Double): Long = Math.round(sol * LAMPORTS_PER_SOL)

    fun formatSol(lamports: Long, decimals: Int = 4): String {
        val sol = lamportsToSol(lamports)
        return String.format("%.${decimals}f", sol).trimEnd('0').trimEnd('.').let {
            if (it.isEmpty() || it == "-0") "0" else if (!it.contains('.')) "$it.00" else it
        }
    }
}

data class AccountMeta(
    val pubkey: SolanaPublicKey,
    val isSigner: Boolean,
    val isWritable: Boolean
)

data class TransactionInstruction(
    val programId: SolanaPublicKey,
    val keys: List<AccountMeta>,
    val data: ByteArray
)

/**
 * Parsed representation of an 80-byte Solana SystemProgram Nonce Account.
 * Matches `@solana/web3.js` `NonceAccount.fromAccountData(buffer)`.
 *
 * Binary layout (little-endian):
 *   0..3   : version (u32) -> 1 (Current)
 *   4..7   : state (u32) -> 0 (Uninitialized), 1 (Initialized)
 *   8..39  : authorizedPubkey (32 bytes)
 *   40..71 : nonce (32 bytes) -> Base58 durable nonce value used as recentBlockhash
 *   72..79 : feeCalculator.lamportsPerSignature (u64)
 */
data class NonceAccountData(
    val version: Int,
    val state: Int,
    val authorizedPubkey: SolanaPublicKey,
    val nonce: String,
    val lamportsPerSignature: Long
) {
    companion object {
        fun fromAccountData(data: ByteArray): NonceAccountData {
            require(data.size >= 80) { "Invalid nonce account data size: ${data.size} bytes (expected 80)" }
            val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val version = buf.int
            val state = buf.int
            val authBytes = ByteArray(32)
            buf.get(authBytes)
            val nonceBytes = ByteArray(32)
            buf.get(nonceBytes)
            val lamportsPerSig = buf.long
            require(state == 1) { "Nonce account is not initialized on devnet" }
            return NonceAccountData(
                version = version,
                state = state,
                authorizedPubkey = SolanaPublicKey(authBytes),
                nonce = Base58.encode(nonceBytes),
                lamportsPerSignature = lamportsPerSig
            )
        }
    }
}

/**
 * Solana SystemProgram instruction builders matching `@solana/web3.js` SystemProgram.
 */
object SystemProgram {
    private const val IX_CREATE_ACCOUNT = 0
    private const val IX_TRANSFER = 2
    private const val IX_ADVANCE_NONCE_ACCOUNT = 4
    private const val IX_INITIALIZE_NONCE_ACCOUNT = 6

    fun createAccount(
        fromPubkey: SolanaPublicKey,
        newAccountPubkey: SolanaPublicKey,
        lamports: Long,
        space: Long,
        programId: SolanaPublicKey
    ): TransactionInstruction {
        val data = ByteBuffer.allocate(4 + 8 + 8 + 32)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(IX_CREATE_ACCOUNT)
            .putLong(lamports)
            .putLong(space)
            .put(programId.bytes)
            .array()
        return TransactionInstruction(
            programId = SolanaPublicKey.SYSTEM_PROGRAM,
            keys = listOf(
                AccountMeta(fromPubkey, isSigner = true, isWritable = true),
                AccountMeta(newAccountPubkey, isSigner = true, isWritable = true)
            ),
            data = data
        )
    }

    fun transfer(
        fromPubkey: SolanaPublicKey,
        toPubkey: SolanaPublicKey,
        lamports: Long
    ): TransactionInstruction {
        require(lamports > 0L) { "Transfer amount must be greater than zero" }
        val data = ByteBuffer.allocate(4 + 8)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(IX_TRANSFER)
            .putLong(lamports)
            .array()
        return TransactionInstruction(
            programId = SolanaPublicKey.SYSTEM_PROGRAM,
            keys = listOf(
                AccountMeta(fromPubkey, isSigner = true, isWritable = true),
                AccountMeta(toPubkey, isSigner = false, isWritable = true)
            ),
            data = data
        )
    }

    fun initializeNonceAccount(
        noncePubkey: SolanaPublicKey,
        authorizedPubkey: SolanaPublicKey
    ): TransactionInstruction {
        val data = ByteBuffer.allocate(4 + 32)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(IX_INITIALIZE_NONCE_ACCOUNT)
            .put(authorizedPubkey.bytes)
            .array()
        return TransactionInstruction(
            programId = SolanaPublicKey.SYSTEM_PROGRAM,
            keys = listOf(
                AccountMeta(noncePubkey, isSigner = false, isWritable = true),
                AccountMeta(SolanaPublicKey.SYSVAR_RECENT_BLOCKHASHES, isSigner = false, isWritable = false),
                AccountMeta(SolanaPublicKey.SYSVAR_RENT, isSigner = false, isWritable = false)
            ),
            data = data
        )
    }

    /**
     * Builds the SystemProgram.createNonceAccount pair: [createAccount, initializeNonceAccount].
     */
    fun createNonceAccountInstructions(
        fromPubkey: SolanaPublicKey,
        noncePubkey: SolanaPublicKey,
        authorizedPubkey: SolanaPublicKey,
        lamports: Long
    ): List<TransactionInstruction> = listOf(
        createAccount(
            fromPubkey = fromPubkey,
            newAccountPubkey = noncePubkey,
            lamports = lamports,
            space = SolanaConstants.NONCE_ACCOUNT_LENGTH,
            programId = SolanaPublicKey.SYSTEM_PROGRAM
        ),
        initializeNonceAccount(
            noncePubkey = noncePubkey,
            authorizedPubkey = authorizedPubkey
        )
    )

    /**
     * MUST be instruction #0 in any durable-nonce transaction.
     */
    fun nonceAdvance(
        noncePubkey: SolanaPublicKey,
        authorizedPubkey: SolanaPublicKey
    ): TransactionInstruction {
        val data = ByteBuffer.allocate(4)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(IX_ADVANCE_NONCE_ACCOUNT)
            .array()
        return TransactionInstruction(
            programId = SolanaPublicKey.SYSTEM_PROGRAM,
            keys = listOf(
                AccountMeta(noncePubkey, isSigner = false, isWritable = true),
                AccountMeta(SolanaPublicKey.SYSVAR_RECENT_BLOCKHASHES, isSigner = false, isWritable = false),
                AccountMeta(authorizedPubkey, isSigner = true, isWritable = false)
            ),
            data = data
        )
    }
}

/**
 * Legacy Solana Transaction compiler & Ed25519 signer.
 */
class SolanaTransaction(
    val feePayer: SolanaPublicKey,
    val recentBlockhash: String,
    val instructions: List<TransactionInstruction>
) {
    private data class CompiledMessage(
        val messageBytes: ByteArray,
        val signerKeys: List<SolanaPublicKey>
    )

    private fun compileMessage(): CompiledMessage {
        // Merge duplicate account metas, preserving highest privileges (signer, writable)
        val merged = linkedMapOf<SolanaPublicKey, AccountMeta>()

        fun upsert(pubkey: SolanaPublicKey, isSigner: Boolean, isWritable: Boolean) {
            val existing = merged[pubkey]
            if (existing == null) {
                merged[pubkey] = AccountMeta(pubkey, isSigner, isWritable)
            } else {
                merged[pubkey] = AccountMeta(
                    pubkey = pubkey,
                    isSigner = existing.isSigner || isSigner,
                    isWritable = existing.isWritable || isWritable
                )
            }
        }

        // Fee payer is ALWAYS writable signer at index 0
        upsert(feePayer, isSigner = true, isWritable = true)

        for (ix in instructions) {
            for (meta in ix.keys) {
                upsert(meta.pubkey, meta.isSigner, meta.isWritable)
            }
            upsert(ix.programId, isSigner = false, isWritable = false)
        }

        val allAccounts = merged.values.toList()
        val writableSigners = mutableListOf<AccountMeta>()
        val readonlySigners = mutableListOf<AccountMeta>()
        val writableNonSigners = mutableListOf<AccountMeta>()
        val readonlyNonSigners = mutableListOf<AccountMeta>()

        // Ensure feePayer is strictly first in writableSigners
        writableSigners.add(merged.getValue(feePayer))
        for (meta in allAccounts) {
            if (meta.pubkey == feePayer) continue
            when {
                meta.isSigner && meta.isWritable -> writableSigners.add(meta)
                meta.isSigner && !meta.isWritable -> readonlySigners.add(meta)
                !meta.isSigner && meta.isWritable -> writableNonSigners.add(meta)
                else -> readonlyNonSigners.add(meta)
            }
        }

        val orderedAccounts = writableSigners + readonlySigners + writableNonSigners + readonlyNonSigners
        val keyToIndex = orderedAccounts.mapIndexed { idx, meta -> meta.pubkey to idx }.toMap()

        val numRequiredSignatures = writableSigners.size + readonlySigners.size
        val numReadonlySigned = readonlySigners.size
        val numReadonlyUnsigned = readonlyNonSigners.size

        val out = ByteArrayOutputStream()
        // Header (3 bytes)
        out.write(numRequiredSignatures)
        out.write(numReadonlySigned)
        out.write(numReadonlyUnsigned)

        // Account keys
        writeCompactU16(out, orderedAccounts.size)
        for (meta in orderedAccounts) {
            out.write(meta.pubkey.bytes)
        }

        // Recent blockhash (or durable nonce value) — must be 32 bytes
        val blockhashBytes = Base58.decode(recentBlockhash)
        require(blockhashBytes.size == 32) { "Blockhash / durable nonce must decode to 32 bytes" }
        out.write(blockhashBytes)

        // Compiled instructions
        writeCompactU16(out, instructions.size)
        for (ix in instructions) {
            out.write(keyToIndex.getValue(ix.programId))
            writeCompactU16(out, ix.keys.size)
            for (meta in ix.keys) {
                out.write(keyToIndex.getValue(meta.pubkey))
            }
            writeCompactU16(out, ix.data.size)
            out.write(ix.data)
        }

        val signerKeys = (writableSigners + readonlySigners).map { it.pubkey }
        return CompiledMessage(out.toByteArray(), signerKeys)
    }

    /**
     * Signs this transaction with the provided keypairs and returns the serialized wire bytes.
     */
    fun signAndSerialize(signers: List<SolanaKeypair>): ByteArray {
        val compiled = compileMessage()
        val signerMap = signers.associateBy { it.publicKey }

        val out = ByteArrayOutputStream()
        writeCompactU16(out, compiled.signerKeys.size)
        for (signerPubkey in compiled.signerKeys) {
            val kp = signerMap[signerPubkey]
                ?: throw IllegalArgumentException("Missing signer keypair for ${signerPubkey.shortAddress()}")
            val signature = kp.sign(compiled.messageBytes)
            require(signature.size == 64) { "Invalid Ed25519 signature length" }
            out.write(signature)
        }
        out.write(compiled.messageBytes)
        return out.toByteArray()
    }

    fun signAndSerializeBase64(signers: List<SolanaKeypair>): String =
        Base64.toBase64String(signAndSerialize(signers))

    companion object {
        fun writeCompactU16(out: ByteArrayOutputStream, value: Int) {
            var rem = value
            while (true) {
                var elem = rem and 0x7F
                rem = rem ushr 7
                if (rem == 0) {
                    out.write(elem)
                    break
                } else {
                    elem = elem or 0x80
                    out.write(elem)
                }
            }
        }

        /**
         * Builds and signs a 100% OFFLINE SOL transfer using a Solana Durable Nonce.
         * Executes inside Rust JNI (`libsolpay_rust_core.so`) when available; zero network calls.
         */
        fun buildOfflineDurableNonceTransfer(
            senderKeypair: SolanaKeypair,
            receiverPubkey: SolanaPublicKey,
            lamports: Long,
            nonceAccountPubkey: SolanaPublicKey,
            storedNonceValue: String
        ): String {
            val secretCopy = senderKeypair.toSecretKeyBytes()
            try {
                SolPayCryptoEngine.buildOfflineDurableNonceTxNativeOrNull(
                    senderSecretKey = secretCopy,
                    receiverAddress = receiverPubkey.base58,
                    lamports = lamports,
                    nonceAccountAddress = nonceAccountPubkey.base58,
                    storedNonceValue = storedNonceValue
                )?.let { return it }
            } finally {
                secretCopy.fill(0)
            }

            val tx = SolanaTransaction(
                feePayer = senderKeypair.publicKey,
                recentBlockhash = storedNonceValue,
                instructions = listOf(
                    // Instruction #0 MUST be AdvanceNonceAccount
                    SystemProgram.nonceAdvance(
                        noncePubkey = nonceAccountPubkey,
                        authorizedPubkey = senderKeypair.publicKey
                    ),
                    // Instruction #1 is the SOL transfer
                    SystemProgram.transfer(
                        fromPubkey = senderKeypair.publicKey,
                        toPubkey = receiverPubkey,
                        lamports = lamports
                    )
                )
            )
            return tx.signAndSerializeBase64(listOf(senderKeypair))
        }

        /**
         * Builds and signs a standard online SOL withdrawal using a latest Devnet blockhash.
         * Executes inside Rust JNI (`libsolpay_rust_core.so`) when available.
         */
        fun buildOnlineTransfer(
            senderKeypair: SolanaKeypair,
            receiverPubkey: SolanaPublicKey,
            lamports: Long,
            recentBlockhash: String
        ): String {
            val secretCopy = senderKeypair.toSecretKeyBytes()
            try {
                SolPayCryptoEngine.buildOnlineTransferTxNativeOrNull(
                    senderSecretKey = secretCopy,
                    receiverAddress = receiverPubkey.base58,
                    lamports = lamports,
                    recentBlockhash = recentBlockhash
                )?.let { return it }
            } finally {
                secretCopy.fill(0)
            }

            val tx = SolanaTransaction(
                feePayer = senderKeypair.publicKey,
                recentBlockhash = recentBlockhash,
                instructions = listOf(
                    SystemProgram.transfer(
                        fromPubkey = senderKeypair.publicKey,
                        toPubkey = receiverPubkey,
                        lamports = lamports
                    )
                )
            )
            return tx.signAndSerializeBase64(listOf(senderKeypair))
        }
    }
}
