package com.example.jiosip

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Bundle
import android.system.Os
import android.text.InputType
import android.util.Log
import android.widget.*

class MainActivity : Activity() {
    private val keys = listOf(
        Triple("username", "Public identity (+91xxxxxxxxxx@domain)", ""),
        Triple("authId", "Auth ID (91xxxxxxxxxx@domain)", ""),
        Triple("domain", "Domain (registrar)", ""),
        Triple("password", "Password", ""),
        Triple("proxy", "Outbound proxy host:port", ""),
        Triple("transport", "Transport (tls / tcp / udp)", "tls"),
        Triple("instanceId", "+sip.instance override (leave empty = automatic)", ""),
        Triple("contactParams", "Extra Contact params (advanced)", ""),
        Triple("headers", "Extra REGISTER headers, one per line (advanced)", "")
    )
    private val fields = HashMap<String, EditText>()
    private lateinit var logView: TextView
    private lateinit var prefs: SharedPreferences
    private var otpSession: OtpSession? = null
    private var otpHost = ""
    private var lastRefresh = 0L

    private fun copy(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("log", text))
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
    }

    private fun f(k: String) = fields[k]!!.text.toString().trim()
    private fun buildCfg() = Cfg(f("username"), f("authId"), f("domain"), fields["password"]!!.text.toString(),
        f("proxy"), f("transport"), f("instanceId"), f("contactParams"), fields["headers"]!!.text.toString())

    private fun saveFields() {
        val ed = prefs.edit(); fields.forEach { (k, v) -> ed.putString(k, v.text.toString()) }; ed.apply()
    }

    private fun apply(p: Provisioned) {
        AppLog.w("Got credentials: user=${p.username} domain=${p.domain} proxy=${p.proxy} validity=${p.validity}s")
        runOnUiThread {
            fields["username"]!!.setText("${p.username}@${p.domain}")
            fields["authId"]!!.setText("${p.authId}@${p.domain}".takeIf { !p.authId.contains("@") } ?: p.authId)
            fields["domain"]!!.setText(p.domain)
            fields["password"]!!.setText(p.password)
            fields["proxy"]!!.setText(p.proxy)
            fields["transport"]!!.setText("tls")
            fields["instanceId"]!!.setText("")
            fields["contactParams"]!!.setText("")
            fields["headers"]!!.setText("")
            saveFields()
            SipManager.start(buildCfg())
        }
    }

    /** Whole router flow. Temporary: credentials at once. Permanent: OTP if the device isn't registered. */
    private fun connect(hostIn: String, name: String, mode: Mode) {
        Thread {
            try {
                AppLog.w("Device name '$name' -> mac ${Provisioner.deviceMac(name)}, mode ${mode.name.lowercase()}")
                val found = Provisioner.discover(Provisioner.candidates(hostIn))
                    ?: throw IllegalStateException("No JioFiber router with a voice line found. Is the phone on its Wi-Fi?")
                val host = found.first
                AppLog.w("Router at $host, line ${found.second}")
                if (mode == Mode.TEMPORARY) { apply(Provisioner.requestCredentials(host, name, mode)); return@Thread }
                try { apply(Provisioner.requestCredentials(host, name, mode)) }
                catch (e: Refused) {
                    AppLog.w("Device not registered yet (HTTP ${e.status}); asking router to send an OTP")
                    val s = Provisioner.registerDevice(host, name)
                    otpSession = s; otpHost = host
                    AppLog.w("OTP sent to ${s.sentTo ?: "your registered number"}. Enter it and tap Verify.")
                }
            } catch (e: Throwable) { AppLog.w("Router step failed: " + (e.message ?: Log.getStackTraceString(e))) }
        }.start()
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        AppLog.init(filesDir)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            AppLog.w("FATAL on ${t.name}: " + Log.getStackTraceString(e)); prev?.uncaughtException(t, e)
        }
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        prefs = getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }

        root.addView(TextView(this).apply { text = "Setup from JioFiber router (phone on its Wi-Fi)"; textSize = 15f })
        val routerHost = EditText(this).apply { hint = "Router address (optional)"; setText(prefs.getString("routerHost", "")) }
        val defaultName = try { Os.uname().nodename } catch (_: Throwable) { "localhost" }
        val deviceName = EditText(this).apply { hint = "Device name"; setText(prefs.getString("deviceName", defaultName)) }
        val modeOptions = arrayOf("temporary (no OTP)", "permanent (OTP)")
        val modeSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, modeOptions)
            setSelection(if (prefs.getString("mode", "temporary") == "permanent") 1 else 0)
        }
        val btnConnect = Button(this).apply { text = "1. Connect to router" }
        val otp = EditText(this).apply { hint = "OTP from SMS (permanent mode)"; inputType = InputType.TYPE_CLASS_NUMBER }
        val btnOtp = Button(this).apply { text = "2. Verify OTP" }
        listOf(routerHost, deviceName, modeSpinner, btnConnect, otp, btnOtp).forEach { root.addView(it) }

        root.addView(TextView(this).apply { text = "\nSIP settings (filled automatically)"; textSize = 15f })
        for ((k, hint, def) in keys) {
            val e = EditText(this); e.hint = hint; e.setText(prefs.getString(k, def))
            if (k == "headers") e.minLines = 2
            fields[k] = e; root.addView(e)
        }
        val reg = Button(this).apply { text = "Save & Register" }
        val num = EditText(this).apply { hint = "Number to call" }
        val dial = Button(this).apply { text = "Call" }
        val ans = Button(this).apply { text = "Answer" }
        val hang = Button(this).apply { text = "Hang up" }
        val copyLog = Button(this).apply { text = "Copy log file" }
        val logcat = Button(this).apply { text = "Show + copy logcat" }
        val clear = Button(this).apply { text = "Clear log" }
        logView = TextView(this).apply { setTextIsSelectable(true); textSize = 11f; typeface = Typeface.MONOSPACE }
        listOf(reg, num, dial, ans, hang, copyLog, logcat, clear, logView).forEach { root.addView(it) }
        setContentView(ScrollView(this).apply { addView(root) })

        val old = AppLog.read()
        if (old.isNotEmpty()) logView.append("--- log from previous run (tail) ---\n" + old.takeLast(6000) + "--- end ---\n")
        AppLog.ui = { s -> runOnUiThread { logView.append(s + "\n") } }
        AppLog.w("=== app started ===")

        fun modeNow() = if (modeSpinner.selectedItemPosition == 1) Mode.PERMANENT else Mode.TEMPORARY
        btnConnect.setOnClickListener {
            val name = deviceName.text.toString().trim().ifEmpty { defaultName }
            prefs.edit().putString("routerHost", routerHost.text.toString().trim()).putString("deviceName", name)
                .putString("mode", modeNow().name.lowercase()).apply()
            connect(routerHost.text.toString().trim(), name, modeNow())
        }
        btnOtp.setOnClickListener {
            val s = otpSession
            if (s == null) { AppLog.w("Tap 'Connect to router' first (permanent mode)"); return@setOnClickListener }
            val name = prefs.getString("deviceName", defaultName) ?: defaultName
            val code = otp.text.toString().trim()
            Thread {
                try { apply(Provisioner.verifyOtp(otpHost, name, s, code)) }
                catch (e: Throwable) { AppLog.w("OTP step failed: " + (e.message ?: Log.getStackTraceString(e))) }
            }.start()
        }
        // Temporary credentials expire: if the router rejects them, ask again (at most every 5 minutes).
        SipManager.regCb = { code ->
            val m = prefs.getString("mode", "temporary")
            if ((code == 401 || code == 403) && m == "temporary" && System.currentTimeMillis() - lastRefresh > 300_000) {
                lastRefresh = System.currentTimeMillis()
                AppLog.w("Credentials rejected ($code) - asking the router for new ones")
                connect(prefs.getString("routerHost", "") ?: "", prefs.getString("deviceName", defaultName) ?: defaultName, Mode.TEMPORARY)
            }
        }
        reg.setOnClickListener {
            try { AppLog.w("Save & Register tapped"); saveFields(); SipManager.start(buildCfg()) }
            catch (e: Throwable) { AppLog.w("ERROR on click: " + Log.getStackTraceString(e)) }
        }
        dial.setOnClickListener { SipManager.dial(num.text.toString().trim()) }
        ans.setOnClickListener { SipManager.answer() }
        hang.setOnClickListener { SipManager.hangup() }
        copyLog.setOnClickListener { copy(AppLog.read()) }
        logcat.setOnClickListener { val t = AppLog.logcat(); logView.append("--- logcat ---\n$t\n"); copy(t) }
        clear.setOnClickListener { AppLog.clear(); logView.text = "" }
    }
}
