package com.skyla.assistant.ears

import org.junit.Assert.*
import org.junit.Test

class SpeakerGateTest {
    @Test fun rejectsInvalidProfilesAndOtherSpeakers() {
        val owner = floatArrayOf(1f, 0f)
        val other = floatArrayOf(0f, 1f)
        val profile = SpeakerProfile.from(listOf(owner, floatArrayOf(2f, 0.1f)))!!
        val decoded = SpeakerProfile.decode(profile.encode())!!
        assertTrue(decoded.matches(owner))
        assertFalse(decoded.matches(other))
        assertFalse(decoded.consistent(other))
        assertFalse(decoded.matches(null))
        assertFalse(decoded.matches(floatArrayOf(Float.NaN, 1f)))
        assertFalse(decoded.matches(floatArrayOf(1f)))
        assertNull(SpeakerProfile.from(listOf(FloatArray(2))))
        assertNull(SpeakerProfile.decode(ByteArray(7)))
    }

    @Test fun interruptionIsDiscardedAndOwnerCanContinue() {
        val gate = SpeakerGate { audio -> audio.all { it > 0f } }
        fun utterance(level: Float): SpeakerGate.Result {
            repeat(5) {
                assertSame(SpeakerGate.Result.Pending, gate.offer(FloatArray(1600) { level }, true, false))
            }
            return gate.offer(FloatArray(1600) { level }, false, true)
        }
        assertTrue(utterance(0.25f) is SpeakerGate.Result.Accepted)
        assertSame(SpeakerGate.Result.Rejected, utterance(-0.5f))
        val next = utterance(0.5f) as SpeakerGate.Result.Accepted
        assertTrue(next.samples.all { it == 0.5f })
    }

    @Test fun longSpeechIsRecheckedAndResetDropsPendingAudio() {
        var checks = 0
        val gate = SpeakerGate { ++checks == 1 }
        repeat(15) { assertSame(SpeakerGate.Result.Pending, gate.offer(FloatArray(1600), true, false)) }
        assertTrue(gate.offer(FloatArray(1600), true, false) is SpeakerGate.Result.Accepted)
        assertSame(SpeakerGate.Result.Rejected, gate.offer(FloatArray(1600), false, true))
        assertEquals(2, checks)
        repeat(4) { gate.offer(FloatArray(1600), true, false) }
        gate.reset()
        assertSame(SpeakerGate.Result.Quiet, gate.offer(FloatArray(1600), false, false))
        assertEquals(2, checks)
    }

    @Test fun cancelledEnrollmentCannotAcceptDelayedSamples() {
        VoiceEnrollment.begin()
        VoiceEnrollment.record()
        val old = VoiceEnrollment.state.value!!
        VoiceEnrollment.cancel()
        VoiceEnrollment.begin()
        VoiceEnrollment.record()
        VoiceEnrollment.accept(old, floatArrayOf(1f, 0f))
        assertEquals(0, VoiceEnrollment.state.value!!.index)
        assertNull(VoiceEnrollment.profile())
        VoiceEnrollment.cancel()
    }
}
