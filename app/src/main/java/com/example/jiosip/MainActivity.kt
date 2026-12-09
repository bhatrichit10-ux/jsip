package com.example.jiosip

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.util.Log
import android.widget.*

class MainActivity : Activity() {
    private val keys = listOf(
        Triple("username", "Public identity (+91xxxxxxxxxx@domain)", ""),
        Triple("authId", "Auth ID (91xxxxxxxxxx@domain)", ""),
        Triple("domain", "Domain / realm", "jk.wln.ims.jio.com"),
        Triple("password", "Password", ""),
        Triple("proxy", "Outbound proxy host:port", "192.168.29.1:5068"),
        Triple("transport", "Transport (tls / tcp / udp)", "tls"),
        Triple("instanceId", "+sip.instance value, e.g. <00000000-0000-1000-8000-AABBCCDDEEFF>", ""),
        Triple("contactParams", "Extra Contact params", ""),
        Triple("headers", "Extra REGISTER headers, one per line (Name: value)", "")
    )
    private val contactDefault = ";reg-id=1;+g.3gpp.icsi-ref=\"urn%3Aurn-7%3A3gpp-service.ims.icsi.mmtel\";video;" +
        "+g.3gpp.iari-ref=\"urn%3Aurn-7%3A3gpp-application.ims.iari.rcs.jio.eucr\";+g.gsma.rcs.telephony=\"none\";q=0.5"
    private val fields = HashMap<String, EditText>()
    private lateinit var logView: TextView
    private lateinit var prefs: SharedPreferences

    private fun copy(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("log", text))
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
    }

    private fun f(k: String) = fields[k]!!.text.toString().trim()

    private fun buildCfg() = Cfg(f("username"), f("authId"), f("domain"), fields["password"]!!.text.toString(),
        f("proxy"), f("transport"), f("instanceId"), f("contactParams"), fields["headers"]!!.text.toString())

    private fun saveFields() {
        val ed = prefs.edit()
        fields.forEach { (k, v) -> ed.putString(k, v.text.toString()) }
        ed.apply()
    }

    private fun applyXml(host: String, xml: String) {
        val p = Provisioner.parse(xml, host)
        if (p == null) { AppLog.w("Could not read config from router response"); return }
        AppLog.w("Got config: user=${p.username} realm=${p.domain} proxy=${p.proxy} instance=${p.instanceId}")
        runOnUiThread {
            fields["username"]!!.setText(p.username)
            fields["authId"]!!.setText(p.authId)
            fields["domain"]!!.setText(p.domain)
            fields["password"]!!.setText(p.password)
            fields["proxy"]!!.setText(p.proxy)
            fields["transport"]!!.setText("tls")
            fields["instanceId"]!!.setText(p.instanceId)
            fields["contactParams"]!!.setText(contactDefault)
            fields["headers"]!!.setText(if (p.psoltid.isNotEmpty()) "P-Access-Network-Info: GPON;PSAPId=${p.psoltid}" else "")
            saveFields()
            SipManager.start(buildCfg())
        }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        AppLog.init(filesDir)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            AppLog.w("FATAL on ${t.name}: " + Log.getStackTraceString(e))
            prev?.uncaughtException(t, e)
        }
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        prefs = getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }

        // --- router setup (JioJoin-style) ---
        root.addView(TextView(this).apply { text = "Setup from JioFiber router (phone must be on its Wi-Fi)"; textSize = 15f })
        val routerHost = EditText(this).apply { hint = "Router host"; setText(prefs.getString("routerHost", "jiofiber.local.html")) }
        val macField = EditText(this).apply {
            hint = "Device MAC (aa:bb:cc:dd:ee:ff)"
            setText(prefs.getString("mac", null) ?: Provisioner.randomMac().also { prefs.edit().putString("mac", it).apply() })
        }
        val nwkSpinner = Spinner(this)
        val nwkOptions = arrayOf("wifi", "eth")
        nwkSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, nwkOptions)
        nwkSpinner.setSelection(nwkOptions.indexOf(prefs.getString("nwkIntf", "wifi")).coerceAtLeast(0))
        val btnFetch = Button(this).apply { text = "1. Connect to router" }
        val otp = EditText(this).apply { hint = "OTP from SMS"; inputType = InputType.TYPE_CLASS_NUMBER }
        val btnOtp = Button(this).apply { text = "2. Verify OTP" }
        listOf(routerHost, macField, nwkSpinner, btnFetch, otp, btnOtp).forEach { root.addView(it) }

        root.addView(TextView(this).apply { text = "\nSIP settings (filled automatically)"; textSize = 15f })
        for ((k, hint, def) in keys) {
            val e = EditText(this)
            e.hint = hint
            e.setText(prefs.getString(k, def))
            if (k == "headers") e.minLines = 2
            fields[k] = e
            root.addView(e)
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

        btnFetch.setOnClickListener {
            val host = routerHost.text.toString().trim()
            val nwk = nwkSpinner.selectedItem.toString()
            prefs.edit().putString("routerHost", host).putString("nwkIntf", nwk).apply()
            val mac = macField.text.toString().trim().lowercase()
            if (!Regex("([0-9a-f]{2}:){5}[0-9a-f]{2}").matches(mac)) { AppLog.w("Invalid MAC, use aa:bb:cc:dd:ee:ff"); return@setOnClickListener }
            prefs.edit().putString("mac", mac).apply()
            Thread {
                try {
                    AppLog.w("Connecting to router ...")
                    val s = Provisioner.start(listOf(host, "192.168.29.1").filter { it.isNotEmpty() }.distinct(), mac, nwk)
                    if (s.xml != null) { AppLog.w("Device already authorised"); applyXml(s.host, s.xml) }
                    else if (s.hasSession) AppLog.w("OTP sent to ${s.amn ?: "your JioFiber number"}. Enter it and tap Verify.")
                    else AppLog.w("Router answered but sent no OTP session and no config - see log above.")
                } catch (e: Throwable) { AppLog.w("Router step failed: " + Log.getStackTraceString(e)) }
            }.start()
        }
        btnOtp.setOnClickListener {
            val code = otp.text.toString().trim()
            Thread {
                try { val s = Provisioner.verify(code); applyXml(s.host, s.xml!!) }
                catch (e: Throwable) { AppLog.w("OTP step failed: " + Log.getStackTraceString(e)) }
            }.start()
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
