package com.skyla.assistant.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.telephony.SmsManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.skyla.assistant.brain.Madad
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.theme.SkylaTheme

class MadadActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())
    private val left = mutableIntStateOf(WAIT)
    private val status = mutableStateOf("")
    private val done = mutableStateOf(false)
    private var fix: Location? = null
    private var stopped = false
    private var signal: CancellationSignal? = null

    private val tick = object : Runnable {
        override fun run() {
            if (stopped) return
            if (left.intValue <= 0) {
                send()
                return
            }
            buzz(180)
            left.intValue--
            main.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Madad.people.isEmpty()) {
            stopped = true
            status.value = "Koi family contact nahi chuna gaya.\nSettings, Ammi Abbu mode mein add karein."
        } else {
            locate()
            main.postDelayed(tick, 400)
        }
        setContent {
            SkylaTheme {
                Column(Modifier.fillMaxSize().background(Color(0xFF3A0808)).systemBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    Text("MADAD", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = 44.sp, color = Color.White)
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (!stopped && !done.value) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("${left.intValue}", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = 120.sp, color = Color.White)
                            Text(Madad.people.joinToString(", ") { it.name } + "\nko SMS aur location, phir ${Madad.people.first().name} ko call", fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp, color = Color.White, textAlign = TextAlign.Center)
                        } else Text(status.value, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp, color = Color.White, textAlign = TextAlign.Center)
                    }
                    Big("Rescue 1122 ko call", Color(0xFFB91C1C)) { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:1122"))) }
                    Big(if (stopped || done.value) "Band karein" else "CANCEL, main theek hoon", Color(0xFF14532D)) { finish() }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Big(text: String, color: Color, onClick: () -> Unit) {
        Box(Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(24.dp)).background(color).clickable { onClick() }, contentAlignment = Alignment.Center) {
            Text(text, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Color.White, textAlign = TextAlign.Center)
        }
    }

    private fun buzz(ms: Long) = runCatching { getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createOneShot(ms, 255)) }

    private fun has(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private fun locate() {
        if (!has(Manifest.permission.ACCESS_COARSE_LOCATION) && !has(Manifest.permission.ACCESS_FINE_LOCATION)) return
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        val from = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        fix = from.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }
        if (Build.VERSION.SDK_INT < 30) return
        val s = CancellationSignal().also { signal = it }
        for (p in from.take(2)) runCatching {
            if (lm.isProviderEnabled(p)) lm.getCurrentLocation(p, s, mainExecutor) { l ->
                val old = fix
                if (l != null && (old == null || l.time - old.time > 60_000L || l.accuracy < old.accuracy)) fix = l
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun send() {
        if (done.value || isFinishing) return
        done.value = true
        val l = fix
        val text = Madad.message(Prefs.userName, l?.let { it.latitude to it.longitude }, l?.let { ((System.currentTimeMillis() - it.time) / 60_000L).toInt() })
        val sent = mutableListOf<String>()
        val failed = mutableListOf<String>()
        if (has(Manifest.permission.SEND_SMS)) {
            val sm = if (Build.VERSION.SDK_INT >= 31) getSystemService(SmsManager::class.java) else SmsManager.getDefault()
            for (p in Madad.people) try {
                sm.sendMultipartTextMessage(p.number, null, sm.divideMessage(text), null, null)
                sent.add(p.name)
            } catch (t: Throwable) {
                SkylaLog.error("MADAD", t)
                failed.add(p.name)
            }
        } else failed.addAll(Madad.people.map { it.name })
        val first = Madad.people.first()
        val calling = has(Manifest.permission.CALL_PHONE) && runCatching { startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(first.number)))) }.isSuccess
        SkylaLog.add("MADAD", "texts handed over ${sent.size}, failed ${failed.size}, location ${if (l != null) "yes" else "no"}, call ${if (calling) "started" else "failed"}")
        status.value = listOfNotNull(
            if (sent.isNotEmpty()) "SMS bhej diya: ${sent.joinToString(", ")}" else null,
            if (failed.isNotEmpty()) "SMS nahi gaya: ${failed.joinToString(", ")}" else null,
            if (l == null) "Location nahi mili." else null,
            if (calling) "${first.name} ko call ho rahi hai." else "Call nahi lagi. Neeche se 1122 milayein."
        ).joinToString("\n")
        buzz(800)
    }

    override fun onDestroy() {
        stopped = true
        main.removeCallbacksAndMessages(null)
        signal?.cancel()
        super.onDestroy()
    }

    companion object {
        const val WAIT = 8
    }
}
