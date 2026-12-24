package com.skyla.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skyla.assistant.core.Mode
import com.skyla.assistant.ui.theme.Sky
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

val LocalHudClock = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.State<Long>?> { null }

object HudPace {
    @Volatile private var touchedAt = 0L
    @Volatile var covered = false

    fun touched() {
        touchedAt = android.os.SystemClock.elapsedRealtime()
    }

    internal fun step(): Long {
        if (covered) return 0L
        val saving = com.skyla.assistant.core.Saver.active
        val mode = com.skyla.assistant.core.SkylaState.status.value.mode
        if (mode == Mode.LISTENING || mode == Mode.THINKING || mode == Mode.SPEAKING) return if (saving) 66L else 33L
        val idle = android.os.SystemClock.elapsedRealtime() - touchedAt
        if (saving) return if (idle < 4_000L) 66L else 0L
        return when {
            idle < 8_000L -> 33L
            idle < 45_000L -> 50L
            else -> 0L
        }
    }
}

@Composable
fun rememberHudClock(): androidx.compose.runtime.State<Long> {
    val state = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        HudPace.touched()
        var last = -1L
        while (true) {
            val step = HudPace.step()
            if (step == 0L) {
                last = -1L
                kotlinx.coroutines.delay(200)
                continue
            }
            kotlinx.coroutines.delay((step - 12L).coerceAtLeast(1L))
            androidx.compose.runtime.withFrameMillis { now ->
                if (last >= 0L) state.longValue += (now - last).coerceIn(0L, 100L)
                last = now
            }
        }
    }
    return state
}

@Composable
fun hudClock(): androidx.compose.runtime.State<Long> = LocalHudClock.current ?: rememberHudClock()

private object Backdrop {
    private var image: ImageBitmap? = null
    private var made = ""

    fun of(w: Int, h: Int, density: androidx.compose.ui.unit.Density): ImageBitmap {
        val look = com.skyla.assistant.ui.theme.Palettes.now.id
        image?.let { if (it.width == w && it.height == h && made == look) return it }
        made = look
        val out = ImageBitmap(w, h)
        val size = Size(w.toFloat(), h.toFloat())
        androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
            density, androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(out), size
        ) {
            drawRect(Brush.verticalGradient(listOf(Sky.Panel.copy(alpha = 0.6f), Sky.Bg, Sky.BgDeep)))
            drawRect(
                Brush.radialGradient(
                    listOf(Sky.Violet.copy(alpha = 0.22f), Sky.Cyan.copy(alpha = 0.06f), Color.Transparent),
                    center = Offset(size.width / 2, size.height * 0.38f),
                    radius = size.width * 0.95f
                )
            )
            val step = 38.dp.toPx()
            val gridColor = Sky.Violet.copy(alpha = 0.05f)
            var x = 0f
            while (x < size.width) {
                drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
                x += step
            }
            var y = 0f
            while (y < size.height) {
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }
            val r = Random(11)
            repeat(70) {
                val sx = r.nextFloat()
                val sy = r.nextFloat()
                val sz = r.nextFloat()
                drawCircle(Color.White.copy(alpha = 0.15f + sz * 0.5f), radius = 0.6f + sz * 1.8f, center = Offset(sx * size.width, sy * size.height))
            }
        }
        out.prepareToDraw()
        image = out
        return out
    }
}

@Composable
fun HudBackground(modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Spacer(
        modifier.fillMaxSize().drawWithCache {
            val img = Backdrop.of(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1), this)
            onDrawBehind { drawImage(img) }
        }
    )
}

@Composable
fun CoreOrb(mode: Mode, modifier: Modifier = Modifier, size: Dp = 240.dp, launcher: Boolean = false) {
    val clock = hudClock()
    val level = com.skyla.assistant.core.SkylaState.levels.collectAsState()
    val lvl = animateFloatAsState(level.value, tween(90), label = "lvl")
    val reactor = ImageBitmap.imageResource(com.skyla.assistant.R.drawable.reactor)
    val active = mode == Mode.LISTENING || mode == Mode.THINKING || mode == Mode.SPEAKING
    val sleeping = !launcher && (mode == Mode.SLEEPING || mode == Mode.OFF)
    val glowColor = when (mode) {
        Mode.THINKING -> Sky.CopperHi
        Mode.LISTENING -> Sky.Ice
        else -> Sky.Electric
    }
    fun energy(): Float {
        val breathe = 0.5f + 0.5f * sin(clock.value / 1_800.0 * Math.PI).toFloat()
        return when {
            sleeping -> 0.25f
            mode == Mode.LISTENING -> 0.75f + lvl.value * 0.6f
            mode == Mode.SPEAKING -> 0.7f + lvl.value * 0.5f
            mode == Mode.THINKING -> 0.65f + 0.25f * breathe
            launcher -> 0.78f + 0.14f * breathe
            else -> 0.45f + 0.2f * breathe
        }.coerceIn(0f, 1f)
    }
    val glow = Modifier.fillMaxSize().graphicsLayer {
        alpha = energy()
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
    }
    Box(modifier.size(size)) {
        androidx.compose.foundation.layout.Spacer(
            glow.drawWithCache {
                val r = this.size.minDimension / 2f
                val c = Offset(this.size.width / 2f, this.size.height / 2f)
                val halo = Brush.radialGradient(listOf(glowColor.copy(alpha = 0.55f), glowColor.copy(alpha = 0.18f), Color.Transparent), center = c, radius = r * 1.18f)
                onDrawBehind { drawCircle(halo, radius = r * 1.18f, center = c) }
            }
        )
        Image(
            reactor, null,
            Modifier.fillMaxSize(0.95f).align(Alignment.Center),
            alpha = if (sleeping) 0.55f else 1f,
            colorFilter = remember(com.skyla.assistant.ui.theme.Palettes.now) { turned(com.skyla.assistant.ui.theme.Palettes.now.turn) },
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium
        )
        androidx.compose.foundation.layout.Spacer(
            glow.drawWithCache {
                val r = this.size.minDimension / 2f
                val c = Offset(this.size.width / 2f, this.size.height / 2f)
                val heart = r * 0.38f
                val ring = r * 0.62f * 1.25f
                val inner = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.65f), Sky.Ice.copy(alpha = 0.45f), glowColor.copy(alpha = 0f)), center = c, radius = heart)
                val outer = Brush.radialGradient(listOf(Color.Transparent, glowColor.copy(alpha = 0.35f), Color.Transparent), center = c, radius = ring)
                onDrawBehind {
                    drawCircle(inner, radius = heart, center = c, blendMode = androidx.compose.ui.graphics.BlendMode.Screen)
                    drawCircle(outer, radius = ring, center = c, blendMode = androidx.compose.ui.graphics.BlendMode.Screen)
                }
            }
        )
        if (active) Canvas(Modifier.fillMaxSize()) {
            val ms = clock.value
            val c = center
            val r = this.size.minDimension / 2f
            val spin = (ms % 2_400L) / 2_400f * 360f * (if (mode == Mode.THINKING) 1.8f else 1f)
            val d = r * 2.02f
            rotate(spin, c) {
                for (i in 0 until 3) {
                    drawArc(
                        glowColor.copy(alpha = 0.9f), i * 120f, 46f + 30f * lvl.value, false,
                        Offset(c.x - d / 2, c.y - d / 2), Size(d, d),
                        style = Stroke(width = r * 0.035f, cap = StrokeCap.Round)
                    )
                }
            }
            val d2 = r * 2.16f
            rotate(-spin * 0.6f, c) {
                drawArc(Sky.Copper.copy(alpha = 0.85f), 30f, 60f, false, Offset(c.x - d2 / 2, c.y - d2 / 2), Size(d2, d2), style = Stroke(width = r * 0.018f, cap = StrokeCap.Round))
                drawArc(Sky.Copper.copy(alpha = 0.85f), 210f, 60f, false, Offset(c.x - d2 / 2, c.y - d2 / 2), Size(d2, d2), style = Stroke(width = r * 0.018f, cap = StrokeCap.Round))
            }
        }
    }
}

private fun turned(degrees: Float): androidx.compose.ui.graphics.ColorFilter? {
    if (degrees == 0f) return null
    val a = Math.toRadians(degrees.toDouble())
    val c = kotlin.math.cos(a).toFloat()
    val s = kotlin.math.sin(a).toFloat()
    return androidx.compose.ui.graphics.ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        0.213f + c * 0.787f - s * 0.213f, 0.715f - c * 0.715f - s * 0.715f, 0.072f - c * 0.072f + s * 0.928f, 0f, 0f,
        0.213f - c * 0.213f + s * 0.143f, 0.715f + c * 0.285f + s * 0.140f, 0.072f - c * 0.072f - s * 0.283f, 0f, 0f,
        0.213f - c * 0.213f - s * 0.787f, 0.715f - c * 0.715f + s * 0.715f, 0.072f + c * 0.928f + s * 0.072f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )))
}

val hudMatrix: ColorMatrix by lazy {
    val gray = ColorMatrix().apply { setToSaturation(0f) }
    val tint = ColorMatrix(
        floatArrayOf(
            0.45f, 0f, 0f, 0f, 10f,
            0f, 0.75f, 0f, 0f, 40f,
            0f, 0f, 1.05f, 0f, 90f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    tint.timesAssign(gray)
    tint
}

@Composable
fun HudIcon(bitmap: ImageBitmap?, hud: Boolean, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    if (!hud) {
        Box(modifier.size(size), contentAlignment = Alignment.Center) {
            if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize())
        }
        return
    }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.radialGradient(listOf(Sky.PanelHi, Sky.Panel, Sky.BgDeep)))
            .border(1.4.dp, Brush.sweepGradient(listOf(Sky.Violet, Sky.Cyan, Sky.Pink, Sky.Violet)), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap, null,
                Modifier.size(size * 0.62f).clip(RoundedCornerShape(30))
            )
        }
    }
}

@Composable
fun HudPanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(Sky.PanelHi.copy(alpha = 0.85f), Sky.Panel.copy(alpha = 0.85f))))
            .border(1.dp, Brush.horizontalGradient(listOf(Sky.Violet.copy(alpha = 0.6f), Sky.Cyan.copy(alpha = 0.4f))), RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) { content() }
}
