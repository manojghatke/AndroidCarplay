package com.drivedeck.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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

class MainActivity : ComponentActivity() {
    private val voiceLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) handleVoiceCommand(spoken)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16, 24, 32)
        window.navigationBarColor = android.graphics.Color.rgb(16, 24, 32)
        setContent { DriveDeckScreen(
            onMaps = { launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))) },
            onMusic = { launch(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)) },
            onPhone = { launch(Intent(Intent.ACTION_DIAL)) },
            onContacts = { launch(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)) },
            onVoice = { startVoice() }
        ) }
    }

    private fun launch(intent: Intent) {
        try { startActivity(intent) }
        catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "No compatible app found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startVoice() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Try: open maps, call, contacts, or play music")
        }
        try { voiceLauncher.launch(intent) }
        catch (_: ActivityNotFoundException) { Toast.makeText(this, "Voice recognition is unavailable", Toast.LENGTH_SHORT).show() }
    }

    private fun handleVoiceCommand(raw: String) {
        val command = raw.lowercase(Locale.getDefault())
        when {
            "map" in command || "navigation" in command || "direction" in command ->
                launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")))
            "music" in command || "song" in command || "play" in command ->
                launch(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC))
            "contact" in command || "phonebook" in command ->
                launch(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI))
            "call" in command || "phone" in command -> launch(Intent(Intent.ACTION_DIAL))
            else -> Toast.makeText(this, "Try: maps, music, contacts, or phone", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
private fun DriveDeckScreen(
    onMaps: () -> Unit,
    onMusic: () -> Unit,
    onPhone: () -> Unit,
    onContacts: () -> Unit,
    onVoice: () -> Unit
) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            kotlinx.coroutines.delay(1000)
        }
    }
    val time = remember(now) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(now) }
    val date = remember(now) { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now) }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Night, surface = Panel, primary = Accent,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Column(
            modifier = Modifier.fillMaxSize().background(Night).padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("DRIVEDECK", color = Accent, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("READY TO DRIVE", color = Color.LightGray, fontSize = 12.sp)
            }
            Spacer(Modifier.height(10.dp))
            Text(time, fontSize = 76.sp, fontWeight = FontWeight.Light, color = Color.White)
            Text(date, color = Color.LightGray, fontSize = 18.sp)
            Spacer(Modifier.height(8.dp))
            Text("Your drive, at a glance", color = Accent, fontSize = 14.sp)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    DriveTile("Navigate", "Open maps", "↗", Modifier.weight(1f), onMaps)
                    DriveTile("Music", "Play audio", "♫", Modifier.weight(1f), onMusic)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    DriveTile("Phone", "Open dialer", "☎", Modifier.weight(1f), onPhone)
                    DriveTile("Contacts", "Find a person", "◎", Modifier.weight(1f), onContacts)
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onVoice,
                modifier = Modifier.fillMaxWidth().height(64.dp),
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Night)
            ) {
                Text("🎙  VOICE COMMAND", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Text("Drive safely • Use hands-free features where legal", color = Color.Gray, fontSize = 11.sp)
        }
    }
}

@Composable
private fun DriveTile(title: String, subtitle: String, symbol: String, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier.height(132.dp),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(symbol, color = Accent, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Column {
                Text(title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Color.LightGray, fontSize = 12.sp)
            }
        }
    }
}
