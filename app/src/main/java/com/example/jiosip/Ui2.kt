package com.example.jiosip

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- messages

@Composable
fun MessagesScreen(onOpen: (String) -> Unit) {
    val convs = MessageStore.items.groupBy { MessageStore.key(it.number) }.values.map { it.last() }.sortedByDescending { it.time }
    var newOpen by remember { mutableStateOf(false) }
    var newNumber by remember { mutableStateOf("") }
    val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    Box(Modifier.fillMaxSize()) {
        if (convs.isEmpty()) {
            Text("No messages yet", Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(convs) { m ->
                    val name = ContactsRepo.nameFor(m.number)
                    ListItem(
                        headlineContent = { Text(name ?: m.number) },
                        supportingContent = { Text(m.text, maxLines = 1) },
                        leadingContent = { Avatar(name ?: m.number) },
                        trailingContent = { Text(fmt.format(Date(m.time)), style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.clickable { onOpen(m.number) }
                    )
                }
            }
        }
        FloatingActionButton(onClick = { newOpen = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
            Icon(Icons.Filled.Add, "New message")
        }
    }
    if (newOpen) {
        AlertDialog(
            onDismissRequest = { newOpen = false },
            title = { Text("New message") },
            text = {
                OutlinedTextField(
                    value = newNumber, onValueChange = { newNumber = it }, label = { Text("Number") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val n = newNumber.trim(); newOpen = false; newNumber = ""
                    if (n.isNotEmpty()) onOpen(n)
                }) { Text("Start") }
            },
            dismissButton = { TextButton(onClick = { newOpen = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadScreen(number: String, onBack: () -> Unit) {
    val key = MessageStore.key(number)
    val msgs = MessageStore.items.filter { MessageStore.key(it.number) == key }
    val name = ContactsRepo.nameFor(number)
    var text by remember { mutableStateOf("") }
    val state = rememberLazyListState()
    val fmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    LaunchedEffect(msgs.size) { if (msgs.isNotEmpty()) state.animateScrollToItem(msgs.size - 1) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(name ?: number) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { IconButton(onClick = { SipManager.dial(number) }) { Icon(Icons.Filled.Call, "Call") } }
            )
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = text, onValueChange = { text = it }, placeholder = { Text("Message") }, modifier = Modifier.weight(1f), maxLines = 4)
                IconButton(onClick = { if (text.isNotBlank()) { SipManager.sendMessage(number, text.trim()); text = "" } }) {
                    Icon(Icons.AutoMirrored.Filled.Send, "Send")
                }
            }
        }
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize().padding(horizontal = 12.dp), state = state,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(msgs) { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.outgoing) Arrangement.End else Arrangement.Start) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (m.outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(m.text)
                            Text(
                                fmt.format(Date(m.time)) + if (m.outgoing) " · ${m.status}" else "",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- settings cards

@Composable
fun MessagesCard() {
    val ctx = LocalContext.current
    var ct by remember { mutableStateOf(ConfigStore.get(ctx, "msgContentType", "text/plain")) }
    var hdr by remember { mutableStateOf(ConfigStore.get(ctx, "msgHeaders")) }
    SectionCard("Messages") {
        Text("Messages go out as SIP MESSAGE requests through your line. If the network refuses one, the thread shows the reply code.", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = ct, onValueChange = { ct = it; ConfigStore.put(ctx, "msgContentType", it.trim()) },
            label = { Text("Content type") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = hdr, onValueChange = { hdr = it; ConfigStore.put(ctx, "msgHeaders", it) },
            label = { Text("Extra MESSAGE headers (Name: value per line)") }, minLines = 2, modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun ApiCard() {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var enabled by remember { mutableStateOf(ConfigStore.get(ctx, "apiEnabled", "0") == "1") }
    var port by remember { mutableStateOf(ConfigStore.get(ctx, "apiPort", "8765")) }
    var token by remember { mutableStateOf(ConfigStore.get(ctx, "apiToken")) }
    SectionCard("Local API") {
        Text("Lets apps on this phone (Termux, Tasker, your own apps) send messages and start calls. It is only reachable from this phone and needs the token.", style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (ApiServer.running) "Enabled and running" else "Enabled / disabled", Modifier.weight(1f))
            Switch(checked = enabled, onCheckedChange = { on ->
                enabled = on
                ConfigStore.put(ctx, "apiEnabled", if (on) "1" else "0")
                if (on) {
                    if (token.isEmpty()) { token = ApiServer.newToken(); ConfigStore.put(ctx, "apiToken", token) }
                    ApiServer.start(port.toIntOrNull() ?: 8765, token)
                } else ApiServer.stop()
            })
        }
        OutlinedTextField(
            value = port, onValueChange = { port = it; ConfigStore.put(ctx, "apiPort", it.trim()) },
            label = { Text("Port (applies when you switch it on)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
        )
        if (token.isNotEmpty()) {
            Text("http://127.0.0.1:$port", fontFamily = FontFamily.Monospace, fontSize = 12.sp)
            Text("Token: $token", fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { clip.setText(AnnotatedString(token)) }) { Text("Copy token") }
                OutlinedButton(onClick = {
                    token = ApiServer.newToken(); ConfigStore.put(ctx, "apiToken", token)
                    if (enabled) ApiServer.start(port.toIntOrNull() ?: 8765, token)
                }) { Text("New token") }
            }
            Text(
                "curl -H 'Authorization: Bearer <token>' -d '{\"to\":\"+91...\",\"text\":\"hi\"}' http://127.0.0.1:$port/sms\n" +
                    "Also: GET /status, GET /messages, POST /call {\"to\":...}, POST /hangup",
                fontFamily = FontFamily.Monospace, fontSize = 10.sp
            )
        }
    }
}
