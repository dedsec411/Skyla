package com.skyla.assistant.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.skyla.assistant.actions.PlannerAlarms
import com.skyla.assistant.brain.Bills
import com.skyla.assistant.ears.PageReader
import com.skyla.assistant.ui.theme.SkylaTheme
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

class BillActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SkylaTheme { BillScreen() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

private fun show(d: LocalDate) = "%02d/%02d/%d".format(java.util.Locale.US, d.dayOfMonth, d.monthValue, d.year)

@Composable
fun BillScreen(first: Bills.Found? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(first?.name.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(first?.amount?.takeIf { it > 0 }?.toString().orEmpty()) }
    var due by rememberSaveable { mutableStateOf(first?.due?.let(::show).orEmpty()) }
    var late by rememberSaveable { mutableStateOf(first?.late?.takeIf { it > 0 }?.toString().orEmpty()) }
    var editing by rememberSaveable { mutableStateOf(first != null) }
    var note by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    var shot by rememberSaveable { mutableStateOf("") }

    fun read(uri: Uri) = scope.launch {
        note = "Bill parh rahi hoon…"
        val page = PageReader.read(ctx, uri)
        if (page == null || page.boxes.isEmpty()) {
            note = "Photo se kuch nahi parha gaya. Seedhi aur roshan photo lein, ya khud likh dein."
            editing = true
            return@launch
        }
        val f = Bills.read(page.boxes, LocalDate.now())
        name = f.name
        amount = if (f.amount > 0) f.amount.toString() else ""
        due = f.due?.let(::show).orEmpty()
        late = if (f.late > 0) f.late.toString() else ""
        editing = true
        note = if (f.amount > 0 && f.due != null) "Bill se mila kar check karein, phir save karein." else "Kuch cheezein nahi mil sakin. Khaali khane khud bhar dein."
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(::read) }
    val snap = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok && shot.isNotEmpty()) read(Uri.parse(shot)) }

    SkyPage("BILLS") {
        Note("Bill ki photo dein. Main raqam aur aakhri tareekh nikal kar do din pehle aur usi din yaad dilaoongi. Photo phone se bahar nahi jati.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton("Photo lo", Modifier.weight(1f)) {
                val made = runCatching {
                    val f = File(File(ctx.cacheDir, "clips").apply { mkdirs() }, "bill.jpg")
                    FileProvider.getUriForFile(ctx, ctx.packageName + ".clips", f)
                }.getOrNull()
                if (made != null) {
                    shot = made.toString()
                    if (runCatching { snap.launch(made) }.isFailure) note = "Camera nahi khula. Gallery se chunein."
                }
            }
            BigButton("Gallery se", Modifier.weight(1f)) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        }
        if (!editing) SkyButton("Khud likhein") { editing = true }
        if (note.isNotBlank()) Note(note, true)
        if (editing) Section("BILL") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Naam, jaise Bijli") }, colors = skyFieldColors())
                OutlinedTextField(amount, { v -> amount = v.filter { it.isDigit() }.take(6) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Raqam") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = skyFieldColors())
                OutlinedTextField(due, { due = it.take(20) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Aakhri tareekh, din/mahina/saal") }, colors = skyFieldColors())
                OutlinedTextField(late, { v -> late = v.filter { it.isDigit() }.take(6) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Tareekh ke baad raqam") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = skyFieldColors())
                SkyButton("Save karein") {
                    val d = Bills.date(due)
                    val n = amount.toIntOrNull() ?: 0
                    note = if (d == null) "Tareekh aise likhein: 15/01/2027" else if (n == 0) "Raqam likhein." else {
                        Bills.add(name, n, d, late.toIntOrNull() ?: 0)
                        PlannerAlarms.schedule(ctx)
                        name = ""
                        amount = ""
                        due = ""
                        late = ""
                        editing = false
                        tick++
                        "Save ho gaya. ${show(d)} se pehle yaad dilaoongi."
                    }
                }
            }
        }
        val open = remember(tick) { Bills.open() }
        val today = LocalDate.now()
        for (b in open) Section(b.name.uppercase()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Note("Rs ${"%,d".format(java.util.Locale.US, b.amount)}  ·  ${show(b.date)}" + if (b.date.isBefore(today)) "  ·  guzar gayi" else "", true)
                if (b.late > 0) Note("Tareekh ke baad Rs ${"%,d".format(java.util.Locale.US, b.late)}")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SkyButton("De diya") {
                        Bills.pay(b)
                        PlannerAlarms.schedule(ctx)
                        tick++
                    }
                    SkyButton("Hatao") {
                        Bills.remove(b)
                        PlannerAlarms.schedule(ctx)
                        tick++
                    }
                }
            }
        }
        if (open.isEmpty() && !editing) Note("Abhi koi bill baqi nahi.")
    }
}
