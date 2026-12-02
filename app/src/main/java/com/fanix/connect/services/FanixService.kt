package com.fanix.connect.services

import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.fanix.connect.FanixApp
import com.fanix.connect.core.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Service de premier plan : garde FANIX CONNECT actif écran éteint, et autorise le micro pendant un appel. */
class FanixService : Service() {
    private var scope: CoroutineScope? = null
    private var callOn = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
    }

    private fun fgType(withMic: Boolean): Int {
        if (Build.VERSION.SDK_INT < 29) return 0
        var t = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        if (withMic && Build.VERSION.SDK_INT >= 30) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        return t
    }

    private fun goForeground(text: String, withMic: Boolean) {
        try {
            ServiceCompat.startForeground(this, Notifier.ID_FG, Notifier.foreground(this, text), fgType(withMic))
        } catch (_: Exception) {
            // l'appli continue de fonctionner tant qu'elle est ouverte
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as FanixApp
        goForeground("Recherche des téléphones…", false)
        app.manager.start()

        scope?.cancel()
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        scope = sc

        sc.launch {
            app.manager.devices
                .map { list -> list.count { it.state == LinkState.CONNECTED } }
                .distinctUntilChanged()
                .collect { n ->
                    val text = when (n) {
                        0 -> "Aucun téléphone connecté"
                        1 -> "1 téléphone connecté"
                        else -> "$n téléphones connectés"
                    }
                    try {
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        nm.notify(Notifier.ID_FG, Notifier.foreground(this@FanixService, text))
                    } catch (_: Exception) {}
                    FanixWidget.refresh(this@FanixService)
                }
        }
        sc.launch {
            app.calls.call
                .map { it.phase == CallPhase.ACTIVE }
                .distinctUntilChanged()
                .collect { active ->
                    if (active != callOn) {
                        callOn = active
                        goForeground(if (active) "Appel en cours" else "Service actif", active)
                    }
                }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope?.cancel()
        super.onDestroy()
    }
}
