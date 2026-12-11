package com.example.jiosip

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.init(filesDir)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            AppLog.w("FATAL on ${t.name}: " + Log.getStackTraceString(e)); prev?.uncaughtException(t, e)
        }
        SipManager.init(this)
        CallLogStore.init(this)
        MessageStore.init(this)
        AppLog.w("=== app started (v0.3) ===")
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) ContactsRepo.load(this)

        SipManager.regCb = { code -> if (code == 401 || code == 403) RouterSetup.autoRefresh(applicationContext) }
        if (ConfigStore.isConfigured(this)) SipManager.start(ConfigStore.load(this))

        if (ConfigStore.get(this, "apiEnabled", "0") == "1") {
            val tok = ConfigStore.get(this, "apiToken").ifEmpty { ApiServer.newToken().also { ConfigStore.put(this, "apiToken", it) } }
            ApiServer.start(ConfigStore.get(this, "apiPort", "8765").toIntOrNull() ?: 8765, tok)
        }

        setContent { AppTheme { AppRoot() } }
    }
}
