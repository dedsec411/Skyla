package com.skyla.assistant.ears

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

class VoiceLabTest {
    private fun run(vararg parts: Pair<Int, Float>): Pair<VoiceLab.Ending, Int> {
        val e = VoiceLab.Endpoint()
        var ms = 0
        for ((length, level) in parts) repeat(length / 30) {
            ms += 30
            val r = e.feed(level)
            if (r != VoiceLab.Ending.LISTENING) return r to ms
        }
        return VoiceLab.Ending.LISTENING to ms
    }

    @Test fun stops_a_second_after_the_last_word() {
        val (r, ms) = run(600 to 0.002f, 900 to 0.08f, 500 to 0.002f, 700 to 0.06f, 3000 to 0.002f)
        assertEquals(VoiceLab.Ending.DONE, r)
        assertEquals(3700, ms, 60)
    }

    @Test fun noise_alone_is_silence() {
        assertEquals(VoiceLab.Ending.SILENT, run(9000 to 0.004f).first)
        assertEquals(VoiceLab.Ending.SILENT, run(9000 to 0.012f).first)
        assertEquals(VoiceLab.Ending.SILENT, run(600 to 0.002f, 90 to 0.2f, 9000 to 0.002f).first)
    }

    @Test fun room_noise_after_the_line_does_not_keep_it_waiting() {
        val (r, ms) = run(300 to 0f, 600 to 0.002f, 1500 to 0.09f, 9000 to 0.0085f)
        assertEquals(VoiceLab.Ending.DONE, r)
        assertEquals(3400, ms, 90)
    }

    @Test fun works_over_a_fan() {
        assertEquals(VoiceLab.Ending.DONE, run(600 to 0.012f, 1200 to 0.1f, 3000 to 0.012f).first)
    }

    @Test fun files_are_real_wavs_in_one_zip() {
        val wav = VoiceLab.header(3200) + ByteArray(3200)
        val h = java.nio.ByteBuffer.wrap(wav).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("data", String(wav, 36, 4))
        assertEquals(16000, h.getInt(24))
        assertEquals(3200, h.getInt(40))
        assertEquals(wav.size - 8, h.getInt(4))
        File("build/check.wav").writeBytes(wav)
        val file = File.createTempFile("r1_01", ".wav").apply { writeBytes(wav); deleteOnExit() }
        val out = ByteArrayOutputStream()
        VoiceLab.pack(listOf(file), listOf("torch on karo"), out)
        val zip = ZipInputStream(out.toByteArray().inputStream())
        assertEquals(listOf("lines.txt", file.name), generateSequence { zip.nextEntry }.map { it.name }.toList())
    }

    @Test fun sixty_lines() = assertEquals(60, File("src/main/assets/voice_lines.txt").readLines().filter { it.isNotBlank() }.distinct().size)

    private fun assertEquals(want: Int, got: Int, slack: Int) = org.junit.Assert.assertTrue("$got", kotlin.math.abs(want - got) <= slack)
}
