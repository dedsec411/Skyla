package com.skyla.assistant.ears

import com.skyla.assistant.brain.NoteTalk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class VoiceNoteTest {
    private fun tone(hz: Double, rate: Int, seconds: Double) = FloatArray((rate * seconds).toInt()) { (0.5 * sin(2 * PI * hz * it / rate)).toFloat() }
    private fun loud(x: FloatArray) = sqrt(x.drop(1000).dropLast(1000).sumOf { (it * it).toDouble() } / (x.size - 2000))

    @Test fun resamplingKeepsSpeechAndDropsHiss() {
        val kept = VoiceNote.resample(tone(1000.0, 48_000, 1.0), 48_000, 16_000)
        assertEquals(16_000, kept.size)
        assertEquals(0.3535, loud(kept), 0.01)
        assertTrue(loud(VoiceNote.resample(tone(11_000.0, 48_000, 1.0), 48_000, 16_000)) < 0.01)
        assertEquals(0.3535, loud(VoiceNote.resample(tone(1000.0, 44_100, 1.0), 44_100, 16_000)), 0.01)
        assertEquals(0.3535, loud(VoiceNote.resample(tone(1000.0, 8_000, 1.0), 8_000, 16_000)), 0.02)
    }

    @Test fun longNotesAreCutInTheGaps() {
        val x = tone(300.0, 16_000, 40.0)
        for (s in listOf(9, 19, 30)) for (i in s * 16_000 until s * 16_000 + 8_000) x[i] = 0f
        val p = VoiceNote.pieces(x)
        assertEquals(0, p.first().first)
        assertEquals(x.size - 1, p.last().last)
        for (i in 1 until p.size) assertEquals(p[i - 1].last + 1, p[i].first)
        assertTrue(p.all { it.last - it.first < 13 * 16_000 })
        assertTrue(p.drop(1).any { abs(it.first - 9.25 * 16_000) < 4_000 })
    }

    @Test fun silenceIsSkipped() = assertTrue(VoiceNote.pieces(FloatArray(16_000 * 5)).isEmpty())

    @Test fun shortNotesStayWhole() = assertEquals(1, VoiceNote.pieces(tone(300.0, 16_000, 5.0)).size)

    @Test fun timesInANoteBecomeReminders() {
        val m = NoteTalk.moments("yaar kal shaam ko paanch baje mere ghar aa jana aur kitab bhi le aana")
        assertEquals(1, m.size)
        assertTrue(m[0].english, m[0].english.contains("5"))
        assertTrue(NoteTalk.around("yaar kal shaam ko paanch baje mere ghar aa jana", m[0].said).contains("ghar"))
        assertTrue(NoteTalk.moments("main theek hoon tum sunao").isEmpty())
    }
}
