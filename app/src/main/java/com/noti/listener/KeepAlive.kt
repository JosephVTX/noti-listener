package com.noti.listener

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Watchdog: alarma periodica que revive el servicio y drena la cola de webhooks
 * aunque el proceso haya sido muerto por el sistema o el fabricante.
 * Compatible desde Android 5.0 (API 21).
 */
object KeepAlive {
    private const val INTERVAL = 15 * 60 * 1000L // 15 minutos
    private const val REQUEST_CODE = 3

    fun schedule(c: Context) {
        try {
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(
                c, REQUEST_CODE,
                Intent(c, InternalReceiver::class.java).setAction(InternalReceiver.ACTION_HEARTBEAT),
                WebhookQueue.pendingFlags()
            )
            if (Build.VERSION.SDK_INT >= 31) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        System.currentTimeMillis() + INTERVAL, pi
                    )
                } else {
                    am.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        System.currentTimeMillis() + INTERVAL, pi
                    )
                }
            } else if (Build.VERSION.SDK_INT >= 23) {
                try {
                    // preciso y ejecuta incluso en Doze (bateria)
                    am.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        System.currentTimeMillis() + INTERVAL, pi
                    )
                } catch (_: Exception) {
                    // sin permiso de alarma exacta: fallback
                    am.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        System.currentTimeMillis() + INTERVAL, pi
                    )
                }
            } else {
                @Suppress("DEPRECATION")
                am.setRepeating(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + INTERVAL, INTERVAL, pi)
            }
        } catch (_: Exception) {
        }
    }

    fun cancel(c: Context) {
        try {
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.cancel(PendingIntent.getBroadcast(
                c, REQUEST_CODE,
                Intent(c, InternalReceiver::class.java).setAction(InternalReceiver.ACTION_HEARTBEAT),
                WebhookQueue.pendingFlags()
            ))
        } catch (_: Exception) {
        }
    }
}
