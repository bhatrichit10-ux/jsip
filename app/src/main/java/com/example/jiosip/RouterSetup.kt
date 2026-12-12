package com.example.jiosip

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Fetches SIP credentials from the JioFiber router and registers with them. */
object RouterSetup {
    var busy by mutableStateOf(false)
    var message by mutableStateOf("")
    var otpPending by mutableStateOf(false)
    private var session: OtpSession? = null
    private var otpHost = ""
    private var lastAuto = 0L

    private fun apply(ctx: Context, p: Provisioned, name: String) {
        val user = fixUsername(p.username, p.domain)
        val authId = if (p.authId.contains("@")) p.authId else "${p.authId}@${p.domain}"
        // The router ties the password to the device name. PJSIP announces the phone's real hostname by itself,
        // so for any other name the matching instance id has to be announced explicitly.
        val sysName = try { android.system.Os.uname().nodename } catch (_: Throwable) { "localhost" }
        val inst = if (name != sysName) Provisioner.instanceId(name) else ""
        ConfigStore.save(ctx, Cfg(user, authId, p.domain, p.password, p.proxy, "tls", inst, "", ""))
        message = "Credentials received for $user"
        AppLog.w("Got credentials: user=$user domain=${p.domain} proxy=${p.proxy} validity=${p.validity}s")
        otpPending = false
        SipManager.start(ConfigStore.load(ctx))
    }

    fun connect(ctx: Context, hostIn: String, name: String, mode: Mode) {
        if (busy) return
        busy = true
        message = "Connecting to router…"
        Thread {
            try {
                AppLog.w("Device name '$name' -> mac ${Provisioner.deviceMac(name)}, mode ${mode.name.lowercase()}")
                val found = Provisioner.discover(Provisioner.candidates(hostIn))
                    ?: throw IllegalStateException("No JioFiber router with a voice line found. Is the phone on its Wi-Fi?")
                val host = found.first
                AppLog.w("Router at $host, line ${found.second}")
                if (mode == Mode.TEMPORARY) {
                    apply(ctx, Provisioner.requestCredentials(host, name, mode), name)
                } else {
                    try { apply(ctx, Provisioner.requestCredentials(host, name, mode), name) }
                    catch (e: Refused) {
                        message = "Device not registered yet - asking the router to send an OTP…"
                        val s = Provisioner.registerDevice(host, name)
                        session = s; otpHost = host; otpPending = true
                        message = "OTP sent to ${s.sentTo ?: "your registered number"}. Enter it below."
                    }
                }
            } catch (e: Throwable) {
                message = e.message ?: "Router step failed"
                AppLog.w("Router step failed: ${e.message}")
            } finally { busy = false }
        }.start()
    }

    fun verifyOtp(ctx: Context, name: String, otp: String) {
        val s = session
        if (s == null) { message = "Connect to the router first"; return }
        if (busy) return
        busy = true
        Thread {
            try { apply(ctx, Provisioner.verifyOtp(otpHost, name, s, otp.trim()), name) }
            catch (e: Throwable) { message = e.message ?: "OTP step failed"; AppLog.w("OTP step failed: ${e.message}") }
            finally { busy = false }
        }.start()
    }

    /** Temporary credentials expire; if the router rejects them, ask again (at most every 5 minutes). */
    fun autoRefresh(ctx: Context) {
        if (ConfigStore.get(ctx, "mode", "temporary") != "temporary") return
        val now = System.currentTimeMillis()
        if (now - lastAuto < 300_000) return
        lastAuto = now
        AppLog.w("Credentials rejected - asking the router for new ones")
        connect(ctx, ConfigStore.get(ctx, "routerHost"), ConfigStore.get(ctx, "deviceName", "localhost"), Mode.TEMPORARY)
    }
}
