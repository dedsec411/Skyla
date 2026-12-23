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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

@Composable
fun rememberHudClock(fps: Int = 30): androidx.compose.runtime.State<Long> {
    val state = remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(fps) {
        val step = 1000L / fps
        val start = androidx.compose.runtime.withFrameMillis { it }
        var last = -step
        while (true) {
            androidx.compose.runtime.withFrameMillis { now ->
                val t = now - start
                if (t - last >= step) {
                    last = t
                    state.longValue = t
                }
            }
        }
    }
    return state
}

@Composable
fun hudClock(): androidx.compose.runtime.State<Long> = LocalHudClock.current ?: rememberHudClock()

@Composable
fun HudBackground(modifier: Modifier = Modifier) {
    val clock = hudClock()
    val stars = remember {
        val r = Random(11)
        List(70) { Triple(r.nextFloat(), r.nextFloat(), r.nextFloat()) }
    }
    Canvas(modifier.fillMaxSize()) {
        val drift = (clock.value % 28_000L) / 28_000f
        drawRect(Brush.verticalGradient(listOf(Color(0xFF06101E), Sky.Bg, Sky.BgDeep)))
        drawRect(
            Brush.radialGradient(
                listOf(Sky.Violet.copy(alpha = 0.22f), Sky.Cyan.copy(alpha = 0.06f), Color.Transparent),
                center = Offset(size.width / 2, size.height * 0.38f),
                radius = size.width * 0.95f
            )
        )
        val step = 38.dp.toPx()
        val gridColor = Sky.Violet.copy(alpha = 0.05f)
        var x = (drift * step) % step
        while (x < size.width) {
            drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), 1f)
            x += step
        }
        var y = (drift * step * 2) % step
        while (y < size.height) {
            drawLine(gridColor, Offset(0f, y), Offset(size.width, y), 1f)
            y += step
        }
        for ((sx, sy, sz) in stars) {
            val yy = ((sy + drift * (0.2f + sz * 0.3f)) % 1f) * size.height
            drawCircle(Color.White.copy(alpha = 0.15f + sz * 0.5f), radius = 0.6f + sz * 1.8f, center = Offset(sx * size.width, yy))
        }
    }
}

@Composable
fun CoreOrb(mode: Mode, level: Float, modifier: Modifier = Modifier, size: Dp = 240.dp, launcher: Boolean = false) {
    val clock = hudClock()
    val lvl by animateFloatAsState(level, tween(90), label = "lvl")
    val reactor = ImageBitmap.imageResource(com.skyla.assistant.R.drawable.reactor)
    val active = mode == Mode.LISTENING || mode == Mode.THINKING || mode == Mode.SPEAKING
    val sleeping = !launcher && (mode == Mode.SLEEPING || mode == Mode.OFF)
    val glowColor = when (mode) {
        Mode.THINKING -> Sky.CopperHi
        Mode.LISTENING -> Sky.Ice
        else -> Sky.Electric
    }
    Canvas(modifier.size(size)) {
        val ms = clock.value
        val c = center
        val r = this.size.minDimension / 2f
        val breathe = 0.5f + 0.5f * sin(ms / 1_800.0 * Math.PI).toFloat()
        val energy = when {
            sleeping -> 0.25f
            mode == Mode.LISTENING -> 0.75f + lvl * 0.6f
            mode == Mode.SPEAKING -> 0.7f + lvl * 0.5f
            mode == Mode.THINKING -> 0.65f + 0.25f * breathe
            launcher -> 0.78f + 0.14f * breathe
            else -> 0.45f + 0.2f * breathe
        }.coerceIn(0f, 1.3f)
        drawCircle(
            Brush.radialGradient(
                listOf(glowColor.copy(alpha = 0.55f * energy), glowColor.copy(alpha = 0.18f * energy), Color.Transparent),
                center = c, radius = r * 1.18f
            ),
            radius = r * 1.18f, center = c
        )
        val img = r * 1.9f
        drawImage(
            reactor,
            dstOffset = androidx.compose.ui.unit.IntOffset((c.x - img / 2).toInt(), (c.y - img / 2).toInt()),
            dstSize = androidx.compose.ui.unit.IntSize(img.toInt(), img.toInt()),
            alpha = if (sleeping) 0.55f else 1f,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium
        )
        val coreGlow = r * (0.30f + 0.10f * energy)
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.65f * energy), Sky.Ice.copy(alpha = 0.45f * energy), glowColor.copy(alpha = 0f)),
                center = c, radius = coreGlow
            ),
            radius = coreGlow, center = c,
            blendMode = androidx.compose.ui.graphics.BlendMode.Screen
        )
        val ringR = r * 0.62f
        drawCircle(
            Brush.radialGradient(
                listOf(Color.Transparent, glowColor.copy(alpha = 0.35f * energy), Color.Transparent),
                center = c, radius = ringR * 1.25f
            ),
            radius = ringR * 1.25f, center = c,
            blendMode = androidx.compose.ui.graphics.BlendMode.Screen
        )
        if (active) {
            val spin = (ms % 2_400L) / 2_400f * 360f * (if (mode == Mode.THINKING) 1.8f else 1f)
            val d = r * 2.02f
            rotate(spin, c) {
                for (i in 0 until 3) {
                    drawArc(
                        glowColor.copy(alpha = 0.9f), i * 120f, 46f + 30f * lvl, false,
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

private val hudMatrix: ColorMatrix by lazy {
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
                Modifier.size(size * 0.62f).clip(RoundedCornerShape(30)),
                colorFilter = ColorFilter.colorMatrix(hudMatrix)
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
