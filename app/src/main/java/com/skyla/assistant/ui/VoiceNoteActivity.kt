package com.skyla.assistant.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skyla.assistant.actions.Reminders
import com.skyla.assistant.brain.NoteTalk
import com.skyla.assistant.brain.OnlineBrain
import com.skyla.assistant.brain.UrduSay
import com.skyla.assistant.brain.Words
import com.skyla.assistant.core.Net
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ears.UrduEar
import com.skyla.assistant.ears.VoiceNote
import com.skyla.assistant.ui.components.HudBackground
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import com.skyla.assistant.voice.SkylaVoice
import com.skyla.assistant.voice.UrduVoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VoiceNoteActivity : ComponentActivity() {
    private val shared = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shared.value = pick(intent)
        UrduVoice.start(this)
        enableEdgeToEdge()
        setContent { SkylaTheme { VoiceNoteScreen(shared.value) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        shared.value = pick(intent)
    }

    override fun onStop() {
        SkylaVoice.stop()
        super.onStop()
    }

    private fun pick(i: Intent?): Uri? = i?.let {
        val u = if (Build.VERSION.SDK_INT >= 33) it.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java) else @Suppress("DEPRECATION") it.getParcelableExtra(Intent.EXTRA_STREAM)
        u?.takeIf { x -> x.scheme == "content" }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VoiceNoteScreen(uri: Uri?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var audio by remember(uri) { mutableStateOf<FloatArray?>(null) }
    var roman by remember(uri) { mutableStateOf("") }
    var script by remember(uri) { mutableStateOf("") }
    var progress by remember(uri) { mutableFloatStateOf(0f) }
    var working by remember(uri) { mutableStateOf(true) }
    var urdu by remember { mutableStateOf(false) }
    var short by remember(uri) { mutableStateOf("") }
    var note by remember(uri) { mutableStateOf("") }
    var better by remember(uri) { mutableStateOf(false) }

    LaunchedEffect(uri) {
        if (uri == null) {
            working = false
            note = "Share a voice note to me from WhatsApp: hold the note, tap Share, and choose Skyla."
            return@LaunchedEffect
        }
        note = "Listening to the note…"
        val problem = withContext(Dispatchers.IO) {
            try {
                VoiceNote.loadPairs(ctx.assets.open("deva_urdu.tsv").bufferedReader().readText())
                if (!UrduSay.loaded) UrduSay.load(ctx.assets.open("say_ur.txt").bufferedReader().readText(), ctx.assets.open("roman_urdu.tsv").bufferedReader().readText())
                val x = VoiceNote.level(VoiceNote.decode(ctx, uri))
                audio = x
                val ear = UrduEar.of(ctx)
                if (!ear.installed) return@withContext "Download my full Urdu ear first. Skyla settings, Downloads."
                if (!ear.prepareForNote()) return@withContext "My Urdu ear can't load right now. The phone may be low on memory. Close some apps and try again."
                val parts = VoiceNote.pieces(x)
                for ((i, r) in parts.withIndex()) {
                    if (!isActive) return@withContext null
                    val p = VoiceNote.both(ear.note(x.copyOfRange(r.first, r.last + 1)))
                    withContext(Dispatchers.Main) {
                        roman = (roman + " " + p.roman).trim()
                        script = (script + " " + p.script).trim()
                        progress = (i + 1f) / parts.size
                    }
                }
                null
            } catch (t: Throwable) {
                SkylaLog.error("VOICENOTE", t)
                "I couldn't open this recording."
            }
        }
        note = problem ?: if (roman.isBlank()) "I couldn't hear any words in it." else "Written on this phone, without internet. About one word in three can be wrong, so check names, times and amounts."
        working = false
    }

    Box(Modifier.fillMaxSize().background(Sky.Bg)) {
        HudBackground(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("VOICE NOTE", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Cyan)
            if (working) Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Sky.PanelHi)) {
                Box(Modifier.fillMaxWidth(progress.coerceIn(0.03f, 1f)).height(6.dp).background(Sky.Cyan))
            }
            if (short.isNotBlank()) Section("IN SHORT") {
                Text(short, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp, color = Sky.Text)
            }
            if (roman.isNotBlank()) Section("WHAT IT SAYS") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Roman", !urdu) { urdu = false }
                    Chip("اردو", urdu) { urdu = true }
                }
                Spacer(Modifier.height(10.dp))
                SelectionContainer {
                    Text(if (urdu) script else roman, Modifier.fillMaxWidth(), fontSize = if (urdu) 22.sp else 19.sp, lineHeight = if (urdu) 40.sp else 27.sp, color = Sky.Text,
                        fontFamily = if (urdu) null else Sky.Rajdhani, style = TextStyle(textDirection = TextDirection.Content))
                }
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkyButton("Copy") {
                        ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Voice note", if (urdu) script else roman))
                        note = "Copied."
                    }
                    if (UrduVoice.ready) SkyButton("Read aloud") {
                        SkylaVoice.speakUrdu(ctx, if (short.isBlank()) script else UrduSay.script(short))
                    }
                    for (m in NoteTalk.moments(roman)) SkyButton("Remind me ${m.said}") {
                        val at = Words.parseClock("at ${m.english}")?.let { Words.resolve(it).timeInMillis }
                        if (at != null) {
                            Reminders.add(ctx, NoteTalk.around(roman, m.said), at)
                            note = "Reminder set for ${m.said}."
                        }
                    }
                    if (!working && short.isBlank() && OnlineBrain.ready(ctx)) SkyButton("Make it short") {
                        note = "Sending the text to your AI provider…"
                        scope.launch {
                            val s = withContext(Dispatchers.IO) { OnlineBrain.summary(ctx, roman) }
                            note = if (s == null) "I couldn't get a summary right now." else ""
                            short = s.orEmpty()
                        }
                    }
                    val x = audio
                    if (!working && !better && x != null && VoiceNote.canAskOnline()) SkyButton("Better text (sends audio to Groq)") {
                        note = "Sending the recording to Groq…"
                        scope.launch {
                            val got = withContext(Dispatchers.IO) { runCatching { if (Net.isOnline(ctx)) VoiceNote.online(x) else null }.onFailure { SkylaLog.error("VOICENOTE", it) }.getOrNull() }
                            if (got.isNullOrBlank()) note = "That didn't work. I kept my own version."
                            else {
                                script = got
                                urdu = true
                                better = true
                                note = "This one is from Groq. The Roman version is still mine."
                            }
                        }
                    }
                }
            }
            if (note.isNotBlank()) Text(note, fontFamily = Sky.Rajdhani, fontSize = 15.sp, color = Sky.TextDim)
        }
    }
}
