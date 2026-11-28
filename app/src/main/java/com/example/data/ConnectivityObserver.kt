package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Observes live Android OS internet reachability via [ConnectivityManager.registerDefaultNetworkCallback].
 *
 * Requires both [NetworkCapabilities.NET_CAPABILITY_INTERNET] and
 * [NetworkCapabilities.NET_CAPABILITY_VALIDATED] (plus NOT_SUSPENDED on API 28+) so that a Wi-Fi
 * or cellular interface with no real internet never falsely displays ONLINE.
 *
 * Tracks validated networks explicitly so [ConnectivityManager.NetworkCallback.onLost] immediately
 * flips offline without suffering from the `activeNetwork` teardown race condition, and notifies
 * listeners whenever the device transitions from offline -> online.
 */
class ConnectivityObserver(context: Context) {
    private val cm =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val lock = Any()
    private val validatedNetworks = mutableSetOf<Network>()
    private val offlineToOnlineListeners = CopyOnWriteArrayList<() -> Unit>()

    private val _isOnline = MutableStateFlow(false)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull()
            updateNetwork(network, caps != null && hasValidatedInternet(caps))
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            updateNetwork(network, hasValidatedInternet(networkCapabilities))
        }

        override fun onLost(network: Network) {
            updateNetwork(network, isValidated = false)
        }

        override fun onUnavailable() {
            clearAllNetworks()
        }
    }

    init {
        refreshConnectivity()
        try {
            cm.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
            refreshConnectivity()
        }
    }

    fun addOnOfflineToOnlineListener(listener: () -> Unit) {
        offlineToOnlineListeners.addIfAbsent(listener)
    }

    fun removeOnOfflineToOnlineListener(listener: () -> Unit) {
        offlineToOnlineListeners.remove(listener)
    }

    /**
     * Re-evaluates the current active default network from [ConnectivityManager] synchronously.
     */
    fun refreshConnectivity(): Boolean {
        return try {
            val active = cm.activeNetwork
            val caps = active?.let { cm.getNetworkCapabilities(it) }
            val online = active != null && caps != null && hasValidatedInternet(caps)
            val transitioned = synchronized(lock) {
                val wasOnline = _isOnline.value
                validatedNetworks.clear()
                if (online && active != null) {
                    validatedNetworks.add(active)
                }
                _isOnline.value = online
                !wasOnline && online
            }
            if (transitioned) {
                notifyOfflineToOnline()
            }
            online
        } catch (_: Exception) {
            clearAllNetworks()
            false
        }
    }

    fun checkCurrentConnectivity(): Boolean = refreshConnectivity()

    private fun updateNetwork(network: Network, isValidated: Boolean) {
        val transitioned = synchronized(lock) {
            val wasOnline = _isOnline.value
            if (isValidated) {
                validatedNetworks.add(network)
            } else {
                validatedNetworks.remove(network)
            }
            val nowOnline = validatedNetworks.isNotEmpty()
            _isOnline.value = nowOnline
            !wasOnline && nowOnline
        }
        if (transitioned) {
            notifyOfflineToOnline()
        }
    }

    private fun clearAllNetworks() {
        synchronized(lock) {
            validatedNetworks.clear()
            _isOnline.value = false
        }
    }

    private fun notifyOfflineToOnline() {
        offlineToOnlineListeners.forEach { listener ->
            runCatching { listener() }
        }
    }

    private fun hasValidatedInternet(caps: NetworkCapabilities): Boolean {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val notSuspended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        } else {
            true
        }
        val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        return hasInternet && isValidated && notSuspended && hasTransport
    }

    fun unregister() {
        try {
            cm.unregisterNetworkCallback(callback)
        } catch (_: Exception) {
            // Safe ignore
        }
    }
}
