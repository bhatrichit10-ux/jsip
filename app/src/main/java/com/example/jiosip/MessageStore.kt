package com.example.jiosip

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject

data class Msg(val id: Long, val number: String, val outgoing: Boolean, val text: String, val time: Long, val status: String)

object MessageStore {
    val items = mutableStateListOf<Msg>()   // oldest first
    private var ctx: Context? = null
    private val main = Handler(Looper.getMainLooper())

    fun key(number: String): String = ContactsRepo.tail(number).ifEmpty { number }

    fun init(c: Context) {
        ctx = c.applicationContext
        val raw = c.getSharedPreferences("messages", Context.MODE_PRIVATE).getString("items", "[]") ?: "[]"
        val list = ArrayList<Msg>()
        try {
            val a = JSONArray(raw)
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                list.add(Msg(o.getLong("i"), o.getString("n"), o.getBoolean("o"), o.getString("x"), o.getLong("t"), o.getString("s")))
            }
        } catch (_: Throwable) {}
        items.clear(); items.addAll(list)
    }

    fun addOutgoing(number: String, text: String) {
        main.post {
            items.add(Msg(System.nanoTime(), number, true, text, System.currentTimeMillis(), "Sending…"))
            trim(); save()
        }
    }

    fun addIncoming(number: String, text: String) {
        main.post {
            items.add(Msg(System.nanoTime(), number, false, text, System.currentTimeMillis(), ""))
            trim(); save()
            CallUi.notice = "New message from " + (ContactsRepo.nameFor(number) ?: number)
        }
    }

    /** Updates the newest still-pending outgoing message to this number with this text. */
    fun setStatus(number: String, text: String, status: String) {
        main.post {
            val k = key(number)
            val i = items.indexOfLast { it.outgoing && it.status == "Sending…" && key(it.number) == k && it.text == text }
            if (i >= 0) { items[i] = items[i].copy(status = status); save() }
        }
    }

    private fun trim() { while (items.size > 1000) items.removeAt(0) }

    private fun save() {
        val c = ctx ?: return
        val a = JSONArray()
        items.forEach { a.put(JSONObject().put("i", it.id).put("n", it.number).put("o", it.outgoing).put("x", it.text).put("t", it.time).put("s", it.status)) }
        c.getSharedPreferences("messages", Context.MODE_PRIVATE).edit().putString("items", a.toString()).apply()
    }
}
