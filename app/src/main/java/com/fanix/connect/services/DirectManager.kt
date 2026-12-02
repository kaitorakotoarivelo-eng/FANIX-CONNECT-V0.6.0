package com.fanix.connect.services

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WpsInfo
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.fanix.connect.core.Journal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Wi-Fi Direct : relie deux téléphones sans routeur. Ensuite, la connexion FANIX se fait comme d'habitude. */
@SuppressLint("MissingPermission")
class DirectManager(context: Context, private val cm: ConnectionManager) {

    private val ctx = context.applicationContext
    private val mgr = ctx.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var registered = false
    private val main = Handler(Looper.getMainLooper())

    private val _peers = MutableStateFlow<List<WifiP2pDevice>>(emptyList())
    val peers: StateFlow<List<WifiP2pDevice>> = _peers.asStateFlow()

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status.asStateFlow()

    val available: Boolean get() = mgr != null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val m = mgr ?: return
            val ch = channel ?: return
            try {
                when (intent.action) {
                    WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION ->
                        m.requestPeers(ch) { list -> _peers.value = list.deviceList.toList() }
                    WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION ->
                        m.requestConnectionInfo(ch) { info ->
                            if (info != null && info.groupFormed) {
                                val owner = info.groupOwnerAddress?.hostAddress
                                _status.value = "Groupe Wi-Fi Direct formé"
                                Journal.add("Wi-Fi Direct : groupe formé (propriétaire $owner)")
                                main.postDelayed({
                                    if (!info.isGroupOwner && owner != null) cm.connectManual(owner)
                                    cm.scanSubnet()
                                }, 2500)
                            }
                        }
                }
            } catch (e: Exception) {
                Journal.add("Wi-Fi Direct : ${e.message}")
            }
        }
    }

    fun start() {
        val m = mgr
        if (m == null) {
            _status.value = "Wi-Fi Direct indisponible sur ce téléphone"
            return
        }
        if (registered) return
        channel = m.initialize(ctx, Looper.getMainLooper(), null)
        val f = IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(ctx, receiver, f, ContextCompat.RECEIVER_EXPORTED)
        registered = true
    }

    fun stop() {
        if (registered) {
            try { ctx.unregisterReceiver(receiver) } catch (_: Exception) {}
            registered = false
        }
    }

    private fun listener(okText: String) = object : WifiP2pManager.ActionListener {
        override fun onSuccess() { _status.value = okText }
        override fun onFailure(reason: Int) {
            _status.value = "Échec Wi-Fi Direct (code $reason). Vérifiez que le Wi-Fi est activé."
        }
    }

    fun discover() {
        val m = mgr ?: return
        val ch = channel ?: return
        _status.value = "Recherche de téléphones à proximité…"
        try { m.discoverPeers(ch, listener("Recherche en cours…")) } catch (e: Exception) { _status.value = "Permission refusée" }
    }

    fun connect(dev: WifiP2pDevice) {
        val m = mgr ?: return
        val ch = channel ?: return
        val cfg = WifiP2pConfig().apply {
            deviceAddress = dev.deviceAddress
            wps.setup = WpsInfo.PBC
        }
        _status.value = "Connexion à ${dev.deviceName}… acceptez l'invitation sur l'autre téléphone"
        try { m.connect(ch, cfg, listener("Invitation envoyée")) } catch (e: Exception) { _status.value = "Permission refusée" }
    }

    fun disconnect() {
        val m = mgr ?: return
        val ch = channel ?: return
        try { m.removeGroup(ch, listener("Groupe fermé")) } catch (_: Exception) {}
    }
}
