package com.skyla.assistant.ui

import android.Manifest
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.skyla.assistant.access.SkylaAccessibilityService
import com.skyla.assistant.access.SkylaNotificationListener
import com.skyla.assistant.assist.SkylaVoiceService
import com.skyla.assistant.core.Mode
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.components.CoreOrb
import com.skyla.assistant.ui.components.HudBackground
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import kotlin.concurrent.thread

class SetupActivity : ComponentActivity() {
    private val tick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Prefs.setupDone && !intent.getBooleanExtra("force", false)) {
            startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }
        enableEdgeToEdge()
        setContent { SkylaTheme { SetupScreen(tick.intValue) { finishSetup() } } }
    }

    override fun onResume() {
        super.onResume()
        tick.intValue++
    }

    private fun finishSetup() {
        val first = !Prefs.setupDone
        Prefs.setupDone = true
        SkylaService.send(this, if (first) SkylaService.ACTION_INTRO else SkylaService.ACTION_START)
        startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }
}

data class SetupItem(
    val title: String,
    val desc: String,
    val required: Boolean,
    val granted: Boolean,
    val button: String,
    val action: () -> Unit
)

fun hasPerm(ctx: Context, p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

fun isDefaultHome(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT >= 29) {
        val rm = ctx.getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) return rm.isRoleHeld(RoleManager.ROLE_HOME)
    }
    val r = ctx.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
    return r?.activityInfo?.packageName == ctx.packageName
}

@Composable
fun SetupScreen(tick: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var wallpaperDone by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(Prefs.userName) }
    var city by remember { mutableStateOf(Prefs.homeCity) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }

    fun open(intent: Intent) {
        try {
            ctx.startActivity(intent)
        } catch (_: Throwable) {
            ctx.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    val pkgUri = Uri.parse("package:" + ctx.packageName)
    val phonePerms = buildList {
        add(Manifest.permission.READ_CONTACTS)
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.SEND_SMS)
        add(Manifest.permission.READ_SMS)
        add(Manifest.permission.READ_PHONE_STATE)
        if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
    }
    val musicPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

    val items = remember(tick, refresh, wallpaperDone) {
        val pm = ctx.getSystemService(PowerManager::class.java)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        listOf(
            SetupItem("Microphone", "Wake detection and Skyla speech recognition run on this phone. Google recognition may send audio off device. Online answers and searches can send request text.", true,
                hasPerm(ctx, Manifest.permission.RECORD_AUDIO), "Allow") { permLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) },
            SetupItem("Notifications", "Lets me show reminders and stay running in the background.", true,
                Build.VERSION.SDK_INT < 33 || hasPerm(ctx, Manifest.permission.POST_NOTIFICATIONS), "Allow") {
                if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            },
            SetupItem("Calls, texts & contacts", "So I can call people, send and read texts, and find your contacts by name.", false,
                phonePerms.all { hasPerm(ctx, it) }, "Allow") { permLauncher.launch(phonePerms.toTypedArray()) },
            SetupItem("Skyla Control (Accessibility)", "Lets Skyla read screen text, tap, type, scroll, change settings and lock the phone at your request. In-app AI tasks can send visible text, including messages, to your provider only if you also enable screen sharing in Settings.", false,
                SkylaAccessibilityService.isEnabled(ctx), "Turn on") { open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            SetupItem("Allow restricted settings", "Samsung blocks accessibility for apps installed from an APK. Open my App info, tap the three dots at the top right, then \"Allow restricted settings\". Then come back and turn on Skyla Control.", false,
                SkylaAccessibilityService.isEnabled(ctx), "App info") { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)) },
            SetupItem("Display over other apps", "Shows my floating HUD when you call me inside other apps, and lets me open apps for you.", false,
                Settings.canDrawOverlays(ctx), "Allow") { open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri)) },
            SetupItem("Notification access", "So I can read your notifications out loud and tell you what song is playing.", false,
                SkylaNotificationListener.isEnabled(ctx), "Allow") { open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            SetupItem("Do Not Disturb access", "For silent mode, focus mode and good night routines.", false,
                nm?.isNotificationPolicyAccessGranted == true, "Allow") { open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) },
            SetupItem("Modify system settings", "So I can change brightness and screen rotation.", false,
                Settings.System.canWrite(ctx), "Allow") { open(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri)) },
            SetupItem("Battery: Unrestricted", "Samsung puts apps to sleep. This keeps me awake so \"Skyla\" always works.", true,
                pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true, "Allow") {
                open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkgUri))
            },
            SetupItem("Location (for weather)", "Optional. Lets me check the weather where you are.", false,
                hasPerm(ctx, Manifest.permission.ACCESS_COARSE_LOCATION), "Allow") { permLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)) },
            SetupItem("Music on your phone", "Optional. Lets me play songs saved on your phone offline.", false,
                hasPerm(ctx, musicPerm), "Allow") { permLauncher.launch(arrayOf(musicPerm)) },
            SetupItem("Make Skyla your Home screen", "The full makeover: my HUD replaces your home screen, app drawer and icons.", false,
                isDefaultHome(ctx), "Set") {
                if (Build.VERSION.SDK_INT >= 29) {
                    val rm = ctx.getSystemService(RoleManager::class.java)
                    if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME))
                    else open(Intent(Settings.ACTION_HOME_SETTINGS))
                } else open(Intent(Settings.ACTION_HOME_SETTINGS))
            },
            SetupItem("Make Skyla your digital assistant", "Lets the assist gesture (swipe up from a bottom corner), long-press Home, the side key and the lock screen open me instantly. Pick Skyla under Digital assistant app.", false,
                SkylaVoiceService.isDefault(ctx), "Choose") { openAssistantSettings(ctx) },
            SetupItem("Skyla wallpaper", "Puts my HUD wallpaper on your home and lock screen.", false,
                wallpaperDone, "Apply") {
                thread {
                    WallpaperMaker.apply(ctx)
                    wallpaperDone = true
                }
            }
        )
    }

    Box(Modifier.fillMaxSize()) {
        HudBackground()
        LazyColumn(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CoreOrb(Mode.WAKE, size = 150.dp)
                    Spacer(Modifier.height(8.dp))
                    Text("SKYLA", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = 34.sp, color = Sky.Text, letterSpacing = 8.sp)
                    Text("SYSTEM SETUP", fontFamily = Sky.Orbitron, fontSize = 11.sp, color = Sky.Cyan, letterSpacing = 4.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Hiii! Give me these powers and I'll run your whole phone. Required ones are marked.",
                        fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Medium, fontSize = 17.sp, color = Sky.TextDim, textAlign = TextAlign.Center
                    )
                }
            }
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Sky.Panel.copy(alpha = 0.85f))
                        .border(1.dp, Sky.Violet.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                        .padding(14.dp)
                ) {
                    Text("ABOUT YOU", fontFamily = Sky.Orbitron, fontSize = 12.sp, color = Sky.Cyan, letterSpacing = 2.sp)
                    Spacer(Modifier.height(8.dp))
                    SkyField(name, "What should I call you?") { name = it; Prefs.userName = it }
                    Spacer(Modifier.height(8.dp))
                    SkyField(city, "Your city (for weather)") { city = it; Prefs.homeCity = it }
                }
            }
            if (com.skyla.assistant.core.Models.small(ctx)) item {
                Section("DOWNLOADS") { PackSettings() }
            }
            items(items) { SetupCard(it) }
            item {
                val micOk = hasPerm(ctx, Manifest.permission.RECORD_AUDIO)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp)
                        .clip(RoundedCornerShape(30.dp))
                        .background(if (micOk) Brush.horizontalGradient(listOf(Sky.Violet, Sky.Cyan)) else Brush.horizontalGradient(listOf(Sky.Panel, Sky.Panel)))
                        .clickable(enabled = micOk) { onDone() }
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (micOk) (if (Prefs.setupDone) "BACK TO SKYLA" else "LAUNCH SKYLA") else "ALLOW MICROPHONE TO CONTINUE",
                        fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        color = if (micOk) Color.White else Sky.TextDim, letterSpacing = 2.sp
                    )
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
fun SkyField(value: String, label: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, fontFamily = Sky.Rajdhani) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Sky.Cyan,
            unfocusedBorderColor = Sky.Violet.copy(alpha = 0.5f),
            focusedTextColor = Sky.Text,
            unfocusedTextColor = Sky.Text,
            cursorColor = Sky.Cyan,
            focusedLabelColor = Sky.Cyan,
            unfocusedLabelColor = Sky.TextDim
        )
    )
}

@Composable
fun SetupCard(item: SetupItem) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Sky.Panel.copy(alpha = 0.85f))
            .border(1.dp, if (item.granted) Sky.Good.copy(alpha = 0.5f) else Sky.Violet.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.title, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Sky.Text)
                if (item.required) {
                    Spacer(Modifier.width(8.dp))
                    Text("REQUIRED", fontFamily = Sky.Orbitron, fontSize = 8.sp, color = Sky.Pink, letterSpacing = 1.sp)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(item.desc, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Sky.TextDim, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(10.dp))
        if (item.granted) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(Sky.Good.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, null, tint = Sky.Good)
            }
        } else {
            Box(
                Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Brush.horizontalGradient(listOf(Sky.Violet, Sky.Cyan)))
                    .clickable { item.action() }
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(item.button.uppercase(), fontFamily = Sky.Orbitron, fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}
