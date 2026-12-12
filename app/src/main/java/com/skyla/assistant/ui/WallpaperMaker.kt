package com.skyla.assistant.ui

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.view.WindowManager
import androidx.core.content.res.ResourcesCompat
import com.skyla.assistant.R
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

object WallpaperMaker {

    fun render(context: Context, w: Int, h: Int, lock: Boolean = true): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val electric = Color.parseColor("#3FA9FF")
        val ice = Color.parseColor("#A6E3FF")
        val copper = Color.parseColor("#C8553A")
        val steel = Color.parseColor("#9AA8B8")

        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(Color.parseColor("#06101E"), Color.parseColor("#03070F"), Color.parseColor("#010309")), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null

        val cx = w / 2f
        val cy = if (lock) h * 0.64f else h * 0.55f
        val r = w * (if (lock) 0.30f else 0.36f)

        p.color = Color.argb(16, 63, 169, 255)
        p.strokeWidth = 1f
        val step = w / 12f
        var gx = 0f
        while (gx <= w) {
            c.drawLine(gx, 0f, gx, h.toFloat(), p)
            gx += step
        }
        var gy = 0f
        while (gy <= h) {
            c.drawLine(0f, gy, w.toFloat(), gy, p)
            gy += step
        }

        val rnd = Random(7)
        repeat(110) {
            val x = rnd.nextFloat() * w
            val y = rnd.nextFloat() * h
            p.color = Color.argb(30 + rnd.nextInt(120), 166, 227, 255)
            c.drawCircle(x, y, 0.8f + rnd.nextFloat() * 1.6f, p)
        }

        p.shader = RadialGradient(cx, cy, r * 2.6f, intArrayOf(Color.argb(150, 63, 169, 255), Color.argb(55, 31, 95, 158), Color.TRANSPARENT), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, r * 2.6f, p)
        p.shader = null

        p.style = Paint.Style.STROKE
        p.color = Color.argb(120, Color.red(electric), Color.green(electric), Color.blue(electric))
        p.strokeWidth = 2.2f
        p.pathEffect = DashPathEffect(floatArrayOf(14f, 12f), 0f)
        c.drawCircle(cx, cy, r * 1.55f, p)
        p.pathEffect = null
        p.color = Color.argb(90, Color.red(steel), Color.green(steel), Color.blue(steel))
        p.strokeWidth = 1.4f
        c.drawCircle(cx, cy, r * 1.95f, p)
        p.strokeCap = Paint.Cap.ROUND
        for (k in 0 until 72) {
            val a = Math.toRadians(k * 5.0)
            val long = k % 6 == 0
            val r1 = r * 1.72f
            val r2 = r * (if (long) 1.84f else 1.77f)
            p.color = if (long) Color.argb(200, Color.red(copper), Color.green(copper), Color.blue(copper)) else Color.argb(90, Color.red(ice), Color.green(ice), Color.blue(ice))
            p.strokeWidth = if (long) 4f else 2f
            c.drawLine(cx + (r1 * cos(a)).toFloat(), cy + (r1 * sin(a)).toFloat(), cx + (r2 * cos(a)).toFloat(), cy + (r2 * sin(a)).toFloat(), p)
        }
        p.strokeWidth = 5f
        p.color = Color.argb(210, Color.red(electric), Color.green(electric), Color.blue(electric))
        val arc = RectF(cx - r * 1.38f, cy - r * 1.38f, cx + r * 1.38f, cy + r * 1.38f)
        c.drawArc(arc, -60f, 70f, false, p)
        c.drawArc(arc, 120f, 70f, false, p)
        p.color = Color.argb(200, Color.red(copper), Color.green(copper), Color.blue(copper))
        p.strokeWidth = 3f
        val arc2 = RectF(cx - r * 2.08f, cy - r * 2.08f, cx + r * 2.08f, cy + r * 2.08f)
        c.drawArc(arc2, 200f, 40f, false, p)
        c.drawArc(arc2, 20f, 40f, false, p)
        p.style = Paint.Style.FILL

        if (lock) {
            try {
                val reactor = android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.reactor)
                val half = r * 1.08f
                val bp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                c.drawBitmap(reactor, null, RectF(cx - half, cy - half, cx + half, cy + half), bp)
                p.shader = RadialGradient(cx, cy, r * 0.42f, intArrayOf(Color.argb(150, 255, 255, 255), Color.argb(90, 166, 227, 255), Color.TRANSPARENT), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
                p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SCREEN)
                c.drawCircle(cx, cy, r * 0.42f, p)
                p.xfermode = null
                p.shader = null
            } catch (_: Throwable) {
            }
        }

        val font = try {
            ResourcesCompat.getFont(context, R.font.orbitron_bold)
        } catch (_: Throwable) {
            Typeface.DEFAULT_BOLD
        }
        p.typeface = font
        p.textAlign = Paint.Align.CENTER
        p.textSize = w * 0.05f
        p.letterSpacing = 0.45f
        p.color = Color.argb(230, Color.red(ice), Color.green(ice), Color.blue(ice))
        p.setShadowLayer(18f, 0f, 0f, electric)
        c.drawText("SKYLA", cx, cy + r * 2.45f, p)
        p.clearShadowLayer()
        p.textSize = w * 0.026f
        p.letterSpacing = 0.3f
        p.color = Color.argb(170, Color.red(copper), Color.green(copper), Color.blue(copper))
        c.drawText(if (lock) "SAY  SKYLA  ANYTIME" else "CORE ONLINE", cx, cy + r * 2.45f + w * 0.06f, p)
        return bmp
    }

    fun apply(context: Context): Boolean {
        return try {
            val wmgr = context.getSystemService(WindowManager::class.java)
            val (w, h) = if (Build.VERSION.SDK_INT >= 30) {
                val b = wmgr.maximumWindowMetrics.bounds
                b.width() to b.height()
            } else {
                val dm = context.resources.displayMetrics
                dm.widthPixels to dm.heightPixels
            }
            val wp = WallpaperManager.getInstance(context)
            wp.setBitmap(render(context, w, h, lock = false), null, true, WallpaperManager.FLAG_SYSTEM)
            wp.setBitmap(render(context, w, h, lock = true), null, true, WallpaperManager.FLAG_LOCK)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
