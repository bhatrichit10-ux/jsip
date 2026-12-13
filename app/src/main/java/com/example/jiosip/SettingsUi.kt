package com.example.jiosip

import android.os.Build
import android.system.Os
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                scrollBehavior = scroll
            )
        }
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StatusCard()
            RouterCard()
            BackgroundCard()
            DialingCard()
            BlocklistCard()
            ExperimentalCard()
            if (Flags.experimental) MessagesCard()
            ApiCard()
            AdvancedCard()
            LogCard()
            AboutCard()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth().animateContentSize(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun StatusCard() {
    val ctx = LocalContext.current
    val connecting = RegUi.text.startsWith("Registering")
    SectionCard("Connection") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill()
            Text(RegUi.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
        AnimatedVisibility(visible = connecting) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        FilledTonalButton(enabled = !connecting, onClick = { SipManager.start(ConfigStore.load(ctx)) }) { Text("Register again") }
    }
}

@Composable
private fun RouterCard() {
    val ctx = LocalContext.current
    val defaultName = remember { try { Os.uname().nodename } catch (_: Throwable) { "localhost" } }
    var host by remember { mutableStateOf(ConfigStore.get(ctx, "routerHost")) }
    var name by remember { mutableStateOf(ConfigStore.get(ctx, "deviceName", defaultName)) }
    var temporary by remember { mutableStateOf(ConfigStore.get(ctx, "mode", "temporary") == "temporary") }
    var otp by remember { mutableStateOf("") }
    SectionCard("JioFiber router") {
        Hint("Connect the phone to the router's Wi-Fi, then fetch your line's credentials automatically.")
        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Router address (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Device name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = temporary, onClick = { temporary = true }, label = { Text("Temporary (no OTP)") })
            FilterChip(selected = !temporary, onClick = { temporary = false }, label = { Text("Permanent (experimental)") })
        }
        AnimatedVisibility(visible = !temporary) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.large) {
                Text(
                    "Permanent (OTP) mode is experimental and does not work on every router. Routers that trust devices on your network automatically, " +
                        "like many JioFiber ones, refuse the OTP request, so no OTP is sent. Use Temporary mode unless you know your router supports this.",
                    Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
        Button(
            enabled = !RouterSetup.busy,
            onClick = {
                val n = name.trim().ifEmpty { defaultName }
                ConfigStore.put(ctx, "routerHost", host.trim()); ConfigStore.put(ctx, "deviceName", n)
                ConfigStore.put(ctx, "mode", if (temporary) "temporary" else "permanent")
                RouterSetup.connect(ctx, host.trim(), n, if (temporary) Mode.TEMPORARY else Mode.PERMANENT)
            }
        ) {
            if (RouterSetup.busy) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary); Spacer(Modifier.width(8.dp)) }
            Text(if (RouterSetup.busy) "Working…" else "Connect to router")
        }
        AnimatedVisibility(visible = RouterSetup.busy) { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        AnimatedVisibility(visible = RouterSetup.otpPending) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = otp, onValueChange = { otp = it }, label = { Text("OTP from SMS") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                )
                FilledTonalButton(enabled = !RouterSetup.busy, onClick = { RouterSetup.verifyOtp(ctx, name.trim().ifEmpty { defaultName }, otp) }) { Text("Verify OTP") }
            }
        }
        if (RouterSetup.message.isNotEmpty()) Text(RouterSetup.message, style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { Provisioner.forgetPins(ctx); RouterSetup.message = "Router certificate forgotten. It will be remembered again on the next connection." }) {
            Text("Forget router certificate")
        }
    }
}

@Composable
private fun DialingCard() {
    val ctx = LocalContext.current
    var prefix by remember { mutableStateOf(ConfigStore.get(ctx, "dialPrefix", "+91")) }
    var viaProxy by remember { mutableStateOf(ConfigStore.get(ctx, "destViaProxy", "1") == "1") }
    SectionCard("Dialing") {
        OutlinedTextField(
            value = prefix, onValueChange = { prefix = it; ConfigStore.put(ctx, "dialPrefix", it.trim()) },
            label = { Text("Country code added to 10-digit numbers") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Send calls to the router address", Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = viaProxy, onCheckedChange = { viaProxy = it; ConfigStore.put(ctx, "destViaProxy", if (it) "1" else "0") })
        }
    }
}

@Composable
private fun AdvancedCard() {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val labels = listOf(
        "username" to "Public identity (user@domain)", "authId" to "Auth ID", "domain" to "Domain (registrar)",
        "password" to "Password", "proxy" to "Outbound proxy host:port", "transport" to "Transport (tls / tcp / udp)",
        "instanceId" to "+sip.instance override (empty = automatic)", "contactParams" to "Extra Contact params",
        "headers" to "Extra REGISTER headers (Name: value per line)"
    )
    val values = remember { labels.associate { it.first to mutableStateOf("") } }
    SectionCard("Advanced SIP account") {
        TextButton(onClick = {
            open = !open
            if (open) labels.forEach { values[it.first]!!.value = ConfigStore.get(ctx, it.first, if (it.first == "transport") "tls" else "") }
        }) { Text(if (open) "Hide" else "Show manual SIP settings") }
        AnimatedVisibility(visible = open) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                labels.forEach { (k, label) ->
                    OutlinedTextField(
                        value = values[k]!!.value, onValueChange = { values[k]!!.value = it }, label = { Text(label) },
                        singleLine = k != "headers", modifier = Modifier.fillMaxWidth(),
                        visualTransformation = if (k == "password") PasswordVisualTransformation() else VisualTransformation.None
                    )
                }
                Button(onClick = {
                    val v = { k: String -> values[k]!!.value }
                    ConfigStore.save(ctx, Cfg(v("username").trim(), v("authId").trim(), v("domain").trim(), v("password"), v("proxy").trim(),
                        v("transport").trim().ifEmpty { "tls" }, v("instanceId").trim(), v("contactParams").trim(), v("headers")))
                    SipManager.start(ConfigStore.load(ctx))
                }) { Text("Save & register") }
            }
        }
    }
}

@Composable
private fun LogCard() {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var shown by remember { mutableStateOf("") }
    var trace by remember { mutableStateOf(ConfigStore.get(ctx, "sipTrace", "0") == "1") }
    SectionCard("Diagnostics") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Capture SIP traffic (restart the app)", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Switch(checked = trace, onCheckedChange = { trace = it; ConfigStore.put(ctx, "sipTrace", if (it) "1" else "0") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { shown = AppLog.read().takeLast(4000) }) { Text("Show log") }
            OutlinedButton(onClick = { clip.setText(AnnotatedString(AppLog.read())) }) { Text("Copy log") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { val t = AppLog.logcat(); shown = t.takeLast(4000); clip.setText(AnnotatedString(t)) }) { Text("Copy logcat") }
            OutlinedButton(onClick = { AppLog.clear(); shown = "" }) { Text("Clear") }
        }
        AnimatedVisibility(visible = shown.isNotEmpty()) { Text(shown, fontFamily = FontFamily.Monospace, fontSize = 10.sp) }
    }
}
