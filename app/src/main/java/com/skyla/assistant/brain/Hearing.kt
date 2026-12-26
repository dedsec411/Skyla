package com.skyla.assistant.brain

object Hearing {
    private val markers = setOf(
        "ko", "ka", "ki", "ke", "se", "par", "mein", "hai", "hain", "hoon", "ho", "karo", "kar", "karna", "karni", "lagao", "laga", "jalao", "jala", "band", "kholo", "khol", "chalao", "chala", "batao", "bata",
        "bhejo", "bhej", "parho", "sunao", "suna", "dikhao", "kya", "kab", "kahan", "kitne", "kitni", "kaisa", "kaise", "kaun", "kaunsi", "mera", "meri", "mere", "mujhe", "main", "tum", "aap", "nahi", "haan", "shukriya",
        "awaz", "roshni", "gana", "gaane", "agla", "agli", "pichla", "mausam", "aaj", "kal", "abhi", "baje", "subah", "shaam", "raat", "dopehar", "yaad", "dilana", "utha", "jaga", "dena", "lena", "theek", "acha", "bohat", "aur", "raha", "rahi", "rahe", "gaya", "gayi", "jawab", "rasta", "ghar", "wapis", "zyada", "kam", "barhao", "roko", "likho", "chup", "bas", "do", "lo", "yaar", "bhai", "zara", "hua", "nai", "wo", "yeh", "hum", "tasveer", "khencho"
    )
    val ENGLISH = setOf(
        "a", "an", "the", "is", "are", "was", "to", "of", "in", "on", "at", "it", "i", "you", "we", "he", "she", "they", "my", "me", "your", "and", "or", "for", "not", "do", "did", "so", "no", "yes", "be", "have", "has", "had", "will", "can", "but", "if", "this", "that", "with", "from", "by", "as", "up", "out", "go", "get", "buy", "milk", "bread", "book", "bring", "see", "late", "here", "there", "ok", "okay", "hi", "hello", "bye", "name", "sun", "moon", "man", "sale", "new", "old", "good", "bad", "home", "work", "gym", "dinner", "lunch", "rent", "bill", "tea", "food", "pen", "bag", "car", "bus", "taxi"
    )
    private val strong = markers - setOf("do", "main", "band", "ho", "se", "par", "hum", "bas", "lo", "kam", "log", "bata", "bhai", "kar")

    fun urduShare(roman: String): Float {
        val w = roman.lowercase().split(" ").filter { it.isNotEmpty() }
        return if (w.isEmpty()) 0f else w.count { it in markers }.toFloat() / w.size
    }

    fun isUrdu(roman: String): Boolean {
        val w = roman.lowercase().split(" ").filter { it.isNotEmpty() }
        val hits = w.count { it in markers }
        val sure = w.count { it in strong }
        return when {
            w.isEmpty() -> false
            w.size == 1 -> sure == 1
            else -> sure >= 1 && hits * 3 >= w.size || hits >= 2 && hits * 2 >= w.size
        }
    }

    fun forMe(loud: Int, before: Int, text: String, asked: Boolean): Boolean {
        val words = text.trim().split(" ").count { it.length > 1 }
        return before >= 40 && loud >= 40 && words >= 2 && loud * 10 >= before * (if (asked) 5 else 7)
    }

    fun repeats(before: String?, now: String): Boolean {
        val a = before?.lowercase()?.split(" ")?.filter { it.length > 1 }?.toSet().orEmpty()
        val b = now.lowercase().split(" ").filter { it.length > 1 }.toSet()
        return a.isNotEmpty() && b.isNotEmpty() && a.count { x -> b.any { SoundMatch.similarity(x, it) >= 0.75f } } * 2 >= maxOf(a.size, b.size)
    }

    private fun person(c: Cmd?): String? = when (c) {
        is Cmd.Call -> c.who
        is Cmd.WaCall -> c.who
        is Cmd.ReplyChat -> c.who
        is Cmd.Sms -> c.who.takeUnless { c.combined }
        is Cmd.WhatsApp -> c.who.takeUnless { c.combined }
        else -> null
    }?.takeIf { it.isNotBlank() }

    private val nameCall = Regex("^(?:video )?(?:call|phone|message|text|whatsapp) (.+?)(?: (?:on|par) whatsapp)?$")

    private fun betterName(english: String, roman: String, contact: (String) -> Float): String {
        val clean = CommandParser.clean(english)
        val first = person(CommandParser.parse(clean)) ?: return english
        val second = nameCall.find(CommandParser.clean(roman))?.groupValues?.get(1)?.trim() ?: return english
        if (second.split(" ").size > 3 || contact(second) < contact(first) + 0.05f) return english
        return clean.replace(first, second)
    }

    fun choose(english: String, roman: String, dictating: Boolean, contact: (String) -> Float = { 0f }): String {
        if (roman.isBlank()) return english
        if (!isUrdu(roman)) return if (dictating) english else betterName(english, roman, contact)
        if (english.isBlank()) return roman
        val parsed = CommandParser.parse(CommandParser.clean(english))
        val solid = !dictating && parsed != null && !RomanUrdu.loose(parsed)
        if (solid && urduShare(roman) < (if (parsed is Cmd.OpenApp) 0.4f else 0.6f) && RomanUrdu.translate(CommandParser.clean(roman)) == null) return english
        return roman
    }
}
