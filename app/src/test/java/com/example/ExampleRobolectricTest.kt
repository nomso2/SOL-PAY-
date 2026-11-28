package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import com.example.data.ConnectivityObserver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Sol Pay", appName)
    }

    @Test
    fun `connectivity observer requires validated internet and detects offline to online transition`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val shadowCm = Shadows.shadowOf(cm)
        val activeNetwork = cm.activeNetwork!!

        // 1. Wi-Fi connected WITHOUT NET_CAPABILITY_VALIDATED must report OFFLINE
        val unvalidatedCaps = ShadowNetworkCapabilities.newInstance()
        Shadows.shadowOf(unvalidatedCaps).apply {
            addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        }
        shadowCm.setNetworkCapabilities(activeNetwork, unvalidatedCaps)

        val observer = ConnectivityObserver(context)
        try {
            assertFalse("Unvalidated network must not show ONLINE", observer.isOnline.value)

            var reconnectEvents = 0
            observer.addOnOfflineToOnlineListener { reconnectEvents++ }

            // 2. Network becomes validated -> flips ONLINE and fires offline->online listener
            val validatedCaps = ShadowNetworkCapabilities.newInstance()
            Shadows.shadowOf(validatedCaps).apply {
                addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
            }
            shadowCm.setNetworkCapabilities(activeNetwork, validatedCaps)
            shadowCm.networkCallbacks.forEach { cb ->
                cb.onCapabilitiesChanged(activeNetwork, validatedCaps)
            }

            assertTrue("Validated network must show ONLINE", observer.isOnline.value)
            assertEquals(1, reconnectEvents)

            // 3. Losing the network immediately flips back to OFFLINE
            shadowCm.networkCallbacks.forEach { cb ->
                cb.onLost(activeNetwork)
            }
            assertFalse("Lost network must immediately show OFFLINE", observer.isOnline.value)
        } finally {
            observer.unregister()
        }
    }
}
