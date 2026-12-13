package com.example.url_checker.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import com.example.url_checker.data.NetworkMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The real network state from Android, replacing the prototype's "Simulate offline" switch.
 *
 * Online means the default network can reach the internet, Android has validated it, and Android
 * lets this app use it. So a Wi-Fi with no internet (or a hotel login page) counts as offline, and so
 * does a network Android blocks for us (e.g. Data Saver, or newer Android versions blocking apps in
 * the background), because a cloud call would fail there too.
 *
 * [isOnline] already holds the right value when this object is created, because the repository
 * and the workers read `isOnline.value` straight away. Create one for the whole app: the callback
 * stays registered until [close].
 */
class ConnectivityNetworkMonitor(context: Context) : NetworkMonitor, AutoCloseable {

    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    private val online = MutableStateFlow(connectivity.isOnlineNow())
    override val isOnline: StateFlow<Boolean> = online.asStateFlow()

    /**
     * The network the last update was about, so losing an old network after a switch is ignored.
     * Starts as the active network, so if that one is lost right after we start, we still notice.
     */
    @Volatile
    private var current: Network? = connectivity.activeNetwork

    @Volatile
    private var reachesInternet = false

    /**
     * Only reported on Android 10+, so it starts as false on older versions. On 10+, no active network
     * at startup can mean "blocked", and Android reports the real value right after registering.
     */
    @Volatile
    private var blocked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !online.value

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            current = network
            reachesInternet = capabilities.reachesInternet()
            publish()
        }

        override fun onBlockedStatusChanged(network: Network, blocked: Boolean) {
            if (network == current) {
                this@ConnectivityNetworkMonitor.blocked = blocked
                publish()
            }
        }

        override fun onLost(network: Network) {
            // When the phone switches from Wi-Fi to mobile data, the new network may be reported
            // before the old one is lost. Only losing the current network means offline.
            if (network == current) {
                current = null
                reachesInternet = false
                publish()
            }
        }
    }

    private fun publish() {
        online.value = reachesInternet && !blocked
    }

    init {
        // Android calls back right away with the current default network, then on every change.
        connectivity.registerDefaultNetworkCallback(callback)
    }

    override fun close() = connectivity.unregisterNetworkCallback(callback)
}

/** activeNetwork is null when there is no network or Android blocks it for this app. */
private fun ConnectivityManager.isOnlineNow(): Boolean =
    activeNetwork?.let(::getNetworkCapabilities)?.reachesInternet() ?: false

private fun NetworkCapabilities.reachesInternet(): Boolean =
    hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
