package com.example

import android.app.Application
import com.example.data.ConnectivityObserver
import com.example.data.SolPayDatabase
import com.example.data.SolPayRepository
import com.example.sync.AutoRelaySyncService

/**
 * Application-scoped container keeping the ConnectivityObserver, SolPayRepository,
 * and AutoRelaySyncService alive across Activity recreations and background transitions.
 */
class SolPayApplication : Application() {
    lateinit var database: SolPayDatabase
        private set
    lateinit var repository: SolPayRepository
        private set
    lateinit var connectivityObserver: ConnectivityObserver
        private set
    lateinit var autoRelaySyncService: AutoRelaySyncService
        private set

    override fun onCreate() {
        super.onCreate()
        database = SolPayDatabase.getInstance(this)
        repository = SolPayRepository(database.solPayDao())
        connectivityObserver = ConnectivityObserver(this)
        autoRelaySyncService = AutoRelaySyncService(
            isOnlineFlow = connectivityObserver.isOnline,
            fetchPendingReceived = { repository.getReceivedPaymentsPendingRelay() },
            relayPayment = { paymentId -> repository.relayPaymentToNetwork(paymentId) }
        )
        autoRelaySyncService.start()
    }
}
