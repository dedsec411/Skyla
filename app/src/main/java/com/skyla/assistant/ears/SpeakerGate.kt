package com.skyla.assistant.ears

/**
 * Hold speech until it passes verification. Never feed rejected PCM into ASR.
 * Keep a short lead-in for VAD latency, and bound continuous-speech windows.
 */
internal class SpeakerGate(private val verify: (FloatArray) -> Boolean) {
    private val pcm = FloatArray(32_000)
    private var size = 0
    private var collecting = false

    sealed class Result {
        object Quiet : Result()
        object Pending : Result()
        object Rejected : Result()
        class Accepted(val samples: FloatArray) : Result()
    }

    fun reset() {
        pcm.fill(0f, 0, size)
        size = 0
        collecting = false
    }

    fun offer(frame: FloatArray, speaking: Boolean, ended: Boolean): Result {
        require(frame.size in 1..1_600)
        frame.copyInto(pcm, size)
        size += frame.size
        if (!collecting && !speaking && !ended) {
            // Retain 200 ms preceding speech, without forwarding room noise.
            keepTail(3_200)
            return Result.Quiet
        }
        collecting = true
        if (!ended && size < 25_600) return Result.Pending
        // Leave enough audio to verify the end of a long utterance independently.
        val count = if (ended) size else size - 6_400
        val chunk = pcm.copyOf(count)
        if (ended) reset() else keepTail(6_400)
        if (chunk.size >= 4_800 && verify(chunk)) return Result.Accepted(chunk)
        chunk.fill(0f)
        return Result.Rejected
    }

    private fun keepTail(limit: Int) {
        if (size <= limit) return
        pcm.copyInto(pcm, 0, size - limit, size)
        pcm.fill(0f, limit, size)
        size = limit
    }
}
