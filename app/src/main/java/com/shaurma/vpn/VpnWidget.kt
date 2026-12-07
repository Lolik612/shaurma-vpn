package com.shaurma.vpn

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.widget.RemoteViews
import androidx.core.content.ContextCompat

/** Виджет рабочего стола: одно нажатие включает и выключает VPN. */
class VpnWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != ACTION_TOGGLE) return
        if (VpnController.state.value != VpnController.State.OFF) {
            context.startService(Intent(context, ShaurmaVpnService::class.java).setAction(ShaurmaVpnService.ACTION_DISCONNECT))
            return
        }
        // нет разрешения VPN или серверов — открываем приложение, там всё настраивается
        if (VpnService.prepare(context) != null || Store.connectList(context).length() == 0) {
            context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        ContextCompat.startForegroundService(context, Intent(context, ShaurmaVpnService::class.java).setAction(ShaurmaVpnService.ACTION_CONNECT))
    }

    companion object {
        const val ACTION_TOGGLE = "com.shaurma.vpn.WIDGET_TOGGLE"

        fun refresh(c: Context) {
            val mgr = AppWidgetManager.getInstance(c)
            val ids = mgr.getAppWidgetIds(ComponentName(c, VpnWidget::class.java))
            if (ids.isEmpty()) return
            val s = VpnController.state.value
            val rv = RemoteViews(c.packageName, R.layout.widget_vpn)
            rv.setInt(R.id.wRoot, "setBackgroundResource", if (s == VpnController.State.OFF) R.drawable.widget_bg_off else R.drawable.widget_bg_on)
            rv.setTextViewText(R.id.wStatus, when (s) {
                VpnController.State.OFF -> "Выключено"
                VpnController.State.CONNECTING -> "Подключение…"
                VpnController.State.ON -> "Подключено"
            })
            rv.setTextColor(R.id.wStatus, if (s == VpnController.State.OFF) 0xFFB8B8B8.toInt() else 0xFFFFB26B.toInt())
            val pi = PendingIntent.getBroadcast(c, 0, Intent(c, VpnWidget::class.java).setAction(ACTION_TOGGLE),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            rv.setOnClickPendingIntent(R.id.wRoot, pi)
            mgr.updateAppWidget(ids, rv)
        }
    }
}
