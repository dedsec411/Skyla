package com.skyla.assistant.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
import android.util.LruCache
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.lifecycle.compose.currentStateAsState
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.skyla.assistant.actions.Actions
import com.skyla.assistant.actions.AppEntry
import com.skyla.assistant.actions.AppIndex
import com.skyla.assistant.core.Mode
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaState
import com.skyla.assistant.core.SkylaStatus
import com.skyla.assistant.overlay.SkylaOverlay
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.components.CoreOrb
import com.skyla.assistant.ui.components.HudBackground
import com.skyla.assistant.ui.components.HudIcon
import com.skyla.assistant.ui.theme.Sky
import com.skyla.assistant.ui.components.hudClock
import com.skyla.assistant.ui.theme.SkylaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

class HomeActivity : ComponentActivity() {
    private val libraryOpen = mutableStateOf(false)
    private val easy = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        easy.value = Prefs.easyMode
        enableEdgeToEdge()
        onBackPressedDispatcher.addCallback(this) {
            if (libraryOpen.value) libraryOpen.value = false
        }
        setContent {
            SkylaTheme {
                val packages by AppIndex.changes.collectAsState()
                val life by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
                if (easy.value) {
                    EasyScreen {
                        Prefs.easyMode = false
                        easy.value = false
                    }
                } else if (life.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
                    androidx.compose.runtime.CompositionLocalProvider(com.skyla.assistant.ui.components.LocalHudClock provides com.skyla.assistant.ui.components.rememberHudClock()) {
                        HomeScreen(libraryOpen, packages)
                    }
                } else {
                    Box(Modifier.fillMaxSize().background(Sky.Bg))
                }
            }
        }
        if (!Prefs.setupDone) startActivity(Intent(this, SetupActivity::class.java).putExtra("force", true))
    }

    override fun onResume() {
        super.onResume()
        easy.value = Prefs.easyMode
        SkylaState.homeVisible = true
        SkylaOverlay.current?.hide()
        com.skyla.assistant.ui.components.HudPace.touched()
        if (Prefs.setupDone && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            SkylaService.send(this, SkylaService.ACTION_START)
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        com.skyla.assistant.ui.components.HudPace.touched()
    }

    override fun onPause() {
        SkylaState.homeVisible = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        easy.value = Prefs.easyMode
        libraryOpen.value = false
    }
}

enum class IconLook { NORMAL, GREY, HUD }

object IconCache {
    private val cache = LruCache<String, ImageBitmap>(320)

    fun peek(key: String, look: IconLook): ImageBitmap? = cache.get("$look:$key")

    suspend fun load(ctx: Context, app: AppEntry, look: IconLook): ImageBitmap? = withContext(Dispatchers.IO) {
        peek(app.key, look) ?: try {
            val plain = ctx.packageManager.getActivityIcon(app.component).toBitmap(144, 144)
            val done = when (look) {
                IconLook.NORMAL -> plain
                else -> {
                    val out = android.graphics.Bitmap.createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888)
                    val m = if (look == IconLook.HUD) com.skyla.assistant.ui.components.hudMatrix else greyMatrix
                    android.graphics.Canvas(out).drawBitmap(plain, 0f, 0f, android.graphics.Paint().apply {
                        colorFilter = android.graphics.ColorMatrixColorFilter(m.values)
                    })
                    out
                }
            }
            done.asImageBitmap().also {
                it.prepareToDraw()
                cache.put("$look:${app.key}", it)
            }
        } catch (_: Throwable) {
            null
        }
    }
}

@Composable
fun rememberAppIcon(app: AppEntry, look: IconLook = IconLook.NORMAL): ImageBitmap? {
    val ctx = LocalContext.current
    val state = produceState(IconCache.peek(app.key, look), app.key, look) { value = IconCache.load(ctx, app, look) }
    return state.value
}

fun launchApp(ctx: Context, app: AppEntry) {
    try {
        ctx.startActivity(AppIndex.launchIntent(ctx, app))
    } catch (_: Throwable) {
    }
}

class RevealShape(private val progress: Float, private val center: Offset) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val cx = if (center == Offset.Unspecified) size.width / 2 else center.x
        val cy = if (center == Offset.Unspecified) size.height / 2 else center.y
        val maxR = hypot(maxOf(cx, size.width - cx), maxOf(cy, size.height - cy))
        val r = maxR * progress
        return Outline.Generic(Path().apply { addOval(Rect(Offset(cx, cy), r)) })
    }
}

@Composable
fun HomeScreen(libraryOpen: MutableState<Boolean>, appsVersion: Int) {
    val ctx = LocalContext.current
    val status by SkylaState.status.collectAsState()
    var battery by remember { mutableIntStateOf(-1) }
    var charging by remember { mutableStateOf(false) }
    var coreCenter by remember { mutableStateOf(Offset.Unspecified) }
    var orbitVersion by remember { mutableIntStateOf(0) }
    var weather by remember { mutableStateOf(com.skyla.assistant.actions.Knowledge.lastNow) }
    LaunchedEffect(status.online) {
        while (true) {
            if (status.online) {
                val w = withContext(Dispatchers.IO) {
                    try {
                        com.skyla.assistant.actions.Knowledge.now(ctx)
                    } catch (_: Throwable) {
                        null
                    }
                }
                if (w != null) weather = w
            }
            delay(if (weather == null) 60_000L else 15 * 60_000L)
        }
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val rcv = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val lvl = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                battery = if (lvl >= 0) lvl * 100 / scale.coerceAtLeast(1) else -1
                val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
            }
        }
        val sticky = androidx.core.content.ContextCompat.registerReceiver(
            ctx, rcv, IntentFilter(Intent.ACTION_BATTERY_CHANGED), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        if (sticky != null) rcv.onReceive(ctx, sticky)
        onDispose {
            try {
                ctx.unregisterReceiver(rcv)
            } catch (_: Throwable) {
            }
        }
    }
    val reveal = animateFloatAsState(
        if (libraryOpen.value) 1f else 0f,
        tween(if (libraryOpen.value) 560 else 380, easing = FastOutSlowInEasing),
        label = "reveal"
    )
    val libraryUp by remember { androidx.compose.runtime.derivedStateOf { reveal.value > 0.001f } }
    val homeCovered by remember { androidx.compose.runtime.derivedStateOf { reveal.value > 0.995f } }
    androidx.compose.runtime.SideEffect { com.skyla.assistant.ui.components.HudPace.covered = homeCovered }
    var dragTotal by remember { mutableStateOf(0f) }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { dragTotal = 0f },
                    onDragEnd = {
                        if (libraryOpen.value) {
                            if (dragTotal > 160f) libraryOpen.value = false
                        } else if (dragTotal < -140f) libraryOpen.value = true
                        else if (dragTotal > 140f) Actions.expandStatusBar(ctx, false)
                        dragTotal = 0f
                    }
                ) { _, amount -> dragTotal += amount }
            }
    ) {
        HudBackground()
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .graphicsLayer {
                    val v = reveal.value
                    alpha = if (v > 0.995f) 0f else 1f - 0.75f * v
                    scaleX = 1f - 0.06f * v
                    scaleY = 1f - 0.06f * v
                }
        ) {
            TopHud(battery, charging, status, weather) {
                ctx.startActivity(Intent(ctx, SettingsActivity::class.java))
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                OrbitStack(
                    status = status,
                    appsVersion = appsVersion + orbitVersion,
                    onCoreTap = { libraryOpen.value = true },
                    onCoreHold = {
                        if (status.mode == Mode.LISTENING || status.mode == Mode.SPEAKING || status.mode == Mode.THINKING) {
                            SkylaService.send(ctx, SkylaService.ACTION_CANCEL)
                        } else SkylaService.send(ctx, SkylaService.ACTION_LISTEN)
                    },
                    onCorePositioned = { coreCenter = it },
                    onLayoutChanged = { orbitVersion++ }
                )
            }
            StatusLine(status)
            Spacer(Modifier.height(10.dp))
        }
        if (libraryUp) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val v = reveal.value
                        clip = v < 0.995f
                        if (clip) shape = RevealShape(v, coreCenter)
                    }
            ) {
                AppLibrary(appsVersion + orbitVersion, { reveal.value }, onClose = { libraryOpen.value = false }, onOrbitChanged = { orbitVersion++ })
            }
        }
    }
}

@Composable
fun TopHud(battery: Int, charging: Boolean, status: SkylaStatus, weather: com.skyla.assistant.actions.Knowledge.Now?, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1000L - System.currentTimeMillis() % 1000L)
        }
    }
    val is24 = android.text.format.DateFormat.is24HourFormat(ctx)
    val hh = SimpleDateFormat(if (is24) "HH" else "h", Locale.US).format(now)
    val mm = SimpleDateFormat("mm", Locale.US).format(now)
    val ampm = if (is24) "" else SimpleDateFormat("a", Locale.US).format(now)
    val blink = (now.time / 1000L) % 2L == 0L
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            BatteryChip(battery, charging)
            Spacer(Modifier.width(10.dp))
            HudTag(if (status.online) "ONLINE" else "OFFLINE", if (status.online) Sky.Good else Sky.Warn)
            Spacer(Modifier.weight(1f))
            HudTag(
                when (status.mode) {
                    Mode.OFF -> "CORE OFF"
                    Mode.LOADING -> "BOOTING"
                    Mode.SLEEPING -> "WAKE PAUSED"
                    else -> "WAKE ACTIVE"
                },
                if (status.mode == Mode.SLEEPING || status.mode == Mode.OFF) Sky.TextDim else Sky.Electric
            )
            IconButton(onClick = onSettings) {
                Icon(Icons.Rounded.Settings, "Settings", tint = Sky.Steel)
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val size = (maxWidth.value / 4.6f).coerceIn(56f, 96f).sp
            val glow = androidx.compose.ui.graphics.Shadow(Sky.Electric.copy(alpha = 0.85f), Offset.Zero, 36f)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(hh, fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = size, color = Sky.Text, style = androidx.compose.ui.text.TextStyle(shadow = glow))
                Text(":", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = size, color = Sky.Copper.copy(alpha = if (blink) 1f else 0.35f))
                Text(mm, fontFamily = Sky.Orbitron, fontWeight = FontWeight.Black, fontSize = size, color = Sky.Ice, style = androidx.compose.ui.text.TextStyle(shadow = glow))
                if (ampm.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    Text(ampm, fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.24f).sp, color = Sky.Copper, modifier = Modifier.padding(bottom = 14.dp))
                }
            }
        }
        Text(
            SimpleDateFormat("EEEE · dd MMMM", Locale.US).format(now).uppercase(),
            fontFamily = Sky.Rajdhani, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Sky.Ice,
            letterSpacing = 4.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (weather != null) {
                WeatherGlyph(weather.code, Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text("${weather.temp}°", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Sky.Text)
                Spacer(Modifier.width(10.dp))
                Text(
                    buildString {
                        append(weather.desc.uppercase())
                        if (weather.place.isNotBlank()) append(" · ").append(weather.place.uppercase())
                        append("   H ").append(weather.hi).append("°  L ").append(weather.lo).append("°")
                    },
                    fontFamily = Sky.Rajdhani, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Sky.TextDim, letterSpacing = 1.5.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(
                    if (status.online) "LOADING WEATHER…" else "WEATHER OFFLINE",
                    fontFamily = Sky.Rajdhani, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Sky.TextDim, letterSpacing = 2.sp
                )
            }
        }
    }
}

@Composable
fun WeatherGlyph(code: Int, modifier: Modifier = Modifier) {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val night = hour < 6 || hour >= 18
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sunny = code <= 1
        if (night && code <= 2) {
            val c = if (code == 2) Offset(w * 0.4f, h * 0.38f) else Offset(w / 2, h / 2)
            val rr = if (code == 2) w * 0.22f else w * 0.3f
            drawCircle(Sky.Ice, rr, c)
            drawCircle(Sky.Bg, rr * 0.85f, Offset(c.x + rr * 0.45f, c.y - rr * 0.3f))
            if (code == 2) {
                drawCircle(Sky.Steel, w * 0.17f, Offset(w * 0.45f, h * 0.62f))
                drawCircle(Sky.Steel, w * 0.21f, Offset(w * 0.63f, h * 0.56f))
                drawRoundRect(Sky.Steel, Offset(w * 0.28f, h * 0.62f), Size(w * 0.58f, h * 0.17f), androidx.compose.ui.geometry.CornerRadius(w * 0.08f))
            }
            return@Canvas
        }
        val partly = code == 2
        val rain = code in 51..67 || code in 80..82
        val snow = code in 71..77 || code in 85..86
        val storm = code >= 95
        val fog = code == 45 || code == 48
        if (sunny || partly) {
            val c = if (partly) Offset(w * 0.38f, h * 0.38f) else Offset(w / 2, h / 2)
            val rr = if (partly) w * 0.2f else w * 0.24f
            drawCircle(Sky.Gold, rr, c)
            for (k in 0 until 8) {
                val a = Math.toRadians(k * 45.0)
                drawLine(
                    Sky.Gold, Offset(c.x + (rr * 1.35f * kotlin.math.cos(a)).toFloat(), c.y + (rr * 1.35f * kotlin.math.sin(a)).toFloat()),
                    Offset(c.x + (rr * 1.8f * kotlin.math.cos(a)).toFloat(), c.y + (rr * 1.8f * kotlin.math.sin(a)).toFloat()),
                    strokeWidth = w * 0.06f, cap = StrokeCap.Round
                )
            }
        }
        if (!sunny) {
            val col = if (storm) Sky.Steel else Sky.Ice
            drawCircle(col, w * 0.2f, Offset(w * 0.40f, h * 0.55f))
            drawCircle(col, w * 0.25f, Offset(w * 0.60f, h * 0.48f))
            drawRoundRect(col, Offset(w * 0.2f, h * 0.55f), Size(w * 0.64f, h * 0.2f), androidx.compose.ui.geometry.CornerRadius(w * 0.1f))
        }
        if (rain) for (k in 0..2) drawLine(Sky.Electric, Offset(w * (0.32f + k * 0.18f), h * 0.82f), Offset(w * (0.27f + k * 0.18f), h * 0.98f), strokeWidth = w * 0.06f, cap = StrokeCap.Round)
        if (snow) for (k in 0..2) drawCircle(Color.White, w * 0.05f, Offset(w * (0.32f + k * 0.18f), h * 0.9f))
        if (storm) drawLine(Sky.Gold, Offset(w * 0.52f, h * 0.76f), Offset(w * 0.44f, h * 0.98f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
        if (fog) for (k in 0..1) drawLine(Sky.Steel, Offset(w * 0.18f, h * (0.84f + k * 0.12f)), Offset(w * 0.82f, h * (0.84f + k * 0.12f)), strokeWidth = w * 0.05f, cap = StrokeCap.Round)
    }
}

@Composable
fun BatteryChip(pct: Int, charging: Boolean) {
    val col = when {
        charging -> Sky.Good
        pct in 0..15 -> Sky.Copper
        else -> Sky.Ice
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Sky.Panel.copy(alpha = 0.8f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(Modifier.size(width = 22.dp, height = 11.dp)) {
            val sw = 1.6.dp.toPx()
            drawRoundRect(col, Offset(sw / 2, sw / 2), Size(size.width - 3.dp.toPx(), size.height - sw), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = Stroke(sw))
            drawRect(col, Offset(size.width - 2.4.dp.toPx(), size.height * 0.3f), Size(2.dp.toPx(), size.height * 0.4f))
            val fill = (size.width - 3.dp.toPx() - sw * 3) * (pct.coerceIn(0, 100) / 100f)
            drawRect(col, Offset(sw * 2, sw * 2), Size(fill, size.height - sw * 4))
        }
        Spacer(Modifier.width(6.dp))
        Text((if (pct >= 0) "$pct%" else "--") + if (charging) " ⚡" else "", fontFamily = Sky.Orbitron, fontSize = 11.sp, color = col)
    }
}

@Composable
fun HudTag(text: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(text, fontFamily = Sky.Orbitron, fontSize = 10.sp, color = color, letterSpacing = 1.5.sp)
    }
}

@Composable
fun BatteryRing(pct: Int, charging: Boolean) {
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(42.dp)) {
            val stroke = 3.dp.toPx()
            val d = size.minDimension - stroke
            drawArc(Sky.Panel, 0f, 360f, false, Offset(stroke / 2, stroke / 2), Size(d, d), style = Stroke(stroke))
            val col = when {
                charging -> Sky.Good
                pct in 0..15 -> Sky.Pink
                else -> Sky.Cyan
            }
            drawArc(col, -90f, 360f * (pct.coerceAtLeast(0) / 100f), false, Offset(stroke / 2, stroke / 2), Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text(if (pct >= 0) "$pct" else "--", fontFamily = Sky.Orbitron, fontSize = 11.sp, color = Sky.Text)
    }
}

@Composable
fun StatusLine(status: SkylaStatus) {
    val main = when (status.mode) {
        Mode.OFF -> "Hold the core to wake me up"
        Mode.LOADING -> "Booting up my systems..."
        Mode.SLEEPING -> "Hold the core to talk to me"
        Mode.WAKE -> ""
        Mode.LISTENING -> status.heard.ifBlank { "I'm listening..." }
        Mode.THINKING -> status.heard.ifBlank { "Thinking..." }
        Mode.SPEAKING -> status.reply
    }
    val sub = when (status.mode) {
        Mode.LISTENING -> "LISTENING"
        Mode.THINKING -> "PROCESSING"
        Mode.SPEAKING -> "SKYLA"
        Mode.WAKE -> "TAP CORE FOR APPS  ·  HOLD TO TALK"
        else -> ""
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (sub.isNotBlank()) {
            Text(sub, fontFamily = Sky.Orbitron, fontSize = 10.sp, color = Sky.Cyan, letterSpacing = 2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (main.isNotBlank()) Spacer(Modifier.height(6.dp))
        }
        if (main.isNotBlank()) Text(
            main,
            fontFamily = Sky.Rajdhani, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = Sky.Text,
            textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = 23.sp
        )
        if (status.error.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(status.error, fontFamily = Sky.Rajdhani, fontSize = 14.sp, color = Sky.Pink, textAlign = TextAlign.Center)
        }
    }
}


@Composable
fun AskBar(onSent: () -> Unit) {
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    var text by remember { mutableStateOf("") }
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        delay(120)
        try {
            requester.requestFocus()
            keyboard?.show()
        } catch (_: Throwable) {
        }
    }
    fun send() {
        val t = text.trim()
        if (t.isNotEmpty()) SkylaService.send(ctx, SkylaService.ACTION_TEXT, t)
        text = ""
        focus.clearFocus()
        onSent()
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Sky.Panel.copy(alpha = 0.9f))
            .border(1.dp, Brush.horizontalGradient(listOf(Sky.Violet, Sky.Cyan)), RoundedCornerShape(28.dp))
            .padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) Text("Type to Skyla...", color = Sky.TextDim, fontFamily = Sky.Rajdhani, fontSize = 17.sp)
            BasicTextField(
                text, { text = it },
                singleLine = true,
                textStyle = TextStyle(color = Sky.Text, fontFamily = Sky.Rajdhani, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(Sky.Cyan),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.fillMaxWidth().focusRequester(requester)
            )
        }
        IconButton(onClick = { send() }) {
            Icon(Icons.AutoMirrored.Rounded.Send, "Send", tint = Sky.Cyan)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppLibrary(appsVersion: Int, reveal: () -> Float, onClose: () -> Unit, onOrbitChanged: () -> Unit) {
    val ctx = LocalContext.current
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    var typing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    val apps by produceState(emptyList<AppEntry>(), appsVersion, version) {
        value = withContext(Dispatchers.IO) { AppIndex.visible(ctx) }
    }
    val hudIcons = remember { Prefs.hudIcons }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query.trim(), true) }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF0C2340), Color(0xFF06101E), Sky.BgDeep), radius = 1800f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
    ) {
        HudBackground(Modifier.graphicsLayer { alpha = 0.55f })
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("LIBRARY", fontFamily = Sky.Orbitron, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Sky.Text, letterSpacing = 4.sp)
                    Text("${apps.size} APPS · HOLD AN APP TO MOVE IT TO A LAYER", fontFamily = Sky.Orbitron, fontSize = 9.sp, color = Sky.Cyan, letterSpacing = 1.5.sp)
                }
                IconButton(onClick = { typing = !typing }) {
                    if (typing) Icon(Icons.Rounded.Search, "Search apps", tint = Sky.Cyan)
                    else Icon(Icons.Rounded.Keyboard, "Type to Skyla", tint = Sky.TextDim)
                }
                IconButton(onClick = { ctx.startActivity(Intent(ctx, SettingsActivity::class.java)) }) { Icon(Icons.Rounded.Settings, "Settings", tint = Sky.TextDim) }
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = Sky.Text) }
            }
            if (typing) {
                AskBar { onClose() }
            } else Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Sky.Panel.copy(alpha = 0.9f))
                    .border(1.dp, Sky.Violet.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = Sky.Cyan)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search apps", color = Sky.TextDim, fontFamily = Sky.Rajdhani, fontSize = 17.sp)
                    BasicTextField(
                        query, { query = it }, singleLine = true,
                        textStyle = TextStyle(color = Sky.Text, fontFamily = Sky.Rajdhani, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                        cursorBrush = SolidColor(Sky.Cyan),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            filtered.firstOrNull()?.let { launchApp(ctx, it); onClose() }
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            LazyVerticalGrid(
                GridCells.Fixed(4),
                Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                itemsIndexed(if (typing) apps else filtered, key = { _, a -> a.key }) { index, app ->
                    var menu by remember { mutableStateOf(false) }
                    Box(
                        Modifier.graphicsLayer {
                            val stagger = ((reveal() - 0.25f - (index % 28) * 0.015f) / 0.45f).coerceIn(0f, 1f)
                            alpha = stagger
                            scaleX = 0.5f + 0.5f * stagger
                            scaleY = 0.5f + 0.5f * stagger
                            translationY = (1f - stagger) * 60f
                        }
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .combinedClickable(
                                    onClick = {
                                        launchApp(ctx, app)
                                        onClose()
                                    },
                                    onLongClick = { menu = true }
                                )
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            HudIcon(rememberAppIcon(app, if (hudIcons) IconLook.HUD else IconLook.NORMAL), hudIcons, size = 56.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                app.label, fontFamily = Sky.Rajdhani, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                                color = Sky.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                        DropdownMenu(menu, { menu = false }) {
                            listOf("ESSENTIALS", "GAMES & BANKING", "SOCIAL", "MEDIA", "TOOLS").forEach { layer ->
                                DropdownMenuItem(text = { Text("Move to $layer") }, onClick = {
                                    com.skyla.assistant.actions.OrbitLayers.moveTo(app, layer)
                                    menu = false
                                    onOrbitChanged()
                                })
                            }
                            DropdownMenuItem(text = { Text("App info") }, onClick = {
                                menu = false
                                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")))
                            })
                            DropdownMenuItem(text = { Text("Uninstall") }, onClick = {
                                menu = false
                                ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.pkg}")))
                            })
                            DropdownMenuItem(text = { Text("Hide from library") }, onClick = {
                                Prefs.hiddenApps = Prefs.hiddenApps + app.key
                                menu = false
                                version++
                            })
                        }
                    }
                }
            }
        }
    }
}
