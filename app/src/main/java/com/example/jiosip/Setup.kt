package com.example.jiosip

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.system.Os
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

@Composable
private fun SetupStep(index: Int, title: String, text: String, done: Boolean, action: String, busy: Boolean = false, onAction: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            AnimatedContent(targetState = done, label = "stepIcon", transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(150)) }) { ok ->
                if (ok) Icon(Icons.Rounded.CheckCircle, "Done", Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                else Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                    Text(index.toString(), color = MaterialTheme.colorScheme.onSecondaryContainer, style = MaterialTheme.typography.labelLarge)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilledTonalButton(onClick = onAction, enabled = !done && !busy) {
                    if (busy) { CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                    Text(if (done) "Done" else action)
                }
            }
        }
    }
}

/** First-run set-up: permissions, background use, and connecting to the router. */
@Composable
fun SetupScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    fun has(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    val perms = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO); add(Manifest.permission.READ_CONTACTS)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
        }.toTypedArray()
    }
    var permsDone by remember { mutableStateOf(has(Manifest.permission.RECORD_AUDIO)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permsDone = has(Manifest.permission.RECORD_AUDIO)
        if (has(Manifest.permission.READ_CONTACTS)) ContactsRepo.load(ctx)
    }
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    var batteryDone by remember { mutableStateOf(pm.isIgnoringBatteryOptimizations(ctx.packageName)) }
    LaunchedEffect(Unit) { while (true) { batteryDone = pm.isIgnoringBatteryOptimizations(ctx.packageName); delay(1000) } }
    val connected = RegUi.ok
    val progress by animateFloatAsState(listOf(permsDone, batteryDone, connected).count { it } / 3f, tween(Motion.Medium, easing = Motion.Emphasized), label = "setupProgress")
    val defaultName = remember { try { Os.uname().nodename } catch (_: Throwable) { "localhost" } }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(Modifier.height(24.dp))
            Text("Welcome", style = MaterialTheme.typography.displaySmall)
            Text("Three quick steps to put your JioFiber number on this phone. You can change everything later in Settings.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            SetupStep(1, "Permissions", "Microphone for calls, notifications for incoming calls, contacts to call from your address book, and Bluetooth for headsets.",
                permsDone, "Allow") { launcher.launch(perms) }
            SetupStep(2, "Run in the background", "Lets the app stay connected so calls ring when it is closed. Choose \"Allow\" on the next screen.",
                batteryDone, "Allow unrestricted use") {
                try { ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))) } catch (_: Throwable) {}
            }
            SetupStep(3, "Connect to your router", "Join your JioFiber router's Wi-Fi first. " + (RouterSetup.message.ifEmpty { RegUi.text }),
                connected, "Connect to router", RouterSetup.busy) {
                val n = ConfigStore.get(ctx, "deviceName", defaultName)
                ConfigStore.put(ctx, "deviceName", n); ConfigStore.put(ctx, "mode", "temporary")
                RouterSetup.connect(ctx, ConfigStore.get(ctx, "routerHost"), n, Mode.TEMPORARY)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDone) { Text("Skip") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onDone) { Text("Finish") }
            }
        }
    }
}
