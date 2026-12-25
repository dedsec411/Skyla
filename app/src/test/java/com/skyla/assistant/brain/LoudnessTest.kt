package com.skyla.assistant.brain

import com.skyla.assistant.voice.evenGain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class LoudnessTest {
    private fun tone(level: Float) = FloatArray(22050) { level * sin(2 * PI * 220 * it / 22050).toFloat() }
    private fun peak(level: Float) = level * evenGain(tone(level))

    @Test fun quiet_and_loud_voices_meet() {
        assertEquals(peak(0.1f), peak(0.25f), 0.01f)
    }

    @Test fun never_clips_and_silence_stays() {
        val spiky = tone(0.05f).also { it[500] = 0.9f }
        assertTrue(0.9f * evenGain(spiky) <= 0.951f)
        assertEquals(1f, evenGain(FloatArray(22050)), 0f)
    }
}
