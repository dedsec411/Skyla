package com.skyla.assistant.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.skyla.assistant.R
import com.skyla.assistant.brain.Ammi

object ReportCard {
    const val W = 1080
    const val H = 1920
    private const val GREEN = 0xFF1E5B44.toInt()
    private const val INK = 0xFF223A73.toInt()
    private const val RED = 0xFFC2281C.toInt()
    private const val PAPER = 0xFFF6F0DC.toInt()

    fun draw(ctx: Context, c: Ammi.Card): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val v = Canvas(bmp)
        val hand = ctx.resources.getFont(R.font.kalam_bold)
        val print = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        val bold = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = GREEN
            strokeWidth = 3f
        }
        fun text(s: String, x: Float, y: Float, size: Float, face: Typeface, color: Int, align: Paint.Align = Paint.Align.LEFT, room: Float = Float.MAX_VALUE) {
            p.typeface = face
            p.color = color
            p.textAlign = align
            p.textSize = size
            while (p.measureText(s) > room && p.textSize > size * 0.55f) p.textSize -= 1f
            v.drawText(s, x, y, p)
        }
        fun block(s: String, x: Float, y: Float, width: Int, size: Float, face: Typeface, color: Int, lines: Int): Float {
            p.typeface = face
            p.color = color
            p.textAlign = Paint.Align.LEFT
            p.textSize = size
            var l = StaticLayout.Builder.obtain(s, 0, s.length, p, width).setLineSpacing(0f, 0.92f).setIncludePad(false).build()
            while (l.lineCount > lines && p.textSize > size * 0.6f) {
                p.textSize -= 1f
                l = StaticLayout.Builder.obtain(s, 0, s.length, p, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 0.92f).setIncludePad(false).build()
            }
            v.save()
            v.translate(x, y)
            l.draw(v)
            v.restore()
            return l.height.toFloat()
        }

        v.drawColor(PAPER)
        val dust = Paint().apply { color = 0x0A5B4A20 }
        val r = java.util.Random(7)
        repeat(900) { v.drawCircle(r.nextInt(W).toFloat(), r.nextInt(H).toFloat(), 1f + r.nextFloat() * 2.4f, dust) }
        v.drawRect(36f, 36f, W - 36f, H - 36f, line.apply { strokeWidth = 7f })
        v.drawRect(50f, 50f, W - 50f, H - 50f, line.apply { strokeWidth = 2f })

        text("AMMI GRAMMAR SCHOOL", W / 2f, 142f, 58f, bold, GREEN, Paint.Align.CENTER, 900f)
        text("Haftawar Report Card  ·  Mazmoon: Mobile Phone", W / 2f, 196f, 30f, print, GREEN, Paint.Align.CENTER, 900f)
        line.strokeWidth = 3f
        v.drawLine(84f, 228f, W - 84f, 228f, line)

        text("Naam", 90f, 308f, 30f, print, GREEN)
        text(c.name, 190f, 310f, 54f, hand, INK, room = 380f)
        v.drawLine(182f, 324f, 580f, 324f, line.apply { strokeWidth = 1.6f })
        text("Muddat", 606f, 308f, 30f, print, GREEN)
        text("${c.span} din", 736f, 310f, 50f, hand, INK, room = 240f)
        v.drawLine(724f, 324f, W - 90f, 324f, line)

        val top = 372f
        val row = 132f
        val rows = c.rows
        val foot = top + 62f + row * 5
        v.drawRect(84f, top, W - 84f, top + 62f, Paint().apply { color = 0x221E5B44 })
        line.strokeWidth = 2.4f
        v.drawRect(84f, top, W - 84f, foot, line)
        v.drawLine(84f, top + 62f, W - 84f, top + 62f, line)
        val x1 = 372f
        val x2 = 596f
        v.drawLine(x1, top, x1, foot, line)
        v.drawLine(x2, top, x2, foot, line)
        text("MAZMOON", 104f, top + 40f, 25f, bold, GREEN)
        text("WAQT", x1 + 20f, top + 40f, 25f, bold, GREEN)
        text("AMMI KE REMARKS", x2 + 20f, top + 40f, 25f, bold, GREEN)
        line.strokeWidth = 1.4f
        for (i in 0 until 5) {
            val y = top + 62f + row * i
            if (i > 0) v.drawLine(84f, y, W - 84f, y, line)
            val it = rows.getOrNull(i) ?: continue
            text(it.subject, 102f, y + 84f, 48f, hand, INK, room = 256f)
            text(it.time, x1 + 16f, y + 84f, 43f, hand, INK, room = 196f)
            block(it.remark, x2 + 16f, y + 18f, (W - 84 - x2 - 30).toInt(), 40f, hand, RED, 2)
        }

        val y = foot + 84f
        text("Kul waqt", 90f, y, 30f, print, GREEN)
        text(c.total, 236f, y + 2f, 56f, hand, INK, room = 350f)
        text("Rozana", 90f, y + 76f, 30f, print, GREEN)
        text(c.perDay, 236f, y + 78f, 56f, hand, INK, room = 350f)

        val left = 90f
        val base = y + 252f
        val most = (c.days.maxOrNull() ?: 1L).coerceAtLeast(3_600_000L).toFloat()
        val bar = Paint(Paint.ANTI_ALIAS_FLAG)
        val today = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK)
        val names = listOf("Itw", "Pir", "Mng", "Bdh", "Jmr", "Jum", "Hft")
        for (i in 0..6) {
            val h = 122f * c.days[i] / most
            val x = left + i * 70f
            bar.color = if (c.days[i] == c.days.max() && h > 0) RED else GREEN
            v.drawRect(x, base - h, x + 46f, base, bar)
            text(names[(today - 1 + i + 1) % 7], x + 23f, base + 32f, 23f, print, GREEN, Paint.Align.CENTER)
        }
        v.drawLine(left - 8f, base, left + 7 * 70f - 14f, base, line)

        v.save()
        v.rotate(-9f, 800f, y + 104f)
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = RED
            strokeWidth = 9f
            strokeCap = Paint.Cap.ROUND
        }
        val loop = Path()
        for (k in 0..80) {
            val a = -1.9 + k * 0.088
            val grow = 1f + 0.05f * kotlin.math.sin(k * 0.23f) + k * 0.0009f
            val px = 800f + (182f * grow * kotlin.math.cos(a)).toFloat()
            val py = y + 104f + (132f * grow * kotlin.math.sin(a)).toFloat()
            if (k == 0) loop.moveTo(px, py) else loop.lineTo(px, py)
        }
        v.drawPath(loop, ring)
        text(c.grade, 800f, y + 104f + (if (c.grade.length > 2) 46f else 62f), if (c.grade.length > 2) 136f else 182f, hand, RED, Paint.Align.CENTER, 290f)
        v.restore()

        var at = base + 78f
        for (n in c.notes.take(2)) at += block("• $n", 90f, at, W - 180, 36f, hand, INK, 1) + 12f
        block(c.verdict, 90f, maxOf(at + 14f, H - 300f), 620, 54f, hand, RED, 2)
        line.strokeWidth = 2f
        v.drawLine(742f, H - 146f, W - 90f, H - 146f, line)
        text("Ammi", 866f, H - 160f, 72f, hand, INK, Paint.Align.CENTER)
        text("Dastakhat", 866f, H - 110f, 26f, print, GREEN, Paint.Align.CENTER)
        text("Skyla ne banaya", 90f, H - 72f, 24f, print, 0xFF7C8A78.toInt())
        return bmp
    }
}
