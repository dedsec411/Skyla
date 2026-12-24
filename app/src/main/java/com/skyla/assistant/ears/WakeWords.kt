package com.skyla.assistant.ears

object WakeWords {
    private class Sound(val name: String, val tokens: String, val boost: Float, val threshold: Float)

    private val sounds = listOf(
        Sound("SKYLOVE", "▁S K Y ▁LOVE", 1.5f, 0.14f),
        Sound("SKYLO", "▁S K Y LO", 1.5f, 0.12f),
        Sound("SKYLAW", "▁S K Y ▁LA", 1.5f, 0.12f),
        Sound("SOKYLA", "▁SO ▁K Y LA", 1.5f, 0.14f),
        Sound("SKYLU", "▁S K Y LU", 1.5f, 0.12f),
        Sound("SCAYLA", "▁S C A Y LA", 1.5f, 0.12f),
        Sound("SKAILA", "▁S K A I LA", 1.5f, 0.12f),
        Sound("SKILA", "▁S K I LA", 1.5f, 0.15f),
        Sound("SGUYLA", "▁S G U Y LA", 1.5f, 0.12f),
        Sound("GUYLA", "▁GU Y LA", 1.5f, 0.22f),
        Sound("GAYLA", "▁GA Y LA", 1.4f, 0.28f),
        Sound("GUYLOVE", "▁GU Y ▁LOVE", 1.3f, 0.30f),
        Sound("CAILA", "▁CA I LA", 1.4f, 0.25f),
        Sound("KYLA", "▁K Y LA", 1.3f, 0.30f)
    )

    private val jaan = listOf("▁MAYBE ▁JO H N", "▁MANY ▁JO H N", "▁ME DI ▁JO H N", "▁VERY ▁JO H N", "▁MA R Y ▁JO H N", "▁ME R Y ▁JO H N", "▁MAYBE ▁DON E", "▁ME RI ▁JO H N")
        .mapIndexed { i, t -> Sound("JAAN$i", t, 1.5f, 0.14f) }

    private fun number(v: Float) = String.format(java.util.Locale.US, "%.3f", v)

    fun list(sensitivity: Float, name: String = "skyla"): String {
        val s = sensitivity.coerceIn(0f, 1f)
        val loosen = 1.6f - 0.923f * s
        return (if (name == "jaan") sounds + jaan else sounds).joinToString("/") {
            "${it.tokens} :${number(it.boost + (s - 0.65f) * 0.5f)} #${number((it.threshold * loosen).coerceIn(0.04f, 0.6f))} @${it.name}"
        }
    }
}
