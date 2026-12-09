package com.example.jiosip

import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.*

class Step(val host: String, val xml: String?, val amn: String?)

data class Provisioned(
    val username: String, val authId: String, val domain: String, val password: String,
    val proxy: String, val instanceId: String, val psoltid: String
)

/** Talks to the JioFiber router's provisioning server (same flow as the JioJoin app). */
object Provisioner {
    private var cookie: String? = null
    private var activeHost = ""

    private class Resp(val code: Int, val cookie: String?, val amn: String?, val body: String)

    // The router uses a self-signed certificate, so trust is relaxed ONLY for this
    // connection, and only for private/local router addresses.
    private fun isLocal(h: String) =
        h.endsWith(".html") || h.endsWith(".local") || h.startsWith("192.168.") || h.startsWith("10.") ||
            Regex("^172\\.(1[6-9]|2\\d|3[01])\\.").containsMatchIn(h)

    private val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
        override fun checkClientTrusted(c: Array<X509Certificate>?, a: String?) {}
        override fun checkServerTrusted(c: Array<X509Certificate>?, a: String?) {}
        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
    })

    private fun get(url: String, cookieHdr: String?): Resp {
        val u = URL(url)
        require(isLocal(u.host)) { "Refusing non-local host ${u.host}" }
        val ctx = SSLContext.getInstance("TLS"); ctx.init(null, trustAll, SecureRandom())
        val c = u.openConnection() as HttpsURLConnection
        c.sslSocketFactory = ctx.socketFactory
        c.hostnameVerifier = HostnameVerifier { _, _ -> true }
        c.connectTimeout = 8000; c.readTimeout = 20000
        if (cookieHdr != null) c.setRequestProperty("Cookie", cookieHdr)
        val code = c.responseCode
        val body = try { (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: "" }
                   catch (_: Exception) { "" }
        return Resp(code, c.getHeaderField("Set-Cookie"), c.getHeaderField("x-amn"), body)
    }

    fun randomMac(): String {
        val b = ByteArray(6); SecureRandom().nextBytes(b)
        b[0] = ((b[0].toInt() and 0xFC) or 0x02).toByte()
        return b.joinToString(":") { "%02x".format(it) }
    }

    /** Step 1: whitelists this install. If already whitelisted, returns the config XML directly;
     *  otherwise the router sends an OTP by SMS. */
    fun start(hosts: List<String>, mac: String, nwk: String = "wifi"): Step {
        var last: Throwable? = null
        for (h in hosts) {
            try {
                val q = "IMEI=&rcs_profile=joyn_blackbird&SMS_port=0&default_sms_app=1&msisdn=&rcs_state=0&vers=0" +
                    "&terminal_vendor=sams&terminal_model=aosp&provisioning_version=2.0&rcs_version=5.1B" +
                    "&device_type=vvm&act_type=volatile&terminal_sw_version=7.1.2&default_vvm_app=0&IMSI=" +
                    "&client_vendor=WITS&client_version=RCSAndrd-5.3&alias=JioSip" +
                    "&mac_address=${URLEncoder.encode(mac, "UTF-8")}&nwk_intf=${URLEncoder.encode(nwk, "UTF-8")}&op_type=add"
                val r = get("https://$h:8443/?$q", null)
                AppLog.w("router $h -> HTTP ${r.code}")
                if (r.code != 200) throw IllegalStateException("HTTP ${r.code}")
                activeHost = h
                if (r.body.contains("wap-provisioningdoc", true)) return Step(h, r.body, null)
                cookie = r.cookie?.substringBefore(';')
                return Step(h, null, r.amn)
            } catch (t: Throwable) { last = t; AppLog.w("router $h failed: ${t.message}") }
        }
        throw IllegalStateException("Could not reach router: ${last?.message}")
    }

    /** Step 2: send the OTP, get the config XML. */
    fun verify(otp: String): Step {
        val c = cookie ?: throw IllegalStateException("No session - run step 1 first")
        val r = get("https://$activeHost:8443/?OTP=${URLEncoder.encode(otp, "UTF-8")}", c)
        AppLog.w("OTP verify -> HTTP ${r.code}")
        if (!r.body.contains("wap-provisioningdoc", true)) throw IllegalStateException("OTP rejected (HTTP ${r.code})")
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
