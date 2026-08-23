package com.noti.listener

import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

object WebhookSender {
    private const val TIMEOUT = 10000
    private const val MAX_REDIRECTS = 5

    /**
     * POST con body JSON. Soporta HTTP y HTTPS, red local o publica.
     * Sigue redirecciones (incluidas http->https y https->http).
     * Devuelve "OK <code>" en exito o una descripcion del error.
     */
    fun post(urlStr: String, jsonBody: String): String {
        if (urlStr.isBlank()) return "URL vacia"
        var current = urlStr
        var sendBody = true
        repeat(MAX_REDIRECTS) {
            var conn: HttpURLConnection? = null
            try {
                conn = open(current, sendBody)
                val code = doSend(conn, if (sendBody) jsonBody else null)
                return@post if (code in 200..299) "OK $code" else "HTTP $code"
            } catch (redir: RedirectException) {
                current = redir.location
                sendBody = redir.keepBody
            } catch (e: Exception) {
                return@post "ERROR ${e.message ?: e.javaClass.simpleName}"
            } finally {
                try {
                    conn?.disconnect()
                } catch (_: Exception) {
                }
            }
        }
        return "ERROR demasiadas redirecciones"
    }

    private class RedirectException(val location: String, val keepBody: Boolean) :
        Exception(location)

    private fun open(urlStr: String, withBody: Boolean): HttpURLConnection {
        val url = URL(urlStr)
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = if (withBody) "POST" else "GET"
        conn.connectTimeout = TIMEOUT
        conn.readTimeout = TIMEOUT
        conn.doOutput = withBody
        conn.instanceFollowRedirects = false
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        conn.setRequestProperty("User-Agent", "NotiListener/1.0")
        return conn
    }

    private fun doSend(conn: HttpURLConnection, body: String?): Int {
        if (body != null) {
            val bytes = body.toByteArray(StandardCharsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            val out: OutputStream = conn.outputStream
            out.write(bytes)
            out.flush()
            out.close()
        }
        val code = conn.responseCode
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
            val loc = conn.getHeaderField("Location")
                ?: throw Exception("redirect sin Location")
            throw RedirectException(
                resolve(conn.url.toString(), loc),
                code == 307 || code == 308
            )
        }
        // consumir respuesta para liberar la conexion
        try {
            conn.inputStream.use { it.read() }
        } catch (_: Exception) {
        }
        return code
    }

    private fun resolve(base: String, loc: String): String =
        if (loc.startsWith("http://") || loc.startsWith("https://")) loc
        else URL(URL(base), loc).toString()
}
