package com.skyla.assistant.ears

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Memory-only session shared by the foreground settings screen and the single mic worker. */
internal object VoiceEnrollment {
    val phrases = listOf(
        "Skyla, what time is it?",
        "Skyla",
        "Set an alarm for seven tomorrow morning",
        "Skyla, open my messages",
        "Search for the weather this weekend",
        "Skyla, lock my phone"
    )
    data class Step(val index: Int, val recording: Boolean = false, val error: String? = null)
    private val current = MutableStateFlow<Step?>(null)
    val state = current.asStateFlow()
    val active get() = current.value != null
    @Volatile var bluetooth = false
        private set
    private val live = MutableStateFlow(false)
    val micReady = live.asStateFlow()
    @Synchronized fun markReady(step: Step) {
        if (current.value === step && step.recording) live.value = true
    }
    private val samples = mutableListOf<FloatArray>()

    @Synchronized fun begin(useBluetooth: Boolean = false) {
        cancel()
        bluetooth = useBluetooth
        current.value = Step(0)
    }

    @Synchronized fun record() {
        val step = current.value ?: return
        live.value = false
        if (!step.recording && step.index < phrases.size) current.value = Step(step.index, true)
    }

    @Synchronized fun fail(step: Step, message: String) {
        if (current.value === step) current.value = Step(step.index, error = message)
    }

    @Synchronized fun accept(step: Step, vector: FloatArray?) {
        if (current.value !== step || !step.recording) return
        if (bluetooth && !live.value) {
            fail(step, "Wait for the Bluetooth microphone before speaking.")
            return
        }
        if (vector == null || SpeakerProfile.from(listOf(vector)) == null) {
            fail(step, "I need a clearer sample. Please try again.")
            return
        }
        if (samples.isNotEmpty() && SpeakerProfile.from(samples)?.consistent(vector) != true) {
            fail(step, "This sounds different. Try again in a quiet place.")
            return
        }
        samples.add(vector)
        current.value = Step(samples.size)
    }

    @Synchronized fun profile(): SpeakerProfile? =
        if (samples.size == phrases.size) SpeakerProfile.from(samples) else null

    @Synchronized fun cancel() {
        current.value = null
        bluetooth = false
        live.value = false
        samples.forEach { it.fill(0f) }
        samples.clear()
    }
}
