package com.noti.listener

import android.content.Context
import java.io.File

object Store {
    private const val MAX_LOG_LINES = 300
    private const val COMPACT_EVERY = 50 // compacta 1 de cada 50 appends, no en cada escritura

    private val counts = HashMap<String, Int>()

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
            val n = (counts[f.name] ?: estimateLines(f)) + 1
            if (n > MAX_LOG_LINES) {
                compact(f)
                counts[f.name] = MAX_LOG_LINES / 2
            } else {
                counts[f.name] = n
            }
        } catch (_: Exception) {
        }
    }

    /** Compacta dejando la mitad mas reciente. Solo se ejecuta ocasionalmente. */
    private fun compact(f: File) {
        try {
            val lines = f.readLines()
            if (lines.size <= MAX_LOG_LINES) return
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(lines.takeLast(MAX_LOG_LINES / 2).joinToString("\n") + "\n")
            if (!tmp.renameTo(f)) {
                f.writeText(lines.takeLast(MAX_LOG_LINES / 2).joinToString("\n") + "\n")
                tmp.delete()
            }
        } catch (_: Exception) {
        }
    }

    private fun estimateLines(f: File): Int =
        try {
            f.readLines().size.coerceAtMost(MAX_LOG_LINES)
        } catch (_: Exception) {
            0
        }

    @Synchronized
    fun lastLog(c: Context, n: Int): String {
        return try {
            val f = File(dir(c), "log.jsonl")
            if (!f.exists()) ""
            else f.readLines().takeLast(n).joinToString("\n")
        } catch (_: Exception) {
            ""
        }
    }

    @Synchronized
    fun clearLog(c: Context) {
        try {
            counts.clear()
            File(dir(c), "log.jsonl").delete()
        } catch (_: Exception) {
        }
    }
}
