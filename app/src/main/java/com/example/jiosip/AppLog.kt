package com.example.jiosip

import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLog {
    private var file: File? = null
    @Volatile var ui: ((String) -> Unit)? = null

    fun init(dir: File) {
        file = File(dir, "sip.log")
        try { if ((file?.length() ?: 0) > 300_000) file?.writeText("") } catch (_: Throwable) {}
    }

    @Synchronized
    fun w(s: String) {
        val t = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        val line = "$t $s"
        Log.i("JioSip", line)
        try { file?.appendText(line + "\n") } catch (_: Throwable) {}
        ui?.invoke(line)
    }

    fun read(): String = try { file?.readText() ?: "" } catch (_: Throwable) { "" }
    fun clear() { try { file?.writeText("") } catch (_: Throwable) {} }

    fun logcat(): String = try {
        val p = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "400"))
        p.inputStream.bufferedReader().readText()
    } catch (e: Throwable) { "logcat failed: $e" }
}
