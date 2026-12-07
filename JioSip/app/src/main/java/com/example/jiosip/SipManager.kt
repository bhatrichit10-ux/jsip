package com.example.jiosip

import org.pjsip.pjsua2.*
import java.util.concurrent.Executors

data class Cfg(
    val username: String, val authId: String, val domain: String, val password: String,
    val proxy: String, val transport: String, val instanceId: String,
    val contactParams: String, val headers: String
)

class MyCall(acc: Account, id: Int = -1) : Call(acc, id) {
    override fun onCallState(prm: OnCallStateParam) {
        val ci = getInfo()
        SipManager.log("Call: ${ci.stateText} (${ci.lastStatusCode})")
        if (ci.state == pjsip_inv_state.PJSIP_INV_STATE_DISCONNECTED) {
            SipManager.current = null
            delete()
        }
    }
    override fun onCallMediaState(prm: OnCallMediaStateParam) {
        val ci = getInfo()
        for (i in 0 until ci.media.size().toInt()) {
            val m = ci.media.get(i)
            if (m.type == pjmedia_type.PJMEDIA_TYPE_AUDIO &&
                m.status == pjsua_call_media_status.PJSUA_CALL_MEDIA_ACTIVE) {
                val am = AudioMedia.typecastFromMedia(getMedia(i.toLong()))
                val adm = SipManager.ep.audDevManager()
                adm.captureDevMedia.startTransmit(am)
                am.startTransmit(adm.playbackDevMedia)
            }
        }
    }
}

class MyAccount : Account() {
    override fun onRegState(prm: OnRegStateParam) {
        SipManager.log("Registration: ${prm.code} ${prm.reason}")
    }
    override fun onIncomingCall(prm: OnIncomingCallParam) {
        val c = MyCall(this, prm.callId)
        SipManager.current = c
        SipManager.log("Incoming call from ${c.getInfo().remoteUri} - tap Answer")
    }
}

object SipManager {
    lateinit var ep: Endpoint
    private var acc: MyAccount? = null
    @Volatile var current: MyCall? = null
    @Volatile var logCb: ((String) -> Unit)? = null
    private var domain = ""
    private val exec = Executors.newSingleThreadExecutor()

    fun log(s: String) { logCb?.invoke(s) }

    private fun run(block: () -> Unit) = exec.execute {
        try {
            if (::ep.isInitialized && !ep.libIsThreadRegistered()) ep.libRegisterThread("sipworker")
            block()
        } catch (e: Throwable) { log("ERROR: ${e.message}") }
    }

    fun start(cfg: Cfg) = run {
        if (!::ep.isInitialized) {
            try { System.loadLibrary("c++_shared") } catch (_: Throwable) {}
            System.loadLibrary("pjsua2")
            ep = Endpoint()
            ep.libCreate()
            ep.libRegisterThread("sipworker")
            val ec = EpConfig()
            ec.uaConfig.userAgent = "JioSip/0.1"
            ec.logConfig.level = 4
            ec.logConfig.consoleLevel = 4
            ep.libInit(ec)
            val tc = TransportConfig()
            tc.tlsConfig.verifyServer = false
            tc.tlsConfig.verifyClient = false
            try { ep.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_TLS, tc) } catch (e: Exception) { log("TLS transport: ${e.message}") }
            try { ep.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_TCP, TransportConfig()) } catch (_: Exception) {}
            try { ep.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_UDP, TransportConfig()) } catch (_: Exception) {}
            ep.libStart()
            val list = StringBuilder()
            val codecs = ep.codecEnum2()
            for (i in 0 until codecs.size().toInt()) {
                val id = codecs.get(i).codecId
                list.append(id).append(' ')
                val prio: Short = when {
                    id.contains("AMR-WB", true) -> 255
                    id.contains("AMR", true) -> 254
                    else -> 1
                }
                ep.codecSetPriority(id, prio)
            }
            log("Codecs in this build: $list")
        }
        domain = cfg.domain
        acc?.delete()
        val tl = cfg.transport.lowercase()
        val tp = if (tl == "udp") "" else ";transport=$tl"
        val ac = AccountConfig()
        val user = if (cfg.username.contains("@")) cfg.username else "${cfg.username}@${cfg.domain}"
        ac.idUri = "sip:$user"
        ac.regConfig.registrarUri = "sip:${cfg.domain}$tp"
        ac.regConfig.timeoutSec = 86400
        ac.sipConfig.authCreds.add(AuthCredInfo("digest", "*", cfg.authId, 0, cfg.password))
        if (cfg.proxy.isNotBlank()) ac.sipConfig.proxies.add("sip:${cfg.proxy}$tp;lr")
        val cp = StringBuilder()
        if (cfg.instanceId.isNotBlank()) cp.append(";+sip.instance=\"${cfg.instanceId}\"")
        cp.append(cfg.contactParams)
        ac.sipConfig.contactParams = cp.toString()
        for (line in cfg.headers.lines()) {
            val i = line.indexOf(':')
            if (i > 0) {
                val h = SipHeader()
                h.hName = line.substring(0, i).trim()
                h.hValue = line.substring(i + 1).trim()
                ac.regConfig.headers.add(h)
            }
        }
        ac.natConfig.udpKaIntervalSec = 15
        val a = MyAccount()
        a.create(ac)
        acc = a
        log("Registering as ${ac.idUri} ...")
    }

    fun dial(number: String) = run {
        val a = acc ?: return@run log("Not registered")
        val c = MyCall(a)
        current = c
        val target = if (number.contains("@")) number else "$number@$domain"
        c.makeCall("sip:$target", CallOpParam(true))
    }

    fun answer() = run {
        val p = CallOpParam(); p.statusCode = pjsip_status_code.PJSIP_SC_OK
        current?.answer(p)
    }

    fun hangup() = run { current?.hangup(CallOpParam(true)) }
}
