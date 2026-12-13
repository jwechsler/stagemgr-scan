package org.theaterwit.stagemgrscan.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the phone has a network at all. Says nothing about whether the server answers. */
interface ConnectivityMonitor {
    val isOnline: StateFlow<Boolean>
}

/**
 * [ConnectivityMonitor] over Android's ConnectivityManager. Listens for the phone's default
 * network (Wi-Fi or mobile data) for the life of the app, so it is created once, in the container.
 *
 * "Online" means the network claims internet access; it is not checked against the server,
 * so a scan made while "online" still falls back to the door list if the server does not answer.
 */
class AndroidConnectivityMonitor(context: Context) : ConnectivityMonitor {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val mutableOnline = MutableStateFlow(hasInternet(manager.activeNetwork))

    override val isOnline: StateFlow<Boolean> = mutableOnline.asStateFlow()

    init {
        manager.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    mutableOnline.value = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }

                override fun onLost(network: Network) {
                    mutableOnline.value = false
                }

                override fun onUnavailable() {
                    mutableOnline.value = false
                }
            },
        )
    }

    private fun hasInternet(network: Network?): Boolean {
        val capabilities = network?.let(manager::getNetworkCapabilities) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
