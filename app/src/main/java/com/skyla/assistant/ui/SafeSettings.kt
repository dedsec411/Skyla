package com.skyla.assistant.ui

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.skyla.assistant.access.FocusGuard
import com.skyla.assistant.access.SkylaNotificationListener
import com.skyla.assistant.actions.DayBook
import com.skyla.assistant.actions.HushAlarms
import com.skyla.assistant.actions.PlannerAlarms
import com.skyla.assistant.brain.Hush
import com.skyla.assistant.brain.PowerCuts
import com.skyla.assistant.core.ModelFetch
import com.skyla.assistant.core.Models
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.theme.Sky
import java.util.Calendar

@Composable
private fun Small(text: String) = Text(text, fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)

@Composable
private fun Head(text: String) = Text(text, Modifier.padding(top = 10.dp), fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SafetySettings() {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var guard by remember { mutableStateOf(Prefs.scamGuard) }
    var calls by remember { mutableStateOf(Prefs.callHelp) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val reads = remember(tick) { SkylaNotificationListener.isEnabled(ctx) }
    val answers = remember(tick) { hasPerm(ctx, Manifest.permission.ANSWER_PHONE_CALLS) }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    fun access() = runCatching { ctx.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
    ToggleRow("Fraud guard", "Warns you when an SMS or WhatsApp message looks like a scam. Messages are checked on this phone and never sent or saved. It can miss some, so never share a code.", guard) {
        if (it && !reads) access() else {
            guard = it
            Prefs.scamGuard = it
        }
    }
    Head("Hands-free calls")
    Small("I say who is calling, then you say haan or nahi. Works with your phone app and WhatsApp.")
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, label) in listOf("off" to "Off", "headphones" to "With headphones", "always" to "Always")) Chip(label, calls == id) {
            if (id != "off" && !reads) access() else {
                calls = id
                Prefs.callHelp = id
                if (id != "off" && !answers) allow.launch(Manifest.permission.ANSWER_PHONE_CALLS)
            }
        }
    }
    if (calls != "off" && !answers) {
        Spacer(Modifier.height(8.dp))
        SkyButton("Allow answering calls") { allow.launch(Manifest.permission.ANSWER_PHONE_CALLS) }
    }
    if (!reads) {
        Spacer(Modifier.height(8.dp))
        Small("Both need notification access.")
        Spacer(Modifier.height(6.dp))
        SkyButton("Give notification access") { access() }
    }
    Head("Lost phone and guard")
    Small("Say \"Skyla, kahan ho?\" and I ring loudly, even on silent. Say \"Skyla, pehra do\" and put the phone down. If someone moves it or pulls the charger, I warn once, then sound a siren until you unlock. Nothing can stop someone from switching the phone off.")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyGuardSettings() {
    val ctx = LocalContext.current
    val all = remember { FocusGuard.tempting(ctx) }
    var chosen by remember { mutableStateOf(FocusGuard.blocked(ctx)) }
    var left by remember { mutableIntStateOf(FocusGuard.left()) }
    var weekly by remember { mutableStateOf(Prefs.ammiWeekly) }
    fun say(text: String) = SkylaService.send(ctx, SkylaService.ACTION_TEXT, text)
    Small("Say \"Skyla, 8 baje tak parhna hai\". If you open one of these apps, I close it and scold you. Needs accessibility access. Calls and messages always work.")
    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((pkg, label) in all) Chip(label, pkg in chosen) {
            chosen = if (pkg in chosen) chosen - pkg else chosen + pkg
            Prefs.focusApps = chosen.joinToString(",").ifEmpty { "none" }
        }
    }
    if (all.isEmpty()) Small("I found no games or social apps on this phone.")
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (left > 0) SkyButton("$left min left, stop") { say("focus khatam") } else {
            SkyButton("Study 45 min") { say("45 minute parhna hai") }
            SkyButton("2 hours") { say("2 ghante parhna hai") }
        }
    }
    Head("Ammi Report")
    Small("Your week on the phone as a report card, with ammi's remarks. Share it or hear it.")
    Spacer(Modifier.height(6.dp))
    SkyButton("Open Ammi Report") { ctx.startActivity(Intent(ctx, ReportActivity::class.java)) }
    ToggleRow("Remind me every Sunday", "At 8 pm.", weekly) {
        weekly = it
        Prefs.ammiWeekly = it
        PlannerAlarms.schedule(ctx)
    }
}

@Composable
fun FunSettings() {
    val ctx = LocalContext.current
    Small("Sach ya himmat, team quiz, bait bazi and roast battle. I host, you play. No internet needed.")
    Spacer(Modifier.height(6.dp))
    SkyButton("Open party mode") { ctx.startActivity(Intent(ctx, PartyActivity::class.java)) }
    Head("Bills")
    Small("Take a photo of a bill and I remind you before the last date. Say \"bill de diya\" when it's paid.")
    Spacer(Modifier.height(6.dp))
    SkyButton("Open bills") { ctx.startActivity(Intent(ctx, BillActivity::class.java)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HushSettings() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Prefs.namazHush) }
    var silent by remember { mutableStateOf(Prefs.hushSilent) }
    var minutes by remember { mutableIntStateOf(Prefs.hushMinutes) }
    var after by remember { mutableStateOf(Hush.read(Prefs.hushAfter)) }
    val place = remember { DayBook.place(ctx) }
    ToggleRow("Quiet phone at jamaat", "Goes quiet at your mosque's jamaat time and comes back by itself. Friday Zuhr stays quiet for an hour. Alarms still ring.", on) {
        if (it && place == null) return@ToggleRow
        on = it
        Prefs.namazHush = it
        PlannerAlarms.schedule(ctx)
    }
    if (place == null) Small("Set your home city under About you first.")
    if (!on || place == null) return
    val times = remember { com.skyla.assistant.brain.Namaz.day(place.first, place.second, Calendar.getInstance(), Prefs.asrHanafi).orEmpty().associate { it.name to it.at } }
    fun put(name: String, v: Int) {
        after = after + (name to v)
        Prefs.hushAfter = Hush.write(after)
        HushAlarms.refresh(ctx)
    }
    for (p in Hush.prayers) {
        val wait = after[p] ?: 0
        val at = times[p]?.let { Calendar.getInstance().apply { timeInMillis = it + wait.coerceAtLeast(0) * 60_000L } }
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (wait < 0) "$p, off" else "$p, ${at?.let { PowerCuts.clock(it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE)) } ?: ""}", Modifier.weight(1f), fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
            Chip("−5", false) { put(p, if (wait <= 0) -1 else (wait - 5).coerceAtLeast(0)) }
            Chip("+5", false) { put(p, if (wait < 0) 0 else (wait + 5).coerceAtMost(180)) }
        }
    }
    Head("For how long")
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in listOf(10, 15, 20, 30)) Chip("$m min", minutes == m) {
            minutes = m
            Prefs.hushMinutes = m
            HushAlarms.refresh(ctx)
        }
        Chip("Vibrate", !silent) {
            silent = false
            Prefs.hushSilent = false
        }
        Chip("Full silent", silent) {
            silent = true
            Prefs.hushSilent = true
            if (ctx.getSystemService(android.app.NotificationManager::class.java)?.isNotificationPolicyAccessGranted != true) runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
        }
    }
}

private val packNames = linkedMapOf(
    Models.URDU to ("Full Urdu ear" to "Understands any Urdu sentence, names and messages."),
    Models.ENGLISH to ("English ear" to "Understands English."),
    Models.VOICE to ("English voice" to "My own voice in English. Urdu already works."),
    Models.LOCK to ("Voice lock" to "Lets me answer only to you.")
)

@Composable
fun PackSettings() {
    val ctx = LocalContext.current
    val now by ModelFetch.state.collectAsState()
    var onData by remember { mutableStateOf(Prefs.fetchOnData) }
    val missing = remember(now.ready, now.running) { Models.missing(ctx) }
    fun get(p: List<String>) = ModelFetch.start(ctx, p, onData) { if (SkylaService.running) SkylaService.send(ctx, SkylaService.ACTION_EARS) }
    if (missing.isEmpty()) {
        Small("Everything is downloaded. It all works without internet now.")
        return
    }
    Small("This is the small install. Quick Urdu commands already work. Download the rest once and it works without internet.")
    for ((id, about) in packNames) {
        val have = id !in missing
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                Text("${about.first}, ${Models.size(ctx, id) / 1_000_000} MB", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
                Small(about.second)
            }
            if (have) Text("READY", fontFamily = Sky.Orbitron, fontSize = 10.sp, color = Sky.Good)
            else if (!now.running) SkyButton("Get") { get(listOf(id)) }
        }
    }
    if (now.running) {
        val part = if (now.total > 0) (now.done.toFloat() / now.total).coerceIn(0f, 1f) else 0f
        Small("${packNames[now.pack]?.first ?: ""}: ${now.done / 1_000_000} of ${now.total / 1_000_000} MB")
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).background(Sky.PanelHi)) {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(part).height(8.dp).background(Sky.Electric))
        }
        Spacer(Modifier.height(8.dp))
        SkyButton("Stop") { ModelFetch.halt() }
    } else {
        SkyButton("Get all, ${missing.sumOf { Models.size(ctx, it) } / 1_000_000} MB") { get(missing) }
    }
    if (now.note.isNotBlank()) Small(now.note)
    ToggleRow("Use mobile data too", "Off means Wi-Fi only.", onData) {
        onData = it
        Prefs.fetchOnData = it
    }
}
