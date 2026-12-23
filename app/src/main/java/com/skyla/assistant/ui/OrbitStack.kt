package com.skyla.assistant.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.skyla.assistant.actions.AppEntry
import com.skyla.assistant.actions.OrbitLayers
import com.skyla.assistant.core.Mode
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaStatus
import com.skyla.assistant.ui.components.CoreOrb
import com.skyla.assistant.ui.components.hudClock
import com.skyla.assistant.ui.theme.Sky
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal val greyMatrix = ColorMatrix().apply { setToSaturation(0.18f) }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OrbitStack(
    status: SkylaStatus,
    appsVersion: Int,
    onCoreTap: () -> Unit,
    onCoreHold: () -> Unit,
    onCorePositioned: (Offset) -> Unit,
    onLayoutChanged: () -> Unit
) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val clock = hudClock()
    val layers by produceState(emptyList<OrbitLayers.Layer>(), appsVersion) {
        value = withContext(Dispatchers.IO) { OrbitLayers.build(ctx) }
    }
    val n = layers.size
    if (n == 0) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CoreOrb(status.mode, size = 190.dp, launcher = true)
        }
        return
    }
    var active by remember { mutableIntStateOf(Prefs.activeLayer.coerceIn(0, n - 1)) }
    if (active >= n) active = 0
    val pos = remember { Animatable(active.toFloat()) }
    val angles = remember { mutableStateMapOf<String, Float>() }
    var driftBase by remember { mutableFloatStateOf(0f) }
    var driftFrom by remember { mutableLongStateOf(0L) }
    var lastTouch by remember { mutableLongStateOf(0L) }
    var layerJob by remember { mutableStateOf<Job?>(null) }
    var flingJob by remember { mutableStateOf<Job?>(null) }

    fun drift(): Float = if (driftFrom < 0) driftBase else driftBase + (clock.value - driftFrom).coerceAtLeast(0) * 0.003f

    fun pauseDrift() {
        driftBase = drift()
        driftFrom = -1L
        lastTouch = System.currentTimeMillis()
    }

    LaunchedEffect(lastTouch) {
        if (lastTouch == 0L) return@LaunchedEffect
        delay(6000)
        driftFrom = clock.value
    }

    fun select(target: Int) {
        if (target == active || n < 2) return
        com.skyla.assistant.core.SkylaLog.add("LAYER", "front: ${layers.getOrNull(target)?.name}")
        pauseDrift()
        val cur = layers.getOrNull(active)?.name
        if (cur != null) angles[cur] = (angles[cur] ?: 0f) + driftBase
        driftBase = 0f
        layerJob?.cancel()
        flingJob?.cancel()
        active = target
        Prefs.activeLayer = target
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        layerJob = scope.launch {
            // An interrupted animation may leave pos between two layers.
            val remaining = ((target - pos.value) % n + n) % n
            pos.animateTo(pos.value + remaining, tween(520, easing = FastOutSlowInEasing))
            pos.snapTo(target.toFloat())
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val labelSpace = with(density) { 34.dp.toPx() }
        val geometry = OrbitGeometry.fit(wPx, hPx, with(density) { 52.dp.toPx() }, labelSpace)
        val iconBase = geometry.iconSize
        val r = geometry.radius
        val cx = wPx / 2f
        val cy = geometry.centerY
        val coreDp = with(density) { geometry.coreDiameter.toDp() }

        fun depthOf(i: Int): Float {
            var d = (i - pos.value) % n
            if (d < 0) d += n
            if (d > n - 1) d -= n
            return d
        }

        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(n, active, geometry) {
                    detectTapGestures { p ->
                        var best = -1
                        var bestErr = Float.MAX_VALUE
                        for (k in 1..2) {
                            if (k >= n) break
                            val pl = plate(k.toFloat())
                            val yc = geometry.y(k.toFloat())
                            if (p.y < yc) continue
                            val ex = (p.x - cx) / (r * pl.rx)
                            val ey = (p.y - yc) / (r * pl.ry)
                            val e = sqrt(ex * ex + ey * ey)
                            val err = abs(e - 1f)
                            if (err < 0.45f && err < bestErr) {
                                bestErr = err
                                best = k
                            }
                        }
                        if (best > 0) select((active + best) % n)
                    }
                }
                .pointerInput(n, active, geometry) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val dist0 = hypot(down.position.x - cx, down.position.y - cy)
                        if (dist0 < geometry.coreDiameter * 0.5f || dist0 > r * 1.35f || down.position.y > cy + r * 1.12f) return@awaitEachGesture
                        flingJob?.cancel()
                        pauseDrift()
                        val name = layers[active].name
                        val count = layers[active].apps.size.coerceAtLeast(1)
                        val slot = 360f / count
                        var prev = Math.toDegrees(atan2((down.position.y - cy).toDouble(), (down.position.x - cx).toDouble())).toFloat()
                        var moved = 0f
                        var dragging = false
                        val samples = ArrayDeque<Pair<Long, Float>>()
                        var total = 0f
                        var lastSlot = floor(((angles[name] ?: 0f) + driftBase) / slot).toInt()
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            val a = Math.toDegrees(atan2((ch.position.y - cy).toDouble(), (ch.position.x - cx).toDouble())).toFloat()
                            var d = a - prev
                            if (d > 180f) d -= 360f
                            if (d < -180f) d += 360f
                            prev = a
                            if (!dragging) {
                                moved += (ch.position - ch.previousPosition).getDistance()
                                if (moved > viewConfiguration.touchSlop) dragging = true
                            }
                            if (dragging) {
                                ch.consume()
                                val nv = (angles[name] ?: 0f) + d
                                angles[name] = nv
                                total += d
                                samples.addLast(ch.uptimeMillis to total)
                                while (samples.size > 2 && ch.uptimeMillis - samples.first().first > 90) samples.removeFirst()
                                val s = floor((nv + driftBase) / slot).toInt()
                                if (s != lastSlot) {
                                    lastSlot = s
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            }
                        }
                        if (dragging && samples.size >= 2) {
                            val (t0, a0) = samples.first()
                            val (t1, a1) = samples.last()
                            val dt = (t1 - t0).coerceAtLeast(1)
                            val vel = ((a1 - a0) / dt * 1000f).coerceIn(-1400f, 1400f)
                            if (abs(vel) > 40f) {
                                val anim = Animatable(angles[name] ?: 0f)
                                flingJob = scope.launch {
                                    var ls = floor(((angles[name] ?: 0f) + driftBase) / slot).toInt()
                                    anim.animateDecay(vel, exponentialDecay(frictionMultiplier = 1.1f)) {
                                        angles[name] = value
                                        val s = floor((value + driftBase) / slot).toInt()
                                        if (s != ls) {
                                            ls = s
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
                                    }
                                }
                            }
                        }
                        lastTouch = System.currentTimeMillis()
                    }
                }
        ) {
            val layerNames = remember(layers) { layers.map { it.name.replace(Regex(" \\d+$"), "") }.distinct() }
            layers.forEachIndexed { i, layer ->
                val band by remember(i, n) { derivedStateOf { depthBand(i, pos.value, n) } }
                if (band >= 6) return@forEachIndexed
                val front = band < 1
                val m = layer.apps.size.coerceAtLeast(1)
                val iconPx = if (m > 10) iconBase * 0.88f else iconBase
                val iconDp = with(density) { iconPx.toDp() }
                Box(
                    Modifier
                        .fillMaxSize()
                        .zIndex(-band.toFloat())
                        .graphicsLayer { alpha = plate(depthOf(i)).al }
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val pl = plate(depthOf(i))
                        val c = Offset(cx, geometry.y(depthOf(i)))
                        if (front) {
                            val rr = r * pl.rx
                            drawCircle(
                                Brush.radialGradient(listOf(Color.Transparent, Sky.Electric.copy(alpha = 0.10f), Color.Transparent), center = c, radius = rr * 1.18f),
                                radius = rr * 1.18f, center = c
                            )
                            drawCircle(Sky.Electric.copy(alpha = 0.55f), rr, c, style = Stroke(2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 9f))))
                            drawCircle(Sky.Copper.copy(alpha = 0.35f), rr * 1.13f, c, style = Stroke(1.2f))
                        } else {
                            val rx = r * pl.rx
                            val ry = r * pl.ry
                            drawOval(
                                Brush.radialGradient(listOf(Sky.Electric.copy(alpha = 0.16f), Sky.Electric.copy(alpha = 0.04f), Color.Transparent), center = c, radius = rx),
                                topLeft = Offset(c.x - rx, c.y - ry), size = Size(rx * 2f, ry * 2f)
                            )
                            drawOval(Sky.Ice.copy(alpha = 0.70f), Offset(c.x - rx, c.y - ry), Size(rx * 2f, ry * 2f), style = Stroke(2.2f))
                            drawOval(
                                Sky.Copper.copy(alpha = 0.45f), Offset(c.x - rx * 1.1f, c.y - ry * 1.1f), Size(rx * 2.2f, ry * 2.2f),
                                style = Stroke(1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 11f)))
                            )
                        }
                    }
                    if (front) Canvas(
                        Modifier.fillMaxSize().graphicsLayer {
                            transformOrigin = TransformOrigin(cx / size.width.coerceAtLeast(1f), geometry.y(depthOf(i)) / size.height.coerceAtLeast(1f))
                            rotationZ = ((angles[layer.name] ?: 0f) + drift()) * 0.5f
                        }
                    ) {
                        val c = Offset(cx, geometry.y(depthOf(i)))
                        val rr = r * plate(depthOf(i)).rx
                        for (k in 0 until 36) {
                            val a = Math.toRadians(k * 10.0)
                            val long = k % 3 == 0
                            val r1 = rr * 1.10f
                            val r2 = rr * (if (long) 1.16f else 1.13f)
                            drawLine(
                                (if (long) Sky.CopperHi else Sky.Steel).copy(alpha = if (long) 0.7f else 0.35f),
                                Offset(c.x + (r1 * cos(a)).toFloat(), c.y + (r1 * sin(a)).toFloat()),
                                Offset(c.x + (r2 * cos(a)).toFloat(), c.y + (r2 * sin(a)).toFloat()),
                                strokeWidth = if (long) 3f else 1.6f, cap = StrokeCap.Round
                            )
                        }
                    }
                    layer.apps.forEachIndexed { j, app ->
                        fun ang(): Double {
                            val base = (angles[layer.name] ?: 0f) + drift() * (if (i == active) 1f else 0.6f)
                            return Math.toRadians((base + j * 360.0 / m) + if (m == 1) 90.0 else -90.0)
                        }
                        LayerIcon(
                            app = app,
                            iconSize = iconDp,
                            front = front,
                            layerNames = layerNames,
                            onSelectLayer = { select(i) },
                            onMoved = onLayoutChanged,
                            position = {
                                val pl = plate(depthOf(i))
                                val a = ang()
                                Offset(
                                    (cx + r * pl.rx * cos(a) - iconPx / 2).toFloat(),
                                    (geometry.y(depthOf(i)) + r * pl.ry * sin(a) - iconPx / 2).toFloat()
                                )
                            },
                            tappable = { depthOf(i) < 0.5f || sin(ang()) > -0.3 },
                            look = {
                                val dd = depthOf(i)
                                val pl = plate(dd)
                                val k = (dd.coerceIn(0f, 1f))
                                val sn = sin(ang()).toFloat()
                                val persp = 1f - k * (0.09f - 0.09f * sn)
                                val fade = (1f - k * (0.5f - 0.5f * sn) * 0.55f).coerceIn(0f, 1f)
                                pl.sc * persp to fade
                            }
                        )
                    }
                }
            }
            Box(
                Modifier
                    .zIndex(10f)
                    .offset { IntOffset((cx - with(density) { coreDp.toPx() } / 2).roundToInt(), (cy - with(density) { coreDp.toPx() } / 2).roundToInt()) }
                    .size(coreDp)
                    .clip(CircleShape)
                    .onGloballyPositioned { coords -> onCorePositioned(coords.boundsInRoot().center) }
                    .semantics { contentDescription = "Skyla core. Tap for apps, hold to talk or cancel." }
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onCoreTap,
                        onLongClick = onCoreHold
                    ),
                contentAlignment = Alignment.Center
            ) {
                CoreOrb(status.mode, size = coreDp, launcher = true)
            }
            LayerDots(
                names = layers.map { it.name },
                active = active,
                onPick = { select(it) },
                modifier = Modifier
                    .zIndex(11f)
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LayerIcon(
    app: AppEntry,
    iconSize: androidx.compose.ui.unit.Dp,
    front: Boolean,
    layerNames: List<String>,
    onSelectLayer: () -> Unit,
    onMoved: () -> Unit,
    position: () -> Offset,
    tappable: () -> Boolean = { true },
    look: () -> Pair<Float, Float> = { 1f to 1f }
) {
    val tapRule = rememberUpdatedState(tappable)
    val canTap by remember { derivedStateOf { tapRule.value() } }
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val icon = rememberAppIcon(app, if (front) IconLook.NORMAL else IconLook.GREY)
    Box(
        Modifier
            .size(iconSize)
            .graphicsLayer {
                val at = position()
                translationX = at.x
                translationY = at.y
                val (sc, fa) = look()
                scaleX = sc
                scaleY = sc
                alpha = fa
            }
    ) {
        if (front) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Sky.Electric.copy(alpha = 0.40f), Color.Transparent)))
            )
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Sky.Steel.copy(alpha = 0.55f), Sky.PanelHi.copy(alpha = 0.95f))))
                    .border(1.2.dp, Sky.Electric.copy(alpha = 0.55f), CircleShape)
            )
        }
        Box(
            if (!front && !canTap) Modifier.fillMaxSize().padding(7.dp)
            else Modifier
                .fillMaxSize()
                .padding(if (front) 5.dp else 7.dp)
                .semantics { contentDescription = if (front) app.label else "Layer with ${app.label}" }
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (front) launchApp(ctx, app) else onSelectLayer() },
                    onLongClick = { if (front) menu = true else onSelectLayer() }
                )
        ) {
            if (icon != null) {
                Image(
                    icon, app.label, Modifier.fillMaxSize()
                )
            }
        }
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text(app.label, fontWeight = FontWeight.Bold) }, onClick = {
                menu = false
                launchApp(ctx, app)
            })
            HorizontalDivider()
            layerNames.forEach { name ->
                DropdownMenuItem(text = { Text("Move to $name") }, onClick = {
                    menu = false
                    OrbitLayers.moveTo(app, name)
                    onMoved()
                })
            }
            HorizontalDivider()
            DropdownMenuItem(text = { Text("App info") }, onClick = {
                menu = false
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${app.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            })
        }
    }
}

@Composable
private fun LayerDots(names: List<String>, active: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier) {
    Box(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            names.forEachIndexed { i, name ->
                Box(
                    Modifier.size(24.dp)
                        .semantics { contentDescription = "Layer dot $name" }
                        .clickable { onPick(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(if (i == active) 9.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (i == active) Sky.Electric else Sky.Steel.copy(alpha = 0.6f)))
                }
            }
            Spacer(Modifier.width(10.dp))
            Text(
                names.getOrNull(active) ?: "",
                fontFamily = Sky.Orbitron, fontSize = 10.sp, color = Sky.Ice, letterSpacing = 2.sp
            )
        }
    }
}

private class Plate(val rx: Float, val ry: Float, val sc: Float, val al: Float)

private val plateKeys = listOf(
    -1f to Plate(0.94f, 0.94f, 0.90f, 0f),
    0f to Plate(1f, 1f, 1f, 1f),
    1f to Plate(0.96f, 0.26f, 0.84f, 1f),
    2f to Plate(0.90f, 0.22f, 0.70f, 0.95f),
    3f to Plate(0.82f, 0.18f, 0.58f, 0f)
)

private fun plate(d: Float): Plate {
    val x = d.coerceIn(-1f, 3f)
    for (k in 0 until plateKeys.size - 1) {
        val (x0, a) = plateKeys[k]
        val (x1, b) = plateKeys[k + 1]
        if (x <= x1) {
            val t = ((x - x0) / (x1 - x0)).coerceIn(0f, 1f)
            fun l(p: Float, q: Float) = p + (q - p) * t
            return Plate(l(a.rx, b.rx), l(a.ry, b.ry), l(a.sc, b.sc), l(a.al, b.al))
        }
    }
    return plateKeys.last().second
}

private fun depthBand(i: Int, pos: Float, n: Int): Int {
    var d = (i - pos) % n
    if (d < 0) d += n
    if (d > n - 1) d -= n
    return if (d > 2.9f) 6 else floor(d * 2f).toInt()
}
