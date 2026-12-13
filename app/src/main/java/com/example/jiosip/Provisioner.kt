package com.example.jiosip

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import android.content.Context
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.*

enum class Mode(val nwk: String) { TEMPORARY("eth"), PERMANENT("wifi") }

class CertChanged(host: String) : Exception(
    "The router's security certificate at $host has changed. If you reset or replaced the router, use 'Forget router certificate' in Settings and connect again. " +
        "Otherwise another device on your network may be impersonating it."
)

class OtpSession(val sentTo: String?, val cookie: String)
class Refused(val status: Int) : Exception("router refused (HTTP $status)")

data class Provisioned(
    val username: String, val authId: String, val domain: String, val password: String,
    val proxy: String, val validity: Long?
)

/** JioFiber/AirFiber router credentials, following the protocol the JioJoin/RusTone clients use. */
object Provisioner {
    const val ROUTER_NAME = "jiofiber.local.html"
    val FALLBACK_IPS = listOf("192.168.29.1", "192.168.31.1")
    const val SIP_PORT = 5068
    private var ctxRef: Context? = null

    fun init(c: Context) { ctxRef = c.applicationContext }

    fun forgetPins(c: Context) { ConfigStore.removeWithPrefix(c, "pin:") }

    /** Trust on first use: remember the router's certificate fingerprint and refuse a different one later. */
    private fun checkPin(host: String, sock: SSLSocket) {
        val c = ctxRef ?: return
        val der = sock.session.peerCertificates[0].encoded
        val fp = MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }
        val known = ConfigStore.get(c, "pin:$host")
        if (known.isEmpty()) {
            ConfigStore.put(c, "pin:$host", fp)
            AppLog.w("Remembered the router certificate for $host (${fp.take(12)}…)")
        } else if (known != fp) throw CertChanged(host)
    }

    private class Resp(val code: Int, val statusLine: String, val cookie: String?, val amn: String?, val body: String)

    // ---- device identity: the router knows a device by its hostname ----
    /** pjproject's string hash: hash*33 + byte, 32 bits. */
    fun deviceHash(name: String): Int { var h = 0; for (b in name.toByteArray()) h = h * 33 + (b.toInt() and 0xff); return h }

    /** "00:00:" + hash bytes in little-endian order. */
    fun deviceMac(name: String): String {
        val h = deviceHash(name)
        return "00:00:%02x:%02x:%02x:%02x".format(h and 0xff, (h ushr 8) and 0xff, (h ushr 16) and 0xff, (h ushr 24) and 0xff)
    }

    /** The +sip.instance value in the form the router accepts (no "urn:uuid:"). */
    fun instanceId(name: String) = "<00000000-0000-1000-8000-" + deviceMac(name).replace(":", "").uppercase() + ">"

    fun candidates(user: String) = (listOf(user.trim(), ROUTER_NAME) + FALLBACK_IPS).filter { it.isNotEmpty() }.distinct()

    // ---- plain-HTTP check: does this host have a voice line? ----
    fun discover(hosts: List<String>): Pair<String, String>? {
        for (h in hosts) {
            try {
                val c = URL("http://$h:8080/request_account").openConnection() as HttpURLConnection
                c.connectTimeout = 4000; c.readTimeout = 6000
                val body = c.inputStream.bufferedReader().readText()
                val num = Regex("\"msisdn\"\\s*:\\s*\"(\\d+)\"").find(body)?.groupValues?.get(1)
                if (c.responseCode == 200 && num != null) return h to ("******" + num.takeLast(2))
                AppLog.w("router $h: no voice line in answer")
            } catch (t: Throwable) { AppLog.w("router $h: ${t.message}") }
        }
        return null
    }

    // ---- HTTPS to the router (self-signed cert, local addresses only) ----
    private fun isLocal(h: String) =
        h.endsWith(".html") || h.endsWith(".local") || h.startsWith("192.168.") || h.startsWith("10.") ||
            Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(h)

    private val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
        override fun checkClientTrusted(c: Array<X509Certificate>?, a: String?) {}
        override fun checkServerTrusted(c: Array<X509Certificate>?, a: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    })

    private fun dechunk(b: String): String {
        val sb = StringBuilder(); var i = 0
        while (i < b.length) {
            val e = b.indexOf("\r\n", i); if (e < 0) break
            val n = b.substring(i, e).trim().substringBefore(';').toIntOrNull(16) ?: break
            if (n == 0) break
            val s = e + 2
            sb.append(b, s, minOf(s + n, b.length)); i = s + n + 2
        }
        return sb.toString()
    }

    /** Hand-written request like the router's own tools send: only Host and Connection. */
    private fun get(host: String, path: String, cookieHdr: String?): Resp {
        require(isLocal(host)) { "Refusing non-local host $host" }
        val ctx = SSLContext.getInstance("TLS"); ctx.init(null, trustAll, SecureRandom())
        val sock = ctx.socketFactory.createSocket() as SSLSocket
        try {
            sock.connect(InetSocketAddress(host, 8443), 4000)
            sock.soTimeout = 15000
            sock.startHandshake()
            checkPin(host, sock)
            val req = StringBuilder("GET $path HTTP/1.1\r\nHost: $host\r\nConnection: close\r\n")
            if (!cookieHdr.isNullOrEmpty()) req.append("Cookie: $cookieHdr\r\n")
            req.append("\r\n")
            sock.outputStream.write(req.toString().toByteArray(Charsets.ISO_8859_1)); sock.outputStream.flush()
            val out = ByteArrayOutputStream(); val buf = ByteArray(4096)
            try { while (true) { val n = sock.inputStream.read(buf); if (n < 0) break; out.write(buf, 0, n) } }
            catch (_: SocketTimeoutException) {}
            val raw = out.toString("ISO-8859-1")
            val split = raw.indexOf("\r\n\r\n")
            val head = if (split >= 0) raw.substring(0, split) else raw
            var body = if (split >= 0) raw.substring(split + 4) else ""
            val lines = head.split("\r\n")
            val statusLine = lines.firstOrNull() ?: ""
            val code = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: 0
            val hdr = HashMap<String, String>()
            for (l in lines.drop(1)) { val i = l.indexOf(':'); if (i > 0) hdr.putIfAbsent(l.substring(0, i).trim().lowercase(), l.substring(i + 1).trim()) }
            if (hdr["transfer-encoding"]?.contains("chunked", true) == true) body = dechunk(body)
            return Resp(code, statusLine, hdr["set-cookie"], hdr["x-amn"], body)
        } finally { try { sock.close() } catch (_: Throwable) {} }
    }

    private fun logResp(tag: String, r: Resp) {
        AppLog.w("$tag: status='${r.statusLine}' cookie=${r.cookie != null} x-amn=${r.amn} bodyLen=${r.body.length}")
        if (r.body.isNotEmpty() && !r.body.contains("wap-provisioningdoc", true))
            AppLog.w("$tag body: " + r.body.take(200).replace("\r", " ").replace("\n", " "))
    }

    private fun query(name: String, mode: Mode, register: Boolean): List<Pair<String, String>> {
        val q = mutableListOf(
            "terminal_sw_version" to "RCSAndrd", "terminal_vendor" to name, "terminal_model" to name,
            "SMS_port" to "0", "act_type" to "volatile", "IMSI" to "", "msisdn" to "", "IMEI" to "",
            "vers" to "0", "token" to "", "rcs_state" to "0", "rcs_version" to "5.1B",
            "rcs_profile" to "joyn_blackbird", "client_vendor" to "JUIC", "default_sms_app" to "2",
            "default_vvm_app" to "0", "device_type" to "vvm", "client_version" to "JSEAndrd-1.0",
            "mac_address" to deviceMac(name), "alias" to name, "nwk_intf" to mode.nwk
        )
        if (register) q.add("op_type" to "add")
        return q
    }

    private fun enc(v: String) = URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    /** Credentials for this device. Temporary (eth): issued at once, no OTP. Permanent (wifi): needs the device registered first. */
    fun requestCredentials(host: String, name: String, mode: Mode): Provisioned {
        val q = query(name, mode, false).joinToString("&") { "${it.first}=${enc(it.second)}" }
        val r = get(host, "/?$q", null)
        logResp("credentials(${mode.nwk}) $host", r)
        if (r.code != 200) throw Refused(r.code)
        return parse(r.body, host) ?: throw IllegalStateException("Router answer had no SIP credentials")
    }

    /** Permanent mode: registers this device; the router sends an OTP to the line's mobile number. */
    fun registerDevice(host: String, name: String): OtpSession {
        val q = query(name, Mode.PERMANENT, true).joinToString("") { "${it.first}=${it.second}&" }
        val r = get(host, "/?$q", null)
        logResp("register $host", r)
        if (r.code != 200) throw IllegalStateException("The router refused to start an OTP registration (${r.statusLine}). Permanent mode is not supported on every router - use Temporary mode.")
        return OtpSession(r.amn, r.cookie ?: "")
    }

    fun verifyOtp(host: String, name: String, s: OtpSession, otp: String): Provisioned {
        require(otp.isNotEmpty() && otp.all { it.isDigit() }) { "Enter the OTP digits" }
        val r = get(host, "/?OTP=$otp", s.cookie)
        logResp("otp $host", r)
        if (r.code != 200) throw IllegalStateException("router didn't accept the OTP (${r.statusLine})")
        return parse(r.body, host) ?: requestCredentials(host, name, Mode.PERMANENT)
    }

    fun parse(xml: String, host: String): Provisioned? {
        val m = HashMap<String, String>()
        Regex("""<parm\s+name="([^"]+)"\s+value="([^"]*)"""", RegexOption.IGNORE_CASE)
            .findAll(xml).forEach { m.putIfAbsent(it.groupValues[1].lowercase(), it.groupValues[2].trim()) }
        val user = m["username"]?.trimStart('+') ?: return null
        val pwd = m["userpwd"] ?: return null
        val domain = m["home_network_domain_name"] ?: m["realm"] ?: return null
        val validity = Regex("""<parm\s+name="validity"\s+value="(\d+)"""", RegexOption.IGNORE_CASE)
            .findAll(xml).lastOrNull()?.groupValues?.get(1)?.toLongOrNull()
        return Provisioned("+$user", user, domain, pwd, "$host:$SIP_PORT", validity)
    }
}
