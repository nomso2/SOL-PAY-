package com.example.sync

import com.example.data.PaymentEntity
import com.example.solana.SolanaConstants
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class AutoSyncBanner(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val message: String,
    val confirmedPaymentIds: List<String> = emptyList(),
    val isError: Boolean = false
)

data class AutoSyncStatus(
    val isEnabled: Boolean = true,
    val isSyncing: Boolean = false,
    val syncingCount: Int = 0,
    val lastSyncedAtMs: Long? = null,
    val activeBanner: AutoSyncBanner? = null
)

/**
 * Background Auto-Relay Sync Service for Sol Pay.
 *
 * Monitors live Android network connectivity (`isOnlineFlow`). Whenever the device regains internet
 * connectivity (offline -> online transition), or when triggered manually while online, it scans
 * local Room storage for any `RECEIVED` offline payments waiting to be relayed, submits each
 * signed durable-nonce transaction to Solana Devnet, and emits a rich banner notification on success.
 *
 * Concurrency & double-spend safety:
 *  - Serialized with a `Mutex` so rapid network flaps never trigger duplicate parallel sync loops.
 *  - Only queries `status = 'RECEIVED'` transactions; already `CONFIRMED` payments are never resent.
 */
class AutoRelaySyncService(
    private val isOnlineFlow: StateFlow<Boolean>,
    private val fetchPendingReceived: suspend () -> List<PaymentEntity>,
    private val relayPayment: suspend (String) -> PaymentEntity,
    private val reconnectDelayMs: Long = 1_200L,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)
) {
    private val syncMutex = Mutex()
    private var monitorJob: Job? = null

    private val _status = MutableStateFlow(AutoSyncStatus())
    val status: StateFlow<AutoSyncStatus> = _status.asStateFlow()

    fun start() {
        if (monitorJob?.isActive == true) return
        monitorJob = scope.launch {
            var wasOnline = isOnlineFlow.value
            // If app starts while already online with queued RECEIVED payments, sync them right away
            if (wasOnline && _status.value.isEnabled) {
                syncReceivedPayments(triggeredByReconnect = false)
            }
            isOnlineFlow.collect { isNowOnline ->
                val regainedInternet = !wasOnline && isNowOnline
                wasOnline = isNowOnline
                if (regainedInternet && _status.value.isEnabled) {
                    if (reconnectDelayMs > 0L) {
                        delay(reconnectDelayMs)
                    }
                    if (isOnlineFlow.value && _status.value.isEnabled) {
                        syncReceivedPayments(triggeredByReconnect = true)
                    }
                }
            }
        }
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        _status.update { it.copy(isEnabled = enabled) }
        if (enabled && isOnlineFlow.value) {
            triggerManualSync()
        }
    }

    fun dismissBanner() {
        _status.update { it.copy(activeBanner = null) }
    }

    fun triggerManualSync() {
        if (!isOnlineFlow.value) return
        scope.launch {
            syncReceivedPayments(triggeredByReconnect = false)
        }
    }

    suspend fun syncReceivedPayments(triggeredByReconnect: Boolean) {
        if (!isOnlineFlow.value) return
        syncMutex.withLock {
            val pending = fetchPendingReceived()
            if (pending.isEmpty()) return

            _status.update {
                it.copy(
                    isSyncing = true,
                    syncingCount = pending.size
                )
            }

            val confirmed = mutableListOf<PaymentEntity>()
            var failedCount = 0
            var lastError: String? = null

            for (payment in pending) {
                if (!isOnlineFlow.value) break
                try {
                    val result = relayPayment(payment.paymentId)
                    confirmed.add(result)
                } catch (e: Exception) {
                    failedCount++
                    lastError = e.message
                }
            }

            val now = System.currentTimeMillis()
            val banner: AutoSyncBanner? = when {
                confirmed.isNotEmpty() -> {
                    val totalLamports = confirmed.sumOf { it.amountLamports }
                    val formattedSol = SolanaConstants.formatSol(totalLamports, 4)
                    val countLabel = if (confirmed.size == 1) "1 received payment" else "${confirmed.size} received payments"
                    val triggerPrefix = if (triggeredByReconnect) "Back online — relayed" else "Auto-synced"
                    val failSuffix = if (failedCount > 0) " ($failedCount failed — check Activity)" else ""
                    AutoSyncBanner(
                        id = now,
                        title = "Background Sync Succeeded",
                        message = "$triggerPrefix $countLabel (+$formattedSol SOL) to Solana Devnet.$failSuffix",
                        confirmedPaymentIds = confirmed.map { it.paymentId },
                        isError = false
                    )
                }

                failedCount > 0 -> {
                    val countLabel = if (failedCount == 1) "1 received payment" else "$failedCount received payments"
                    AutoSyncBanner(
                        id = now,
                        title = "Auto-Relay Needs Attention",
                        message = "Could not relay $countLabel to Devnet: ${lastError ?: "Check Activity to retry."}",
                        confirmedPaymentIds = emptyList(),
                        isError = true
                    )
                }

                else -> null
            }

            _status.update {
                it.copy(
                    isSyncing = false,
                    syncingCount = 0,
                    lastSyncedAtMs = if (confirmed.isNotEmpty()) now else it.lastSyncedAtMs,
                    activeBanner = banner ?: it.activeBanner
                )
            }
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
    }
}
