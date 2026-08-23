package com.noti.listener

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

class NotiListenerService : NotificationListenerService() {

    private val executor = Executors.newSingleThreadExecutor()

    // cache de apps seleccionadas (evita leer SharedPreferences en cada notificacion)
    private var cachedSelRev = -1L
    private var cachedSelection: Set<String> = emptySet()

    // cache de etiquetas de apps (evita PackageManager IPC por notificacion)
    private val labelCache = HashMap<String, String>()

    private fun selectedAppsCached(): Set<String> {
        val rev = Prefs.selectedAppsRev(this)
        if (rev != cachedSelRev) {
            cachedSelRev = rev
            cachedSelection = Prefs.selectedApps(this)
        }
        return cachedSelection
    }

    private fun appLabelCached(pkg: String): String? {
        labelCache[pkg]?.let { return it }
        return try {
            val pm = packageManager
            val l = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            if (labelCache.size > 256) labelCache.clear()
            labelCache[pkg] = l
            l
        } catch (_: Exception) {
            null
        }
    }

    override fun onCreate() {
        super.onCreate()
        startForegroundSilent()
        WebhookQueue.init(applicationContext)
        KeepAlive.schedule(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // START_STICKY: el sistema reinicia el servicio si el proceso muere.
        return Service.START_STICKY
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        startForegroundSilent()
        WebhookQueue.init(applicationContext)
        WebhookQueue.drain(applicationContext)
        KeepAlive.schedule(applicationContext)
    }

    override fun onListenerDisconnected() {
        if (Build.VERSION.SDK_INT >= 24) {
            requestRebind(android.content.ComponentName(this, NotiListenerService::class.java))
        }
        // respaldo por si el rebind falla
        scheduleRestart()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg !in selectedAppsCached()) return

        // BUGFIX: apps de mensajeria (WhatsApp etc.) actualizan LA MISMA notificacion
        // con cada mensaje nuevo (misma key). Si el id fuera solo la key, los mensajes
        // siguientes se perderian. Se agrega huella del contenido: contenido nuevo ->
        // id nuevo -> se envia; contenido identico -> duplicado -> se descarta.
        val ex = sbn.notification.extras
        val fingerprint = buildString {
            append(sbn.notification.`when`).append('|')
            append(ex.getCharSequence(android.app.Notification.EXTRA_TITLE)).append('|')
            append(ex.getCharSequence(android.app.Notification.EXTRA_TEXT)).append('|')
            append(ex.getCharSequence(android.app.Notification.EXTRA_BIG_TEXT)).append('|')
            append(ex.getCharSequence(android.app.Notification.EXTRA_SUB_TEXT)).append('|')
            append(sbn.notification.number)
        }
        val notifId =
            (sbn.key ?: "$pkg:${sbn.postTime}:${sbn.id}") + "#" + (fingerprint.hashCode().toLong() shl 32 or sbn.postTime)

        // snapshot inmediato de los datos tal cual se reciben
        val body = buildJson(sbn).toString()
        val url = Prefs.webhookUrl(this)

        executor.execute {
            // respaldo local siempre (aunque no haya internet)
            Store.append(applicationContext, pkg, body)
            if (url.isNotBlank()) {
                WebhookQueue.enqueue(applicationContext, notifId, url, body)
            }
        }
    }

    private fun buildJson(sbn: StatusBarNotification): JSONObject {
        val n = sbn.notification
        val root = JSONObject()
        try {
            root.put("package", sbn.packageName)
            root.put("key", sbn.key)
            root.put("id", sbn.id)
            root.put("tag", sbn.tag ?: JSONObject.NULL)
            root.put("post_time", sbn.postTime)
            root.put("is_ongoing", sbn.isOngoing)
            root.put("is_clearable", sbn.isClearable)
            root.put("group_key", sbn.groupKey ?: JSONObject.NULL)
            if (Build.VERSION.SDK_INT >= 26) {
                root.put("channel_id", n.channelId ?: JSONObject.NULL)
            }
        } catch (_: Exception) {
        }

        val notif = JSONObject()
        try {
            notif.put("when", n.`when`)
            notif.put("ticker_text", n.tickerText?.toString() ?: JSONObject.NULL)
            notif.put("category", n.category ?: JSONObject.NULL)
            notif.put("priority", n.priority)
            notif.put("visibility", n.visibility)
            notif.put("defaults", n.defaults)
            notif.put("flags", n.flags)
            notif.put("color", n.color)
            notif.put("number", n.number)
            notif.put("sound", n.sound?.toString() ?: JSONObject.NULL)
            notif.put("vibrate", n.vibrate?.contentToString() ?: JSONObject.NULL)

            val ex = n.extras
            val extras = JSONObject()
            for (k in ex.keySet()) {
                try {
                    val v = ex.get(k) ?: continue
                    extras.put(k, stringify(v))
                } catch (_: Exception) {
                }
            }
            notif.put("extras", extras)

            val actions = JSONArray()
            n.actions?.forEach { a ->
                val o = JSONObject()
                o.put("title", a.title?.toString() ?: JSONObject.NULL)
                actions.put(o)
            }
            if (actions.length() > 0) notif.put("actions", actions)
        } catch (_: Exception) {
        }
        root.put("notification", notif)

        try {
            val appLabel = appLabelCached(sbn.packageName)
            root.put("app_name", appLabel ?: JSONObject.NULL)
        } catch (_: Exception) {
        }
        return root
    }

    private fun stringify(v: Any): Any {
        return when (v) {
            is String -> v
            is CharSequence -> v.toString()
            is Bundle -> {
                val b = JSONObject()
                for (k in v.keySet()) {
                    try {
                        val inner = v.get(k) ?: continue
                        b.put(k, stringify(inner))
                    } catch (_: Exception) {
                    }
                }
                b
            }
            else -> v.toString()
        }
    }

    private fun startForegroundSilent() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = "keepalive"
            if (Build.VERSION.SDK_INT >= 26) {
                val ch = NotificationChannel(
                    channelId, "Servicio activo",
                    NotificationManager.IMPORTANCE_MIN
                ).apply { setShowBadge(false) }
                nm.createNotificationChannel(ch)
            }
            val pi = PendingIntent.getActivity(
                this, 0,
                Intent(this, MainActivity::class.java),
                WebhookQueue.pendingFlags()
            )
            val b = if (Build.VERSION.SDK_INT >= 26)
                Notification.Builder(this, channelId)
            else
                @Suppress("DEPRECATION") Notification.Builder(this)
            b.setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("Noti Listener activo")
                .setContentIntent(pi)
                .setOngoing(true)
                .setPriority(Notification.PRIORITY_MIN)
            startForeground(1, b.build())
        } catch (_: Exception) {
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        scheduleRestart()
    }

    override fun onDestroy() {
        activeInstance = null
        scheduleRestart()
        executor.shutdown()
        super.onDestroy()
    }

    private fun scheduleRestart() {
        try {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(
                this, 1,
                Intent(this, InternalReceiver::class.java).setAction(InternalReceiver.ACTION_RESTART),
                WebhookQueue.pendingFlags()
            )
            am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, 1500L, pi)
        } catch (_: Exception) {
        }
    }

    override fun onBind(intent: Intent?): IBinder? = super.onBind(intent)

    companion object {
        @Volatile
        var activeInstance: NotiListenerService? = null
    }
}
