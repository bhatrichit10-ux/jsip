package com.example.jiosip

import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.*

class Step(val host: String, val xml: String?, val amn: String?, val hasSession: Boolean = false)

data class Provisioned(
    val username: String, val authId: String, val domain: String, val password: String,
    val proxy: String, val instanceId: String, val psoltid: String
)

/** Talks to the JioFiber router's provisioning server (same flow as the JioJoin app). */
object Provisioner {
    private var cookie: String? = null
    private var activeHost = ""
    private var activePort = 8443

    private class Resp(val code: Int, val statusLine: String, val cookie: String?, val amn: String?,
                       val headerNames: List<String>, val body: String)

    // Router uses a self-signed certificate: trust is relaxed ONLY for these connections,
    // and only for private/local router addresses.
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

    /** Minimal HTTPS GET over a raw socket, so odd status lines (e.g. "HTTP/1.1 0 -") don't break us. */
    private fun get(url: String, cookieHdr: String?): Resp {
        val u = URL(url)
        require(isLocal(u.host)) { "Refusing non-local host ${u.host}" }
        val port = if (u.port > 0) u.port else 443
        val ctx = SSLContext.getInstance("TLS"); ctx.init(null, trustAll, SecureRandom())
        val sock = ctx.socketFactory.createSocket() as SSLSocket
        try {
            sock.connect(InetSocketAddress(u.host, port), 8000)
            sock.soTimeout = 8000
            sock.startHandshake()
            val req = StringBuilder("GET ${u.file} HTTP/1.1\r\nHost: ${u.host}:$port\r\n" +
                "User-Agent: RCSAndrd-5.3\r\nAccept: */*\r\nConnection: close\r\n")
            if (cookieHdr != null) req.append("Cookie: $cookieHdr\r\n")
            req.append("\r\n")
            sock.outputStream.write(req.toString().toByteArray(Charsets.ISO_8859_1))
            sock.outputStream.flush()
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
            val hdr = HashMap<String, String>(); val names = ArrayList<String>()
            for (l in lines.drop(1)) {
                val i = l.indexOf(':'); if (i <= 0) continue
                val k = l.substring(0, i).trim().lowercase()
                names.add(k); hdr.putIfAbsent(k, l.substring(i + 1).trim())
            }
            if (hdr["transfer-encoding"]?.contains("chunked", true) == true) body = dechunk(body)
            return Resp(code, statusLine, hdr["set-cookie"], hdr["x-amn"], names, body)
        } finally { try { sock.close() } catch (_: Throwable) {} }
    }

    private fun logResp(tag: String, r: Resp) {
        AppLog.w("$tag: status='${r.statusLine}' headers=${r.headerNames} cookie=${r.cookie != null} x-amn=${r.amn} bodyLen=${r.body.length}")
        if (r.body.isNotEmpty() && !r.body.contains("wap-provisioningdoc", true))
            AppLog.w("$tag body: " + r.body.take(200).replace("\r", " ").replace("\n", " "))
    }

    fun randomMac(): String {
        val b = ByteArray(6); SecureRandom().nextBytes(b)
        b[0] = ((b[0].toInt() and 0xFC) or 0x02).toByte()
        return b.joinToString(":") { "%02x".format(it) }
    }

    /** Step 1: authorise this device. Returns the config XML directly if already trusted, a session
     *  if an OTP was sent, or neither (see the log) if the router answered without either. */
    fun start(hosts: List<String>, mac: String, nwk: String = "wifi"): Step {
        var last: Throwable? = null
        for (h in hosts) for (port in listOf(8443, 7443)) {
            try {
                val q = "IMEI=&rcs_profile=joyn_blackbird&SMS_port=0&default_sms_app=1&msisdn=&rcs_state=0&vers=0" +
                    "&terminal_vendor=sams&terminal_model=aosp&provisioning_version=2.0&rcs_version=5.1B" +
                    "&device_type=vvm&act_type=volatile&terminal_sw_version=7.1.2&default_vvm_app=0&IMSI=" +
                    "&client_vendor=WITS&client_version=RCSAndrd-5.3&alias=JioSip" +
                    "&mac_address=${URLEncoder.encode(mac, "UTF-8")}&nwk_intf=${URLEncoder.encode(nwk, "UTF-8")}&op_type=add"
                val r = get("https://$h:$port/?$q", null)
                logResp("router $h:$port", r)
                activeHost = h; activePort = port
                if (r.body.contains("wap-provisioningdoc", true)) return Step(h, r.body, null)
                cookie = r.cookie?.substringBefore(';')
                return Step(h, null, r.amn, cookie != null)
            } catch (t: Throwable) { last = t; AppLog.w("router $h:$port failed: ${t.message}") }
        }
        throw IllegalStateException("Could not reach router: ${last?.message}")
    }

    /** Step 2: send the OTP, get the config XML. */
    fun verify(otp: String): Step {
        val c = cookie ?: throw IllegalStateException("No session - run step 1 first")
        val r = get("https://$activeHost:$activePort/?OTP=${URLEncoder.encode(otp, "UTF-8")}", c)
        logResp("OTP verify", r)
        if (!r.body.contains("wap-provisioningdoc", true)) throw IllegalStateException("OTP rejected (${r.statusLine})")
        return Step(activeHost, r.body, null)
    }

    fun parse(xml: String, host: String): Provisioned? {
        val m = HashMap<String, String>()
        Regex("""<parm\s+name="([^"]+)"\s+value="([^"]*)"""", RegexOption.IGNORE_CASE)
            .findAll(xml).forEach { m.putIfAbsent(it.groupValues[1].lowercase(), it.groupValues[2]) }
        val authId = m["username"] ?: return null
        val domain = m["realm"] ?: m["home_network_domain_name"] ?: return null
        val pwd = m["userpwd"] ?: return null
        val pub = m["public_user_identity"]?.removePrefix("sip:") ?: "+$authId"
        val port = m["address"]?.substringAfterLast(':', "5068")?.takeIf { it.all(Char::isDigit) } ?: "5068"
        val uuid = m["uuid_value"] ?: ""
        return Provisioned(pub, authId, domain, pwd, "$host:$port",
            if (uuid.isNotEmpty()) "<$uuid>" else "", m["psoltid"] ?: "")
    }
}
