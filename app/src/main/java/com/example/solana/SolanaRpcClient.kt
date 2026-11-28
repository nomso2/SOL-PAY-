package com.example.solana

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.bouncycastle.util.encoders.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Strictly DEVNET-ONLY Solana JSON-RPC client.
 * Hardcoded to https://api.devnet.solana.com — mainnet is never referenced or permitted.
 */
class SolanaRpcClient(
    private val rpcUrl: String = SolanaConstants.DEVNET_RPC_URL
) {
    init {
        require(rpcUrl.contains("devnet", ignoreCase = true)) {
            "Sol Pay is strictly Devnet-only. Refusing non-devnet RPC endpoint."
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val requestId = AtomicInteger(1)

    private suspend fun callRpc(method: String, params: JSONArray): JSONObject =
        withContext(Dispatchers.IO) {
            val payload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", requestId.getAndIncrement())
                put("method", method)
                put("params", params)
            }

            val request = Request.Builder()
                .url(rpcUrl)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            val response = try {
                client.newCall(request).execute()
            } catch (e: IOException) {
                throw SolanaRpcException("Unable to reach Solana Devnet. Check your internet connection.")
            }

            response.use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.code == 410) {
                    throw DevnetFaucetClosedException(
                        "Solana moved Devnet airdrops to faucet.solana.com."
                    )
                }
                if (resp.code == 429) {
                    throw SolanaRpcException(
                        "Devnet faucet rate limit reached. Try faucet.solana.com."
                    )
                }
                if (!resp.isSuccessful) {
                    throw SolanaRpcException("Devnet unavailable (HTTP ${resp.code}). Try again.")
                }
                val json = try {
                    JSONObject(body)
                } catch (_: Exception) {
                    throw SolanaRpcException("Received an unexpected response from Solana Devnet.")
                }
                if (json.has("error") && !json.isNull("error")) {
                    val errObj = json.optJSONObject("error")
                    val rawMsg = errObj?.optString("message").orEmpty()
                    throw SolanaRpcException(friendlyError(rawMsg))
                }
                json
            }
        }

    suspend fun getBalance(pubkey: String): Long {
        val params = JSONArray().apply {
            put(pubkey)
            put(JSONObject().put("commitment", "confirmed"))
        }
        val response = callRpc("getBalance", params)
        return response.getJSONObject("result").getLong("value")
    }

    suspend fun requestAirdrop(
        pubkey: String,
        lamports: Long = 2L * SolanaConstants.LAMPORTS_PER_SOL
    ): String {
        val params = JSONArray().apply {
            put(pubkey)
            put(lamports)
        }
        val response = callRpc("requestAirdrop", params)
        val sig = response.getString("result")
        confirmTransaction(sig)
        return sig
    }

    suspend fun getLatestBlockhash(): String {
        val params = JSONArray().apply {
            put(JSONObject().put("commitment", "confirmed"))
        }
        val response = callRpc("getLatestBlockhash", params)
        return response.getJSONObject("result").getJSONObject("value").getString("blockhash")
    }

    suspend fun getMinimumBalanceForRentExemption(dataLength: Long): Long {
        val params = JSONArray().apply {
            put(dataLength)
        }
        val response = callRpc("getMinimumBalanceForRentExemption", params)
        return response.getLong("result")
    }

    suspend fun getNonceAccountData(noncePubkey: String): NonceAccountData {
        val params = JSONArray().apply {
            put(noncePubkey)
            put(
                JSONObject()
                    .put("encoding", "base64")
                    .put("commitment", "confirmed")
            )
        }
        val response = callRpc("getAccountInfo", params)
        val result = response.getJSONObject("result")
        if (result.isNull("value")) {
            throw SolanaRpcException("Nonce account not found on Solana Devnet yet.")
        }
        val valueObj = result.getJSONObject("value")
        val dataArray = valueObj.getJSONArray("data")
        val base64Data = dataArray.getString(0)
        val rawBytes = Base64.decode(base64Data)
        return NonceAccountData.fromAccountData(rawBytes)
    }

    suspend fun sendRawTransaction(base64SignedTx: String): String {
        val params = JSONArray().apply {
            put(base64SignedTx)
            put(
                JSONObject()
                    .put("encoding", "base64")
                    .put("skipPreflight", false)
                    .put("preflightCommitment", "confirmed")
                    .put("maxRetries", 3)
            )
        }
        val response = callRpc("sendTransaction", params)
        return response.getString("result")
    }

    suspend fun confirmTransaction(signature: String, timeoutMs: Long = 35_000L) {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            val params = JSONArray().apply {
                put(JSONArray().put(signature))
                put(JSONObject().put("searchTransactionHistory", true))
            }
            val response = callRpc("getSignatureStatuses", params)
            val values = response.getJSONObject("result").getJSONArray("value")
            if (values.length() > 0 && !values.isNull(0)) {
                val statusObj = values.getJSONObject(0)
                if (statusObj.has("err") && !statusObj.isNull("err")) {
                    throw SolanaRpcException(
                        "Transaction was rejected on Solana Devnet. Check balance or nonce status."
                    )
                }
                val confirmation = statusObj.optString("confirmationStatus", "")
                if (confirmation == "confirmed" || confirmation == "finalized") {
                    return
                }
            }
            delay(1_200L)
        }
        throw SolanaRpcException("Devnet confirmation timed out. Check Activity or Devnet Explorer.")
    }

    /**
     * Creates a single durable nonce account on Devnet and returns its address + current nonce value.
     */
    suspend fun createSingleNonceAccount(
        vaultKeypair: SolanaKeypair,
        rentLamports: Long
    ): Pair<String, String> {
        val nonceKeypair = SolanaKeypair.generate()
        val blockhash = getLatestBlockhash()
        val tx = SolanaTransaction(
            feePayer = vaultKeypair.publicKey,
            recentBlockhash = blockhash,
            instructions = SystemProgram.createNonceAccountInstructions(
                fromPubkey = vaultKeypair.publicKey,
                noncePubkey = nonceKeypair.publicKey,
                authorizedPubkey = vaultKeypair.publicKey,
                lamports = rentLamports
            )
        )
        val encoded = tx.signAndSerializeBase64(listOf(vaultKeypair, nonceKeypair))
        val sig = sendRawTransaction(encoded)
        confirmTransaction(sig)

        // Fetch initialized nonce account on-chain to read its authoritative durable nonce value
        var lastError: Exception? = null
        repeat(4) {
            try {
                val nonceData = getNonceAccountData(nonceKeypair.publicKey.base58)
                nonceKeypair.wipe()
                return nonceKeypair.publicKey.base58 to nonceData.nonce
            } catch (e: Exception) {
                lastError = e
                delay(800L)
            }
        }
        nonceKeypair.wipe()
        throw lastError ?: SolanaRpcException("Nonce account created, but could not read its nonce value yet.")
    }

    private fun friendlyError(raw: String): String {
        val lower = raw.lowercase()
        return when {
            lower.contains("airdrop") || lower.contains("429") || lower.contains("limit") ->
                "Devnet faucet limit reached. Wait a few minutes or deposit Devnet SOL from faucet.solana.com."
            lower.contains("insufficient") || lower.contains("attempt to debit") ->
                "Insufficient Devnet SOL balance to cover the amount and network fee."
            lower.contains("already been processed") ->
                "This payment was already processed on Solana Devnet."
            lower.contains("blockhash not found") || lower.contains("nonce") ->
                "Durable nonce is no longer valid on-chain. Refresh nonces while online before creating a new payment."
            lower.contains("simulation failed") ->
                "Solana Devnet simulation failed. Verify your SOL balance covers the transfer and rent/fees."
            raw.isBlank() -> "Solana Devnet request failed. Please try again."
            else -> "Solana Devnet error: ${raw.take(120)}"
        }
    }
}

open class SolanaRpcException(message: String) : Exception(message)

class DevnetFaucetClosedException(message: String) : SolanaRpcException(message)
