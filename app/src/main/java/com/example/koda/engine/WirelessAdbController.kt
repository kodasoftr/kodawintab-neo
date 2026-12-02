package com.example.koda.engine

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class WirelessAdbState(
    val isDiscovering: Boolean = false,
    val discoveredHost: String = KodaEngineClient.detectLocalWifiIp(),
    val pairingPort: String = "",
    val pairingCode: String = "",
    val connectPort: String = "5555",
    val statusMessage: String = "Toque em Buscar mDNS para detectar Depuração Sem Fio na rede local"
)

/**
 * Discovers Android Wireless ADB services (`_adb-tls-pairing._tcp.` and `_adb-tls-connect._tcp.`)
 * via NsdManager and formats ready-to-run pairing / activation commands without needing third-party tools.
 */
class WirelessAdbController(private val context: Context) {

    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val _state = MutableStateFlow(WirelessAdbState())
    val state: StateFlow<WirelessAdbState> = _state.asStateFlow()

    private var pairingListener: NsdManager.DiscoveryListener? = null
    private var connectListener: NsdManager.DiscoveryListener? = null

    fun startDiscovery() {
        val mgr = nsdManager ?: run {
            _state.update { it.copy(statusMessage = "NsdManager indisponível neste dispositivo.") }
            return
        }
        stopDiscovery()
        _state.update {
            it.copy(
                isDiscovering = true,
                discoveredHost = KodaEngineClient.detectLocalWifiIp(),
                statusMessage = "Buscando serviços ADB mDNS (_adb-tls-pairing / _adb-tls-connect)..."
            )
        }

        val pListener = createDiscoveryListener(isPairing = true)
        val cListener = createDiscoveryListener(isPairing = false)
        pairingListener = pListener
        connectListener = cListener

        runCatching { mgr.discoverServices(SERVICE_ADB_PAIRING, NsdManager.PROTOCOL_DNS_SD, pListener) }
        runCatching { mgr.discoverServices(SERVICE_ADB_CONNECT, NsdManager.PROTOCOL_DNS_SD, cListener) }
    }

    fun stopDiscovery() {
        val mgr = nsdManager
        pairingListener?.let { l -> runCatching { mgr?.stopServiceDiscovery(l) } }
        connectListener?.let { l -> runCatching { mgr?.stopServiceDiscovery(l) } }
        pairingListener = null
        connectListener = null
        _state.update { it.copy(isDiscovering = false) }
    }

    fun updatePairingFields(pairingPort: String, pairingCode: String, connectPort: String) {
        _state.update {
            it.copy(
                pairingPort = pairingPort.filter { c -> c.isDigit() }.take(5),
                pairingCode = pairingCode.filter { c -> c.isDigit() }.take(8),
                connectPort = connectPort.filter { c -> c.isDigit() }.take(5)
            )
        }
    }

    fun buildWirelessShellCommand(apkPath: String, packageName: String): String {
        val st = _state.value
        val host = st.discoveredHost.ifBlank { "127.0.0.1" }
        val cPort = st.connectPort.ifBlank { "5555" }
        val pairPrefix = if (st.pairingPort.isNotBlank() && st.pairingCode.isNotBlank()) {
            "adb pair $host:${st.pairingPort} ${st.pairingCode} && "
        } else ""
        return "${pairPrefix}adb connect $host:$cPort && adb -s $host:$cPort shell CLASSPATH=$apkPath app_process /system/bin com.example.koda.engine.KodaShellServer --daemon --pkg=$packageName"
    }

    private fun createDiscoveryListener(isPairing: Boolean): NsdManager.DiscoveryListener {
        return object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String?) = Unit
            override fun onDiscoveryStopped(serviceType: String?) = Unit
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
            override fun onServiceLost(serviceInfo: NsdServiceInfo?) = Unit

            @Suppress("DEPRECATION")
            override fun onServiceFound(serviceInfo: NsdServiceInfo?) {
                val info = serviceInfo ?: return
                val mgr = nsdManager ?: return
                runCatching {
                    mgr.resolveService(info, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(si: NsdServiceInfo?, errorCode: Int) = Unit
                        override fun onServiceResolved(resolved: NsdServiceInfo?) {
                            if (resolved == null) return
                            val host = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                resolved.hostAddresses.firstOrNull()?.hostAddress ?: resolved.host?.hostAddress
                            } else {
                                resolved.host?.hostAddress
                            } ?: KodaEngineClient.detectLocalWifiIp()
                            val port = resolved.port.takeIf { it > 0 }?.toString() ?: return
                            _state.update { cur ->
                                if (isPairing) {
                                    cur.copy(
                                        discoveredHost = host,
                                        pairingPort = port,
                                        statusMessage = "Pareamento Wireless ADB encontrado em $host:$port"
                                    )
                                } else {
                                    cur.copy(
                                        discoveredHost = host,
                                        connectPort = port,
                                        statusMessage = "Porta Wireless ADB detectada em $host:$port"
                                    )
                                }
                            }
                        }
                    })
                }
            }
        }
    }

    companion object {
        private const val SERVICE_ADB_PAIRING = "_adb-tls-pairing._tcp."
        private const val SERVICE_ADB_CONNECT = "_adb-tls-connect._tcp."
    }
}
