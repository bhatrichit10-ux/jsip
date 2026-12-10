package com.example.jiosip

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

data class CallEntry(val number: String, val outgoing: Boolean, val missed: Boolean, val time: Long, val durationSec: Int)

object CallLogStore {
    val entries = mutableStateListOf<CallEntry>()
    private var ctx: Context? = null
    private val main = Handler(Looper.getMainLooper())

    fun init(c: Context) {
        ctx = c.applicationContext
        val raw = c.getSharedPreferences("calllog", Context.MODE_PRIVATE).getString("items", "[]") ?: "[]"
        val list = ArrayList<CallEntry>()
        try {
            val a = JSONArray(raw)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                list.add(CallEntry(o.getString("n"), o.getBoolean("o"), o.getBoolean("m"), o.getLong("t"), o.getInt("d")))
            }
        } catch (_: Throwable) {}
        entries.clear(); entries.addAll(list)
    }

    fun add(e: CallEntry) {
        main.post {
            entries.add(0, e)
            while (entries.size > 300) entries.removeAt(entries.size - 1)
            save()
        }
    }

    fun clear() { main.post { entries.clear(); save() } }

    private fun save() {
        val c = ctx ?: return
        val a = JSONArray()
        entries.forEach { a.put(JSONObject().put("n", it.number).put("o", it.outgoing).put("m", it.missed).put("t", it.time).put("d", it.durationSec)) }
        c.getSharedPreferences("calllog", Context.MODE_PRIVATE).edit().putString("items", a.toString()).apply()
    }
}
