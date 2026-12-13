package com.example.jiosip

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object Notifier {
    private const val CH_STATUS = "status"
    private const val CH_CALL = "calls"
    private const val CH_MISSED = "missed"
    const val ID_STATUS = 1
    private const val ID_INCOMING = 2

    fun init(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_STATUS, "Connection status", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Shows that the line is connected while the app runs in the background"
            setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_CALL, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_MISSED, "Missed calls", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun openApp(ctx: Context, code: Int, extras: Intent.() -> Unit = {}): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            extras()
        }
        return PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(ctx: Context, code: Int, act: String): PendingIntent =
        PendingIntent.getBroadcast(ctx, code, Intent(ctx, ActionReceiver::class.java).setAction(act),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun status(ctx: Context): Notification {
        val text = if (CallUi.phase != Phase.IDLE) "In a call: " + (ContactsRepo.nameFor(CallUi.number) ?: CallUi.number) else RegUi.text
        return NotificationCompat.Builder(ctx, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat_call).setContentTitle("JioSip").setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openApp(ctx, 1))
            .addAction(0, "Quit", action(ctx, 5, ActionReceiver.QUIT))
            .build()
    }

    fun refreshStatus(ctx: Context) {
        if (!SipService.running) return
        try { NotificationManagerCompat.from(ctx).notify(ID_STATUS, status(ctx)) } catch (_: Throwable) {}
    }

    fun showIncoming(ctx: Context, who: String) {
        val n = NotificationCompat.Builder(ctx, CH_CALL)
            .setSmallIcon(R.drawable.ic_stat_call).setContentTitle(who).setContentText("Incoming call")
            .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true).setOnlyAlertOnce(true)
            .setFullScreenIntent(openApp(ctx, 10), true).setContentIntent(openApp(ctx, 10))
            .addAction(0, "Decline", action(ctx, 12, ActionReceiver.DECLINE))
            .addAction(0, "Answer", openApp(ctx, 11) { putExtra("answer", true) })
            .build()
        try { NotificationManagerCompat.from(ctx).notify(ID_INCOMING, n) } catch (_: Throwable) {}
    }

    fun cancelIncoming(ctx: Context) {
        try { NotificationManagerCompat.from(ctx).cancel(ID_INCOMING) } catch (_: Throwable) {}
    }

    fun showMissed(ctx: Context, who: String) {
        val n = NotificationCompat.Builder(ctx, CH_MISSED)
            .setSmallIcon(R.drawable.ic_stat_call).setContentTitle("Missed call").setContentText(who)
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL).setAutoCancel(true)
            .setContentIntent(openApp(ctx, 20)).build()
        try { NotificationManagerCompat.from(ctx).notify(100 + (System.currentTimeMillis() % 10000).toInt(), n) } catch (_: Throwable) {}
    }
}
