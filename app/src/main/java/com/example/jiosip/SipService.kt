package com.example.jiosip

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** Keeps the process alive so the line stays registered and incoming calls can ring. */
class SipService : Service() {
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        running = true
        Notifier.init(this)
        goForeground()
        try {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
            wifiLock = wm.createWifiLock(mode, "jiosip").apply { setReferenceCounted(false); acquire() }
        } catch (_: Throwable) {}
    }

    /** Re-posts the notification; while a call is active the service also claims the microphone type (Android 14+). */
    fun goForeground() {
        val n = Notifier.status(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                if (CallUi.phase == Phase.ACTIVE) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                try { ServiceCompat.startForeground(this, Notifier.ID_STATUS, n, type) }
                catch (_: Throwable) { ServiceCompat.startForeground(this, Notifier.ID_STATUS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) }
            } else {
                startForeground(Notifier.ID_STATUS, n)
            }
        } catch (t: Throwable) { AppLog.w("startForeground failed: ${t.message}") }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        SipManager.init(this)
        SipManager.ensureStarted(this)
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        instance = null
        try { wifiLock?.release() } catch (_: Throwable) {}
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false
        @Volatile var instance: SipService? = null

        fun start(ctx: Context) {
            try { ContextCompat.startForegroundService(ctx, Intent(ctx, SipService::class.java)) }
            catch (t: Throwable) { AppLog.w("Could not start the background service: ${t.message}") }
        }

        fun stop(ctx: Context) { try { ctx.stopService(Intent(ctx, SipService::class.java)) } catch (_: Throwable) {} }
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            DECLINE -> SipManager.hangup()
            QUIT -> { SipService.stop(c); android.os.Process.killProcess(android.os.Process.myPid()) }
        }
    }

    companion object {
        const val DECLINE = "com.example.jiosip.DECLINE"
        const val QUIT = "com.example.jiosip.QUIT"
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED &&
            ConfigStore.get(c, "bg", "1") == "1" && ConfigStore.get(c, "boot", "1") == "1" && ConfigStore.isConfigured(c)) {
            SipService.start(c)
        }
    }
}
