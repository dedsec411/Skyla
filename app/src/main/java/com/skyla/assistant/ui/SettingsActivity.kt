package com.skyla.assistant.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.collectAsState
import com.skyla.assistant.assist.SkylaVoiceService
import com.skyla.assistant.actions.AppAgent
import com.skyla.assistant.brain.OnlineBrain
import com.skyla.assistant.core.ProviderEndpoint
import com.skyla.assistant.core.SkylaLog
import kotlin.math.roundToInt
import com.skyla.assistant.core.Net
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.components.HudBackground
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import com.skyla.assistant.voice.SkylaVoice
import com.skyla.assistant.voice.VoiceCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SkylaTheme { SettingsScreen { finish() } } }
    }
}

fun openAssistantSettings(ctx: Context) {
    val intents = listOf(
        Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
        Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"),
        Intent(Settings.ACTION_SETTINGS)
    )
    for (i in intents) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Throwable) {
        }
    }
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Sky.Panel.copy(alpha = 0.88f))
            .border(1.dp, Brush.horizontalGradient(listOf(Sky.Violet.copy(alpha = 0.6f), Sky.Cyan.copy(alpha = 0.35f))), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Text(title, fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Sky.Cyan, letterSpacing = 2.5.sp)
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
fun ToggleRow(title: String, desc: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Sky.Text)
            if (desc.isNotBlank()) Text(desc, fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
        }
        Switch(
            value, onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Sky.Violet, uncheckedTrackColor = Sky.PanelHi)
        )
    }
}

@Composable
fun SkyButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.horizontalGradient(listOf(Sky.Violet, Sky.Cyan)))
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text.uppercase(), fontFamily = Sky.Orbitron, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, letterSpacing = 1.sp)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Sky.Violet.copy(alpha = 0.35f) else Sky.PanelHi)
            .border(1.dp, if (selected) Sky.Cyan else Sky.Violet.copy(alpha = 0.3f), RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (selected) Sky.Text else Sky.TextDim)
    }
}

@Composable
fun skyFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Sky.Cyan,
    unfocusedBorderColor = Sky.Violet.copy(alpha = 0.5f),
    focusedTextColor = Sky.Text,
    unfocusedTextColor = Sky.Text,
    cursorColor = Sky.Cyan,
    focusedLabelColor = Sky.Cyan,
    unfocusedLabelColor = Sky.TextDim
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var wake by remember { mutableStateOf(Prefs.wakeEnabled) }
    var skylaLock by remember { mutableStateOf(Prefs.skylaLock) }
    var sens by remember { mutableFloatStateOf(Prefs.wakeSensitivity) }
    var voiceId by remember { mutableStateOf(Prefs.voiceId) }
    var speed by remember { mutableFloatStateOf(Prefs.voiceSpeed) }
    var pitch by remember { mutableFloatStateOf(Prefs.voicePitch) }
    var speech by remember { mutableStateOf(Prefs.speechMode) }
    var ownerVoice by remember { mutableStateOf(Prefs.ownerVoiceEnabled) }
    var aiOn by remember { mutableStateOf(Prefs.aiEnabled) }
    var provider by remember { mutableStateOf(Prefs.aiProvider) }
    var baseUrl by remember { mutableStateOf(Prefs.aiBaseUrl) }
    var model by remember { mutableStateOf(Prefs.aiModel) }
    var key by remember(baseUrl) { mutableStateOf("") }
    var keySaved by remember(baseUrl) { mutableStateOf(Prefs.hasKey(baseUrl.trimEnd('/'))) }
    var shareScreen by remember(baseUrl) { mutableStateOf(Prefs.shareScreen) }
    var savingKey by remember { mutableStateOf(false) }
    var testResult by remember(baseUrl) { mutableStateOf("") }

    fun saveKey(value: String) {
        if (savingKey) return
        val endpoint = baseUrl.trimEnd('/')
        if (value.isNotBlank() && !ProviderEndpoint.valid(endpoint)) {
            testResult = "Use an HTTPS base URL without credentials, query or fragment."
            return
        }
        savingKey = true
        AppAgent.stop()
        scope.launch {
            val saved = withContext(Dispatchers.IO) { Prefs.saveKey(endpoint, value) }
            savingKey = false
            if (endpoint != Prefs.aiBaseUrl) return@launch
            keySaved = Prefs.hasKey(endpoint)
            if (saved) key = ""
            testResult = when {
                !saved -> "Key storage failed. Check your device and try again."
                value.isBlank() -> "Key removed."
                else -> "Key saved on this device."
            }
        }
    }
    var name by remember { mutableStateOf(Prefs.userName) }
    var city by remember { mutableStateOf(Prefs.homeCity) }
    var hud by remember { mutableStateOf(Prefs.hudIcons) }
    var overlay by remember { mutableStateOf(Prefs.overlayEnabled) }
    var haptics by remember { mutableStateOf(Prefs.haptics) }
    var wallMsg by remember { mutableStateOf("") }
    val progress = remember { mutableStateMapOf<String, Float>() }
    var refresh by remember { mutableStateOf(0) }
    var waitSec by remember { mutableFloatStateOf(Prefs.listenWaitSec.toFloat()) }
    var pauseMs by remember { mutableFloatStateOf(Prefs.endPauseMs.toFloat()) }
    var screenOff by remember { mutableStateOf(Prefs.wakeLockEnabled) }
    val logs by SkylaLog.entries.collectAsState()

    Box(Modifier.fillMaxSize()) {
        HudBackground()
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Sky.Text) }
                Column {
                    Text("SKYLA SETTINGS", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Sky.Text, letterSpacing = 3.sp)
                    Text("CORE CONFIGURATION", fontFamily = Sky.Orbitron, fontSize = 9.sp, color = Sky.Cyan, letterSpacing = 2.sp)
                }
            }

            Section("ZERO ARMOUR") {
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    var useBluetooth by remember { mutableStateOf(com.skyla.assistant.core.ArmourAudio.enabled(ctx)) }
                    ToggleRow("Bluetooth mic and speaker", "Use the only connected call headset for Android assistant requests, including phone gestures. For voice matching, see Bluetooth voice under Admin.", useBluetooth) {
                        useBluetooth = it
                        com.skyla.assistant.core.ArmourAudio.enable(ctx, it)
                    }
                }
                var shareStatus by remember { mutableStateOf(com.skyla.assistant.core.Armour.enabled(ctx)) }
                ToggleRow("Share status replies", "Post time, date and phone battery replies as notifications for Da Fit. Applies to all command sources. Enable Skyla in Da Fit to forward them.", shareStatus) {
                    shareStatus = it
                    com.skyla.assistant.core.Armour.enable(ctx, it)
                }
                SkyButton("Send test notification") {
                    android.widget.Toast.makeText(ctx, com.skyla.assistant.core.Armour.test(ctx), android.widget.Toast.LENGTH_LONG).show()
                }
            }

            Section("LOCK SCREEN") {
                ToggleRow("Skyla lock screen", "Her reactor screen covers your lock screen. Swipe up or tap UNLOCK, then your fingerprint, face or PIN opens the phone as usual.", skylaLock) {
                    skylaLock = it
                    Prefs.skylaLock = it
                    if (!it) com.skyla.assistant.ui.LockHud.closeAll()
                }
                if (skylaLock && !android.provider.Settings.canDrawOverlays(ctx)) {
                    Text("Android needs \"display over other apps\" to let this screen open by itself.", fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
                    Spacer(Modifier.height(6.dp))
                    SkyButton("Allow it") {
                        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))) }
                    }
                }
                var lockNotes by remember { mutableStateOf(Prefs.lockNotes) }
                ToggleRow("Show who's new", "Shows app names and a count on the lock screen, never the message text.", lockNotes) { lockNotes = it; Prefs.lockNotes = it }
            }

            VoiceAdmin(ownerVoice) { ownerVoice = it }

            Section("WAKE WORD") {
                ToggleRow("Listen for \"Skyla\"", "Just say her name. \"Skyla\" works too.", wake) {
                    wake = it
                    Prefs.wakeEnabled = it
                    SkylaService.send(ctx, SkylaService.ACTION_REFRESH)
                }
                Spacer(Modifier.height(6.dp))
                var also by remember { mutableStateOf(Prefs.wakeName) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Skyla", also != "jaan") { also = "skyla"; Prefs.wakeName = "skyla" }
                    Chip("Skyla or Meri Jaan", also == "jaan") { also = "jaan"; Prefs.wakeName = "jaan" }
                }
                Spacer(Modifier.height(6.dp))
                Text("Sensitivity", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
                Slider(
                    sens, { sens = it }, onValueChangeFinished = { Prefs.wakeSensitivity = sens },
                    colors = SliderDefaults.colors(thumbColor = Sky.Cyan, activeTrackColor = Sky.Violet, inactiveTrackColor = Sky.PanelHi)
                )
                Row(Modifier.fillMaxWidth()) {
                    Text("Fewer false alarms", fontFamily = Sky.Rajdhani, fontSize = 13.sp, color = Sky.TextDim, modifier = Modifier.weight(1f))
                    Text("Hears you easier", fontFamily = Sky.Rajdhani, fontSize = 13.sp, color = Sky.TextDim)
                }
                var twice by remember { mutableStateOf(Prefs.wakeDoubleCheck) }
                ToggleRow("Double-check my name", "I listen to the last two seconds again before I react, so other talk wakes me less. If I miss you, call me again and I'll answer.", twice) { twice = it; Prefs.wakeDoubleCheck = it }
            }

            Section("CONVERSATION") {
                var talk by remember { mutableStateOf(Prefs.keepTalking) }
                var askCall by remember { mutableStateOf(Prefs.confirmCalls) }
                var over by remember { mutableStateOf(Prefs.talkOver) }
                var yes by remember { mutableStateOf(Prefs.wakeReply) }
                ToggleRow("Interrupt me", "Say \"Skyla\" while I'm talking and I'll stop and listen.", over) { over = it; Prefs.talkOver = it }
                ToggleRow("Say \"Yes?\" when called", "Off is faster: I beep and listen straight away.", yes) { yes = it; Prefs.wakeReply = it }
                ToggleRow("Keep talking", "After each answer I keep listening until you say thanks, go quiet or open an app.", talk) { talk = it; Prefs.keepTalking = it }
                var urdu by remember { mutableStateOf(Prefs.romanUrdu) }
                ToggleRow("Roman Urdu commands", "Skyla has a second ear trained for Urdu. Say things like \"ammi ko call karo\", \"torch on karo\" or \"whatsapp kholo\". Choose my language under Urdu replies.", urdu) { urdu = it; Prefs.romanUrdu = it }
                ToggleRow("Ask before calling", "Off: I call straight away when I'm sure of the name. I always check when I'm not.", askCall) { askCall = it; Prefs.confirmCalls = it }
            }

            Section("CLASSES AND DEADLINES") { ClassPlanner() }

            Section("URDU REPLIES") { UrduTalk() }

            if (com.skyla.assistant.core.Models.small(ctx)) Section("DOWNLOADS") { PackSettings() }

            Section("SAFETY AND CALLS") { SafetySettings() }

            Section("STUDY AND AMMI REPORT") { StudyGuardSettings() }

            Section("PARTY AND BILLS") { FunSettings() }

            Section("DAILY LIFE") { DailyLife() }

            Section("AMMI ABBU MODE") { CareSettings() }

            Section("THEMES AND EXTRAS") { Extras() }

            Section("ROUTINES") { RoutineMaker() }

            Section("ECO MODE") { SaverChoice() }

            Section("WHATSAPP") {
                var mode by remember { mutableStateOf(Prefs.announceChats) }
                var groups by remember { mutableStateOf(Prefs.announceGroups) }
                var locked by remember { mutableStateOf(Prefs.announceLocked) }
                Text("Read new messages aloud", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Sky.Text)
                Text("I read it, ask if you want to reply, and check with you before sending. Say \"read my WhatsApp\" any time. Muted chats and Do Not Disturb stay quiet.", fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((id, label) in listOf("off" to "Off", "headphones" to "Headphones or Bluetooth", "always" to "Always")) Chip(label, mode == id) {
                        mode = id
                        Prefs.announceChats = id
                    }
                }
                ToggleRow("Group chats too", "Off: groups are only read when you ask.", groups) { groups = it; Prefs.announceGroups = it }
                ToggleRow("Read while locked", "Only over headphones or Bluetooth. Replying still needs an unlock.", locked) { locked = it; Prefs.announceLocked = it }
                if (!com.skyla.assistant.access.SkylaNotificationListener.isEnabled(ctx)) SkyButton("Allow notification access") {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }

            Section("NAMES") {
                NameTrainer()
            }

            Section("TEACH MY VOICE") {
                Text("Read 60 short Roman Urdu commands so my Urdu ear can be trained on how you talk. About five minutes.", fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
                Spacer(Modifier.height(8.dp))
                SkyButton("Start recording") { ctx.startActivity(Intent(ctx, VoiceLabActivity::class.java)) }
            }

            Section("LISTENING") {
                Text("Wait for me to start talking: ${waitSec.roundToInt()} s", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
                Slider(
                    waitSec, { waitSec = it }, valueRange = 4f..15f, steps = 10, onValueChangeFinished = { Prefs.listenWaitSec = waitSec.roundToInt() },
                    colors = SliderDefaults.colors(thumbColor = Sky.Cyan, activeTrackColor = Sky.Violet, inactiveTrackColor = Sky.PanelHi)
                )
                Text("Pause before I answer: ${"%.1f".format(pauseMs / 1000f)} s", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
                Slider(
                    pauseMs, { pauseMs = it }, valueRange = 400f..2500f, onValueChangeFinished = { Prefs.endPauseMs = pauseMs.roundToInt() },
                    colors = SliderDefaults.colors(thumbColor = Sky.Cyan, activeTrackColor = Sky.Violet, inactiveTrackColor = Sky.PanelHi)
                )
                Text("Complete commands finish faster. This pause gives you time for dictation and follow-up answers.", fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
                Spacer(Modifier.height(6.dp))
                ToggleRow("Listen with the screen off", "Keeps my ears awake when the phone is locked or the screen is off. Uses a little more battery.", screenOff) {
                    screenOff = it
                    Prefs.wakeLockEnabled = it
                    SkylaService.send(ctx, SkylaService.ACTION_REFRESH)
                }
            }

            Section("DIGITAL ASSISTANT") {
                Text(
                    if (SkylaVoiceService.isDefault(ctx)) "Skyla is your phone's digital assistant. Swipe up from a bottom corner, long-press Home, or use the side key if it's set to Digital assistant."
                    else "Make me the phone's digital assistant so the assist gesture, the side key and the lock screen open me instantly.",
                    fontFamily = Sky.Rajdhani, fontSize = 15.sp, color = Sky.TextDim
                )
                Spacer(Modifier.height(8.dp))
                SkyButton("Choose digital assistant") { openAssistantSettings(ctx) }
            }

            Section("VOICE") {
                VoiceCatalog.voices.forEach { v ->
                    val ready = refresh >= 0 && VoiceCatalog.isReady(ctx, v)
                    val p = progress[v.id]
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (voiceId == v.id) Sky.Violet.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable(enabled = ready) {
                                voiceId = v.id
                                Prefs.voiceId = v.id
                                SkylaVoice.reload(ctx)
                                SkylaVoice.speak(ctx, "Hi! This is how I sound now. Do you like it?")
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(v.name + if (voiceId == v.id) "  • ACTIVE" else "", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = if (voiceId == v.id) Sky.Cyan else Sky.Text)
                            Text(v.vibe, fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
                            if (p != null && p < 1f) {
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth(), color = Sky.Cyan, trackColor = Sky.PanelHi)
                            }
                        }
                        if (!ready && p == null) {
                            SkyButton("Get ${v.sizeMb}MB") {
                                if (!Net.isOnline(ctx)) {
                                    testResult = "Connect to the internet to download voices."
                                    return@SkyButton
                                }
                                progress[v.id] = 0f
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) {
                                        try {
                                            val dir = VoiceCatalog.dir(ctx, v.id)
                                            dir.mkdirs()
                                            Net.download(VoiceCatalog.tokensUrl(v.id), VoiceCatalog.tokensFile(ctx, v.id)) {}
                                            Net.download(VoiceCatalog.modelUrl(v.id), VoiceCatalog.modelFile(ctx, v.id)) { f -> progress[v.id] = f }
                                            true
                                        } catch (_: Throwable) {
                                            false
                                        }
                                    }
                                    progress.remove(v.id)
                                    refresh++
                                    if (!ok) testResult = "Download failed. Try again on a good connection."
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Speed ${"%.2f".format(speed)}x", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
                Slider(
                    speed, { speed = it }, valueRange = 0.8f..1.4f, onValueChangeFinished = { Prefs.voiceSpeed = speed },
                    colors = SliderDefaults.colors(thumbColor = Sky.Cyan, activeTrackColor = Sky.Violet, inactiveTrackColor = Sky.PanelHi)
                )
                Text("Pitch ${"%.2f".format(pitch)}", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
                Slider(
                    pitch, { pitch = it }, valueRange = 0.9f..1.25f, onValueChangeFinished = { Prefs.voicePitch = pitch },
                    colors = SliderDefaults.colors(thumbColor = Sky.Cyan, activeTrackColor = Sky.Violet, inactiveTrackColor = Sky.PanelHi)
                )
                SkyButton("Test voice") { SkylaVoice.speak(ctx, "Hey${if (Prefs.userName.isNotBlank()) " " + Prefs.userName else ""}! I'm Skyla, and I'm so ready to run this phone!") }
            }

            if (!ownerVoice) Section("SPEECH RECOGNITION") {
                Text("How I understand you", fontFamily = Sky.Rajdhani, fontSize = 15.sp, color = Sky.TextDim)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Skyla engine", speech == "offline") { speech = "offline"; Prefs.speechMode = "offline" }
                    Chip("Google when online", speech == "auto") { speech = "auto"; Prefs.speechMode = "auto" }
                    Chip("Google always", speech == "google") { speech = "google"; Prefs.speechMode = "google" }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Skyla engine recognizes speech on this phone. Google recognition may send audio off device. Online answers and web searches can send your request separately.",
                    fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim
                )
            }

            Section("ONLINE BRAIN (AI)") {
                ToggleRow("Smart answers when online", "Sends requests, recent AI conversation, time and battery level to the selected provider.", aiOn) {
                    aiOn = it
                    Prefs.aiEnabled = it
                    if (!it) AppAgent.stop()
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Gemini (free)", provider == "gemini") {
                        provider = "gemini"; Prefs.aiProvider = provider
                        AppAgent.stop()
                        baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai"; Prefs.aiBaseUrl = baseUrl
                        testResult = ""
                        model = "gemini-flash-latest"; Prefs.aiModel = model
                    }
                    Chip("Groq (free)", provider == "groq") {
                        provider = "groq"; Prefs.aiProvider = provider
                        AppAgent.stop()
                        baseUrl = "https://api.groq.com/openai/v1"; Prefs.aiBaseUrl = baseUrl
                        testResult = ""
                        model = "llama-3.3-70b-versatile"; Prefs.aiModel = model
                    }
                    Chip("OpenRouter", provider == "openrouter") {
                        provider = "openrouter"; Prefs.aiProvider = provider
                        AppAgent.stop()
                        baseUrl = "https://openrouter.ai/api/v1"; Prefs.aiBaseUrl = baseUrl
                        testResult = ""
                        model = "openrouter/auto"; Prefs.aiModel = model
                    }
                    Chip("Custom", provider == "custom") { provider = "custom"; Prefs.aiProvider = provider }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(key, { key = it }, enabled = !savingKey,
                    label = { Text(if (keySaved) "Key saved · enter replacement" else "API key") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(), colors = skyFieldColors())
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkyButton(if (savingKey) "Saving…" else "Save key") {
                        if (key.isNotBlank()) saveKey(key.trim()) else testResult = "Enter a key first."
                    }
                    if (keySaved) SkyButton("Remove key") { saveKey("") }
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(model, { model = it; Prefs.aiModel = it }, label = { Text("Model") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = skyFieldColors())
                if (provider == "custom") {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(baseUrl, {
                        AppAgent.stop()
                        baseUrl = it.trim()
                        Prefs.aiBaseUrl = baseUrl
                    }, label = { Text("HTTPS base URL (OpenAI-compatible)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), colors = skyFieldColors())
                }
                Spacer(Modifier.height(8.dp))
                ToggleRow("Share screen text for in-app tasks",
                    "During tasks you request, send visible text (including private messages), app identity, goal and steps to ${baseUrl.trimEnd('/')}. Off by default for each provider.",
                    shareScreen) {
                    if (!it || ProviderEndpoint.valid(Prefs.aiBaseUrl)) {
                        shareScreen = it
                        Prefs.shareScreen = it
                        if (!it) AppAgent.stop()
                    } else testResult = "Enter a valid HTTPS provider URL first."
                }
                Spacer(Modifier.height(8.dp))
                var quickAi by remember { mutableStateOf(Prefs.fastAnswers) }
                if (provider == "gemini") ToggleRow("Fast answers", "Ask Google's quickest model first. Off: your chosen model first, a little smarter and slower.", quickAi) { quickAi = it; Prefs.fastAnswers = it }
                var liveOn by remember { mutableStateOf(Prefs.liveTalk) }
                var liveCall by remember { mutableStateOf(Prefs.liveOnWake) }
                var liveVoice by remember { mutableStateOf(Prefs.liveVoice) }
                ToggleRow("Live talk", "A real voice conversation you can interrupt. Say \"Skyla, live\" or \"baat karo\". While it's on, your microphone sound goes to Google with your own Gemini key. It stops when you say bye, lock the phone or go quiet.", liveOn) {
                    liveOn = it
                    Prefs.liveTalk = it
                }
                if (liveOn) {
                    ToggleRow("Go live when I say Skyla", "Every call opens Live talk when you're online. Commands then go through Google too.", liveCall) { liveCall = it; Prefs.liveOnWake = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (v in listOf("Leda", "Aoede", "Kore", "Zephyr")) Chip(v, liveVoice == v) { liveVoice = v; Prefs.liveVoice = v }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SkyButton("Test brain") {
                        when {
                            !aiOn -> testResult = "Enable smart answers first."
                            savingKey || key.isNotBlank() -> testResult = "Save the key first."
                            else -> {
                                testResult = "Testing..."
                                scope.launch {
                                    testResult = withContext(Dispatchers.IO) { OnlineBrain.test(ctx) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    SkyButton("Get free key") {
                        val url = when (provider) {
                            "groq" -> "https://console.groq.com/keys"
                            "openrouter" -> "https://openrouter.ai/keys"
                            else -> "https://aistudio.google.com/apikey"
                        }
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                }
                if (testResult.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(testResult, fontFamily = Sky.Rajdhani, fontSize = 15.sp, color = Sky.Pink)
                }
            }

            Section("ABOUT YOU") {
                OutlinedTextField(name, { name = it; Prefs.userName = it }, label = { Text("What should I call you?") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = skyFieldColors())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(city, { city = it; Prefs.homeCity = it }, label = { Text("Home city (weather)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), colors = skyFieldColors())
            }

            Section("LOOK & FEEL") {
                ToggleRow("HUD icons", "Tint every app icon in my colors. Off shows original icons.", hud) { hud = it; Prefs.hudIcons = it }
                ToggleRow("Floating HUD over apps", "Shows me at the top of the screen when you call me inside apps.", overlay) { overlay = it; Prefs.overlayEnabled = it }
                ToggleRow("Haptic pulse on wake", "", haptics) { haptics = it; Prefs.haptics = it }
                Text("Skyla always asks before sending a message. Say yes to confirm.",
                    fontFamily = Sky.Rajdhani, fontSize = 15.sp, color = Sky.Ice)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SkyButton("Apply Skyla wallpaper") {
                        wallMsg = "Applying..."
                        thread {
                            val ok = WallpaperMaker.apply(ctx)
                            wallMsg = if (ok) "Wallpaper applied to home and lock screen!" else "Couldn't set the wallpaper."
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    SkyButton("Unhide apps") { Prefs.hiddenApps = emptySet() }
                }
                if (wallMsg.isNotBlank()) Text(wallMsg, fontFamily = Sky.Rajdhani, fontSize = 15.sp, color = Sky.Cyan)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Tip: For the full makeover, open Samsung's Theme Park (Galaxy Store) and set the quick panel and keyboard to violet #A855F7 and cyan #22D3EE to match me.",
                    fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim
                )
            }

            Section("ACTIVITY LOG") {
                Text("Command types, timings and errors. Review the log before sharing it.", fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
                var logWords by remember { mutableStateOf(Prefs.logWords) }
                ToggleRow("Include what was said", "Off by default. Adds the words both ears heard and my replies, so mistakes can be traced. They stay on the phone until you copy the log.", logWords) {
                    logWords = it
                    Prefs.logWords = it
                    if (!it) SkylaLog.forgetWords()
                }
                Spacer(Modifier.height(8.dp))
                Row {
                    SkyButton("Copy log") {
                        val cm = ctx.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("Skyla log", SkylaLog.dump()))
                        testResult = "Log copied!"
                    }
                    Spacer(Modifier.width(10.dp))
                    SkyButton("Clear") { SkylaLog.clear() }
                }
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF02060C))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    if (logs.isEmpty()) Text("Nothing yet. Talk to me and come back!", fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
                    logs.takeLast(60).reversed().forEach { e ->
                        Text(
                            SkylaLog.format(e),
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = when (e.tag) {
                                "ERROR", "ENGINE", "AI", "STT" -> if (e.text.contains("Exception") || e.text.contains("error")) Sky.Pink else Sky.Text
                                "HEARD" -> Sky.Cyan
                                "SAY" -> Sky.Violet
                                else -> Sky.TextDim
                            }
                        )
                    }
                }
            }

            Section("SYSTEM") {
                Row {
                    SkyButton("Permissions & setup") {
                        ctx.startActivity(Intent(ctx, SetupActivity::class.java).putExtra("force", true))
                    }
                    Spacer(Modifier.width(10.dp))
                    SkyButton("Restart core") {
                        SkylaService.send(ctx, SkylaService.ACTION_STOP)
                        scope.launch {
                            kotlinx.coroutines.delay(800)
                            SkylaService.send(ctx, SkylaService.ACTION_START)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Skyla 1.0. Offline speech by sherpa-onnx (Apache 2.0) with Piper voices. Fonts: Orbitron and Rajdhani (SIL OFL). Weather by Open-Meteo.",
                    fontFamily = Sky.Rajdhani, fontSize = 13.sp, color = Sky.TextDim
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
