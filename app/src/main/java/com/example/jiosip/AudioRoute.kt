package com.example.jiosip

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** kind: 0 = phone earpiece, 1 = speaker, 2 = bluetooth, 3 = wired headset */
class Route(val label: String, val kind: Int, val device: AudioDeviceInfo? = null)

object AudioRoute {
    var current by mutableStateOf("Phone")
    var currentKind by mutableStateOf(0)

    private fun am(ctx: Context) = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun available(ctx: Context): List<Route> {
        val out = ArrayList<Route>()
        if (Build.VERSION.SDK_INT >= 31) {
            for (d in am(ctx).availableCommunicationDevices) {
                when (d.type) {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> out.add(Route("Phone", 0, d))
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> out.add(Route("Speaker", 1, d))
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET ->
                        out.add(Route("Bluetooth " + (d.productName?.toString() ?: ""), 2, d))
                    AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET ->
                        out.add(Route("Headset", 3, d))
                }
            }
        } else {
            out.add(Route("Phone", 0))
            out.add(Route("Speaker", 1))
            if (am(ctx).isBluetoothScoAvailableOffCall) out.add(Route("Bluetooth", 2))
        }
        return out
    }

    @Suppress("DEPRECATION")
    fun set(ctx: Context, r: Route) {
        val a = am(ctx)
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                r.device?.let { a.setCommunicationDevice(it) }
            } else {
                when (r.kind) {
                    1 -> { a.stopBluetoothSco(); a.isBluetoothScoOn = false; a.isSpeakerphoneOn = true }
                    2 -> { a.isSpeakerphoneOn = false; a.startBluetoothSco(); a.isBluetoothScoOn = true }
                    else -> { a.stopBluetoothSco(); a.isBluetoothScoOn = false; a.isSpeakerphoneOn = false }
                }
            }
            current = r.label
            currentKind = r.kind
        } catch (t: Throwable) { AppLog.w("Audio route failed: ${t.message}") }
    }

    /** At the start of a call: use a Bluetooth or wired headset if one is connected, otherwise the phone earpiece. */
    fun autoSelect(ctx: Context) {
        try {
            val list = available(ctx)
            val pick = list.firstOrNull { it.kind == 2 } ?: list.firstOrNull { it.kind == 3 } ?: list.firstOrNull { it.kind == 0 }
            if (pick != null) set(ctx, pick) else { current = "Phone"; currentKind = 0 }
        } catch (t: Throwable) { AppLog.w("Audio auto-select failed: ${t.message}") }
    }

    @Suppress("DEPRECATION")
    fun reset(ctx: Context) {
        val a = am(ctx)
        try {
            if (Build.VERSION.SDK_INT >= 31) a.clearCommunicationDevice()
            else { a.stopBluetoothSco(); a.isBluetoothScoOn = false; a.isSpeakerphoneOn = false }
        } catch (_: Throwable) {}
        current = "Phone"
        currentKind = 0
    }
}
