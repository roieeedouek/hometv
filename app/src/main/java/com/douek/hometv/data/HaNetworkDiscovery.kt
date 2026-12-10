package com.douek.hometv.data

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DiscoveredHaInstance(
    val name: String,
    val url: String,
)

/**
 * Discovers Home Assistant instances on the local network via mDNS (_home-assistant._tcp.)
 * using Android's built-in NsdManager.
 */
class HaNetworkDiscovery(context: Context) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager

    private val _discovered = MutableStateFlow<List<DiscoveredHaInstance>>(emptyList())
    val discovered: StateFlow<List<DiscoveredHaInstance>> = _discovered.asStateFlow()

    private var listener: NsdManager.DiscoveryListener? = null

    fun start() {
        val mgr = nsdManager ?: return
        if (listener != null) return

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                stop()
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                listener = null
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                runCatching {
                    mgr.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            val host = resolved.host?.hostAddress ?: return
                            val port = resolved.port.takeIf { it > 0 } ?: 8123
                            val attrs = resolved.attributes
                            val baseUrlAttr = attrs["internal_url"]?.decodeToString()
                                ?: attrs["base_url"]?.decodeToString()
                                ?: attrs["external_url"]?.decodeToString()
                            val url = baseUrlAttr?.takeIf { it.startsWith("http") }?.trimEnd('/')
                                ?: "http://$host:$port"
                            val displayName = resolved.serviceName.ifBlank { "Home Assistant" }
                            val instance = DiscoveredHaInstance(displayName, url)
                            _discovered.update { list ->
                                if (list.any { it.url == instance.url }) list else list + instance
                            }
                        }
                    })
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
        }

        listener = discoveryListener
        runCatching {
            mgr.discoverServices(HA_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }.onFailure {
            listener = null
        }
    }

    fun stop() {
        val mgr = nsdManager ?: return
        val current = listener ?: return
        listener = null
        runCatching { mgr.stopServiceDiscovery(current) }
    }

    companion object {
        private const val HA_SERVICE_TYPE = "_home-assistant._tcp."
    }
}
