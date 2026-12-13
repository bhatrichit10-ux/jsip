package com.example.jiosip

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.init(filesDir)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            AppLog.w("FATAL on ${t.name}: " + Log.getStackTraceString(e)); prev?.uncaughtException(t, e)
        }
        SipManager.init(this)
        CallLogStore.init(this)
        MessageStore.init(this)
        Flags.load(this)
        Provisioner.init(this)
        Notifier.init(this)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) ContactsRepo.load(this)
        SipManager.regCb = { code -> if (code == 401 || code == 403) RouterSetup.autoRefresh(applicationContext) }
        if (ConfigStore.get(this, "apiEnabled", "0") == "1") {
            val tok = ConfigStore.get(this, "apiToken").ifEmpty { ApiServer.newToken().also { ConfigStore.put(this, "apiToken", it) } }
            ApiServer.start(ConfigStore.get(this, "apiPort", "8765").toIntOrNull() ?: 8765, tok)
        }
        AppLog.w("=== process started (v1.0.0-rc1) ===")
    }
}
