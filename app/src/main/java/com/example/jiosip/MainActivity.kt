package com.example.jiosip

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ConfigStore.get(this, "bg", "1") == "1") SipService.start(this) else SipManager.ensureStarted(this)
        handleIntent(intent)
        setContent { AppTheme { AppRoot() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        val d = i.data
        if (d != null && d.scheme == "tel") Pending.number = Uri.decode(d.schemeSpecificPart ?: "")
        if (i.getBooleanExtra("answer", false)) {
            i.removeExtra("answer")
            SipManager.answer()
        }
    }
}
