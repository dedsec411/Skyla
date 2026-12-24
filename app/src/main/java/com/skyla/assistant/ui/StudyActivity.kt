package com.skyla.assistant.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skyla.assistant.actions.PlannerAlarms
import com.skyla.assistant.actions.StudyBook
import com.skyla.assistant.brain.Lesson
import com.skyla.assistant.brain.OnlineBrain
import com.skyla.assistant.brain.Planner
import com.skyla.assistant.brain.Timetable
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.ears.PageReader
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.components.HudBackground
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class StudyActivity : ComponentActivity() {
    private val ask = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) take(intent)
        setContent { SkylaTheme { StudyScreen(ask.intValue) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(i: Intent?) {
        if (i?.getStringExtra("op") == "timetable") ask.intValue++
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyScreen(askTimetable: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var notes by remember { mutableStateOf(Prefs.studyNotes) }
    var note by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<Lesson>>(emptyList()) }
    var off by remember { mutableStateOf<Set<Lesson>>(emptySet()) }
    var count by remember { mutableIntStateOf(StudyBook.cards().size) }
    fun keep(text: String) {
        notes = text
        StudyBook.notes(text)
        count = StudyBook.cards().size
    }
    val table = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            note = "Reading your timetable…"
            val page = PageReader.read(ctx, uri)
            found = page?.let { Timetable.read(it.boxes) }.orEmpty()
            off = emptySet()
            note = when {
                page == null -> "I couldn't open that photo."
                found.isEmpty() -> "I couldn't find classes in it. A straight, close photo works best, or type them in Settings."
                else -> "Check each one. Tap a class to leave it out."
            }
        }
    }
    val scan = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            note = "Reading the page…"
            val page = PageReader.read(ctx, uri)
            if (page == null || page.text.isBlank()) note = "I couldn't read any text in that photo."
            else {
                keep((notes.trim() + "\n\n" + page.text).trim())
                note = "Added. Check the text for mistakes."
            }
        }
    }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    LaunchedEffect(askTimetable) { if (askTimetable > 0) table.launch(images) }
    Box(Modifier.fillMaxSize().background(Sky.Bg)) {
        HudBackground(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("STUDENT MODE", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Cyan)
            if (note.isNotBlank()) Text(note, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
            Section("TIMETABLE") {
                Text("Pick a photo or screenshot. I read it on the phone and set class reminders.", fontFamily = Sky.Rajdhani, fontSize = 15.sp, color = Sky.TextDim)
                Spacer(Modifier.height(8.dp))
                SkyButton("Choose timetable photo") { table.launch(images) }
                if (found.isNotEmpty()) {
                    for (l in found) {
                        val on = l !in off
                        Row(Modifier.fillMaxWidth().clickable { off = if (on) off + l else off - l }.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(l.name, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = if (on) Sky.Text else Sky.TextDim)
                                Text(Planner.dayName(l.day) + ", " + Planner.time(l) + (l.room?.let { ", $it" } ?: ""), fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.TextDim)
                            }
                            Text(if (on) "ADD" else "SKIP", fontFamily = Sky.Orbitron, fontSize = 11.sp, color = if (on) Sky.Cyan else Sky.TextDim)
                        }
                    }
                    SkyButton("Save ${found.size - off.size} classes") {
                        Planner.add(found.filterNot { it in off })
                        PlannerAlarms.schedule(ctx)
                        note = "Saved. I'll remind you ${if (Prefs.classLead > 0) "${Prefs.classLead} minutes before each class" else "once you turn class reminders on in Settings"}."
                        found = emptyList()
                    }
                }
            }
            Section("STUDY NOTES") {
                OutlinedTextField(notes, { keep(it) }, Modifier.fillMaxWidth(), minLines = 6, maxLines = 16, label = { Text("Paste your notes here") }, colors = skyFieldColors())
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkyButton("Add a page from a photo") { scan.launch(images) }
                    if (count > 0) SkyButton("Quiz me aloud") { SkylaService.send(ctx, SkylaService.ACTION_TEXT, "quiz me") }
                    if (notes.length > 80 && OnlineBrain.ready(ctx)) SkyButton("Better questions (sends notes to your AI)") {
                        scope.launch {
                            note = "Asking your AI provider…"
                            val made = withContext(Dispatchers.IO) { OnlineBrain.cards(ctx, notes) }
                            if (made.isEmpty()) note = "That didn't work. I'm using my own questions."
                            else {
                                StudyBook.keep(made)
                                note = "Got ${made.size} questions."
                            }
                            count = StudyBook.cards().size
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(if (count > 0) "$count question${if (count == 1) "" else "s"} ready. Say \"quiz me\"." else "Add a few full sentences and I'll make questions from them.", fontFamily = Sky.Rajdhani, fontSize = 15.sp, color = Sky.TextDim)
            }
        }
    }
}
