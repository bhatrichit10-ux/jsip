package com.example.jiosip

import android.util.Log
import org.pjsip.pjsua2.*
import java.util.concurrent.Executors

data class Cfg(
    val username: String, val authId: String, val domain: String, val password: String,
    val proxy: String, val transport: String, val instanceId: String,
    val contactParams: String, val headers: String
)

class PjLogWriter : LogWriter() {
    override fun write(entry: LogEntry) { AppLog.w("pj: " + entry.msg.trimEnd()) }
}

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
        for (i in 0 until ci.media.size) {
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
        SipManager.regCb?.invoke(prm.code)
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
    // PJSIP messages go to logcat (use the logcat button). Turn on to route them into the app log instead.
    private const val USE_PJ_LOG_WRITER = false
    private var logWriter: PjLogWriter? = null
    private var ready = false
    @Volatile var current: MyCall? = null
    @Volatile var regCb: ((Int) -> Unit)? = null
    private var domain = ""
    private val exec = Executors.newSingleThreadExecutor()

    fun log(s: String) = AppLog.w(s)

    private fun run(name: String, block: () -> Unit) = exec.execute {
        try {
            if (::ep.isInitialized && !ep.libIsThreadRegistered()) ep.libRegisterThread("sipworker")
            block()
        } catch (e: Throwable) {
            log("ERROR in $name: " + Log.getStackTraceString(e))
            log("If init failed, fully close the app and try again.")
        }
    }

    fun start(cfg: Cfg) = run("start") {
        log("start (build r4): ABI=${android.os.Build.SUPPORTED_ABIS.joinToString()} sdk=${android.os.Build.VERSION.SDK_INT}")
        if (!ready) {
            log("step 1: loading libraries")
            try { System.loadLibrary("c++_shared"); log("c++_shared loaded") }
            catch (t: Throwable) { log("c++_shared not loaded: ${t.message}") }
            System.loadLibrary("pjsua2")
            log("step 2: libpjsua2 loaded")
            ep = Endpoint()
            ep.libCreate()
            log("step 3: libCreate ok")
            log("step 3a: creating EpConfig")
            val ec = EpConfig()
            log("step 3b: EpConfig ok")
            ec.uaConfig.userAgent = "JioSip/0.1"
            if (USE_PJ_LOG_WRITER) {
                logWriter = PjLogWriter()
                ec.logConfig.writer = logWriter
                log("step 3c: pj log writer set")
            }
            ec.logConfig.level = 5
            ec.logConfig.consoleLevel = 5
            log("step 3d: calling libInit")
            ep.libInit(ec)
            log("step 4: libInit ok")

            val tc = TransportConfig()
            tc.tlsConfig.verifyServer = false
            tc.tlsConfig.verifyClient = false
            log("step 5: creating TLS transport")
            try { ep.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_TLS, tc); log("TLS transport ok") }
            catch (e: Throwable) { log("TLS transport failed: $e") }
            log("step 6: creating TCP transport")
            try { ep.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_TCP, TransportConfig()); log("TCP transport ok") }
            catch (e: Throwable) { log("TCP transport failed: $e") }
            log("step 7: creating UDP transport")
            try { ep.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_UDP, TransportConfig()); log("UDP transport ok") }
            catch (e: Throwable) { log("UDP transport failed: $e") }

            log("step 8: libStart")
            ep.libStart()
            log("step 9: libStart ok")

            val list = StringBuilder()
            val codecs = ep.codecEnum2()
            for (i in 0 until codecs.size) {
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
            ready = true
        }

        log("step 10: building account config")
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
        // Only when a manual +sip.instance is given: switch off PJSIP's own instance id.
        if (cfg.instanceId.isNotBlank()) ac.natConfig.sipOutboundUse = 0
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
        log("step 11: account id=${ac.idUri} registrar=${ac.regConfig.registrarUri} contact params=${cp}")
        val a = MyAccount()
        a.create(ac)
        acc = a
        log("step 12: account created, waiting for registration result")
    }

    fun dial(number: String) = run("dial") {
        val a = acc ?: return@run log("Not registered")
        val c = MyCall(a)
        current = c
        val target = if (number.contains("@")) number else "$number@$domain"
        log("Dialing sip:$target")
        c.makeCall("sip:$target", CallOpParam(true))
    }

    fun answer() = run("answer") {
        val p = CallOpParam(); p.statusCode = pjsip_status_code.PJSIP_SC_OK
        current?.answer(p)
    }

    fun hangup() = run("hangup") { current?.hangup(CallOpParam(true)) }
}
