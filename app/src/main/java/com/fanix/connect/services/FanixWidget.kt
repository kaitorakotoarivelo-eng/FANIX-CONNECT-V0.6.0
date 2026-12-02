package com.fanix.connect.services

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.fanix.connect.FanixApp
import com.fanix.connect.MainActivity
import com.fanix.connect.R

/** Widget « Qui est connecté ? ». */
class FanixWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) appWidgetManager.updateAppWidget(id, build(context))
    }

    companion object {
        fun build(ctx: Context): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.widget_status)
            val app = ctx.applicationContext as FanixApp
            val list = app.manager.devices.value
            val n = list.count { it.state == LinkState.CONNECTED }
            val names = list.filter { it.state == LinkState.CONNECTED }.joinToString(", ") { it.name }
            v.setTextViewText(R.id.w_count, if (n == 0) "Personne" else "$n connecté(s)")
            v.setTextViewText(R.id.w_title, if (names.isEmpty()) "FANIX CONNECT" else names.take(36))
            val pi = PendingIntent.getActivity(
                ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            v.setOnClickPendingIntent(R.id.widget_root, pi)
            return v
        }

        fun refresh(ctx: Context) {
            try {
                val mgr = AppWidgetManager.getInstance(ctx)
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, FanixWidget::class.java))
                if (ids.isNotEmpty()) mgr.updateAppWidget(ids, build(ctx))
            } catch (_: Exception) {}
        }
    }
}
