package com.noti.listener

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Logica compartida de arranque/revivicion. Ejecutada por:
 * - BootReceiver (acciones del sistema: BOOT_COMPLETED, MY_PACKAGE_REPLACED, QUICKBOOT_POWERON)
 * - InternalReceiver (watchdog, reintentos, re-arranque tras cierre)
 */
object RestartHelper {
    fun reviveAndDrain(context: Context) {
        startService(context)
        WebhookQueue.drain(context)
        KeepAlive.schedule(context)
    }

    private fun startService(context: Context) {
        try {
            val i = Intent(context, NotiListenerService::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(i)
            } else {
                context.startService(i)
            }
        } catch (_: Exception) {
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            ACTION_QUICKBOOT ->
                RestartHelper.reviveAndDrain(context)
        }
    }

    companion object {
        const val ACTION_QUICKBOOT = "android.intent.action.QUICKBOOT_POWERON"
    }
}

/** Acciones internas (alarmas del propio app). No exportado. */
class InternalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_RETRY -> WebhookQueue.drain(context)

            else -> // ACTION_HEARTBEAT / ACTION_RESTART
                RestartHelper.reviveAndDrain(context)
        }
    }

    companion object {
        const val ACTION_RESTART = "com.noti.listener.RESTART"
        const val ACTION_RETRY = "com.noti.listener.RETRY_WEBHOOKS"
        const val ACTION_HEARTBEAT = "com.noti.listener.HEARTBEAT"
    }
}
