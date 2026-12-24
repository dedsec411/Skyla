package com.skyla.assistant.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skyla.assistant.core.Mode
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaState
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.components.CoreOrb
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BikeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        current = WeakReference(this)
        setContent {
            SkylaTheme {
                val status by SkylaState.status.collectAsState()
                val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        now.longValue = System.currentTimeMillis()
                        kotlinx.coroutines.delay(5000)
                    }
                }
                Column(Modifier.fillMaxSize().background(Sky.BgDeep).systemBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(SimpleDateFormat("h:mm", Locale.US).format(Date(now.longValue)), fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = 56.sp, color = Sky.Text)
                    Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(36.dp)).background(Sky.Panel).clickable { SkylaService.send(this@BikeActivity, SkylaService.ACTION_LISTEN) }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CoreOrb(status.mode, size = 170.dp)
                            Text(
                                when (status.mode) {
                                    Mode.LISTENING -> status.heard.ifBlank { "Listening" }
                                    Mode.THINKING -> "One second"
                                    Mode.SPEAKING -> status.reply
                                    else -> "TAP TO TALK"
                                },
                                Modifier.padding(12.dp), fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp, maxLines = 3, color = Sky.Cyan, textAlign = TextAlign.Center
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Tile("Home", Sky.PanelHi, Modifier.weight(1f)) { say("navigate to home") }
                        Tile("Messages", Sky.PanelHi, Modifier.weight(1f)) { say("read my whatsapp") }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Tile("Music", Sky.PanelHi, Modifier.weight(1f)) { say("play music") }
                        Tile("End ride", Color(0xFF7F1D1D), Modifier.weight(1f)) {
                            Prefs.bikeMode = false
                            finish()
                        }
                    }
                }
            }
        }
    }

    private fun say(text: String) = SkylaService.send(this, SkylaService.ACTION_TEXT, text)

    @androidx.compose.runtime.Composable
    private fun Tile(text: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
        Box(modifier.height(104.dp).clip(RoundedCornerShape(28.dp)).background(color).clickable { onClick() }, contentAlignment = Alignment.Center) {
            Text(text, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Sky.Text)
        }
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var current: WeakReference<BikeActivity>? = null

        fun close() {
            current?.get()?.let { it.runOnUiThread { it.finish() } }
        }
    }
}
