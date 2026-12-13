package com.example.jiosip

import android.content.Context
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.pjsip.pjsua2.*
import java.util.concurrent.Executors

data class Cfg(
    val username: String, val authId: String, val domain: String, val password: String,
    val proxy: String, val transport: String, val instanceId: String,
    val contactParams: String, val headers: String
)

enum class Phase { IDLE, DIALING, RINGING, INCOMING, ACTIVE }

/** Call state shown by the UI. */
object CallUi {
    var phase by mutableStateOf(Phase.IDLE)
    var number by mutableStateOf("")
    var status by mutableStateOf("")
    var startMs by mutableStateOf(0L)
    var muted by mutableStateOf(false)
    var speaker by mutableStateOf(false)
    var held by mutableStateOf(false)
    var notice by mutableStateOf("")
}

object RegUi {
    var text by mutableStateOf("Not registered")
    var ok by mutableStateOf(false)
}

fun numberFromUri(uri: String): String = Regex("sip:([^@>;]+)").find(uri)?.groupValues?.get(1) ?: uri

class PjLogWriter : LogWriter() {
    override fun write(entry: LogEntry) {
        AppLog.w("pj: " + entry.msg.trimEnd().replace(Regex("response=\"[0-9a-fA-F]+\""), "response=\"…\""))
    }
}

class MyCall(acc: Account, id: Int = -1) : Call(acc, id) {
    @Volatile var outgoing = true
    @Volatile var confirmedAt = 0L
    @Volatile var audio: AudioMedia? = null
    @Volatile var number = ""
    @Volatile var silent = false

    override fun onCallState(prm: OnCallStateParam) {
        val ci = getInfo()
        SipManager.log("Call: ${ci.stateText} (${ci.lastStatusCode})")
        when (ci.state) {
            pjsip_inv_state.PJSIP_INV_STATE_CALLING -> { CallUi.phase = Phase.DIALING; CallUi.status = "Calling…" }
            pjsip_inv_state.PJSIP_INV_STATE_EARLY -> if (outgoing) { CallUi.phase = Phase.RINGING; CallUi.status = "Ringing…" }
            pjsip_inv_state.PJSIP_INV_STATE_CONFIRMED -> {
                confirmedAt = System.currentTimeMillis()
                CallUi.startMs = confirmedAt
                CallUi.phase = Phase.ACTIVE
                SipManager.stopRing()
                SipManager.refreshNotif()
            }
            pjsip_inv_state.PJSIP_INV_STATE_DISCONNECTED -> {
                SipManager.onCallEnded(this, ci.lastStatusCode, ci.lastReason)
                delete()
            }
        }
    }

    override fun onCallMediaState(prm: OnCallMediaStateParam) {
        val ci = getInfo()
        for (i in 0 until ci.media.size) {
            val m = ci.media.get(i)
            if (m.type == pjmedia_type.PJMEDIA_TYPE_AUDIO &&
                m.status == pjsua_call_media_status.PJSUA_CALL_MEDIA_ACTIVE) {
                val am = AudioMedia.typecastFromMedia(getMedia(i.toLong()))
                audio = am
                val adm = SipManager.ep.audDevManager()
                if (!CallUi.muted) adm.captureDevMedia.startTransmit(am)
                am.startTransmit(adm.playbackDevMedia)
            }
        }
    }
}

class MyAccount : Account() {
    override fun onRegState(prm: OnRegStateParam) {
        val code = prm.code
        SipManager.log("Registration: $code ${prm.reason}")
        RegUi.ok = code / 100 == 2
        RegUi.text = if (RegUi.ok) "Registered" else "Registration failed: $code ${prm.reason}"
        SipManager.refreshNotif()
        SipManager.regCb?.invoke(code)
    }

    override fun onInstantMessage(prm: OnInstantMessageParam) {
        val from = numberFromUri(prm.fromUri)
        val ct = prm.contentType
        SipManager.log("MESSAGE from $from type=$ct len=${prm.msgBody.length}")
        if (ct.startsWith("text/plain", true)) MessageStore.addIncoming(from, prm.msgBody.trim())
        else SipManager.log("Message not shown (type $ct): " + prm.msgBody.take(120))
    }

    override fun onInstantMessageStatus(prm: OnInstantMessageStatusParam) {
        val code = prm.code
        SipManager.log("MESSAGE status: $code ${prm.reason}")
        val ok = code / 100 == 2
        MessageStore.setStatus(numberFromUri(prm.toUri), prm.msgBody, if (ok) "Sent" else "Failed ($code ${prm.reason})")
    }

    override fun onIncomingCall(prm: OnIncomingCallParam) {
        val c = MyCall(this, prm.callId)
        c.outgoing = false
        c.number = numberFromUri(c.getInfo().remoteUri)
        if (SipManager.isBlocked(c.number)) {
            SipManager.log("Blocked call from ${c.number}")
            c.silent = true
            val p = CallOpParam(); p.statusCode = pjsip_status_code.PJSIP_SC_DECLINE
            c.hangup(p)
            return
        }
        if (SipManager.current != null) {
            val p = CallOpParam(); p.statusCode = pjsip_status_code.PJSIP_SC_BUSY_HERE
            c.hangup(p)
            return
        }
        SipManager.current = c
        CallUi.number = c.number
        CallUi.phase = Phase.INCOMING
        CallUi.status = "Incoming call"
        CallUi.muted = false
        CallUi.speaker = false
        CallUi.held = false
        SipManager.incomingStarted(c.number)
        val p = CallOpParam(); p.statusCode = pjsip_status_code.PJSIP_SC_RINGING
        c.answer(p)
    }
}

object SipManager {
    lateinit var ep: Endpoint
    @Volatile private var acc: MyAccount? = null
    private var ready = false
    @Volatile private var started = false
    private var appCtx: Context? = null
    @Volatile var current: MyCall? = null
    @Volatile var regCb: ((Int) -> Unit)? = null
    private var domain = ""
    private var proxyHost = ""
    private var transport = "tls"
    private var logWriter: PjLogWriter? = null
    private var ringtone: Ringtone? = null
    private val buddies = ArrayList<Buddy>()
    private val main = Handler(Looper.getMainLooper())
    private val exec = Executors.newSingleThreadExecutor()

    fun init(ctx: Context) { appCtx = ctx.applicationContext }
    fun log(s: String) = AppLog.w(s)

    private fun run(name: String, block: () -> Unit) = exec.execute {
        try {
            if (::ep.isInitialized && !ep.libIsThreadRegistered()) ep.libRegisterThread("sipworker")
            block()
        } catch (e: Throwable) {
            log("ERROR in $name: " + Log.getStackTraceString(e))
        }
    }

    fun start(cfg: Cfg) = run("start") {
        if (cfg.username.isBlank() || cfg.domain.isBlank()) { RegUi.text = "Not configured"; return@run }
        started = true
        RegUi.ok = false
        RegUi.text = "Registering…"
        if (!ready) {
            try { System.loadLibrary("c++_shared") } catch (_: Throwable) {}
            System.loadLibrary("pjsua2")
            ep = Endpoint()
            ep.libCreate()
            val ec = EpConfig()
            ec.uaConfig.userAgent = "JioSip/1.0.0-rc1"
            ec.logConfig.level = 5
            ec.logConfig.consoleLevel = 5
            val trace = appCtx?.let { ConfigStore.get(it, "sipTrace", "0") == "1" } ?: false
            if (trace) {
                logWriter = PjLogWriter()
                ec.logConfig.writer = logWriter
                log("SIP traffic capture is on")
            }
            ep.libInit(ec)
            val tc = TransportConfig()
            tc.tlsConfig.verifyServer = false
            tc.tlsConfig.verifyClient = false
            try { ep.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_TLS, tc) } catch (e: Throwable) { log("TLS transport failed: $e") }
            try { ep.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_TCP, TransportConfig()) } catch (_: Throwable) {}
            try { ep.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_UDP, TransportConfig()) } catch (_: Throwable) {}
            ep.libStart()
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
            log("Codecs: $list")
            ready = true
        }

        domain = cfg.domain
        proxyHost = cfg.proxy
        transport = cfg.transport.lowercase()
        acc?.delete()
        val tp = if (transport == "udp") "" else ";transport=$transport"
        val ac = AccountConfig()
        val user = fixUsername(cfg.username, cfg.domain)
        ac.idUri = "sip:$user"
        ac.regConfig.registrarUri = "sip:${cfg.domain}$tp"
        ac.regConfig.timeoutSec = 86400
        ac.regConfig.retryIntervalSec = 30
        ac.regConfig.firstRetryIntervalSec = 5
        ac.sipConfig.authCreds.add(AuthCredInfo("digest", "*", cfg.authId, 0, cfg.password))
        if (cfg.proxy.isNotBlank()) ac.sipConfig.proxies.add("sip:${cfg.proxy}$tp;lr")
        val cp = StringBuilder()
        if (cfg.instanceId.isNotBlank()) {
            val inst = cfg.instanceId.trim().let { if (it.startsWith("<")) it else "<$it>" }
            ac.natConfig.sipOutboundInstanceId = inst
            log("Using instance id $inst")
        }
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
        log("Registering as ${ac.idUri} via ${cfg.proxy}")
        val a = MyAccount()
        a.create(ac)
        acc = a
    }

    fun dial(raw: String) {
        val ctx = appCtx
        if (acc == null) { CallUi.notice = "Not registered yet - check Settings"; return }
        if (current != null || CallUi.phase != Phase.IDLE) return
        val num = normalizeNumber(raw, if (ctx != null) ConfigStore.get(ctx, "dialPrefix", "+91") else "")
        if (num.isEmpty()) return
        CallUi.number = num
        CallUi.phase = Phase.DIALING
        CallUi.status = "Calling…"
        CallUi.muted = false
        CallUi.speaker = false
        run("dial") {
            val a = acc
            if (a == null) { resetCall(); return@run }
            val c = MyCall(a)
            c.number = num
            c.outgoing = true
            current = c
            setAudioMode(true)
            val viaProxy = ctx == null || ConfigStore.get(ctx, "destViaProxy", "1") == "1"
            val host = if (viaProxy && proxyHost.isNotBlank()) proxyHost else domain
            val tp = if (transport == "udp") "" else ";transport=$transport"
            val uri = if (num.contains("@")) "sip:$num" else "sip:$num@$host$tp"
            log("Dialing $uri")
            try { c.makeCall(uri, CallOpParam(true)) }
            catch (e: Throwable) {
                log("makeCall failed: ${e.message}")
                CallUi.notice = "Could not start the call"
                current = null
                resetCall()
            }
        }
    }

    fun sendDtmf(d: String) = run("dtmf") { current?.dialDtmf(d) }

    fun sendMessage(raw: String, text: String) {
        val ctx = appCtx
        if (acc == null) { CallUi.notice = "Not registered yet - check Settings"; return }
        val num = normalizeNumber(raw, if (ctx != null) ConfigStore.get(ctx, "dialPrefix", "+91") else "")
        if (num.isEmpty() || text.isEmpty()) return
        MessageStore.addOutgoing(num, text)
        run("sms") {
            val a = acc
            if (a == null) { MessageStore.setStatus(num, text, "Failed (not registered)"); return@run }
            val viaProxy = ctx == null || ConfigStore.get(ctx, "destViaProxy", "1") == "1"
            val host = if (viaProxy && proxyHost.isNotBlank()) proxyHost else domain
            val tp = if (transport == "udp") "" else ";transport=$transport"
            val uri = if (num.contains("@")) "sip:$num" else "sip:$num@$host$tp"
            val ctype = (if (ctx != null) ConfigStore.get(ctx, "msgContentType", "text/plain") else "text/plain").ifBlank { "text/plain" }
            try {
                val b = Buddy()
                val bc = BuddyConfig()
                bc.uri = uri
                bc.subscribe = false
                b.create(a, bc)
                val p = SendInstantMessageParam()
                p.contentType = ctype
                p.content = text
                if (ctx != null) {
                    for (line in ConfigStore.get(ctx, "msgHeaders").lines()) {
                        val i = line.indexOf(':')
                        if (i > 0) {
                            val h = SipHeader()
                            h.hName = line.substring(0, i).trim()
                            h.hValue = line.substring(i + 1).trim()
                            p.txOption.headers.add(h)
                        }
                    }
                }
                log("MESSAGE -> $uri ($ctype)")
                b.sendInstantMessage(p)
                buddies.add(b)
                while (buddies.size > 20) buddies.removeAt(0).delete()
            } catch (e: Throwable) {
                log("send message failed: ${e.message}")
                MessageStore.setStatus(num, text, "Failed (" + (e.message?.lines()?.firstOrNull() ?: "error") + ")")
            }
        }
    }

    fun ensureStarted(ctx: Context) {
        if (!started && ConfigStore.isConfigured(ctx)) start(ConfigStore.load(ctx))
    }

    fun isBlocked(number: String): Boolean = appCtx?.let { Blocklist.isBlocked(it, number) } ?: false

    fun incomingStarted(number: String) {
        startRing()
        appCtx?.let { Notifier.showIncoming(it, ContactsRepo.nameFor(number) ?: number) }
        refreshNotif()
    }

    fun refreshNotif() { SipService.instance?.goForeground() }

    fun toggleHold() = run("hold") {
        val c = current ?: return@run
        if (!CallUi.held) {
            c.setHold(CallOpParam(true))
            CallUi.held = true
        } else {
            val p = CallOpParam(true)
            p.opt.flag = pjsua_call_flag.PJSUA_CALL_UNHOLD.toLong()
            c.reinvite(p)
            CallUi.held = false
        }
    }

    fun answer() = run("answer") {
        stopRing()
        setAudioMode(true)
        val p = CallOpParam(); p.statusCode = pjsip_status_code.PJSIP_SC_OK
        current?.answer(p)
    }

    fun hangup() = run("hangup") {
        stopRing()
        current?.hangup(CallOpParam(true))
    }

    fun toggleMute() = run("mute") {
        val am = current?.audio
        val nowMuted = !CallUi.muted
        if (am != null) {
            val cap = ep.audDevManager().captureDevMedia
            if (nowMuted) cap.stopTransmit(am) else cap.startTransmit(am)
        }
        CallUi.muted = nowMuted
    }

    @Suppress("DEPRECATION")
    fun toggleSpeaker() {
        val ctx = appCtx ?: return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val on = !CallUi.speaker
        am.isSpeakerphoneOn = on
        CallUi.speaker = on
    }

    fun onCallEnded(call: MyCall, code: Int, reason: String) {
        if (call.silent) return
        val now = System.currentTimeMillis()
        val dur = if (call.confirmedAt > 0) ((now - call.confirmedAt) / 1000).toInt() else 0
        val missed = !call.outgoing && call.confirmedAt == 0L
        if (call.number.isNotEmpty()) CallLogStore.add(CallEntry(call.number, call.outgoing, missed, now, dur))
        if (missed) appCtx?.let { Notifier.showMissed(it, ContactsRepo.nameFor(call.number) ?: call.number) }
        if (call.outgoing && call.confirmedAt == 0L && code != 487 && code != 200) CallUi.notice = "Call failed: $code $reason"
        if (current === call) { current = null; resetCall() }
        refreshNotif()
    }

    private fun resetCall() {
        stopRing()
        setAudioMode(false)
        CallUi.phase = Phase.IDLE
        CallUi.status = "Call ended"
        CallUi.muted = false
        CallUi.held = false
        CallUi.speaker = false
    }

    @Suppress("DEPRECATION")
    private fun setAudioMode(on: Boolean) {
        val ctx = appCtx ?: return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.mode = if (on) AudioManager.MODE_IN_COMMUNICATION else AudioManager.MODE_NORMAL
        if (on) AudioRoute.autoSelect(ctx) else AudioRoute.reset(ctx)
    }

    fun startRing() {
        val ctx = appCtx ?: return
        main.post {
            try {
                val r = RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
                if (Build.VERSION.SDK_INT >= 28) r.isLooping = true
                r.play()
                ringtone = r
            } catch (_: Throwable) {}
        }
    }

    fun stopRing() {
        main.post {
            try { ringtone?.stop() } catch (_: Throwable) {}
            ringtone = null
            appCtx?.let { Notifier.cancelIncoming(it) }
        }
    }
}
