package com.example.jiosip

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class PhoneContact(val name: String, val numbers: List<String>)

object ContactsRepo {
    var contacts by mutableStateOf<List<PhoneContact>>(emptyList())
    var loading by mutableStateOf(false)
    @Volatile private var byTail: Map<String, String> = emptyMap()

    fun tail(n: String): String = n.filter { it.isDigit() }.takeLast(10)

    fun nameFor(number: String): String? {
        if (number.none { it.isDigit() }) return null
        return byTail[tail(number)]
    }

    fun load(ctx: Context) {
        val app = ctx.applicationContext
        loading = true
        Thread {
            try {
                val map = LinkedHashMap<String, MutableList<String>>()
                val c = app.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                    null, null, "display_name COLLATE NOCASE ASC"
                )
                c?.use {
                    while (it.moveToNext()) {
                        val name = it.getString(0) ?: continue
                        val num = it.getString(1) ?: continue
                        val l = map.getOrPut(name) { mutableListOf() }
                        if (!l.contains(num)) l.add(num)
                    }
                }
                val list = map.map { PhoneContact(it.key, it.value) }
                val idx = HashMap<String, String>()
                list.forEach { pc -> pc.numbers.forEach { idx[tail(it)] = pc.name } }
                byTail = idx
                Handler(Looper.getMainLooper()).post { contacts = list; loading = false }
            } catch (t: Throwable) { AppLog.w("Contacts load failed: ${t.message}"); loading = false }
        }.start()
    }
}
