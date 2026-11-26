package com.drivedeck.app

import android.Manifest
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.pm.ActivityInfo
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.app.role.RoleManager
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Night = Color(0xFF101820)
private val Panel = Color(0xFF1D2A35)
private val Accent = Color(0xFF59D6C5)

data class DriveEvent(val app: String, val title: String, val body: String, val key: String)

class MainActivity : ComponentActivity() {
    private val defaultDialerState = mutableStateOf(false)
    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) handleVoiceCommand(spoken)
    }
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { LinkManager.startDashboard() }
    private val dialerRoleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        defaultDialerState.value = isDefaultDialer()
        Toast.makeText(this, if (defaultDialerState.value) "DriveDeck is now the default dialer" else "Default dialer role was not granted", Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16, 24, 32)
        window.navigationBarColor = android.graphics.Color.rgb(16, 24, 32)
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 31) {
            permissions += Manifest.permission.BLUETOOTH_CONNECT
            permissions += Manifest.permission.BLUETOOTH_SCAN
        }
        if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        if (permissions.isNotEmpty()) permissionLauncher.launch(permissions.toTypedArray())
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        LinkManager.startDashboard()
        defaultDialerState.value = isDefaultDialer()
        setContent {
            val dialerEnabled = defaultDialerState.value
            var role by remember { mutableStateOf("Dashboard phone") }
            var wifiIp by remember { mutableStateOf("") }
            var bluetoothMac by remember { mutableStateOf("") }
            var status by remember { mutableStateOf("Not connected") }
            val events = remember { mutableStateListOf<DriveEvent>() }
            DisposableEffect(Unit) {
                LinkManager.onStatus = { runOnUiThread { status = it } }
                LinkManager.onEvent = { app, title, body, key ->
                    runOnUiThread {
                        if (app == "command") {
                            if (title == "DIAL") openDialer(body)
                            else if (title == "CALL") {
                                val handled = DriveDeckInCallService.handleRemoteCommand(body)
                                if (!handled) Toast.makeText(this@MainActivity, "No eligible call to control", Toast.LENGTH_SHORT).show()
                            }
                            else if (title == "MEDIA") NotificationRelayService.controlMedia(this@MainActivity, body)
                            else if (title == "REPLY") {
                                val sent = NotificationRelayService.sendReply(this@MainActivity, body, key)
                                Toast.makeText(this@MainActivity, if (sent) "Reply sent" else "This notification no longer supports replies", Toast.LENGTH_SHORT).show()
                            }
                        } else if (app == "call-control") {
                            events.removeAll { it.app == "call-control" }
                            if (body != "IDLE") events.add(0, DriveEvent(app, title, body, key))
                        } else {
                            events.add(0, DriveEvent(app, title, body, key))
                            while (events.size > 40) events.removeAt(events.lastIndex)
                        }
                    }
                }
                onDispose { LinkManager.onStatus = null; LinkManager.onEvent = null }
            }
            DriveDeckConnectScreen(
                role = role, onRole = { role = it; requestedOrientation = if (it == "Dashboard phone") ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT; if (it == "Dashboard phone") LinkManager.startDashboard() else LinkManager.stop() },
                wifiIp = wifiIp, onWifiIp = { wifiIp = it },
                bluetoothMac = bluetoothMac, onBluetoothMac = { bluetoothMac = it },
                status = status, events = events,
                onConnectWifi = { LinkManager.connectWifi(wifiIp) },
                onConnectBluetooth = { LinkManager.connectBluetooth(bluetoothMac) },
                onPair = { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) },
                onNotificationAccess = { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                notificationAccess = isNotificationAccessEnabled(),
                isDefaultDialer = dialerEnabled,
                onDefaultDialer = { requestDefaultDialer() },
                onMaps = { launch(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q="))) },
                onMusic = { launch(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)) },
                onPhone = { launch(Intent(Intent.ACTION_DIAL)) },
                onVoice = { startVoice() },
                onDial = { LinkManager.sendCommand("DIAL", it) },
                onMedia = { LinkManager.sendCommand("MEDIA", it) },
                onReply = { notificationKey, reply -> LinkManager.sendCommand("REPLY", notificationKey, reply) },
                onCall = { LinkManager.sendCommand("CALL", it) }
            )
        }
    }

    private fun isDefaultDialer(): Boolean {
        val manager = getSystemService(RoleManager::class.java)
        return manager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
    }

    private fun requestDefaultDialer() {
        val manager = getSystemService(RoleManager::class.java)
        if (manager == null || !manager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
            Toast.makeText(this, "Default dialer role is unavailable on this device", Toast.LENGTH_LONG).show()
            return
        }
        dialerRoleLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_DIALER))
    }

    private fun isNotificationAccessEnabled(): Boolean {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        return if (Build.VERSION.SDK_INT >= 27) manager.isNotificationListenerAccessGranted(
            android.content.ComponentName(this, NotificationRelayService::class.java)
        ) else Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true
    }

    private fun launch(intent: Intent) {
        try { startActivity(intent) }
        catch (_: ActivityNotFoundException) { Toast.makeText(this, "No compatible app found", Toast.LENGTH_SHORT).show() }
    }

    private fun openDialer(number: String) {
        launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
    }

    private fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Try: maps, music, or phone")
        }
        try { voiceLauncher.launch(intent) }
        catch (_: ActivityNotFoundException) { Toast.makeText(this, "Voice recognition unavailable", Toast.LENGTH_SHORT).show() }
    }

    private fun handleVoiceCommand(raw: String) {
        when {
            "map" in raw.lowercase() || "navigation" in raw.lowercase() -> launch(Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=")))
            "music" in raw.lowercase() || "play" in raw.lowercase() -> launch(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
            "phone" in raw.lowercase() || "call" in raw.lowercase() -> launch(Intent(Intent.ACTION_DIAL))
            else -> Toast.makeText(this, "Try: maps, music, or phone", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }
}

@Composable
private fun DriveDeckConnectScreen(
    role: String, onRole: (String) -> Unit,
    wifiIp: String, onWifiIp: (String) -> Unit,
    bluetoothMac: String, onBluetoothMac: (String) -> Unit,
    status: String, events: List<DriveEvent>,
    onConnectWifi: () -> Unit, onConnectBluetooth: () -> Unit,
    onPair: () -> Unit, onNotificationAccess: () -> Unit, notificationAccess: Boolean,
    onMaps: () -> Unit, onMusic: () -> Unit, onPhone: () -> Unit, onVoice: () -> Unit,
    onDial: (String) -> Unit, onMedia: (String) -> Unit, onReply: (String, String) -> Unit,
    isDefaultDialer: Boolean, onDefaultDialer: () -> Unit, onCall: (String) -> Unit
) {
    var now by remember { mutableStateOf(Date()) }
    var number by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { while (true) { now = Date(); kotlinx.coroutines.delay(1000) } }
    val time = remember(now) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(now) }
    val date = remember(now) { SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(now) }
    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Panel, primary = Accent, onSurface = Color.White)) {
        Column(Modifier.fillMaxSize().background(Night).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("DRIVEDECK CONNECT", color = Accent, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Text(if (status.contains("connected", true)) "● LINKED" else "○ OFFLINE", color = if (status.contains("connected", true)) Accent else Color.LightGray, fontSize = 11.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onRole("Dashboard phone") }, modifier = Modifier.weight(1f)) { Text("Dashboard") }
                OutlinedButton(onClick = { onRole("Main phone") }, modifier = Modifier.weight(1f)) { Text("Main phone") }
            }
            if (role == "Dashboard phone") {
                Text(time, color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
                Text(date, color = Color.LightGray)
                Text("Car dashboard", color = Accent, modifier = Modifier.padding(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile("Navigate", "↗", Modifier.weight(1f), onMaps)
                    Tile("Music", "♫", Modifier.weight(1f), onMusic)
                    Tile("Phone", "☎", Modifier.weight(1f), onPhone)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onMedia("PREVIOUS") }, modifier = Modifier.weight(1f)) { Text("⏮ Previous") }
                    Button(onClick = { onMedia("PLAY_PAUSE") }, modifier = Modifier.weight(1f)) { Text("▶ / Ⅱ") }
                    OutlinedButton(onClick = { onMedia("NEXT") }, modifier = Modifier.weight(1f)) { Text("Next ⏭") }
                }
                Text("Connection details", color = Accent, modifier = Modifier.padding(top = 12.dp))
                Text("Wi-Fi IP: ${LinkManager.dashboardIp(androidx.compose.ui.platform.LocalContext.current)}  •  Port $47832", color = Color.LightGray, fontSize = 12.sp)
                Text("Keep this screen open while connected. On the main phone, enter this IP.", color = Color.Gray, fontSize = 11.sp)
                Button(onClick = onVoice, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("🎙 Voice command") }
                Text("Incoming notifications", color = Accent, modifier = Modifier.align(Alignment.Start).padding(top = 10.dp))
                if (events.isEmpty()) Text("Notifications from your main phone will appear here.", color = Color.Gray, fontSize = 12.sp)
                LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                    items(events) { event ->
                        var replyText by remember(event.key) { mutableStateOf("") }
                        Card(Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(if (event.app.startsWith("incoming-call:")) "INCOMING CALL • " + event.title else event.title.ifBlank { event.app }, color = Color.White, fontWeight = FontWeight.Bold)
                                Text(event.body, color = Color.LightGray, fontSize = 13.sp)
                                Text(event.app.removePrefix("incoming-call:"), color = Accent, fontSize = 10.sp)
                                if (event.key.startsWith("reply:")) {
                                    OutlinedTextField(value = replyText, onValueChange = { replyText = it }, label = { Text("Quick reply") }, modifier = Modifier.fillMaxWidth())
                                    Button(onClick = { if (replyText.isNotBlank()) { onReply(event.key.removePrefix("reply:"), replyText); replyText = "" } }, enabled = replyText.isNotBlank()) { Text("Send reply") }
                                }
                                if (event.app == "call-control") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { onCall("ANSWER") }, enabled = event.body == "RINGING") { Text("Answer") }
                                        OutlinedButton(onClick = { onCall(if (event.body == "RINGING") "REJECT" else "END") }, enabled = event.body in listOf("RINGING", "ACTIVE", "HOLDING")) { Text(if (event.body == "RINGING") "Reject" else "End call") }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Text("Main phone companion", color = Color.White, fontSize = 25.sp, modifier = Modifier.padding(vertical = 18.dp))
                Text("This phone keeps its SIM and forwards supported notifications to the dashboard phone.", color = Color.LightGray)
                Text("1. Enable notification access", color = Accent, modifier = Modifier.align(Alignment.Start).padding(top = 20.dp))
                Button(onClick = onNotificationAccess, modifier = Modifier.fillMaxWidth()) {
                    Text(if (notificationAccess) "Notification access enabled" else "Enable notification access")
                }
                Text("Optional: enable remote cellular call controls", color = Accent, modifier = Modifier.align(Alignment.Start).padding(top = 16.dp))
                Text("Android requires DriveDeck to be your default dialer on this SIM phone. You can change this back in Android Settings.", color = Color.LightGray, fontSize = 11.sp)
                Button(onClick = onDefaultDialer, modifier = Modifier.fillMaxWidth()) { Text(if (isDefaultDialer) "Default dialer enabled" else "Set DriveDeck as default dialer") }
                Text("2. Connect both phones", color = Accent, modifier = Modifier.align(Alignment.Start).padding(top = 18.dp))
                OutlinedTextField(value = wifiIp, onValueChange = onWifiIp, label = { Text("Dashboard phone Wi-Fi IP") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = onConnectWifi, modifier = Modifier.fillMaxWidth()) { Text("Connect using Wi-Fi") }
                Text("Bluetooth fallback (pair phones in Android Settings first)", color = Color.LightGray, fontSize = 12.sp)
                OutlinedTextField(value = bluetoothMac, onValueChange = onBluetoothMac, label = { Text("Paired dashboard Bluetooth MAC") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPair, modifier = Modifier.weight(1f)) { Text("Pair devices") }
                    Button(onClick = onConnectBluetooth, modifier = Modifier.weight(1f)) { Text("Connect Bluetooth") }
                }
                Text("Optional: send a dial request to the main phone", color = Accent, modifier = Modifier.align(Alignment.Start).padding(top = 16.dp))
                OutlinedTextField(value = number, onValueChange = { number = it }, label = { Text("Phone number") }, modifier = Modifier.fillMaxWidth())
                Button(onClick = { if (number.isNotBlank()) onDial(number) }, modifier = Modifier.fillMaxWidth()) { Text("Open dialer on main phone") }
                Spacer(Modifier.weight(1f))
                Text("Connection: $status", color = Color.Gray, fontSize = 12.sp)
            }
            Text("Use only when safely parked. Notification previews may contain private information.", color = Color.Gray, fontSize = 10.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun Tile(title: String, symbol: String, modifier: Modifier, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = modifier.height(90.dp), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(symbol, color = Accent, fontSize = 26.sp)
            Text(title, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}