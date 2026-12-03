package dev.aladins.focustube.core.common.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** Whether the phone has an internet connection now; shared by any screen that reacts to it. */
interface NetworkMonitor {
    /** True while the default network can reach the internet; emits the current state first. */
    val isOnline: Flow<Boolean>
}

/** [NetworkMonitor] backed by the system's default-network callback. Only observes; never retries anything. */
@Singleton
class ConnectivityNetworkMonitor @Inject constructor(@ApplicationContext private val context: Context) :
    NetworkMonitor {
    override val isOnline: Flow<Boolean> = callbackFlow {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                trySend(false)
            }

            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(capabilities.canReachInternet())
            }
        }
        val now = manager.activeNetwork?.let(manager::getNetworkCapabilities)
        trySend(now?.canReachInternet() == true)
        manager.registerDefaultNetworkCallback(callback)
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }.conflate().distinctUntilChanged()

    // Validated, not just connected: right after Wi-Fi comes back a request can still fail for a
    // moment, so "online" waits until Android has checked the connection really works.
    private fun NetworkCapabilities.canReachInternet(): Boolean =
        hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
