package com.skyla.assistant.ears

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class BluetoothVoiceTest {
    @After fun stop() = VoiceEnrollment.cancel()

    @Test fun needsLiveBluetoothRouteForEachOfSixSamples() {
        VoiceEnrollment.begin(true)
        assertEquals(6, VoiceEnrollment.phrases.size)
        VoiceEnrollment.record()
        VoiceEnrollment.accept(VoiceEnrollment.state.value!!, floatArrayOf(1f, 0f))
        assertEquals(0, VoiceEnrollment.state.value!!.index)
        repeat(6) { index ->
            assertNull(VoiceEnrollment.profile())
            VoiceEnrollment.record()
            val step = VoiceEnrollment.state.value!!
            assertEquals(index, step.index)
            assertFalse(VoiceEnrollment.micReady.value)
            VoiceEnrollment.markReady(step)
            VoiceEnrollment.accept(step, floatArrayOf(1f, 0f))
        }
        val profile = VoiceEnrollment.profile()!!
        assertTrue(profile.matches(floatArrayOf(1f, 0f)))
        assertFalse(profile.matches(floatArrayOf(0f, 1f)))
        VoiceEnrollment.cancel()
        assertFalse(VoiceEnrollment.bluetooth)
        assertFalse(VoiceEnrollment.micReady.value)
        assertNull(VoiceEnrollment.profile())
    }

    @Test fun wrongSpeakerAndStaleCallbacksCannotEnroll() {
        VoiceEnrollment.begin(true)
        VoiceEnrollment.record()
        val first = VoiceEnrollment.state.value!!
        VoiceEnrollment.markReady(first)
        VoiceEnrollment.accept(first, floatArrayOf(1f, 0f))
        VoiceEnrollment.record()
        val second = VoiceEnrollment.state.value!!
        VoiceEnrollment.markReady(first)
        assertFalse(VoiceEnrollment.micReady.value)
        VoiceEnrollment.markReady(second)
        VoiceEnrollment.accept(second, floatArrayOf(0f, 1f))
        assertEquals(1, VoiceEnrollment.state.value!!.index)
        assertNotNull(VoiceEnrollment.state.value!!.error)
        VoiceEnrollment.begin()
        assertFalse(VoiceEnrollment.bluetooth)
        VoiceEnrollment.record()
        VoiceEnrollment.accept(second, floatArrayOf(1f, 0f))
        assertEquals(0, VoiceEnrollment.state.value!!.index)
    }
}
