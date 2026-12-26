package com.skyla.assistant.ui

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skyla.assistant.actions.HomeBook
import com.skyla.assistant.actions.Watchman
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme
import java.lang.ref.WeakReference

class AlertActivity : ComponentActivity() {
    private val guard = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = 1f }
        current = WeakReference(this)
        guard.value = intent?.getStringExtra("op") == "guard"
        setContent { SkylaTheme { Screen(guard.value) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        guard.value = intent.getStringExtra("op") == "guard"
    }

    @androidx.compose.runtime.Composable
    private fun Screen(guarding: Boolean) {
        val beat by rememberInfiniteTransition(label = "beat").animateFloat(0f, 1f, infiniteRepeatable(tween(if (guarding) 350 else 600), RepeatMode.Reverse), label = "beat")
        val bg = if (guarding) lerp(Color(0xFF3A0505), Color(0xFFB91C1C), beat) else lerp(Color(0xFF0B2A5C), Color(0xFF38BDF8), beat)
        Column(Modifier.fillMaxSize().background(bg).systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(if (guarding) "HAATH\nHATAO!" else "MAIN\nYAHAN HOON!", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = 46.sp, lineHeight = 56.sp, color = Color.White, textAlign = TextAlign.Center)
                    Text(if (guarding) "Ye phone pehre par hai.\nWapas rakh dein, warna siren bajega." else "Mil gaya? Neeche dabayein.", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp, color = Color.White, textAlign = TextAlign.Center)
                }
            }
            Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(28.dp)).background(Color.Black.copy(alpha = 0.45f)).clickable { if (guarding) mine() else HomeBook.found(this@AlertActivity) }, contentAlignment = Alignment.Center) {
                Text(if (guarding) "Ye mera phone hai, unlock" else "Mil gaya!", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Color.White)
            }
        }
    }

    private fun mine() {
        getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = Watchman.stop("unlocked")
        })
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    companion object {
        @Volatile private var current: WeakReference<AlertActivity>? = null

        fun intent(ctx: Context, op: String): Intent = Intent(ctx, AlertActivity::class.java).putExtra("op", op).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        fun close() {
            current?.get()?.let { it.runOnUiThread { it.finish() } }
        }
    }
}
