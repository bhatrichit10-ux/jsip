package com.example.jiosip

import android.Manifest
import android.content.pm.PackageManager
import android.system.Os
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Green = Color(0xFF2E7D32)
val Red = Color(0xFFC62828)

// ---------------------------------------------------------------- root

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    var showSettings by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var number by remember { mutableStateOf("") }
    var thread by remember { mutableStateOf<String?>(null) }
    val notice = CallUi.notice
    LaunchedEffect(notice) {
        if (notice.isNotEmpty()) { Toast.makeText(ctx, notice, Toast.LENGTH_LONG).show(); CallUi.notice = "" }
    }
    BackHandler(enabled = showSettings && CallUi.phase == Phase.IDLE) { showSettings = false }
    BackHandler(enabled = thread != null && !showSettings && CallUi.phase == Phase.IDLE) { thread = null }
    Box(Modifier.fillMaxSize()) {
        val t = thread
        if (showSettings) SettingsScreen(onBack = { showSettings = false })
        else if (t != null) ThreadScreen(t) { thread = null }
        else MainScaffold(tab, { tab = it }, number, { number = it }, { showSettings = true }, { thread = it })
        if (CallUi.phase != Phase.IDLE) InCallScreen()
    }
}

private class NavItem(val label: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffold(tab: Int, onTab: (Int) -> Unit, number: String, onNumber: (String) -> Unit, onSettings: () -> Unit, onMessage: (String) -> Unit) {
    val items = listOf(NavItem("Keypad", Icons.Filled.Dialpad), NavItem("Recents", Icons.Filled.History), NavItem("Messages", Icons.Filled.Sms), NavItem("Contacts", Icons.Filled.Contacts))
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(items[tab].label) },
                actions = {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(if (RegUi.ok) Green else Red))
                    Text(if (RegUi.ok) "  Online  " else "  Offline  ", style = MaterialTheme.typography.labelMedium)
                    IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Settings") }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                items.forEachIndexed { i, it ->
                    NavigationBarItem(selected = tab == i, onClick = { onTab(i) }, icon = { Icon(it.icon, null) }, label = { Text(it.label) })
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> DialerScreen(number, onNumber)
                1 -> RecentsScreen { SipManager.dial(it) }
                2 -> MessagesScreen(onMessage)
                else -> ContactsScreen({ SipManager.dial(it) }, onMessage)
            }
        }
    }
}

// ---------------------------------------------------------------- dialer

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeyButton(main: String, sub: String, onClick: () -> Unit, onLong: (() -> Unit)? = null) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.size(76.dp).clip(CircleShape).combinedClickable(onClick = onClick, onLongClick = onLong)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(main, style = MaterialTheme.typography.headlineSmall)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerScreen(number: String, onNumber: (String) -> Unit) {
    val rows = listOf(
        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
        listOf("*" to "", "0" to "+", "#" to "")
    )
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(48.dp))
            Text(number, style = MaterialTheme.typography.displaySmall, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(48.dp).clip(CircleShape).combinedClickable(
                    enabled = number.isNotEmpty(), onClick = { onNumber(number.dropLast(1)) }, onLongClick = { onNumber("") }),
                contentAlignment = Alignment.Center
            ) { if (number.isNotEmpty()) Icon(Icons.Filled.Backspace, "Delete") }
        }
        Text(ContactsRepo.nameFor(number) ?: " ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                row.forEach { (m, s) ->
                    KeyButton(m, s, { onNumber(number + m) }, if (m == "0") ({ onNumber(number + "+") }) else null)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(8.dp))
        FloatingActionButton(
            onClick = { if (number.isNotBlank()) { SipManager.dial(number) } },
            containerColor = Green, contentColor = Color.White, shape = CircleShape, modifier = Modifier.size(72.dp)
        ) { Icon(Icons.Filled.Call, "Call") }
        Spacer(Modifier.weight(0.4f))
    }
}

// ---------------------------------------------------------------- recents

@Composable
fun Avatar(name: String, size: Int = 40) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
        Text(name.trim().take(1).uppercase(), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = (size * 0.45f).sp)
    }
}

@Composable
fun RecentsScreen(onCall: (String) -> Unit) {
    val list = CallLogStore.entries
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No recent calls", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { CallLogStore.clear() }) { Text("Clear history") }
            }
        }
        items(list) { e ->
            val name = ContactsRepo.nameFor(e.number)
            val icon = if (e.missed) Icons.Filled.CallMissed else if (e.outgoing) Icons.Filled.CallMade else Icons.Filled.CallReceived
            val tint = if (e.missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            val dur = if (e.durationSec > 0) " · ${e.durationSec / 60}:%02d".format(e.durationSec % 60) else ""
            ListItem(
                headlineContent = { Text(name ?: e.number, color = if (e.missed) MaterialTheme.colorScheme.error else Color.Unspecified) },
                supportingContent = { Text(fmt.format(Date(e.time)) + dur) },
                leadingContent = { Icon(icon, null, tint = tint) },
                trailingContent = { IconButton(onClick = { onCall(e.number) }) { Icon(Icons.Filled.Call, "Call back") } },
                modifier = Modifier.clickable { onCall(e.number) }
            )
        }
    }
}

// ---------------------------------------------------------------- contacts

@Composable
fun ContactsScreen(onCall: (String) -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) ContactsRepo.load(ctx)
    }
    LaunchedEffect(granted) { if (granted && ContactsRepo.contacts.isEmpty()) ContactsRepo.load(ctx) }
    if (!granted) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("Allow access to your contacts to call them from here.", textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { launcher.launch(Manifest.permission.READ_CONTACTS) }) { Text("Allow contacts") }
        }
        return
    }
    var q by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf<PhoneContact?>(null) }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = q, onValueChange = { q = it }, singleLine = true, label = { Text("Search contacts") },
            leadingIcon = { Icon(Icons.Filled.Search, null) }, modifier = Modifier.fillMaxWidth().padding(12.dp)
        )
        val list = ContactsRepo.contacts.filter { c -> c.name.contains(q, true) || c.numbers.any { it.contains(q) } }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list) { c ->
                ListItem(
                    headlineContent = { Text(c.name) },
                    supportingContent = { Text(c.numbers.first() + if (c.numbers.size > 1) "  +${c.numbers.size - 1} more" else "") },
                    leadingContent = { Avatar(c.name) },
                    trailingContent = { IconButton(onClick = { onMessage(c.numbers[0]) }) { Icon(Icons.Filled.Sms, "Message") } },
                    modifier = Modifier.clickable { if (c.numbers.size == 1) onCall(c.numbers[0]) else pick = c }
                )
            }
        }
    }
    pick?.let { c ->
        AlertDialog(
            onDismissRequest = { pick = null },
            title = { Text(c.name) },
            text = { Column { c.numbers.forEach { n -> TextButton(onClick = { pick = null; onCall(n) }) { Text(n) } } } },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pick = null }) { Text("Cancel") } }
        )
    }
}

// ---------------------------------------------------------------- in-call

@Composable
fun InCallScreen() {
    val phase = CallUi.phase
    val name = ContactsRepo.nameFor(CallUi.number)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showPad by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    LaunchedEffect(phase) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val status = if (phase == Phase.ACTIVE) {
        val s = ((now - CallUi.startMs) / 1000).coerceAtLeast(0)
        "%d:%02d".format(s / 60, s % 60)
    } else CallUi.status
    val rows = listOf(
        listOf("1" to "", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
        listOf("*" to "", "0" to "+", "#" to "")
    )
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            if (showPad && phase == Phase.ACTIVE) {
                Text(name ?: CallUi.number, style = MaterialTheme.typography.titleMedium)
                Text(status, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Text(typed.takeLast(18), style = MaterialTheme.typography.headlineMedium, maxLines = 1, modifier = Modifier.height(44.dp))
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        row.forEach { (m, s) -> KeyButton(m, s, { typed += m; SipManager.sendDtmf(m) }) }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            } else {
                Avatar(name ?: CallUi.number.ifEmpty { "?" }, 120)
                Spacer(Modifier.height(24.dp))
                Text(name ?: CallUi.number, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                if (name != null) Text(CallUi.number, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(status, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.weight(1f))
            if (phase != Phase.INCOMING) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconToggleButton(checked = CallUi.muted, onCheckedChange = { SipManager.toggleMute() }, modifier = Modifier.size(60.dp)) {
                            Icon(if (CallUi.muted) Icons.Filled.MicOff else Icons.Filled.Mic, "Mute")
                        }
                        Text("Mute", style = MaterialTheme.typography.labelMedium)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconToggleButton(checked = showPad, onCheckedChange = { showPad = it }, enabled = phase == Phase.ACTIVE, modifier = Modifier.size(60.dp)) {
                            Icon(Icons.Filled.Dialpad, "Keypad")
                        }
                        Text("Keypad", style = MaterialTheme.typography.labelMedium)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        FilledIconToggleButton(checked = CallUi.speaker, onCheckedChange = { SipManager.toggleSpeaker() }, modifier = Modifier.size(60.dp)) {
                            Icon(Icons.Filled.VolumeUp, "Speaker")
                        }
                        Text("Speaker", style = MaterialTheme.typography.labelMedium)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
            if (phase == Phase.INCOMING) {
                Row(horizontalArrangement = Arrangement.spacedBy(72.dp)) {
                    FloatingActionButton(onClick = { SipManager.hangup() }, containerColor = Red, contentColor = Color.White, shape = CircleShape, modifier = Modifier.size(72.dp)) {
                        Icon(Icons.Filled.CallEnd, "Decline")
                    }
                    FloatingActionButton(onClick = { SipManager.answer() }, containerColor = Green, contentColor = Color.White, shape = CircleShape, modifier = Modifier.size(72.dp)) {
                        Icon(Icons.Filled.Call, "Answer")
                    }
                }
            } else {
                FloatingActionButton(onClick = { SipManager.hangup() }, containerColor = Red, contentColor = Color.White, shape = CircleShape, modifier = Modifier.size(72.dp)) {
                    Icon(Icons.Filled.CallEnd, "Hang up")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ---------------------------------------------------------------- settings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            StatusCard()
            RouterCard()
            DialingCard()
            MessagesCard()
            ApiCard()
            AdvancedCard()
            LogCard()
            Text("JioSip v0.3.2", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun StatusCard() {
    val ctx = LocalContext.current
    SectionCard("Connection") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(if (RegUi.ok) Green else Red))
            Text("  " + RegUi.text)
        }
        OutlinedButton(onClick = { SipManager.start(ConfigStore.load(ctx)) }) { Text("Register again") }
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
        Text("Connect the phone to the router's Wi-Fi, then fetch your line's credentials automatically.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Router address (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Device name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = temporary, onClick = { temporary = true }, label = { Text("Temporary (no OTP)") })
            FilterChip(selected = !temporary, onClick = { temporary = false }, label = { Text("Permanent (OTP)") })
        }
        Button(
            enabled = !RouterSetup.busy,
            onClick = {
                val n = name.trim().ifEmpty { defaultName }
                ConfigStore.put(ctx, "routerHost", host.trim()); ConfigStore.put(ctx, "deviceName", n)
                ConfigStore.put(ctx, "mode", if (temporary) "temporary" else "permanent")
                RouterSetup.connect(ctx, host.trim(), n, if (temporary) Mode.TEMPORARY else Mode.PERMANENT)
            }
        ) { Text(if (RouterSetup.busy) "Working…" else "Connect to router") }
        if (RouterSetup.otpPending) {
            OutlinedTextField(
                value = otp, onValueChange = { otp = it }, label = { Text("OTP from SMS") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
            )
            Button(enabled = !RouterSetup.busy, onClick = { RouterSetup.verifyOtp(ctx, name.trim().ifEmpty { defaultName }, otp) }) { Text("Verify OTP") }
        }
        if (RouterSetup.message.isNotEmpty()) Text(RouterSetup.message, style = MaterialTheme.typography.bodySmall)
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
            Switch(checked = viaProxy, onCheckedChange = { viaProxy = it; ConfigStore.put(ctx, "destViaProxy", if (it) "1" else "0") })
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
    val values = remember { labels.associate { it.first to mutableStateOf(ConfigStore.get(ctx, it.first, if (it.first == "transport") "tls" else "")) } }
    SectionCard("Advanced SIP account") {
        TextButton(onClick = {
            open = !open
            if (open) labels.forEach { values[it.first]!!.value = ConfigStore.get(ctx, it.first, if (it.first == "transport") "tls" else "") }
        }) { Text(if (open) "Hide" else "Show manual SIP settings") }
        if (open) {
            labels.forEach { (k, label) ->
                OutlinedTextField(
                    value = values[k]!!.value, onValueChange = { values[k]!!.value = it }, label = { Text(label) },
                    singleLine = k != "headers", modifier = Modifier.fillMaxWidth(),
                    visualTransformation = if (k == "password") PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None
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

@Composable
private fun LogCard() {
    val clip = LocalClipboardManager.current
    val ctx = LocalContext.current
    var shown by remember { mutableStateOf("") }
    var trace by remember { mutableStateOf(ConfigStore.get(ctx, "sipTrace", "0") == "1") }
    SectionCard("Diagnostics") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Capture SIP traffic in the log (restart the app)", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            Switch(checked = trace, onCheckedChange = { trace = it; ConfigStore.put(ctx, "sipTrace", if (it) "1" else "0") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { shown = AppLog.read().takeLast(4000) }) { Text("Show log") }
            OutlinedButton(onClick = { clip.setText(AnnotatedString(AppLog.read())) }) { Text("Copy log") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { val t = AppLog.logcat(); shown = t.takeLast(4000); clip.setText(AnnotatedString(t)) }) { Text("Copy logcat") }
            OutlinedButton(onClick = { AppLog.clear(); shown = "" }) { Text("Clear") }
        }
        if (shown.isNotEmpty()) Text(shown, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
    }
}
