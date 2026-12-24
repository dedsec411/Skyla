package com.skyla.assistant.brain

object UrduGrammar {
    private val spelling = mapOf(
        "kro" to "karo", "pach" to "paanch", "panch" to "paanch", "pone" to "paune", "pune" to "paune", "fes" to "fees", "sare" to "sarhe", "sade" to "sarhe", "esaenaes" to "sms", "baj" to "baje", "subha" to "subah", "sbha" to "subah", "kia" to "kya", "gyi" to "gayi", "thori" to "thora", "kr" to "kar", "krdo" to "kar do", "kardo" to "kar do", "krna" to "karna", "karna" to "karo", "kar dein" to "kar do", "bje" to "baje", "bjy" to "baje", "bajay" to "baje", "bajy" to "baje",
        "mn" to "mein", "main" to "main", "mai" to "mein", "msg" to "message", "msgs" to "messages", "mjhe" to "mujhe", "mjy" to "mujhe", "mujhay" to "mujhe", "hy" to "hai", "ha" to "hai", "h" to "hai",
        "lgao" to "lagao", "lga" to "laga", "lagado" to "laga do", "lgado" to "laga do", "btao" to "batao", "bta" to "bata", "yad" to "yaad", "dopahar" to "dopehar", "dopeher" to "dopehar", "sham" to "shaam", "rat" to "raat",
        "wtsp" to "whatsapp", "watsapp" to "whatsapp", "whatsap" to "whatsapp", "wi-fi" to "wifi", "ghanta" to "ghante", "ghanty" to "ghante", "minat" to "minute", "mint" to "minute", "minutes" to "minute", "seconds" to "second",
        "khol" to "khol", "kholdo" to "khol do", "chalado" to "chala do", "bhejdo" to "bhej do", "pe" to "par", "pr" to "par", "pay" to "par", "k" to "ke", "kay" to "ke", "keh" to "ke", "aur" to "aur"
    )

    private const val LEAD = "please|plz|pls|yaar|yar|bhai|jaldi se|jaldi|foran|fauran|zara|suno|sunao|sunno|acha|achha|accha|abhi|ek kaam karo|agar ho sake to|ho sake to|mujhe|mere liye|skyla|haan|ab|loudspeaker par|background mein|silent mein|short mein|detail mein|draft mein|confirm karke"
    private const val TAIL = "please|plz|pls|yaar|yar|bhai|na|abhi|zara|jaldi se|jaldi|shukriya|lazmi|yaad se|theek hai|speaker par|foran"
    private val lead = Regex("^(?:$LEAD) (?!ko )")
    private val tail = Regex(" (?:$TAIL)$")
    private val onWhatsapp = Regex(" whatsapp par$")

    fun tidy(text: String): String = text.trim().split(Regex("\\s+")).joinToString(" ") { spelling[it] ?: it }.replace(Regex("^me "), "mein ").replace(Regex("\\b(short|detail|silent|draft|background) me\\b"), "$1 mein").replace(Regex(" me (?=abhi|kya|kitne|timer|alarm)"), " mein ")

    private fun strip(s: String, re: Regex): String {
        var t = s
        repeat(6) {
            val n = t.replace(re, "")
            if (n == t || n.isBlank()) return t
            t = n
        }
        return t
    }

    fun trimLead(text: String) = strip(tidy(text), lead)
    fun trim(text: String) = strip(trimLead(text), tail)

    private val numbers = mapOf(
        "aik" to 1, "ek" to 1, "do" to 2, "teen" to 3, "chaar" to 4, "char" to 4, "paanch" to 5, "panch" to 5, "chay" to 6, "chhe" to 6, "chhay" to 6, "saat" to 7, "sat" to 7, "aath" to 8, "ath" to 8,
        "nau" to 9, "no" to 9, "das" to 10, "dus" to 10, "gyarah" to 11, "gyara" to 11, "barah" to 12, "bara" to 12, "pandrah" to 15, "pandra" to 15, "bees" to 20, "pachees" to 25, "pachis" to 25, "tees" to 30, "chalees" to 40, "pentalees" to 45, "pachaas" to 50, "pachas" to 50, "saath" to 60
    )
    private val numberWord = "(?:\\d{1,3}|" + numbers.keys.joinToString("|") + ")"
    private fun num(s: String) = s.toIntOrNull() ?: numbers[s]

    private const val VERB = "(?:karo|laga|lagaen|kar do|kar dena|kar dein|laga do|lagao|laga dena|bhejo|bhej do|bhej dena|do|de do)"
    private val clock = "(?:(aaj|kal) )?(?:(subah|dopehar|shaam|raat)(?: ko| ke)? )?(?:(sarhe|sawa|paune) )?($numberWord) baje"

    private fun time(m: List<String>): String? {
        val (day, part, frac, raw) = m
        var h = num(raw) ?: return null
        if (h !in 1..12) return null
        val min = when (frac) {
            "sarhe" -> 30
            "sawa" -> 15
            "paune" -> {
                h = if (h == 1) 12 else h - 1
                45
            }
            else -> 0
        }
        val half = when (part) {
            "subah" -> " am"
            "dopehar" -> if (h == 11) " am" else " pm"
            "shaam" -> " pm"
            "raat" -> if (h in 7..11) " pm" else " am"
            else -> ""
        }
        val face = if (min == 0) "$h" else "$h:$min"
        return face + half + if (day == "kal") " tomorrow" else ""
    }

    private val alarm = Regex("^$clock (?:ka |par |ko )?(?:alarm $VERB|utha dena|uthana|utha do|jaga dena|jagana|jaga do)$")
    private val close = Regex("^(.+?) (?:band|off) (?:karo|kar do)$")
    private val alarmOff = Regex("^(?:.+ wala |mera |saare |sare )?alarm (?:cancel karo|cancel kar do|band karo|band kar do|hatao|hata do|khatam karo)$")
    private val timer = Regex("^($numberWord) (second|minute|ghante) (?:ka |ke liye )?(?:workout )?timer $VERB$")
    private val remindClock = Regex("^$clock (?:par |ko )?(?:mujhe )?yaad (?:dilana|dila dena|dilao|dila do|karana|kara dena)(?: ke)? (.+)$")
    private val remindIn = Regex("^($numberWord) (second|minute|ghante) (?:baad|bad|mein) (?:mujhe )?yaad (?:dilana|dila dena|dilao|dila do|karana|kara dena)(?: ke)? (.+)$")
    private val sleep = Regex("^(?:main |mein |ab )*(?:sone ja raha hoon|sone ja rahi hoon|sone laga hoon|sone lagi hoon)$")
    private val songs = Regex("^(.+?) (?:ke gaane|ke gane|ka gana|ki qawwali) (?:chala do|chalao|laga do|lagao|suna do|sunao)$")
    private val remindDay = Regex("^(aaj raat|aaj|kal|is weekend) (?:mujhe )?yaad (?:dilana|dila dena|dilao|dila do|karana|kara dena)(?: ke)? (.+)$")
    private val remind = Regex("^yaad (?:dilana|dila dena|dilao|dila do|karana|kara dena)(?: ke)? (.+)$")
    private val note = Regex("^(?:note|yeh note) (?:likh lo|likho|kar lo|karo|bana lo|banao)(?: ke)? (.+)$")
    private val weather = Regex("^(?:(aaj raat|aaj|kal|is weekend) )?(.+?) (?:ka|mein) mausam (?:kaisa hai|batao|kaisa hoga|kaisa rahega)$")
    private val zone = Regex("^(.+?) mein (?:abhi )?(?:kya time (?:hua )?hai|time kya (?:hua )?hai|kitne baje hain|kitne baje hai)$")
    private val route = Regex("^(?:mujhe )?(.+?) (?:ka rasta (?:batao|dikhao|bata do)|le chalo|jana hai|jaana hai)$")
    private val ride = Regex("^(.+?) ke liye (?:ride|cab|gaari|gari|taxi|rickshaw) (?:book )?(?:karo|kar do|mangwao|bulao)$")
    private val summary = Regex("^(.+?) (?:ka |ki )(?:short )?(?:summary|khulasa|matlab|definition) (?:do|batao|de do|bata do|kya hai)$")
    private val about = Regex("^(.+?) ke (?:baare|bare) mein (?:batao|bata do)$")
    private val pictures = Regex("^(.+?) ki (?:photo|photos|tasveer|tasveerein|picture|pictures) (?:dikhao|dikha do)$")
    private val schedule = Regex("^(?:(aaj raat|aaj|kal|is weekend) )?(?:mera schedule|meri classes|meri kitni class(?:es)?|kitni class(?:es)?|meri kaunsi class|kaunsi class|meri kaunsi classes|kaunsi classes|kitni classes) (?:kya hai|batao|dikhao|hain|hai|kya hain)$")
    private val nextClass = Regex("^(?:meri )?agli (?:class|lecture) (?:kab hai|kaunsi hai|kya hai|kahan hai|batao)$")
    private val email = Regex("^(.+?) ko email (?:draft )?(?:karo|kar do|likho|likh do|bhejo|bhej do)$")
    private val play = Regex("^(.+?) (?:chala do|chalao|laga do|lagao|baja do|bajao|suna do|sunao)$")
    private val tell = Regex("^(.+?) ko (?:(whatsapp) (?:par )?)?(?:message |sms )?(?:$VERB|bolo|bol do|batao|bata do|kaho|keh do) ke (.+)$")
    private val call = Regex("^(.+?) ko (?:(whatsapp) (?:par )?)?(video )?(?:call|phone) (?:karo|kar do|lagao|laga do|milao|mila do|kar dena)$")
    private val near = setOf("pharmacy", "hospital", "atm", "petrol pump", "masjid", "mosque", "bank", "restaurant", "medical store", "gas station")
    private val notMusic = Regex("(alarm|timer|torch|light|wifi|bluetooth|data|hotspot|internet|awaz|volume|phone|silent|gana|gaane|music)")
    private val english = Regex("\\b(the|my|is|are|to|and|for|you|it)\\b")

    private val cities = listOf("karachi", "lahore", "islamabad", "peshawar", "multan", "quetta", "faisalabad", "rawalpindi", "mardan", "swat", "abbottabad", "gujranwala", "sialkot", "hyderabad", "bahawalpur", "sargodha", "kohat", "bannu", "nowshera", "charsadda", "swabi", "dubai", "london", "new york", "riyadh", "makkah", "madinah", "jeddah", "doha", "istanbul", "toronto", "berlin", "paris", "tokyo", "delhi")

    private val places = setOf("hayatabad", "saddar", "university", "university town", "university road", "ring road", "home", "ghar", "office", "airport", "hospital", "mosque", "masjid", "bazar", "market", "park", "gulberg", "clifton", "murree", "gilgit", "hunza", "chitral", "nathia gali")

    fun city(raw: String): String {
        val w = raw.trim()
        if (w in cities || w in places) return w
        if (w.length in 4..6 && (w.endsWith("eta") || w.endsWith("etta"))) return "quetta"
        if (w in setOf("jawat", "sawat", "sawad", "sarwad", "swad")) return "swat"
        if (w == "adan" || w == "ardan") return "mardan"
        if (w.length >= 4) cities.singleOrNull { it.length - w.length in 1..2 && it.endsWith(w) }?.let { return it }
        val best = cities.map { it to SoundMatch.similarity(w, it) }.sortedByDescending { it.second }
        return if (best[0].second >= 0.62f && best[0].second - best[1].second >= 0.04f) best[0].first else w
    }

    private val bare = Regex("^$clock(?: par| pe| ko| ka)?$")
    private val span = Regex("^($numberWord) (second|minute|ghante)(?: baad| bad| ka| ke| ke liye| mein)?$")

    fun follow(raw: String): String? {
        val t = trim(raw)
        bare.find(t)?.let { m -> time(m.groupValues.subList(1, 5))?.let { return it } }
        span.find(t)?.let { m ->
            val n = num(m.groupValues[1]) ?: return null
            val unit = if (m.groupValues[2] == "ghante") "hour" else m.groupValues[2]
            return (if (Regex(" (baad|bad|mein)$").containsMatchIn(t)) "in " else "") + "$n $unit${if (n == 1) "" else "s"}"
        }
        return null
    }

    private fun day(s: String) = when (s) {
        "kal" -> "tomorrow"
        "aaj raat" -> "tonight"
        "is weekend" -> "this weekend"
        else -> "today"
    }

    fun translate(raw: String, app: (String) -> Float): String? {
        val front = trimLead(raw)
        tell.find(front)?.let { m ->
            val (who, wa, said) = m.destructured
            val moved = onWhatsapp.containsMatchIn(said)
            val body = said.replace(onWhatsapp, "").trim()
            if (body.isNotEmpty()) return (if (wa.isNotEmpty() || moved) "whatsapp message to " else "message to ") + "$who saying $body"
        }
        remindClock.find(front)?.let { m ->
            time(m.groupValues.subList(1, 5))?.let { return "remind me at ${it.replace(" tomorrow", "")}${if (it.endsWith("tomorrow")) " tomorrow" else ""} to ${strip(m.groupValues[5], tail)}" }
        }
        remindIn.find(front)?.let { m -> num(m.groupValues[1])?.let { return "remind me in $it ${if (m.groupValues[2] == "ghante") "hours" else m.groupValues[2] + "s"} to ${strip(m.groupValues[3], tail)}" } }
        remindDay.find(front)?.let { return "remind me ${day(it.groupValues[1])} to ${strip(it.groupValues[2], tail)}" }
        remind.find(front)?.let { return "remind me to ${strip(it.groupValues[1], tail)}" }

        val full = trim(raw)
        val wa = onWhatsapp.containsMatchIn(full)
        val t = strip(full.replace(onWhatsapp, ""), tail)
        call.find(t)?.let { m ->
            val (who, w, video) = m.destructured
            return (if (video.isNotEmpty()) "video call " else "call ") + who + if (video.isNotEmpty() || w.isNotEmpty() || wa) " on whatsapp" else ""
        }
        if (sleep.matches(t)) return "good night"
        close.find(t)?.let { if (it.groupValues[1] != "phone" && app(it.groupValues[1]) >= 0.95f) return "go home" }
        songs.find(t)?.let { if (it.groupValues[1] !in setOf("koi", "acha")) return "play ${it.groupValues[1]}" }
        alarm.find(t)?.let { m -> time(m.groupValues.subList(1, 5))?.let { return "set an alarm for $it" } }
        if (alarmOff.matches(t)) return "cancel my alarm"
        timer.find(t)?.let { m ->
            val n = num(m.groupValues[1]) ?: return@let
            val unit = if (m.groupValues[2] == "ghante") "hour" else m.groupValues[2]
            return "set a timer for $n $unit${if (n == 1) "" else "s"}"
        }
        note.find(t)?.let { return "take a note ${it.groupValues[1]}" }
        weather.find(t)?.let { m -> if (m.groupValues[2] !in setOf("aaj", "kal", "abhi", "bahar")) return "what's the weather ${if (m.groupValues[1].isEmpty()) "" else day(m.groupValues[1]) + " "}in ${city(m.groupValues[2])}" }
        zone.find(t)?.let { return "what time is it in ${city(it.groupValues[1])}" }
        ride.find(t)?.let { return "book a ride to ${it.groupValues[1].let { p -> if (p == "ghar") "home" else p }}" }
        route.find(t)?.let { m ->
            val p = m.groupValues[1]
            return "navigate to " + when {
                p == "ghar" || p == "mere ghar" -> "home"
                p in near -> "nearest $p"
                else -> city(p)
            }
        }
        if (nextClass.matches(t)) return "what's my next class"
        schedule.find(t)?.let { return "my schedule " + if (it.groupValues[1] == "kal") "tomorrow" else "today" }
        email.find(t)?.let { return "write an email to ${it.groupValues[1]}" }
        summary.find(t)?.let { return "what is ${it.groupValues[1]}" }
        about.find(t)?.let { return "tell me about ${it.groupValues[1]}" }
        pictures.find(t)?.let { return "search for photos of ${it.groupValues[1]}" }
        play.find(t)?.let { m ->
            val what = m.groupValues[1]
            what.split(" ").last().let { if (what.contains(" ") && app(it) >= 0.95f) return "open $it" }
            if (!notMusic.containsMatchIn(what) && !english.containsMatchIn(what) && what.length >= 3) return if (app(what) >= 0.95f) "open $what" else "play $what"
        }
        return null
    }
}
