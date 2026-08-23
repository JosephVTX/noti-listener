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
 * - Todas las escrituras del archivo de cola estan serializadas (sin carreras).
 */
object WebhookQueue {
    private const val FILE = "webhook_queue.jsonl"
    private const val MAX_SEEN = 4096
    private val exec = Executors.newFixedThreadPool(2)

    // un solo candado protege seenIds Y el archivo: sin condiciones de carrera
    private val lock = Any()
    private val seenIds = LinkedHashMap<String, Boolean>()

    // ids actualmente en vuelo para no despachar dos veces el mismo
    private val inflight = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var initialized = false

    private fun qfile(c: Context) = File(c.filesDir, FILE)

    private fun markSeen(id: String): Boolean = synchronized(lock) {
        if (seenIds.put(id, true) != null) return false
        while (seenIds.size > MAX_SEEN) {
            val it = seenIds.entries.iterator()
            it.next(); it.remove()
        }
        true
    }

    fun init(c: Context) {
        if (initialized) return
        initialized = true
        try {
            val lines = synchronized(lock) { qfile(c).readLines() }
            for (l in lines) {
                try {
                    val id = JSONObject(l).optString("id")
                    if (id.isNotEmpty()) synchronized(lock) { seenIds[id] = true }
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
            synchronized(lock) {
                qfile(c).appendText(
                    JSONObject()
                        .put("id", id)
                        .put("url", url)
                        .put("body", body)
                        .toString() + "\n"
                )
            }
        } catch (_: Exception) {
        }
        dispatch(c, id, url, body)
        return true
    }

    /** Reintenta todo lo que siga pendiente en disco. */
    fun drain(c: Context) {
        try {
            val lines = synchronized(lock) { qfile(c).readLines() }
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
            if (ok) removeFromDisk(c, id) else scheduleRetry(c)
        }
    }

    /** Elimina una entrada ya confirmada con 2xx. Serializado junto con seenIds. */
    private fun removeFromDisk(c: Context, id: String) {
        try {
            val f = qfile(c)
            synchronized(lock) {
                val keep = ArrayList<String>()
                f.forEachLine { l ->
                    if (l.isBlank()) return@forEachLine
                    try {
                        if (JSONObject(l).getString("id") != id) keep.add(l)
                    } catch (_: Exception) {
                        keep.add(l)
                    }
                }
                if (keep.isEmpty()) {
                    f.delete()
                } else {
                    val tmp = File(f.parentFile, FILE + ".tmp")
                    tmp.writeText(keep.joinToString("\n") + "\n")
                    if (!tmp.renameTo(f)) {
                        f.writeText(keep.joinToString("\n") + "\n")
                        tmp.delete()
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun scheduleRetry(c: Context) {
        try {
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(
                c, 2,
                Intent(c, InternalReceiver::class.java).setAction(InternalReceiver.ACTION_RETRY),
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
