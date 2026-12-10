package com.example.jiosip

import android.content.Context

/** SIP username must be user@domain exactly once (the router's username already carries the domain). */
fun fixUsername(u: String, domain: String): String {
    val t = u.trim().removePrefix("sip:")
    val parts = t.split("@")
    return when {
        parts.size >= 2 -> parts[0] + "@" + parts[1]
        domain.isNotEmpty() -> "$t@$domain"
        else -> t
    }
}

/** A 10-digit number gets the country prefix (e.g. +91); anything else is only cleaned up. */
fun normalizeNumber(raw: String, prefix: String): String {
    val t = raw.trim().replace(Regex("[\\s\\-().]"), "")
    if (t.contains("@") || t.startsWith("+")) return t
    if (prefix.isNotEmpty() && t.length == 10 && t.all { it.isDigit() }) return prefix + t
    return t
}

object ConfigStore {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("cfg", Context.MODE_PRIVATE)
    fun get(ctx: Context, k: String, def: String = ""): String = prefs(ctx).getString(k, def) ?: def
    fun put(ctx: Context, k: String, v: String) { prefs(ctx).edit().putString(k, v).apply() }

    fun load(ctx: Context): Cfg {
        val domain = get(ctx, "domain")
        return Cfg(
            fixUsername(get(ctx, "username"), domain), get(ctx, "authId"), domain, get(ctx, "password"),
            get(ctx, "proxy"), get(ctx, "transport", "tls").ifEmpty { "tls" }, get(ctx, "instanceId"),
            get(ctx, "contactParams"), get(ctx, "headers")
        )
    }

    fun save(ctx: Context, c: Cfg) {
        prefs(ctx).edit()
            .putString("username", fixUsername(c.username, c.domain)).putString("authId", c.authId)
            .putString("domain", c.domain).putString("password", c.password).putString("proxy", c.proxy)
            .putString("transport", c.transport).putString("instanceId", c.instanceId)
            .putString("contactParams", c.contactParams).putString("headers", c.headers).apply()
    }

    fun isConfigured(ctx: Context): Boolean {
        val c = load(ctx)
        return c.username.isNotBlank() && c.password.isNotEmpty() && c.domain.isNotBlank()
    }
}
