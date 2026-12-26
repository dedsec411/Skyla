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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skyla.assistant.access.FocusGuard
import com.skyla.assistant.actions.HomeBook
import com.skyla.assistant.brain.Focus
import com.skyla.assistant.brain.UrduSay
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import com.skyla.assistant.voice.SkylaVoice

class FocusActivity : ComponentActivity() {
    private val line = mutableStateOf(Focus.scolds.first())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.skyla.assistant.voice.UrduVoice.start(this) { runOnUiThread { scold() } }
        setContent { SkylaTheme { Wall() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        scold()
    }

    private fun scold() {
        val s = Focus.scolds.random()
        line.value = s
        val l = UrduSay.line(s)
        if (l != null) SkylaVoice.speakUrdu(this, l.script) else SkylaVoice.speak(this, s)
    }

    private fun home() {
        runCatching { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        finish()
    }

    @androidx.compose.runtime.Composable
    private fun Wall() {
        androidx.activity.compose.BackHandler { home() }
        var left by remember { mutableIntStateOf(FocusGuard.left()) }
        LaunchedEffect(Unit) {
            while (true) {
                left = FocusGuard.left()
                if (left == 0) home()
                kotlinx.coroutines.delay(5000)
            }
        }
        Column(Modifier.fillMaxSize().background(Color(0xFF140A06)).systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("AMMI DEKH RAHI HAI", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 2.sp, color = Color(0xFFE47B52))
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text(UrduSay.line(line.value)?.roman ?: line.value, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp, color = Color.White, textAlign = TextAlign.Center)
                    Text("$left", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = 84.sp, color = Color(0xFFF2B33D))
                    Text("minute baqi  ·  ${Prefs.focusCaught} dafa pakre gaye", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color(0xFFD6C4B8), textAlign = TextAlign.Center)
                }
            }
            BigButton("Theek hai, wapas parhai", Modifier.fillMaxWidth(), Color(0xFF166534)) { home() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BigButton("5 minute break", Modifier.weight(1f), Color(0xFF3B2A20)) {
                    FocusGuard.rest(this@FocusActivity, 5)
                    finish()
                }
                BigButton("Aaj bas", Modifier.weight(1f), Color(0xFF3B2A20)) {
                    val r = HomeBook.focusOver(this@FocusActivity)
                    android.widget.Toast.makeText(this@FocusActivity, UrduSay.line(r.say)?.roman ?: r.say, android.widget.Toast.LENGTH_LONG).show()
                    home()
                }
            }
        }
    }
}
