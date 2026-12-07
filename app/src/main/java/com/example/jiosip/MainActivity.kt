package com.example.jiosip

import android.Manifest
import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    private val keys = listOf(
        Triple("username", "Public identity (+91xxxxxxxxxx@jk.wln.ims.jio.com)", ""),
        Triple("authId", "Auth ID (91xxxxxxxxxx@jk.wln.ims.jio.com)", ""),
        Triple("domain", "Domain / registrar", "jk.wln.ims.jio.com"),
        Triple("password", "Password", ""),
        Triple("proxy", "Outbound proxy host:port", "192.168.29.1:5068"),
        Triple("transport", "Transport (tls / tcp / udp)", "tls"),
        Triple("instanceId", "+sip.instance value, e.g. <urn:gsma:imei:...>", ""),
        Triple("contactParams", "Extra Contact params, e.g. ;+g.3gpp.smsip", ""),
        Triple("headers", "Extra REGISTER headers, one per line (Name: value)", "")
    )
    private val fields = HashMap<String, EditText>()
    private lateinit var logView: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        val prefs = getSharedPreferences("cfg", Context.MODE_PRIVATE)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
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
        logView = TextView(this)
        root.addView(reg); root.addView(num); root.addView(dial); root.addView(ans); root.addView(hang); root.addView(logView)
        setContentView(ScrollView(this).apply { addView(root) })

        SipManager.logCb = { s -> runOnUiThread { logView.append(s + "\n") } }
        reg.setOnClickListener {
            val ed = prefs.edit()
            fields.forEach { (k, v) -> ed.putString(k, v.text.toString()) }
            ed.apply()
            fun f(k: String) = fields[k]!!.text.toString().trim()
            SipManager.start(Cfg(f("username"), f("authId"), f("domain"), fields["password"]!!.text.toString(),
                f("proxy"), f("transport"), f("instanceId"), f("contactParams"), fields["headers"]!!.text.toString()))
        }
        dial.setOnClickListener { SipManager.dial(num.text.toString().trim()) }
        ans.setOnClickListener { SipManager.answer() }
        hang.setOnClickListener { SipManager.hangup() }
    }
}
