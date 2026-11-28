package com.example

import com.example.data.PaymentDirection
import com.example.data.PaymentEntity
import com.example.data.PaymentStatus
import com.example.sync.AutoRelaySyncService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutoRelaySyncServiceTest {

    private fun samplePayment(id: String, status: String, lamports: Long = 50_000_000L) = PaymentEntity(
        paymentId = id,
        direction = PaymentDirection.INCOMING,
        senderAddress = "Sender1111111111111111111111111111111111111",
        receiverAddress = "Receiver11111111111111111111111111111111111",
        amountLamports = lamports,
        signedTxBase64 = "AQIDBA==",
        nonceAccountAddress = "Nonce11111111111111111111111111111111111111",
        status = status,
        fiveDigitCode = null,
        codeHash = "hash-$id",
        codeExpiresAtMs = System.currentTimeMillis() + 600_000L,
        signature = null,
        errorMessage = null
    )

    @Test
    fun `automatically relays RECEIVED payments when device regains internet and emits success banner`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val serviceScope = CoroutineScope(SupervisorJob() + dispatcher)
        val isOnline = MutableStateFlow(false)
        val store = linkedMapOf(
            "pay-received-1" to samplePayment("pay-received-1", PaymentStatus.RECEIVED, 50_000_000L),
            "pay-received-2" to samplePayment("pay-received-2", PaymentStatus.RECEIVED, 100_000_000L),
            "pay-pending-1" to samplePayment("pay-pending-1", PaymentStatus.PENDING, 25_000_000L)
        )
        val relayedIds = mutableListOf<String>()

        val service = AutoRelaySyncService(
            isOnlineFlow = isOnline,
            fetchPendingReceived = { store.values.filter { it.status == PaymentStatus.RECEIVED } },
            relayPayment = { id ->
                relayedIds.add(id)
                val updated = store.getValue(id).copy(
                    status = PaymentStatus.CONFIRMED,
                    signature = "sig-$id"
                )
                store[id] = updated
                updated
            },
            reconnectDelayMs = 1_200L,
            dispatcher = dispatcher,
            scope = serviceScope
        )

        try {
            service.start()
            advanceUntilIdle()

            // While offline, nothing should be relayed and no banner shown
            assertTrue(relayedIds.isEmpty())
            assertNull(service.status.value.activeBanner)

            // Simulate device regaining internet (offline -> online event!)
            isOnline.value = true
            advanceUntilIdle()

            // Only the two RECEIVED transactions must be relayed (PENDING untouched)
            assertEquals(listOf("pay-received-1", "pay-received-2"), relayedIds)
            assertEquals(PaymentStatus.CONFIRMED, store["pay-received-1"]?.status)
            assertEquals(PaymentStatus.CONFIRMED, store["pay-received-2"]?.status)
            assertEquals(PaymentStatus.PENDING, store["pay-pending-1"]?.status)

            // Banner notification emitted on success
            val banner = service.status.value.activeBanner
            assertNotNull(banner)
            assertFalse(banner!!.isError)
            assertEquals("Background Sync Succeeded", banner.title)
            assertTrue(banner.message.contains("Back online"))
            assertTrue(banner.message.contains("2 received payments"))
            assertTrue(banner.message.contains("0.15"))
            assertEquals(listOf("pay-received-1", "pay-received-2"), banner.confirmedPaymentIds)

            // Subsequent offline -> online flap must NOT double-submit already confirmed payments
            service.dismissBanner()
            isOnline.value = false
            advanceUntilIdle()
            isOnline.value = true
            advanceUntilIdle()

            assertEquals(2, relayedIds.size)
            assertNull(service.status.value.activeBanner)
        } finally {
            service.stop()
        }
    }

    @Test
    fun `paused auto-sync does not relay automatically on reconnect`() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val serviceScope = CoroutineScope(SupervisorJob() + dispatcher)
        val isOnline = MutableStateFlow(false)
        val relayedIds = mutableListOf<String>()

        val service = AutoRelaySyncService(
            isOnlineFlow = isOnline,
            fetchPendingReceived = { listOf(samplePayment("pay-1", PaymentStatus.RECEIVED)) },
            relayPayment = { id ->
                relayedIds.add(id)
                samplePayment(id, PaymentStatus.CONFIRMED)
            },
            reconnectDelayMs = 0L,
            dispatcher = dispatcher,
            scope = serviceScope
        )

        try {
            service.setAutoSyncEnabled(false)
            service.start()
            advanceUntilIdle()

            isOnline.value = true
            advanceUntilIdle()

            assertTrue(relayedIds.isEmpty())
            assertNull(service.status.value.activeBanner)
        } finally {
            service.stop()
        }
    }
}
