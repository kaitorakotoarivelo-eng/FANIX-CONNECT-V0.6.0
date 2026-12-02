package com.fanix.connect.services

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.fanix.connect.FanixApp
import com.fanix.connect.MainActivity

/** Tuile rapide : « Qui est connecté ? » depuis le panneau de notifications. */
class FanixTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        val t = qsTile ?: return
        val n = (application as FanixApp).manager.devices.value.count { it.state == LinkState.CONNECTED }
        t.state = if (n > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "FANIX"
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (n == 0) "Personne" else "$n connecté(s)"
        t.updateTile()
    }

    @Suppress("DEPRECATION")
    override fun onClick() {
        super.onClick()
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(i)
        }
    }
}
