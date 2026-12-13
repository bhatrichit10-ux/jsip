package com.example.jiosip

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.animation.core.LinearEasing
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts as ContactsOutlined
import androidx.compose.material.icons.outlined.Dialpad as DialpadOutlined
import androidx.compose.material.icons.outlined.History as HistoryOutlined
import androidx.compose.material.icons.outlined.Sms as SmsOutlined
import androidx.compose.material.icons.rounded.Backspace
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CallMade
import androidx.compose.material.icons.rounded.CallMissed
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Headset
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFloatingActionButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Screen { Main, Thread, Settings }
private data class Dest(val screen: Screen, val arg: String = "")

// ---------------------------------------------------------------- root

@Composable
fun AppRoot() {
    val ctx = LocalContext.current
    var dest by remember { mutableStateOf(Dest(Screen.Main)) }
    var tab by remember { mutableIntStateOf(0) }
    var number by remember { mutableStateOf("") }
    var setupDone by remember { mutableStateOf(ConfigStore.get(ctx, "setup_v1", "0") == "1") }
    val phase = CallUi.phase
    val notice = CallUi.notice
    val pending = Pending.number

    LaunchedEffect(notice) {
        if (notice.isNotEmpty()) { Toast.makeText(ctx, notice, Toast.LENGTH_LONG).show(); CallUi.notice = "" }
    }
    LaunchedEffect(pending) {
        if (pending.isNotEmpty()) { number = pending; tab = 0; dest = Dest(Screen.Main); Pending.number = "" }
    }
    // Show the incoming-call screen over the lock screen only while a call is ringing.
    LaunchedEffect(phase) {
        val a = ctx as? Activity
        if (a != null && Build.VERSION.SDK_INT >= 27) {
            val on = phase == Phase.INCOMING
            a.setShowWhenLocked(on); a.setTurnScreenOn(on)
        }
    }
    BackHandler(enabled = dest.screen != Screen.Main && phase == Phase.IDLE) { dest = Dest(Screen.Main) }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = dest,
            transitionSpec = {
                val dir = if (targetState.screen != Screen.Main) 1 else -1
                (slideInHorizontally(tween(Motion.Medium, easing = Motion.EmphasizedDecelerate)) { dir * it / 6 } +
                    fadeIn(tween(Motion.Medium, Motion.Short))) togetherWith
                    (slideOutHorizontally(tween(Motion.Short, easing = Motion.EmphasizedAccelerate)) { -dir * it / 6 } +
                        fadeOut(tween(Motion.Short)))
            },
            label = "screen"
        ) { d ->
            when (d.screen) {
                Screen.Settings -> SettingsScreen(onBack = { dest = Dest(Screen.Main) })
                Screen.Thread -> ThreadScreen(d.arg) { dest = Dest(Screen.Main) }
                Screen.Main -> MainScaffold(
                    tab, { tab = it }, number, { number = it },
                    { dest = Dest(Screen.Settings) }, { dest = Dest(Screen.Thread, it) }
                )
            }
        }
        if (!setupDone) SetupScreen { ConfigStore.put(ctx, "setup_v1", "1"); setupDone = true }
        AnimatedVisibility(
            visible = phase != Phase.IDLE,
            enter = slideInVertically(tween(Motion.Medium, easing = Motion.EmphasizedDecelerate)) { it / 3 } + fadeIn(tween(Motion.Medium)),
            exit = slideOutVertically(tween(Motion.Short, easing = Motion.EmphasizedAccelerate)) { it / 3 } + fadeOut(tween(Motion.Short))
        ) { InCallScreen() }
    }
}

// ---------------------------------------------------------------- shell

private class NavItem(val label: String, val selected: ImageVector, val unselected: ImageVector)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainScaffold(tab: Int, onTab: (Int) -> Unit, number: String, onNumber: (String) -> Unit, onSettings: () -> Unit, onMessage: (String) -> Unit) {
    val items = listOfNotNull(
        NavItem("Keypad", Icons.Rounded.Dialpad, Icons.Outlined.DialpadOutlined),
        NavItem("Recents", Icons.Rounded.History, Icons.Outlined.HistoryOutlined),
        if (Flags.experimental) NavItem("Messages", Icons.Rounded.Sms, Icons.Outlined.SmsOutlined) else null,
        NavItem("Contacts", Icons.Rounded.Contacts, Icons.Outlined.ContactsOutlined)
    )
    val cur = tab.coerceIn(0, items.size - 1)
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(items[cur].label) },
                    actions = {
                        StatusPill()
                        IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Settings") }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
                AnimatedVisibility(visible = RegUi.text.startsWith("Registering")) {
                    ExpressiveWaveProgress(Modifier.fillMaxWidth())
                }
            }
        },
        bottomBar = {
            NavigationBar {
                items.forEachIndexed { i, item ->
                    NavigationBarItem(
                        selected = cur == i, onClick = { onTab(i) },
                        icon = { Icon(if (cur == i) item.selected else item.unselected, null) },
                        label = { Text(item.label) }
                    )
                }
            }
        }
    ) { pad ->
        // "Fade through": the old page fades out, then the new one fades in and settles from 92% scale.
        AnimatedContent(
            targetState = items[cur].label,
            transitionSpec = {
                (fadeIn(tween(210, 90)) + scaleIn(tween(210, 90), initialScale = 0.92f)) togetherWith fadeOut(tween(90))
            },
            modifier = Modifier.padding(pad).fillMaxSize(),
            label = "tab"
        ) { label ->
            when (label) {
                "Keypad" -> DialerScreen(number, onNumber)
                "Recents" -> RecentsScreen { SipManager.dial(it) }
                "Messages" -> MessagesScreen(onMessage)
                else -> ContactsScreen({ SipManager.dial(it) }, onMessage)
            }
        }
    }
}

@Composable
fun StatusPill() {
    val connecting = RegUi.text.startsWith("Registering")
    val ok = RegUi.ok
    val cs = MaterialTheme.colorScheme
    val container by animateColorAsState(
        if (ok) cs.primaryContainer else if (connecting) cs.surfaceContainerHigh else cs.errorContainer,
        tween(Motion.Medium), label = "pillBg"
    )
    val content = if (ok) cs.onPrimaryContainer else if (connecting) cs.onSurfaceVariant else cs.onErrorContainer
    Surface(color = container, shape = CircleShape) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (connecting) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp, color = content)
            else Box(Modifier.size(8.dp).clip(CircleShape).background(content))
            Spacer(Modifier.width(8.dp))
            Text(if (ok) "Online" else if (connecting) "Connecting" else "Offline", style = MaterialTheme.typography.labelMedium, color = content)
        }
    }
    Spacer(Modifier.width(4.dp))
}

// ---------------------------------------------------------------- shared pieces

@Composable
fun Avatar(name: String, size: Int = 40) {
    val cs = MaterialTheme.colorScheme
    val pairs = listOf(cs.primaryContainer to cs.onPrimaryContainer, cs.secondaryContainer to cs.onSecondaryContainer, cs.tertiaryContainer to cs.onTertiaryContainer)
    val (bg, fg) = pairs[(name.hashCode() and 0x7fffffff) % pairs.size]
    val ch = name.trim().firstOrNull { it.isLetter() }
    Box(Modifier.size(size.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        if (ch != null) Text(ch.uppercase(), color = fg, fontSize = (size * 0.42f).sp, fontWeight = FontWeight.Medium)
        else Icon(Icons.Rounded.Person, null, tint = fg, modifier = Modifier.size((size * 0.55f).dp))
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) { Spacer(Modifier.height(20.dp)); action() }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
    }
}

// ---------------------------------------------------------------- keypad

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KeyButton(main: String, sub: String, onClick: () -> Unit, onLong: (() -> Unit)? = null, width: Dp = 96.dp, height: Dp = 64.dp) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, spring(dampingRatio = 0.65f, stiffness = 700f), label = "keyScale")
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(height / 2)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.size(width, height).scale(scale).clip(shape).combinedClickable(
            interactionSource = src, indication = LocalIndication.current,
            onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
            onLongClick = onLong
        )
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(main, style = MaterialTheme.typography.headlineSmall)
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val KeyRows = listOf(
    listOf("1" to "", "2" to "ABC", "3" to "DEF"),
    listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
    listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
    listOf("*" to "", "0" to "+", "#" to "")
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DialerScreen(number: String, onNumber: (String) -> Unit) {
    val digits = number.filter { it.isDigit() }
    val suggestions = remember(digits, ContactsRepo.contacts) {
        if (digits.length < 2) emptyList()
        else ContactsRepo.contacts.filter { c -> c.numbers.any { n -> n.filter { ch -> ch.isDigit() }.contains(digits) } }.take(3)
    }
    val fontSize by animateFloatAsState(
        when { number.length <= 10 -> 40f; number.length <= 14 -> 32f; else -> 26f }, tween(Motion.Medium), label = "numberSize"
    )
    val callAlpha by animateFloatAsState(if (number.isBlank()) 0.38f else 1f, tween(Motion.Medium), label = "callAlpha")

    Column(Modifier.fillMaxSize()) {
        // Number display sits at the bottom of the free space, close to the keys.
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Bottom) {
            AnimatedVisibility(visible = suggestions.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Column {
                    suggestions.forEach { c ->
                        ListItem(
                            headlineContent = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(c.numbers.first()) },
                            leadingContent = { Avatar(c.name, 36) },
                            modifier = Modifier.clip(MaterialTheme.shapes.large).clickable { onNumber(c.numbers.first()) }
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(48.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (number.isEmpty()) Text("Enter a number", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else Text(number, style = MaterialTheme.typography.displaySmall.copy(fontSize = fontSize.sp), maxLines = 1, textAlign = TextAlign.Center)
                }
                Box(
                    Modifier.size(48.dp).clip(CircleShape).combinedClickable(
                        enabled = number.isNotEmpty(), onClick = { onNumber(number.dropLast(1)) }, onLongClick = { onNumber("") }
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.animation.AnimatedVisibility(visible = number.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                        Icon(Icons.Rounded.Backspace, "Delete")
                    }
                }
            }
            Text(
                ContactsRepo.nameFor(number) ?: " ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), textAlign = TextAlign.Center
            )
        }

        // Keys live in a raised panel anchored to the bottom, within thumb reach.
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(top = 20.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                KeyRows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { (m, s) -> KeyButton(m, s, { onNumber(number + m) }, if (m == "0") ({ onNumber(number + "+") }) else null) }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.height(6.dp))
                ExtendedFloatingActionButton(
                    onClick = { if (number.isNotBlank()) SipManager.dial(number) },
                    containerColor = CallGreen, contentColor = Color.White,
                    icon = { Icon(Icons.Rounded.Call, null) }, text = { Text("Call", style = MaterialTheme.typography.titleMedium) },
                    modifier = Modifier.height(64.dp).alpha(callAlpha)
                )
            }
        }
    }
}

// ---------------------------------------------------------------- recents

private fun dayLabel(time: Long, fmt: SimpleDateFormat): String = when {
    DateUtils.isToday(time) -> "Today"
    DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
    else -> fmt.format(Date(time))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecentsScreen(onCall: (String) -> Unit) {
    val list = CallLogStore.entries
    if (list.isEmpty()) {
        EmptyState(Icons.Outlined.HistoryOutlined, "No recent calls", "Calls you make and receive will show up here.")
        return
    }
    val dayFmt = remember { SimpleDateFormat("EEEE, MMM d", Locale.getDefault()) }
    val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val groups = list.groupBy { dayLabel(it.time, dayFmt) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        groups.forEach { (day, entries) ->
            stickyHeader(key = day) { SectionHeader(day) }
            items(entries, key = { "${it.time}-${it.number}" }) { e ->
                RecentRow(e, timeFmt, onCall, Modifier.animateItem())
            }
        }
        item { TextButton(onClick = { CallLogStore.clear() }, Modifier.padding(horizontal = 8.dp)) { Text("Clear history") } }
    }
}

@Composable
private fun RecentRow(e: CallEntry, timeFmt: SimpleDateFormat, onCall: (String) -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val name = ContactsRepo.nameFor(e.number)
    val icon = if (e.missed) Icons.Rounded.CallMissed else if (e.outgoing) Icons.Rounded.CallMade else Icons.Rounded.CallReceived
    val tint = if (e.missed) cs.error else cs.onSurfaceVariant
    val dur = if (e.durationSec > 0) " · %d:%02d".format(e.durationSec / 60, e.durationSec % 60) else ""
    ListItem(
        headlineContent = { Text(name ?: e.number, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (e.missed) cs.error else cs.onSurface) },
        supportingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(14.dp), tint = tint)
                Spacer(Modifier.width(4.dp))
                Text(timeFmt.format(Date(e.time)) + dur, style = MaterialTheme.typography.bodySmall)
            }
        },
        leadingContent = { Avatar(name ?: e.number, 44) },
        trailingContent = { FilledTonalIconButton(onClick = { onCall(e.number) }) { Icon(Icons.Rounded.Call, "Call back") } },
        modifier = modifier.clickable { onCall(e.number) }
    )
}

// ---------------------------------------------------------------- contacts

@OptIn(ExperimentalFoundationApi::class)
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ContactsScreen(onCall: (String) -> Unit, onMessage: (String) -> Unit) {
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) ContactsRepo.load(ctx)
    }
    LaunchedEffect(granted) { if (granted && ContactsRepo.contacts.isEmpty() && !ContactsRepo.loading) ContactsRepo.load(ctx) }
    if (!granted) {
        EmptyState(Icons.Outlined.ContactsOutlined, "Call from your contacts", "Allow access to your contacts to see them here.") {
            Button(onClick = { launcher.launch(Manifest.permission.READ_CONTACTS) }) { Text("Allow contacts") }
        }
        return
    }
    var q by remember { mutableStateOf("") }
    var pick by remember { mutableStateOf<PhoneContact?>(null) }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = q, onValueChange = { q = it }, singleLine = true, placeholder = { Text("Search contacts") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                AnimatedVisibility(visible = q.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                    IconButton(onClick = { q = "" }) { Icon(Icons.Rounded.Close, "Clear") }
                }
            },
            shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        )
        val filtered = remember(q, ContactsRepo.contacts) { ContactsRepo.contacts.filter { c -> c.name.contains(q, true) || c.numbers.any { it.contains(q) } } }
        val grouped = remember(filtered) {
            filtered.groupBy { c -> c.name.trim().firstOrNull()?.uppercaseChar()?.takeIf { it.isLetter() } ?: '#' }.toSortedMap()
        }
        when {
            ContactsRepo.loading && ContactsRepo.contacts.isEmpty() ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { ExpressiveShapeLoader() }
            filtered.isEmpty() -> EmptyState(Icons.Rounded.Search, "No contacts found", "Try a different name or number.")
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
                grouped.forEach { (letter, cs) ->
                    stickyHeader(key = "h$letter") { SectionHeader(letter.toString()) }
                    items(cs, key = { it.name + it.numbers.first() }) { c ->
                        ListItem(
                            headlineContent = { Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(c.numbers.first() + if (c.numbers.size > 1) "  +${c.numbers.size - 1} more" else "") },
                            leadingContent = { Avatar(c.name, 44) },
                            trailingContent = {
                                if (Flags.experimental) IconButton(onClick = { onMessage(c.numbers[0]) }) { Icon(Icons.Rounded.Sms, "Message") }
                            },
                            modifier = Modifier.animateItem().clickable { if (c.numbers.size == 1) onCall(c.numbers[0]) else pick = c }
                        )
                    }
                }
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

// ---------------------------------------------------------------- in call

@Composable
private fun CallControl(icon: ImageVector, label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconToggleButton(checked = checked, onCheckedChange = onChange, enabled = enabled, modifier = Modifier.size(56.dp)) {
            Icon(icon, label)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
fun InCallScreen() {
    val ctx = LocalContext.current
    val phase = CallUi.phase
    val number = CallUi.number
    val name = ContactsRepo.nameFor(number)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showPad by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    LaunchedEffect(phase) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val ringing = phase == Phase.DIALING || phase == Phase.RINGING || phase == Phase.INCOMING

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(0.6f))

            // Header: avatar with a pulsing ring while ringing, or the keypad during a call.
            AnimatedContent(targetState = showPad && phase == Phase.ACTIVE, label = "callHeader",
                transitionSpec = { (fadeIn(tween(210, 90)) + scaleIn(tween(210, 90), initialScale = 0.92f)) togetherWith fadeOut(tween(90)) }) { pad ->
                if (pad) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(name ?: number, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(typed.takeLast(18).ifEmpty { " " }, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
                        Spacer(Modifier.height(12.dp))
                        KeyRows.forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { (m, s) -> KeyButton(m, s, { typed += m; SipManager.sendDtmf(m) }, null, 84.dp, 52.dp) }
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val inf = rememberInfiniteTransition(label = "pulse")
                        val ringScale by inf.animateFloat(1f, 1.45f, infiniteRepeatable(tween(1500, easing = LinearOutSlowInEasing), RepeatMode.Restart), label = "ringScale")
                        val ringAlpha by inf.animateFloat(0.35f, 0f, infiniteRepeatable(tween(1500, easing = LinearOutSlowInEasing), RepeatMode.Restart), label = "ringAlpha")
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(180.dp)) {
                            if (ringing) Box(Modifier.size(120.dp).scale(ringScale).alpha(ringAlpha).background(MaterialTheme.colorScheme.primary, CircleShape))
                            Avatar(name ?: number.ifEmpty { "?" }, 120)
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(name ?: number, style = MaterialTheme.typography.headlineLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        if (name != null) Text(number, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            AnimatedContent(targetState = phase to CallUi.held, label = "status",
                transitionSpec = { fadeIn(tween(Motion.Medium)) togetherWith fadeOut(tween(Motion.Short)) }) { (p, held) ->
                val text = when {
                    held -> "On hold"
                    p == Phase.ACTIVE -> { val s = ((now - CallUi.startMs) / 1000).coerceAtLeast(0); "%d:%02d".format(s / 60, s % 60) }
                    else -> CallUi.status
                }
                Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.weight(1f))

            if (phase != Phase.INCOMING) {
                Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        CallControl(if (CallUi.muted) Icons.Rounded.MicOff else Icons.Rounded.Mic, "Mute", CallUi.muted) { SipManager.toggleMute() }
                        CallControl(if (CallUi.held) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, "Hold", CallUi.held, phase == Phase.ACTIVE) { SipManager.toggleHold() }
                        CallControl(Icons.Rounded.Dialpad, "Keypad", showPad, phase == Phase.ACTIVE) { showPad = it }
                        var menu by remember { mutableStateOf(false) }
                        val routes = remember(menu) { if (menu) AudioRoute.available(ctx) else emptyList() }
                        val routeIcon = when (AudioRoute.currentKind) { 1 -> Icons.Rounded.VolumeUp; 2 -> Icons.Rounded.Bluetooth; 3 -> Icons.Rounded.Headset; else -> Icons.Rounded.PhoneInTalk }
                        Box {
                            CallControl(routeIcon, "Audio", AudioRoute.currentKind != 0) { menu = true }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                routes.forEach { r ->
                                    DropdownMenuItem(
                                        text = { Text(r.label) },
                                        leadingIcon = { Icon(when (r.kind) { 1 -> Icons.Rounded.VolumeUp; 2 -> Icons.Rounded.Bluetooth; 3 -> Icons.Rounded.Headset; else -> Icons.Rounded.PhoneInTalk }, null) },
                                        onClick = { AudioRoute.set(ctx, r); menu = false }
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }

            if (phase == Phase.INCOMING) {
                Row(horizontalArrangement = Arrangement.spacedBy(64.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        LargeFloatingActionButton(onClick = { SipManager.hangup() }, containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError, shape = CircleShape) {
                            Icon(Icons.Rounded.CallEnd, "Decline", Modifier.size(36.dp))
                        }
                        Spacer(Modifier.height(8.dp)); Text("Decline", style = MaterialTheme.typography.labelLarge)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        LargeFloatingActionButton(onClick = { SipManager.answer() }, containerColor = CallGreen, contentColor = Color.White, shape = CircleShape) {
                            Icon(Icons.Rounded.Call, "Answer", Modifier.size(36.dp))
                        }
                        Spacer(Modifier.height(8.dp)); Text("Answer", style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                LargeFloatingActionButton(onClick = { SipManager.hangup() }, containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError, shape = CircleShape) {
                    Icon(Icons.Rounded.CallEnd, "Hang up", Modifier.size(36.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}


@Composable
private fun ExpressiveShapeLoader() {
    val transition = rememberInfiniteTransition(label = "shapeLoader")
    val phase by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing)), label = "phase")
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(48.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) {
        val path = Path()
        val radius = size.minDimension * 0.39f
        for (i in 0..96) {
            val angle = i * 2.0 * Math.PI / 96.0
            val rotation = phase * 2.0 * Math.PI
            val morph = (1.0 + kotlin.math.cos(rotation)) / 2.0
            val r = radius * (1.0 + 0.18 * morph * kotlin.math.cos(5 * angle) + 0.13 * (1 - morph) * kotlin.math.cos(3 * angle))
            val x = center.x + (r * kotlin.math.cos(angle + rotation)).toFloat()
            val y = center.y + (r * kotlin.math.sin(angle + rotation)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color)
    }
}

@Composable
private fun ExpressiveWaveProgress(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "waveProgress")
    val phase by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "wavePhase")
    val color = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier.height(12.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) {
        val stroke = 3.dp.toPx()
        val inset = stroke / 2
        val usable = (size.width - stroke).coerceAtLeast(0f)
        drawLine(track, Offset(inset, center.y), Offset(inset + usable, center.y), strokeWidth = stroke, cap = StrokeCap.Round)
        val path = Path()
        val wavelength = 24.dp.toPx()
        for (i in 0..100) {
            val x = inset + usable * i / 100f
            val y = center.y + 3.dp.toPx() * kotlin.math.sin(2.0 * Math.PI * (x / wavelength - phase)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}
