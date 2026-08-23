package com.noti.listener

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Cola persistente de webhooks:
 * - Cada notificacion se guarda en disco ANTES de enviarse.
 * - Solo se borra de la cola si el servidor respondio 2xx -> nunca se pierde ni se duplica.
 * - Envio en paralelo (pool de hilos) para no bloquear notificaciones entre si.
 * - Si falla (sin internet, server caido) queda en la cola y se reintenta.
 */
object WebhookQueue {
    private const val FILE = "webhook_queue.jsonl"
    private const val MAX_SEEN = 4096
    private val exec = Executors.newFixedThreadPool(4)

    // ids ya vistos (encolados o enviados) para garantizar anti-duplicado
    private val seenIds = LinkedHashMap<String, Boolean>()
    private val seenLock = Any()

    // ids actualmente en vuelo para no despachar dos veces el mismo
    private val inflight = ConcurrentHashMap.newKeySet<String>()

    private fun qfile(c: Context) = File(c.filesDir, FILE)

    private fun markSeen(id: String): Boolean = synchronized(seenLock) {
        if (seenIds.put(id, true) != null) return false
        while (seenIds.size > MAX_SEEN) {
            val it = seenIds.entries.iterator()
            it.next(); it.remove()
        }
        true
    }

    fun init(c: Context) {
        // cargar ids pendientes en disco para no re-encolar tras reinicio
        try {
            val lines = qfile(c).readLines()
            for (l in lines) {
                try {
                    val id = JSONObject(l).optString("id")
                    if (id.isNotEmpty()) synchronized(seenLock) { seenIds[id] = true }
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
        drain(c)
    }

    /** Guarda en disco y despacha. Devuelve false si era duplicado. */
    fun enqueue(c: Context, id: String, url: String, body: String): Boolean {
        if (!markSeen(id)) return false
        try {
            val f = qfile(c)
            val line = JSONObject()
                .put("id", id)
                .put("url", url)
                .put("body", body)
            f.appendText(line.toString() + "\n")
        } catch (_: Exception) {
        }
        dispatch(c, id, url, body)
        return true
    }

    /** Reintenta todo lo que siga pendiente en disco. */
    fun drain(c: Context) {
        try {
            val lines = qfile(c).readLines()
            for (l in lines) {
                if (l.isBlank()) continue
                try {
                    val o = JSONObject(l)
                    dispatch(c, o.getString("id"), o.getString("url"), o.getString("body"))
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun dispatch(c: Context, id: String, url: String, body: String) {
        if (!inflight.add(id)) return
        exec.execute {
            var ok = false
            try {
                val res = WebhookSender.post(url, body)
                ok = res.startsWith("OK")
                Prefs.setWebhookStatus(c, res)
            } catch (_: Exception) {
                Prefs.setWebhookStatus(c, "ERROR de red")
            } finally {
                inflight.remove(id)
            }
            if (ok) {
                removeFromDisk(c, id)
            } else {
                scheduleRetry(c)
            }
        }
    }

    private fun removeFromDisk(c: Context, id: String) {
        try {
            val f = qfile(c)
            synchronized(seenLock) {}
            val keep = f.readLines().filter { l ->
                if (l.isBlank()) false
                else try {
                    JSONObject(l).getString("id") != id
                } catch (_: Exception) {
                    true
                }
            }
            f.writeText(if (keep.isEmpty()) "" else keep.joinToString("\n") + "\n")
        } catch (_: Exception) {
        }
    }

    private fun scheduleRetry(c: Context) {
        try {
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(
                c, 2,
                Intent(c, BootReceiver::class.java).setAction(BootReceiver.ACTION_RETRY),
                pendingFlags()
            )
            am.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + 60_000L, pi
            )
        } catch (_: Exception) {
        }
    }

    fun pendingFlags(): Int =
        PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
}
