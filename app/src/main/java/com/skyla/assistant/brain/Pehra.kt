package com.skyla.assistant.brain

import kotlin.math.acos
import kotlin.math.sqrt

object Pehra {
    private val find = Regex(
        "^(?:(?:oye|arey|are|o|acha|yaar) )?(?:(?:tum |aap |tu )?(?:kahan|kidhar|kaha|kahaan)(?: par| pe)? (?:ho|hai|hain|ho tum|ho aap|ho yaar|hai tu|gayi|gayi ho|chali gayi|gum ho|gum ho gayi)|" +
            "(?:mera |apna |mera yeh |ye )?(?:phone|mobile) (?:kahan|kidhar|kaha|kahaan) (?:hai|he|gaya|gaya hai|rakha hai|para hai|chala gaya)|" +
            "(?:mera |apna )?(?:phone|mobile) (?:dhoondo|dhundo|dhoond do|dhund do|dhoondho|nahi mil raha|gum gaya|gum ho gaya|gum gaya hai|gum ho gaya hai)|" +
            "(?:awaz|awaaz) do|where are you|where'?s my phone|where is my phone|where'?s the phone|find my phone|find the phone|ring my phone|i can'?t find my phone|i lost my phone)$"
    )
    private val arm = Regex(
        "^(?:(?:mere |mera )?(?:phone |mobile )?(?:ka |ki |par |pe |pr )?(?:pehra|pahra|pehera|pera) (?:do|dena|de|de do|dey|shuru|shuru karo|lagao|laga do|on|on karo|mode|mode on)|" +
            "(?:phone |mobile |mere phone |mere mobile )(?:ki |par |pe )(?:hifazat|nazar|nigrani) (?:karo|karna|rakho|rakhna)|" +
            "(?:chor|chori|anti theft|theft|guard|pocket)(?: wala| ka)? (?:alarm|mode|alarm mode)(?: on| lagao| laga do| on karo| chalao)?|" +
            "guard (?:my |the )?phone|watch my phone|protect my phone|turn on (?:the )?(?:guard|anti theft|theft)(?: mode| alarm)?)$"
    )
    private val off = Regex("^(?:(?:pehra|pahra|pehera|guard mode|guard|chor alarm|theft alarm|anti theft)(?: mode| alarm)? (?:band karo|band kar do|band|khatam|khatam karo|hatao|hata do|off|off karo|stop)|(?:stop|turn off|disable) (?:the )?(?:pehra|guard mode|guard|guarding|theft alarm|anti theft)(?: mode| alarm)?|stop guarding(?: my phone)?)$")

    fun parse(t: String): Cmd? = when {
        find.matches(t) -> Cmd.Guard("find")
        off.matches(t) -> Cmd.Guard("off")
        arm.matches(t) -> Cmd.Guard("arm")
        else -> null
    }

    class Sense(private val tilt: Double = 14.0, private val jolt: Float = 1.6f, private val settle: Int = 15) {
        private val base = FloatArray(3)
        private val slow = FloatArray(3)
        private var n = 0
        private var hits = 0f

        fun reset() {
            base.fill(0f)
            n = 0
            hits = 0f
        }

        fun offer(x: Float, y: Float, z: Float): Boolean {
            val s = floatArrayOf(x, y, z)
            if (n < settle) {
                for (i in 0..2) base[i] += s[i] / settle
                n++
                if (n == settle) base.copyInto(slow)
                return false
            }
            var d = 0f
            for (i in 0..2) d += (s[i] - slow[i]) * (s[i] - slow[i])
            hits = if (sqrt(d) > jolt) hits + 1f else (hits - 0.35f).coerceAtLeast(0f)
            for (i in 0..2) slow[i] = slow[i] * 0.7f + s[i] * 0.3f
            return hits >= 2.6f || angle(base, slow) > tilt
        }

        private fun angle(a: FloatArray, b: FloatArray): Double {
            fun len(v: FloatArray) = sqrt((v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).toDouble())
            val l = len(a) * len(b)
            if (l < 1.0) return 0.0
            return Math.toDegrees(acos(((a[0] * b[0] + a[1] * b[1] + a[2] * b[2]) / l).coerceIn(-1.0, 1.0)))
        }
    }
}
