package com.skyla.assistant.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.skyla.assistant.brain.UrduSay
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ui.components.HudBackground
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import com.skyla.assistant.voice.ClipMaker
import com.skyla.assistant.voice.SkylaVoice
import java.io.File
import kotlin.concurrent.thread

class ClipActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.skyla.assistant.voice.UrduVoice.start(this)
        val first = intent?.getStringExtra("text").orEmpty()
        setContent { SkylaTheme { ClipScreen(first) } }
    }

    override fun onStop() {
        SkylaVoice.stop()
        super.onStop()
    }
}

@Composable
fun ClipScreen(first: String) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(first) }
    var note by remember { mutableStateOf("") }
    fun script() = if (text.any { it in '\u0600'..'\u06FF' }) text else UrduSay.script(text)
    Box(Modifier.fillMaxSize().background(Sky.Bg)) {
        HudBackground(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("VOICE CLIP", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Cyan)
            OutlinedTextField(text, { text = it.take(400) }, Modifier.fillMaxWidth(), minLines = 4, maxLines = 8, label = { Text("Roman Urdu or اردو") }, colors = skyFieldColors())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SkyButton("Play") { if (text.isNotBlank()) SkylaVoice.speakUrdu(ctx, script()) }
                SkyButton("Share") {
                    if (text.isBlank()) return@SkyButton
                    note = "Making the clip…"
                    SkylaVoice.record(ctx, script()) { pcm, rate ->
                        if (pcm == null) note = "I couldn't make the clip."
                        else thread {
                            val made = runCatching {
                                val f = File(File(ctx.cacheDir, "clips").apply { mkdirs() }, "Skyla clip.m4a")
                                ClipMaker.save(pcm, rate, f)
                                FileProvider.getUriForFile(ctx, ctx.packageName + ".clips", f)
                            }.onFailure { SkylaLog.error("CLIP", it) }.getOrNull()
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                note = if (made == null) "I couldn't make the clip." else ""
                                if (made != null) runCatching {
                                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("audio/mp4").putExtra(Intent.EXTRA_STREAM, made).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share clip"))
                                }
                            }
                        }
                    }
                }
            }
            if (note.isNotBlank()) Text(note, fontFamily = Sky.Rajdhani, fontSize = 16.sp, color = Sky.TextDim)
        }
    }
}
