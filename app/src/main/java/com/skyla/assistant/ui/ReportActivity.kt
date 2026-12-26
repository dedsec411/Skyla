package com.skyla.assistant.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.skyla.assistant.actions.HomeBook
import com.skyla.assistant.actions.PlannerAlarms
import com.skyla.assistant.brain.Ammi
import com.skyla.assistant.brain.UrduSay
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ui.theme.SkylaTheme
import com.skyla.assistant.voice.ClipMaker
import com.skyla.assistant.voice.SkylaVoice
import com.skyla.assistant.voice.UrduVoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.concurrent.thread

class ReportActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        UrduVoice.start(this)
        setContent { SkylaTheme { ReportScreen() } }
    }

    override fun onStop() {
        SkylaVoice.stop()
        super.onStop()
    }
}

fun usageAccess(ctx: Context) {
    val own = Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
    if (runCatching { ctx.startActivity(own) }.isFailure) runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
}

private fun share(ctx: Context, f: File, type: String) = runCatching {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".clips", f)
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri("", uri) }, "Ammi Report"))
}

@Composable
fun ReportScreen(preset: Ammi.Card? = null) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var may by remember { mutableStateOf(preset != null || HomeBook.mayCount(ctx)) }
    var card by remember { mutableStateOf(preset) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    var note by remember { mutableStateOf("") }
    var weekly by remember { mutableStateOf(Prefs.ammiWeekly) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (preset == null) may = HomeBook.mayCount(ctx)
        tick++
    }
    LaunchedEffect(may, tick) {
        if (!may) return@LaunchedEffect
        val c = preset ?: withContext(Dispatchers.Default) { runCatching { HomeBook.card(ctx) }.onFailure { SkylaLog.error("REPORT", it) }.getOrNull() }
        if (c == null) note = "Abhi hisaab ke liye kuch nahi mila. Ek din baad dobara dekhein."
        else {
            card = c
            image = withContext(Dispatchers.Default) { ReportCard.draw(ctx, c) }
        }
    }
    fun folder() = File(ctx.cacheDir, "clips").apply { mkdirs() }
    SkyPage("AMMI REPORT") {
        if (!may) {
            Note("Ammi ko pata hona chahiye ke tum phone par kya karte ho.", true)
            Note("Is ke liye Android ki Usage access chahiye. Hisaab sirf isi phone par hota hai, kahin bheja nahi jata. Agli screen par Skyla ko on karein, phir wapas aayein.")
            BigButton("Ammi ko ijazat dein", Modifier.fillMaxWidth()) { usageAccess(ctx) }
        }
        image?.let { b ->
            Image(b.asImageBitmap(), "Ammi Report", Modifier.fillMaxWidth().aspectRatio(ReportCard.W.toFloat() / ReportCard.H).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Fit)
        }
        card?.let { c ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("Sunao", Modifier.weight(1f)) { SkylaVoice.speakUrdu(ctx, UrduSay.script(c.speech)) }
                BigButton("Card bhejo", Modifier.weight(1f)) {
                    val b = image ?: return@BigButton
                    val f = File(folder(), "Ammi Report.png")
                    if (runCatching { f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }.isSuccess) share(ctx, f, "image/png")
                }
            }
            BigButton("Awaz mein bhejo", Modifier.fillMaxWidth(), sub = "Dost ko ammi ki daant voice message mein") {
                note = "Awaz ban rahi hai…"
                SkylaVoice.record(ctx, UrduSay.script(c.speech)) { pcm, rate ->
                    if (pcm == null) note = "Awaz nahi ban saki."
                    else thread {
                        val f = File(folder(), "Ammi Report.m4a")
                        val ok = runCatching { ClipMaker.save(pcm, rate, f) }.onFailure { SkylaLog.error("REPORT", it) }.isSuccess
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            note = if (ok) "" else "Awaz nahi ban saki."
                            if (ok) share(ctx, f, "audio/mp4")
                        }
                    }
                }
            }
            ToggleRow("Har Itwar raat 8 baje", "Report tayyar hone par yaad dilaoongi.", weekly) {
                weekly = it
                Prefs.ammiWeekly = it
                PlannerAlarms.schedule(ctx)
            }
        }
        if (note.isNotBlank()) Note(note, true)
    }
}
