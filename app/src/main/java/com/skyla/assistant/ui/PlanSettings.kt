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
import com.skyla.assistant.actions.Actions
import com.skyla.assistant.actions.PlannerAlarms
import com.skyla.assistant.brain.Planner
import com.skyla.assistant.brain.RoutineBook
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.theme.Sky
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
