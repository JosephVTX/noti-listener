package com.noti.listener

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        when (action) {
            ACTION_RETRY -> WebhookQueue.drain(context)

            ACTION_HEARTBEAT -> {
                // revive el servicio si el proceso fue muerto
                startService(context)
                WebhookQueue.drain(context)
                KeepAlive.schedule(context)
            }

            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            ACTION_RESTART -> {
                startService(context)
                WebhookQueue.drain(context)
                KeepAlive.schedule(context)
            }
        }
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

    companion object {
        const val ACTION_RESTART = "com.noti.listener.RESTART"
        const val ACTION_RETRY = "com.noti.listener.RETRY_WEBHOOKS"
        const val ACTION_HEARTBEAT = "com.noti.listener.HEARTBEAT"
    }
}
