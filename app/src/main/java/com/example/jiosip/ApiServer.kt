package com.example.jiosip

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom

/** Tiny local HTTP API. Listens on 127.0.0.1 only and needs a bearer token. */
object ApiServer {
    var running by mutableStateOf(false)
    private var server: ServerSocket? = null
    @Volatile private var token = ""

    fun newToken(): String {
        val b = ByteArray(18); SecureRandom().nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    @Synchronized
    fun start(port: Int, tok: String) {
        stop()
        token = tok
        try {
            val s = ServerSocket(port, 10, InetAddress.getByName("127.0.0.1"))
            server = s
            running = true
            AppLog.w("API listening on 127.0.0.1:$port")
            Thread {
                while (!s.isClosed) {
                    try { val c = s.accept(); Thread { handle(c) }.start() } catch (_: Throwable) { break }
                }
            }.start()
        } catch (e: Throwable) { AppLog.w("API start failed: ${e.message}"); running = false }
    }

    @Synchronized
    fun stop() {
        try { server?.close() } catch (_: Throwable) {}
        server = null
        running = false
    }

    private fun readLine(i: InputStream): String? {
        val sb = ByteArrayOutputStream()
        while (true) {
            val b = i.read()
            if (b < 0) return if (sb.size() == 0) null else sb.toString("UTF-8")
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.write(b)
            if (sb.size() > 8192) break
        }
        return sb.toString("UTF-8")
    }

    private fun handle(s: Socket) {
        try {
            s.soTimeout = 5000
            val i = s.getInputStream()
            val parts = (readLine(i) ?: return).split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val path = parts[1].substringBefore('?')
            var len = 0
            var auth = ""
            while (true) {
                val h = readLine(i) ?: break
                if (h.isEmpty()) break
                val k = h.substringBefore(':').trim().lowercase()
                val v = h.substringAfter(':', "").trim()
                if (k == "content-length") len = v.toIntOrNull() ?: 0
                if (k == "authorization") auth = v
            }
            val body = if (len in 1..16384) {
                val b = ByteArray(len); var n = 0
                while (n < len) { val r = i.read(b, n, len - n); if (r < 0) break; n += r }
                String(b, 0, n, Charsets.UTF_8)
            } else ""
            val (code, out) = route(method, path, auth, body)
            val bytes = out.toString().toByteArray(Charsets.UTF_8)
            val reason = when (code) { 200 -> "OK"; 400 -> "Bad Request"; 401 -> "Unauthorized"; 404 -> "Not Found"; else -> "Error" }
            val o = s.getOutputStream()
            o.write("HTTP/1.1 $code $reason\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
            o.write(bytes); o.flush()
        } catch (_: Throwable) {
        } finally { try { s.close() } catch (_: Throwable) {} }
    }

    private fun route(method: String, path: String, auth: String, body: String): Pair<Int, JSONObject> {
        if (!MessageDigest.isEqual(auth.toByteArray(), "Bearer $token".toByteArray())) return 401 to JSONObject().put("error", "unauthorized")
        return try {
            when {
                method == "GET" && path == "/status" ->
                    200 to JSONObject().put("registered", RegUi.ok).put("status", RegUi.text).put("call", CallUi.phase.name.lowercase())
                method == "POST" && path == "/sms" -> {
                    val j = JSONObject(body)
                    SipManager.sendMessage(j.getString("to"), j.getString("text"))
                    200 to JSONObject().put("ok", true)
                }
                method == "POST" && path == "/call" -> {
                    SipManager.dial(JSONObject(body).getString("to"))
                    200 to JSONObject().put("ok", true)
                }
                method == "POST" && path == "/hangup" -> { SipManager.hangup(); 200 to JSONObject().put("ok", true) }
                method == "GET" && path == "/messages" -> {
                    val a = JSONArray()
                    MessageStore.items.toList().takeLast(50).forEach {
                        a.put(JSONObject().put("number", it.number).put("outgoing", it.outgoing).put("text", it.text).put("time", it.time).put("status", it.status))
                    }
                    200 to JSONObject().put("messages", a)
                }
                else -> 404 to JSONObject().put("error", "not found")
            }
        } catch (e: Throwable) { 400 to JSONObject().put("error", e.message ?: "bad request") }
    }
}
