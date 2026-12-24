package com.skyla.assistant.ui

import android.Manifest
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.skyla.assistant.ears.VoiceLab
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.components.HudBackground
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VoiceLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        setContent { SkylaTheme { VoiceLabScreen() } }
    }

    override fun onStart() {
        super.onStart()
        VoiceLab.active = true
        if (SkylaService.running) SkylaService.send(this, SkylaService.ACTION_VOICE_SETUP)
    }

    override fun onStop() {
        VoiceLab.active = false
        if (SkylaService.running) SkylaService.send(this, SkylaService.ACTION_VOICE_SETUP)
        super.onStop()
    }
}

@Composable
private fun VoiceLabScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lines = remember { VoiceLab.lines(ctx) }
    var round by remember { mutableIntStateOf(if (VoiceLab.count(ctx, 1, lines.size) == lines.size) 2 else 1) }
    var index by remember { mutableIntStateOf(VoiceLab.next(ctx, round, lines.size) ?: lines.size) }
    var saved by remember { mutableIntStateOf(VoiceLab.count(ctx, round, lines.size)) }
    var recording by remember { mutableStateOf(false) }
    var level by remember { mutableFloatStateOf(0f) }
    var note by remember { mutableStateOf("") }
    var live by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) recording = true else note = "I need the microphone permission."
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { recording = false }

    LaunchedEffect(recording) {
        if (!recording) {
            level = 0f
            live = false
            return@LaunchedEffect
        }
        note = ""
        delay(500)
        while (recording && index < lines.size) {
            val context = currentCoroutineContext()
            val result = withContext(Dispatchers.IO) { VoiceLab.record(ctx, round, index, { context.isActive }, {
                level = it
                if (it > 0.0001f) live = true
            }) }
            live = false
            when (result) {
                VoiceLab.Result.SAVED -> {
                    saved = VoiceLab.count(ctx, round, lines.size)
                    index = VoiceLab.next(ctx, round, lines.size, index + 1) ?: lines.size
                    level = 0f
                    delay(450)
                }
                VoiceLab.Result.TOO_LOUD -> {
                    note = "Too loud. Hold the phone a little further away."
                    delay(900)
                }
                VoiceLab.Result.SILENT -> {
                    note = "I didn't hear you. Tap Start to go on."
                    recording = false
                }
                VoiceLab.Result.NO_MIC -> {
                    note = "I can't reach the microphone. Close other apps that use it."
                    recording = false
                }
                VoiceLab.Result.STOPPED -> recording = false
            }
        }
        recording = false
    }

    Box(Modifier.fillMaxSize().background(Sky.Bg)) {
        HudBackground(Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("TEACH ME YOUR VOICE", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Cyan)
            Text("Read each line the way you normally talk. Speak when the line turns bright, say it once, and I show the next one.", fontFamily = Sky.Rajdhani, fontSize = 16.sp, color = Sky.TextDim)
            Section("ROUND $round  ·  $saved OF ${lines.size}") {
                Text(
                    lines.getOrNull(index) ?: "Round $round is done. Shukriya!",
                    Modifier.fillMaxWidth().padding(vertical = 26.dp),
                    fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, color = if (live || !recording) Sky.Text else Sky.TextDim, textAlign = TextAlign.Center
                )
                Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Sky.PanelHi)) {
                    Box(Modifier.fillMaxWidth((level * 8f).coerceIn(0f, 1f)).height(8.dp).background(Sky.Cyan))
                }
                Spacer(Modifier.height(14.dp))
                if (index < lines.size) {
                    SkyButton(if (recording) "Pause" else "Start", Modifier.fillMaxWidth()) {
                        if (recording) recording = false
                        else if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) recording = true
                        else ask.launch(Manifest.permission.RECORD_AUDIO)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(onClick = {
                            recording = false
                            if (index > 0) index--
                        }) { Text("Say the last one again", fontFamily = Sky.Rajdhani, fontSize = 16.sp, color = Sky.Cyan) }
                        TextButton(onClick = {
                            recording = false
                            index++
                        }) { Text("Skip", fontFamily = Sky.Rajdhani, fontSize = 16.sp, color = Sky.TextDim) }
                    }
                } else if (round < 3) SkyButton("Do another round", Modifier.fillMaxWidth()) {
                    round++
                    saved = VoiceLab.count(ctx, round, lines.size)
                    index = VoiceLab.next(ctx, round, lines.size) ?: lines.size
                }
                if (note.isNotBlank()) Text(note, Modifier.padding(top = 8.dp), fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Sky.Text)
            }
            Section("SAVE") {
                Text("Recordings stay on this phone. Save puts ${VoiceLab.EXPORT} in Downloads so you can share it yourself.", fontFamily = Sky.Rajdhani, fontSize = 15.sp, color = Sky.TextDim)
                Spacer(Modifier.height(10.dp))
                SkyButton("Save to Downloads", Modifier.fillMaxWidth()) {
                    recording = false
                    scope.launch {
                        note = if (withContext(Dispatchers.IO) { VoiceLab.export(ctx) }) "Saved ${VoiceLab.EXPORT} in Downloads." else "Couldn't save the file."
                    }
                }
                TextButton(onClick = {
                    recording = false
                    VoiceLab.forget(ctx)
                    round = 1
                    index = 0
                    saved = 0
                    note = "Recordings deleted."
                }) { Text("Delete my recordings", fontFamily = Sky.Rajdhani, fontSize = 16.sp, color = Sky.TextDim) }
            }
        }
    }
}
