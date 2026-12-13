package com.example.jiosip

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object Flags {
    var experimental by mutableStateOf(false)
    fun load(ctx: Context) { experimental = ConfigStore.get(ctx, "experimental", "0") == "1" }
    fun set(ctx: Context, on: Boolean) { experimental = on; ConfigStore.put(ctx, "experimental", if (on) "1" else "0") }
}

/** A number handed to the app from outside (a tel: link) that the keypad should show. */
object Pending {
    var number by mutableStateOf("")
}
