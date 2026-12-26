package com.skyla.assistant.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.skyla.assistant.actions.Actions
import com.skyla.assistant.actions.DayBook
import com.skyla.assistant.actions.PlannerAlarms
import com.skyla.assistant.brain.Khata
import com.skyla.assistant.brain.Madad
import com.skyla.assistant.brain.Medicines
import com.skyla.assistant.brain.Planner
import com.skyla.assistant.brain.PowerCuts
import com.skyla.assistant.brain.RoutineBook
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.voice.SkylaVoice
import com.skyla.assistant.voice.UrduVoice
import java.util.Calendar

@Composable
private fun Hint(text: String) = Text(text, fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)

@Composable
private fun Label(text: String) = Text(text, Modifier.padding(top = 10.dp), fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)

@Composable
private fun Removable(title: String, detail: String, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Remove") { onRemove() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
            if (detail.isNotBlank()) Hint(detail)
        }
        Text("REMOVE", fontFamily = Sky.Orbitron, fontSize = 10.sp, color = Sky.Cyan)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClassPlanner() {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    var lead by remember { mutableIntStateOf(Prefs.classLead) }
    val lessons = remember(tick) { Planner.lessons }
    val dues = remember(tick) { Planner.open() }

    Hint("One per line. Classes: \"DAA Monday 9 to 10:30 C-12\". Deadlines: \"CN quiz Friday 10 am\" or \"DAA assignment 5 January\".")
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 10, label = { Text("Add classes or deadlines") }, colors = skyFieldColors())
    Spacer(Modifier.height(8.dp))
    SkyButton("Add") {
        val left = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.filterNot { Actions.plan(it) != null }
        note = if (left.isEmpty()) "Added." else "I couldn't read the lines still in the box. Each needs a day and a time."
        text = left.joinToString("\n")
        PlannerAlarms.schedule(ctx)
        tick++
    }
    if (note.isNotBlank()) Text(note, Modifier.padding(top = 6.dp), fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Sky.Cyan)
    Label("Remind me before class")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in listOf(0, 5, 10, 15, 30)) Chip(if (m == 0) "Off" else "$m min", lead == m) {
            lead = m
            Prefs.classLead = m
            PlannerAlarms.schedule(ctx)
        }
    }
    if (dues.isNotEmpty()) Label("Deadlines")
    for (d in dues) Removable(d.name, Planner.whenDue(d, Calendar.getInstance()).replaceFirstChar { it.uppercase() }) {
        Planner.remove(d)
        PlannerAlarms.schedule(ctx)
        tick++
    }
    for (day in 1..7) {
        val list = lessons.filter { it.day == day }
        if (list.isEmpty()) continue
        Label(Planner.dayName(day))
        for (l in list) Removable(l.name, Planner.time(l) + (l.room?.let { ", $it" } ?: "")) {
            Planner.remove(l)
            PlannerAlarms.schedule(ctx)
            tick++
        }
    }
}

@Composable
fun RoutineMaker() {
    var name by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    var brief by remember { mutableStateOf(Prefs.autoBrief) }
    val all = remember(tick) { RoutineBook.all }

    Hint("\"Good night\" and \"good morning\" are built in. Make your own: pick what you'll say, then list the commands.")
    Spacer(Modifier.height(6.dp))
    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("When I say, e.g. study time") }, colors = skyFieldColors())
    OutlinedTextField(steps, { steps = it }, Modifier.fillMaxWidth(), minLines = 2, maxLines = 8, label = { Text("Do these, one per line") }, colors = skyFieldColors())
    Spacer(Modifier.height(8.dp))
    SkyButton("Save routine") {
        val list = RoutineBook.steps(steps)
        val bad = RoutineBook.unclear(list)
        note = when {
            name.trim().length < 4 -> "Give it a longer name so I don't mix it up."
            com.skyla.assistant.brain.CommandParser.parse(com.skyla.assistant.brain.CommandParser.clean(name)).let { it != null && it !is com.skyla.assistant.brain.Cmd.RunRoutine } -> "That's already a command. Pick another name."
            list.isEmpty() -> "Add at least one command."
            bad != null -> "I don't understand \"$bad\". Try saying it another way."
            else -> {
                RoutineBook.put(name, list)
                name = ""
                steps = ""
                tick++
                "Saved. Just say it to run it."
            }
        }
    }
    if (note.isNotBlank()) Text(note, Modifier.padding(top = 6.dp), fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Sky.Cyan)
    for ((k, v) in all) Removable(k.replaceFirstChar { it.uppercase() }, v.joinToString(", ")) {
        RoutineBook.remove(k)
        tick++
    }
    ToggleRow("Morning briefing by itself", "Speaks the briefing the first time you unlock between 5 and 11 am.", brief) {
        brief = it
        Prefs.autoBrief = it
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UrduTalk() {
    val ctx = LocalContext.current
    var lang by remember { mutableStateOf(Prefs.replyLang) }
    var mood by remember { mutableStateOf(Prefs.urduMood) }
    var chosen by remember { mutableStateOf(Prefs.urduVoice) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { UrduVoice.start(ctx) { UrduVoice.refresh(); tick++ } }
    Hint("Auto: speak Urdu and I answer in Urdu, speak English and I answer in English.")
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, label) in listOf("auto" to "Auto", "urdu" to "Urdu", "english" to "English")) Chip(label, lang == id) {
            lang = id
            UrduVoice.chooseLanguage(id)
        }
    }
    Label("Mood in Urdu")
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, label) in listOf("" to "Polite", "funny" to "Funny", "ammi" to "Strict ammi")) Chip(label, mood == id) {
            mood = id
            UrduVoice.chooseMood(id)
        }
    }
    Label("Urdu voice")
    var engine by remember { mutableStateOf(Prefs.urduEngine) }
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, label) in listOf("skyla" to "Skyla", "google" to "Google")) Chip(label, engine == id) {
            engine = id
            UrduVoice.chooseEngine(ctx, id) {
                tick++
                if (id == "skyla") SkylaVoice.speakUrdu(ctx, HELLO)
            }
        }
    }
    if (engine == "skyla") {
        Hint("My own Pakistani voice. It's built in and needs no internet. Based on Aegis by Proxima AI, MIT licence.")
        return
    }
    val voices = remember(tick) { UrduVoice.voices() }
    if (voices.isEmpty()) {
        Hint("Google's Urdu voice isn't on this phone yet. Choose Urdu (Pakistan) in the next screen, then come back here.")
        Spacer(Modifier.height(8.dp))
        SkyButton("Get Google's Urdu voice") {
            if (runCatching { ctx.startActivity(UrduVoice.installIntent()) }.isFailure) runCatching { ctx.startActivity(android.content.Intent("com.android.settings.TTS_SETTINGS")) }
        }
    } else FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        voices.forEachIndexed { i, v ->
            Chip("Voice ${i + 1}", v.name == chosen || chosen.isBlank() && i == 0) {
                chosen = v.name
                UrduVoice.choose(v.name)
                SkylaVoice.speakUrdu(ctx, HELLO)
            }
        }
    }
}

private const val HELLO = "سلام! میں سکائلہ ہوں۔ کیا حال ہے؟"

@Composable
fun CareSettings() {
    val ctx = LocalContext.current
    var easy by remember { mutableStateOf(Prefs.easyMode) }
    var tick by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var times by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.data?.let { uri ->
            ctx.contentResolver.query(uri, arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { c ->
                if (c.moveToFirst()) Madad.add(Madad.Person(c.getString(0).orEmpty(), c.getString(1).orEmpty()))
            }
            tick++
        }
    }
    val allow = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { tick++ }
    Hint("A home screen with big buttons and faces. Say \"ammi mode on\". Hold the clock to leave it.")
    ToggleRow("Big button home screen", "Works when Skyla is the home app.", easy) {
        easy = it
        Prefs.easyMode = it
    }
    Label("Family")
    Hint("They show up as big buttons. If you say \"madad\", I wait 8 seconds, then text them all your location and call the first one. Your SMS charges apply.")
    val people = remember(tick) { Madad.people }
    for (p in people) Removable(p.name, p.number) {
        Madad.remove(p)
        tick++
    }
    Spacer(Modifier.height(8.dp))
    if (people.size < 6) SkyButton("Add a person") {
        runCatching { pick.launch(android.content.Intent(android.content.Intent.ACTION_PICK, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
    }
    val needs = remember(tick) { listOf(android.Manifest.permission.SEND_SMS, android.Manifest.permission.CALL_PHONE, android.Manifest.permission.ACCESS_FINE_LOCATION).filterNot { hasPerm(ctx, it) } }
    if (people.isNotEmpty() && needs.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Hint("Madad still needs permission for SMS, calls or exact location.")
        Spacer(Modifier.height(6.dp))
        SkyButton("Allow for madad") { allow.launch((needs + android.Manifest.permission.ACCESS_COARSE_LOCATION).toTypedArray()) }
    }
    Label("Medicines")
    Hint("Say \"Panadol ki dawai subah 8 baje aur raat 9 baje\". I ask again after 15 and 30 minutes until you say \"dawai le li\". This is a reminder only, so follow your doctor's instructions.")
    for (m in remember(tick) { Medicines.all }) Removable(m.name, m.times.joinToString(", ") { PowerCuts.clock(it) }) {
        Medicines.remove(m)
        PlannerAlarms.schedule(ctx)
        tick++
    }
    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Medicine name") }, colors = skyFieldColors())
    OutlinedTextField(times, { times = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Times, e.g. 8 am and 9 pm") }, colors = skyFieldColors())
    Spacer(Modifier.height(8.dp))
    SkyButton("Add medicine") {
        val at = Medicines.times("at $times").first
        note = if (name.isBlank() || at.isEmpty()) "Write a name and at least one time." else {
            Medicines.add(name, at)
            PlannerAlarms.schedule(ctx)
            name = ""
            times = ""
            tick++
            "Added for ${at.joinToString(", ") { PowerCuts.clock(it) }}."
        }
    }
    if (note.isNotBlank()) Hint(note)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Extras() {
    val ctx = LocalContext.current
    var theme by remember { mutableStateOf(Prefs.theme) }
    var key by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    Hint("Colours for every Skyla screen.")
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in com.skyla.assistant.ui.theme.Palettes.all) Chip(p.label, theme == p.id) {
            theme = p.id
            Prefs.theme = p.id
            com.skyla.assistant.ui.theme.Palettes.choose(p.id)
        }
    }
    Label("Student mode")
    Hint("Read a timetable from a photo, and get quizzed aloud from your notes.")
    Spacer(Modifier.height(6.dp))
    SkyButton("Open student mode") { ctx.startActivity(android.content.Intent(ctx, StudyActivity::class.java)) }
    Label("Voice clip")
    Hint("Make me say anything and share it.")
    Spacer(Modifier.height(6.dp))
    SkyButton("Make a clip") { ctx.startActivity(android.content.Intent(ctx, ClipActivity::class.java)) }
    Label("Cricket scores")
    Hint(if (Prefs.hasKey(com.skyla.assistant.actions.CareBook.CRICKET)) "Your cricketdata.org key is saved. Say \"cricket score\"." else "Get a free key from cricketdata.org and paste it here. Without it I search the web instead.")
    OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("cricketdata.org key") }, visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(), colors = skyFieldColors())
    Spacer(Modifier.height(8.dp))
    SkyButton("Save key") {
        note = if (key.isNotBlank() && Prefs.saveKey(com.skyla.assistant.actions.CareBook.CRICKET, key.trim())) "Saved." else "I couldn't save that key."
        key = ""
    }
    if (note.isNotBlank()) Hint(note)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyLife() {
    val ctx = LocalContext.current
    var alerts by remember { mutableStateOf(Prefs.namazAlerts) }
    var hanafi by remember { mutableStateOf(Prefs.asrHanafi) }
    var tick by remember { mutableIntStateOf(0) }
    Hint("Prayer times are worked out on the phone for your home city. They can differ from your mosque by a few minutes.")
    ToggleRow("Prayer alerts", "A notification at Fajr, Zuhr, Asr, Maghrib and Isha.", alerts) {
        if (it && DayBook.place(ctx) == null) return@ToggleRow
        alerts = it
        Prefs.namazAlerts = it
        PlannerAlarms.schedule(ctx)
    }
    if (DayBook.place(ctx) == null) Hint("Set your home city under About you first.")
    Label("Asr time")
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, label) in listOf(true to "Hanafi", false to "Shafi")) Chip(label, hanafi == id) {
            hanafi = id
            Prefs.asrHanafi = id
            PlannerAlarms.schedule(ctx)
        }
    }
    HushSettings()
    var fast by remember { mutableStateOf(Prefs.fastingAlarms) }
    var lead by remember { mutableIntStateOf(Prefs.sehriLead) }
    ToggleRow("Sehri and iftar alarms", "Rings before sehri ends and tells you when it's iftar. Turn it on for Ramadan or any roza.", fast) {
        if (it && DayBook.place(ctx) == null) return@ToggleRow
        fast = it
        Prefs.fastingAlarms = it
        PlannerAlarms.schedule(ctx)
    }
    if (fast) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (m in listOf(30, 45, 60, 90)) Chip("$m min before", lead == m) {
            lead = m
            Prefs.sehriLead = m
            PlannerAlarms.schedule(ctx)
        }
    }
    Label("Udhaar")
    val open = remember(tick) { Khata.open() }
    if (open.isEmpty()) Hint("Say \"Ali ko 500 udhaar diye\" or \"udhaar batao\".")
    for ((who, sum) in open) Removable(who, if (sum > 0) "owes you $sum rupees" else "you owe ${-sum} rupees") {
        Khata.clear(who)
        tick++
    }
    Label("Kharcha this month")
    val spent = remember(tick) { Khata.since("month") }
    Hint(if (spent.isEmpty()) "Say \"kharcha likho 250 chai\"." else "${spent.sumOf { it.amount }} rupees in ${spent.size} ${if (spent.size == 1) "entry" else "entries"}.")
    for (s in spent.takeLast(3).reversed()) Hint("${s.amount}  ·  ${s.what}")
    Label("Load shedding")
    val cuts = remember(tick) { PowerCuts.cuts }
    if (cuts.isEmpty()) Hint("Say \"bijli do baje se chaar baje tak jati hai\". I warn you 15 minutes before.")
    for (c in cuts) Removable("${PowerCuts.clock(c.from)} to ${PowerCuts.clock(c.to)}", "every day") {
        PowerCuts.remove(c)
        PlannerAlarms.schedule(ctx)
        tick++
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaverChoice() {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf(Prefs.saverMode) }
    Hint("Calmer animations, and I only listen for my name while the screen is on. Auto starts at 20% or with the phone's power saving, and ends when you charge.")
    Spacer(Modifier.height(8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((id, label) in listOf("auto" to "Auto", "always" to "Always on", "off" to "Off")) Chip(label, mode == id) {
            mode = id
            Prefs.saverMode = id
            SkylaService.send(ctx, SkylaService.ACTION_REFRESH)
        }
    }
}
