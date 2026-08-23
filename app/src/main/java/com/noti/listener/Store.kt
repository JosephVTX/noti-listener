package com.noti.listener

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object Store {
    private const val MAX_LOG_LINES = 300

    private fun dir(c: Context): File {
        val d = File(c.filesDir, "notis")
        if (!d.exists()) d.mkdirs()
        return d
    }

    @Synchronized
    fun append(c: Context, pkg: String, jsonLine: String) {
        val d = dir(c)
        appendCapped(File(d, "log.jsonl"), jsonLine)
        val safe = pkg.replace(Regex("[^A-Za-z0-9._-]"), "_")
        appendCapped(File(d, "$safe.jsonl"), jsonLine)
    }

    private fun appendCapped(f: File, line: String) {
        try {
            f.appendText(line + "\n")
            val lines = f.readLines()
            if (lines.size > MAX_LOG_LINES) {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(lines.takeLast(MAX_LOG_LINES / 2).joinToString("\n") + "\n")
                tmp.renameTo(f)
            }
        } catch (_: Exception) {
        }
    }

    fun lastLog(c: Context, n: Int): String {
        return try {
            val f = File(dir(c), "log.jsonl")
            if (!f.exists()) ""
            else f.readLines().takeLast(n).joinToString("\n")
        } catch (_: Exception) {
            ""
        }
    }

    fun clearLog(c: Context) {
        try {
            File(dir(c), "log.jsonl").delete()
        } catch (_: Exception) {
        }
    }
}
