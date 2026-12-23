package com.skyla.assistant.overlay

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.skyla.assistant.R
import com.skyla.assistant.core.Mode
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaState
import com.skyla.assistant.core.SkylaStatus
import com.skyla.assistant.service.SkylaService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

class SkylaOverlay(private val ctx: Context, private val scope: CoroutineScope) {

    companion object {
        @Volatile var current: SkylaOverlay? = null
    }

    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var root: View? = null
    private var orb: OrbView? = null
    private var label: TextView? = null
    private var job: Job? = null

    init {
        current = this
    }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    fun show() {
        main.post { showNow() }
    }

    private fun showNow() {
        val pm = ctx.getSystemService(android.os.PowerManager::class.java)
        val km = ctx.getSystemService(android.app.KeyguardManager::class.java)
        val screenUsable = pm?.isInteractive != false && km?.isKeyguardLocked != true
        if (!Prefs.overlayEnabled || !Settings.canDrawOverlays(ctx) || SkylaState.homeVisible || !screenUsable) {
            if (SkylaState.homeVisible) hideNow()
            return
        }
        if (root != null) return
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f).toInt(), dp(8f).toInt(), dp(18f).toInt(), dp(8f).toInt())
            background = GradientDrawable().apply {
                cornerRadius = dp(30f)
                setColor(Color.parseColor("#EE050D1A"))
                setStroke(dp(1.2f).toInt(), Color.parseColor("#993FA9FF"))
            }
            elevation = dp(8f)
            setOnClickListener { SkylaService.send(ctx, SkylaService.ACTION_CANCEL) }
        }
        val o = OrbView(ctx)
        container.addView(o, LinearLayout.LayoutParams(dp(46f).toInt(), dp(46f).toInt()))
        val t = TextView(ctx).apply {
            setTextColor(Color.parseColor("#FFE6F3FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            typeface = ResourcesCompat.getFont(ctx, R.font.rajdhani_semibold)
            maxLines = 3
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = (ctx.resources.displayMetrics.widthPixels * 0.68f).toInt()
            setPadding(dp(10f).toInt(), 0, 0, 0)
            text = "Listening..."
        }
        container.addView(t, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(44f).toInt()
        }
        try {
            wm?.addView(container, lp)
            root = container
            orb = o
            label = t
            container.alpha = 0f
            container.translationY = -dp(20f)
            container.animate().alpha(1f).translationY(0f).setDuration(220).start()
            job = scope.launch { SkylaState.status.collect { update(it) } }
        } catch (_: Throwable) {
            root = null
        }
    }

    private fun update(s: SkylaStatus) {
        val t = label ?: return
        orb?.mode = s.mode
        orb?.level = SkylaState.levels.value
        t.text = when (s.mode) {
            Mode.LISTENING -> s.heard.ifBlank { "Listening..." }
            Mode.THINKING -> if (s.heard.isNotBlank()) "“${s.heard}”" else "Thinking..."
            Mode.SPEAKING -> s.reply.ifBlank { "..." }
            else -> t.text
        }
    }

    fun hide() {
        main.post { hideNow() }
    }

    fun release() {
        hide()
        if (current === this) current = null
    }

    private fun hideNow() {
        job?.cancel()
        job = null
        val r = root ?: return
        root = null
        orb?.stop()
        orb = null
        label = null
        try {
            wm?.removeView(r)
        } catch (_: Throwable) {
        }
    }
}

class OrbView(context: Context) : View(context) {
    var mode: Mode = Mode.LISTENING
    var level: Float = 0f
    private var phase = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var shaderKey = -1
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val reactor: android.graphics.Bitmap? by lazy {
        try {
            val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
            android.graphics.BitmapFactory.decodeResource(resources, com.skyla.assistant.R.drawable.reactor, o)
        } catch (_: Throwable) {
            null
        }
    }
    private var coreShader: RadialGradient? = null
    private val anim = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 2400
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            phase = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        anim.start()
    }

    fun stop() = anim.cancel()

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2
        val cy = h / 2
        val r = minOf(w, h) / 2 * 0.92f
        val violet = Color.parseColor("#3FA9FF")
        val cyan = Color.parseColor("#A6E3FF")
        val pink = Color.parseColor("#C8553A")
        val accent = when (mode) {
            Mode.LISTENING -> cyan
            Mode.THINKING -> pink
            else -> violet
        }
        val speed = when (mode) {
            Mode.THINKING -> 3f
            Mode.LISTENING -> 1.6f
            else -> 1f
        }
        val pulse = 1f + level * 0.18f + 0.04f * sin(Math.toRadians((phase * 2).toDouble())).toFloat()
        paint.style = Paint.Style.FILL
        val key = accent xor width
        if (key != shaderKey || coreShader == null) {
            coreShader = RadialGradient(0f, 0f, r * 0.75f, intArrayOf(Color.argb(170, Color.red(accent), Color.green(accent), Color.blue(accent)), Color.TRANSPARENT), floatArrayOf(0.2f, 1f), Shader.TileMode.CLAMP)
            shaderKey = key
        }
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(pulse, pulse)
        paint.shader = coreShader
        canvas.drawCircle(0f, 0f, r * 0.75f, paint)
        paint.shader = null
        canvas.restore()
        val bmp = reactor
        if (bmp != null) {
            val half = r * 0.68f
            rect.set(cx - half, cy - half, cx + half, cy + half)
            canvas.drawBitmap(bmp, null, rect, bmpPaint)
        }
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = r * 0.09f
        paint.color = accent
        rect.set(cx - r * 0.8f, cy - r * 0.8f, cx + r * 0.8f, cy + r * 0.8f)
        canvas.drawArc(rect, phase * speed, 110f, false, paint)
        canvas.drawArc(rect, phase * speed + 180f, 110f, false, paint)
        paint.strokeWidth = r * 0.05f
        paint.color = if (accent == violet) cyan else violet
        rect.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(rect, -phase * speed * 0.7f, 70f, false, paint)
        canvas.drawArc(rect, -phase * speed * 0.7f + 120f, 70f, false, paint)
        canvas.drawArc(rect, -phase * speed * 0.7f + 240f, 70f, false, paint)
        paint.style = Paint.Style.FILL
        paint.color = pink
        val a = Math.toRadians((phase * speed * 1.3f).toDouble())
        canvas.drawCircle(cx + (r * 0.8f * cos(a)).toFloat(), cy + (r * 0.8f * sin(a)).toFloat(), r * 0.07f, paint)
    }
}
