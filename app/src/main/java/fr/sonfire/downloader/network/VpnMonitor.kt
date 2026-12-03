package fr.sonfire.downloader.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

enum class VpnStatus { DETECTED, NOT_DETECTED, UNAVAILABLE }

/** État du réseau par défaut vu par SonFire, y compris le VPN s'il s'applique à l'app. */
class VpnMonitor(context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    val status = callbackFlow {
        fun publish(capabilities: NetworkCapabilities?) {
            trySend(when {
                capabilities == null -> VpnStatus.UNAVAILABLE
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> VpnStatus.DETECTED
                else -> VpnStatus.NOT_DETECTED
            })
        }
        var current: Network? = null
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { current = network }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                current = network
                publish(capabilities)
            }
            override fun onLost(network: Network) {
                if (network == current) { current = null; publish(null) }
            }
        }
        try {
            publish(connectivity.activeNetwork?.let(connectivity::getNetworkCapabilities))
            connectivity.registerDefaultNetworkCallback(callback)
        } catch (_: SecurityException) {
            trySend(VpnStatus.UNAVAILABLE)
            close()
            return@callbackFlow
        } catch (_: RuntimeException) {
            trySend(VpnStatus.UNAVAILABLE)
            close()
            return@callbackFlow
        }
        awaitClose { runCatching { connectivity.unregisterNetworkCallback(callback) } }
    }.distinctUntilChanged()
}
