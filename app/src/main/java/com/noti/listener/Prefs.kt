package com.noti.listener

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private const val FILE = "noti_prefs"

    private fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun webhookUrl(c: Context): String = sp(c).getString("webhook_url", "") ?: ""

    fun setWebhookUrl(c: Context, url: String) =
        sp(c).edit().putString("webhook_url", url.trim()).apply()

    fun webhookStatus(c: Context): String = sp(c).getString("webhook_status", "") ?: ""

    fun setWebhookStatus(c: Context, status: String) =
        sp(c).edit().putString("webhook_status", status).apply()

    fun selectedApps(c: Context): MutableSet<String> =
        sp(c).getStringSet("selected_apps", emptySet())?.toMutableSet() ?: mutableSetOf()

    fun setSelectedApps(c: Context, apps: Set<String>) =
        sp(c).edit()
            .putStringSet("selected_apps", apps)
            .putLong("selected_apps_rev", sp(c).getLong("selected_apps_rev", 0L) + 1L)
            .apply()

    fun selectedAppsRev(c: Context): Long = sp(c).getLong("selected_apps_rev", 0L)
}
