package com.skyla.assistant.brain

import java.text.Normalizer

object Devanagari {
    private const val NUKTA = '\u093c'
    private const val HALANT = '\u094d'
    private val consonants = "कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसहळ".toList().zip(
        listOf("k", "kh", "g", "gh", "n", "ch", "chh", "j", "jh", "n", "t", "th", "d", "dh", "n", "t", "th", "d", "dh", "n", "p", "f", "b", "bh", "m", "y", "r", "l", "w", "sh", "sh", "s", "h", "l")
    ).toMap()
    private val dotted = mapOf('क' to "q", 'ख' to "kh", 'ग' to "gh", 'ज' to "z", 'झ' to "zh", 'ड' to "r", 'ढ' to "rh", 'फ' to "f")
    private val signs = mapOf('ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u", 'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o", 'ॅ' to "e")
    private val vowels = mapOf('अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u", 'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o", 'ऍ' to "e")
    @Volatile private var words: Map<String, String> = emptyMap()
    @Volatile private var known: Set<String> = emptySet()
    private val glued = listOf(
        "blu tooth" to "bluetooth", "blu tuth" to "bluetooth", "izi paisa" to "easypaisa", "ezi paisa" to "easypaisa", "easy paisa" to "easypaisa", "jaz cash" to "jazzcash", "wai fai" to "wifi", "vai fai" to "wifi", "hot spot" to "hotspot",
        "you tube" to "youtube", "snap chat" to "snapchat", "face book" to "facebook", "insta gram" to "instagram", "cap cut" to "capcut", "screen shot" to "screenshot", "flash light" to "flashlight", "tik tok" to "tiktok", "aise mes" to "sms", "es em es" to "sms", "islam aabad" to "islamabad", "islam abad" to "islamabad", "faisal abad" to "faisalabad", "faisal aabad" to "faisalabad", "waibet" to "vibrate", "waibret" to "vibrate", "sait" to "silent", "note kho" to "notes kholo", "maisejej" to "message", "mesejes" to "message", "kwaiz" to "quiz", "kois" to "quiz", "dilana hai ke" to "dilana ke", "likadang" to "linkedin", "mazi paisa" to "easypaisa", "faj hi paisa" to "easypaisa", "jawab doge ke" to "jawab do ke", "kvata ka" to "quetta ka", "kwata ka" to "quetta ka", "lata on karo" to "data on karo", "lata band karo" to "data band karo", "kaun s" to "kaunsi", "snip chet" to "snapchat", "blu tuth" to "bluetooth", "izi paisa" to "easypaisa", "linkedin ing" to "linkedin", "saiz" to "size", "kaun si" to "kaunsi", "whats app" to "whatsapp", "whats ep" to "whatsapp", "wats ep" to "whatsapp", "play store" to "playstore", "git hub" to "github", "play list" to "playlist"
    )
    private val targets = listOf(
        "torch", "light", "flashlight", "whatsapp", "instagram", "facebook", "youtube", "snapchat", "tiktok", "telegram", "messenger", "chrome", "gmail", "maps", "camera", "gallery", "calculator", "settings", "spotify", "daraz", "easypaisa", "jazzcash", "capcut", "pubg", "netflix", "calendar", "clock",
        "contacts", "notes", "linkedin", "github", "discord", "wifi", "bluetooth", "hotspot", "data", "mobile", "internet", "alarm", "timer", "battery", "volume", "music", "brightness", "screen", "screenshot", "silent", "vibrate", "normal", "notification", "notifications", "photo", "selfie", "email", "reminder", "cancel", "message", "video",
        "karachi", "lahore", "islamabad", "peshawar", "multan", "quetta", "faisalabad", "rawalpindi", "mardan", "abbottabad", "dubai", "london", "kholo", "chalao", "lagao", "jalao", "batao", "bhejo", "parho", "sunao", "barhao", "mausam", "awaz", "roshni", "dilana"
    )

    fun load(text: String) {
        words = text.lines().map { it.split("\t") }.filter { it.size == 2 }.associate { it[0] to it[1] }
        known = words.values.flatMap { it.split(" ") }.toSet()
    }

    fun key(word: String): String = Normalizer.normalize(Normalizer.normalize(word, Normalizer.Form.NFD).filter { it != NUKTA && it != '\u200d' && it != '\u200c' }, Normalizer.Form.NFC)

    fun roman(text: String): String = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ") { w -> words[key(w)] ?: spell(w) }.let { repair(it) }

    fun plain(text: String): String = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ") { w -> words[key(w)] ?: spell(w) }

    fun repair(roman: String): String {
        var t = " $roman "
        for ((a, b) in glued) t = t.replace(" $a ", " $b ")
        val list = t.trim().split(" ")
        return list.mapIndexed { i, w ->
            if (w.length < 4 || w in known || list.getOrNull(i + 1) in setOf("ko", "bhai", "khan", "sahab", "baji")) return@mapIndexed w
            val best = targets.map { it to SoundMatch.similarity(w, it) }.maxByOrNull { it.second } ?: return@mapIndexed w
            if (best.second >= (if (w.length < 6) 0.74f else 0.66f)) best.first else w
        }.joinToString(" ")
    }

    private fun spell(word: String): String {
        val s = Normalizer.normalize(word, Normalizer.Form.NFD)
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val base = consonants[c]
            if (base != null) {
                val soft = i + 1 < s.length && s[i + 1] == NUKTA
                out.append(if (soft) dotted[c] ?: base else base)
                if (soft) i++
                val next = s.getOrNull(i + 1)
                when {
                    next == null -> Unit
                    next == HALANT -> i++
                    signs[next] != null -> {
                        out.append(signs[next])
                        i++
                    }
                    next == 'ं' || next == 'ँ' || next == 'ः' -> out.append('a')
                    out.length > 2 && consonants[next] != null && signs[s.getOrNull(i + 2)] != null -> Unit
                    else -> out.append('a')
                }
            } else when (c) {
                'ं', 'ँ' -> out.append('n')
                'ः' -> out.append('h')
                else -> vowels[c]?.let { out.append(it) } ?: if (c.code < 128) out.append(c) else Unit
            }
            i++
        }
        return out.toString()
    }
}
