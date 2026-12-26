package com.skyla.assistant.brain

import java.util.Calendar

object Ammi {
    const val OPEN = 1
    const val CLOSE = 2
    const val SCREEN_OFF = 3
    const val UNLOCK = 4

    data class Ev(val pkg: String, val at: Long, val kind: Int)
    data class Digest(val total: Long, val apps: List<Pair<String, Long>>, val days: List<Long>, val late: Long, val unlocks: Int, val covered: Int)

    private const val MAX = 6 * 3_600_000L
    const val DAY = 86_400_000L

    fun midnight(now: Calendar): Long = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun digest(events: List<Ev>, start: Long, now: Long, skip: (String) -> Boolean = { false }): Digest {
        val use = HashMap<String, Long>()
        val days = LongArray(7)
        var late = 0L
        var unlocks = 0
        var pkg = ""
        var from = 0L
        fun close(at: Long) {
            if (pkg.isEmpty()) return
            val a = maxOf(from, start)
            val b = minOf(at, now)
            if (b > a && b - a <= MAX && !skip(pkg)) {
                use[pkg] = (use[pkg] ?: 0L) + b - a
                var x = a
                while (x < b) {
                    val i = ((x - start) / DAY).toInt()
                    val end = minOf(b, start + (i + 1) * DAY)
                    if (i in 0..6) days[i] += end - x
                    val night = start + i * DAY + 4 * 3_600_000L
                    if (x < night) late += minOf(end, night) - x
                    x = end
                }
            }
            pkg = ""
        }
        for (e in events.sortedBy { it.at }) when (e.kind) {
            OPEN -> if (e.pkg != pkg) {
                close(e.at)
                pkg = e.pkg
                from = e.at
            }
            CLOSE -> if (e.pkg == pkg) close(e.at)
            SCREEN_OFF -> close(e.at)
            UNLOCK -> if (e.at >= start) unlocks++
        }
        close(now)
        val first = events.minOfOrNull { it.at } ?: now
        return Digest(use.values.sum(), use.entries.sortedByDescending { it.value }.map { it.key to it.value }, days.toList(), late, unlocks, ((now - maxOf(first, start) + DAY - 1) / DAY).toInt().coerceIn(1, 7))
    }

    data class Row(val subject: String, val time: String, val remark: String)
    data class Card(val name: String, val rows: List<Row>, val total: String, val perDay: String, val grade: String, val verdict: String, val notes: List<String>, val speech: String, val days: List<Long>, val span: Int)

    fun span(ms: Long): String {
        val m = (ms / 60_000L).toInt()
        return if (m < 60) "$m min" else if (m % 60 == 0) "${m / 60} ghante" else "${m / 60} gh ${m % 60} min"
    }

    fun spoken(ms: Long): String {
        val m = (ms / 60_000L).toInt()
        val h = m / 60
        val hour = if (h == 1) "ghanta" else "ghante"
        return if (h == 0) "$m minute" else if (m % 60 < 10 || h >= 10) "$h $hour" else "$h $hour aur ${m % 60} minute"
    }

    private val remarks = listOf(
        "instagram" to listOf("Reels dekh kar rizq nahi aata", "Sab ki shaadi dekh li, apna kamra nahi dekha", "Doosron ki zindagi yaad hai, apna roll number nahi"),
        "tiktok|musically|trill" to listOf("Ye hunar CV mein likho ge?", "Naach dekh dekh kar aankhein gol ho gayin", "Is se acha qawwali sun lete"),
        "youtube" to listOf("Bas ek video, aur subah ho gayi", "Itna to maine tumhe paala nahi jitna is ne", "Tutorial tha? Mujhe pagal samjha hai?"),
        "whatsapp" to listOf("Phupho ko kabhi jawab nahi diya", "Itni baatein karte ho, mujh se nahi", "Online tha, magar ammi ki call miss"),
        "facebook" to listOf("Abbu wali app chala rahe ho?", "Kaun si khala ki tasveer dhoond rahe the?", "Yahan ab sirf uncle rehte hain"),
        "snapchat" to listOf("Kuttay ke kaan laga kar kya milta hai?", "Streak rakhi, namaz ki nahi", "Apni shakal achi hai, filter ki zaroorat nahi"),
        "tencent\\.ig|pubg" to listOf("Chicken dinner khaya, ghar ka khana nahi", "Dushman mil gaye, apni jurabein nahi milin", "Itni bahaduri doodh lane mein dikhao"),
        "freefire" to listOf("Game mein zinda, imtihaan mein shaheed", "Diamond kharide? Abbu ko bataoon?", "Itni bhaag daur bazaar tak bhi kar lo"),
        "ludo" to listOf("Goti laal ho gayi, result bhi", "Asli ludo almari mein pari hai"),
        "netflix|tapmad|tamasha|myco" to listOf("Drama ghar mein kam hai kya?", "Ek qist aur, phir ek aur"),
        "chrome|browser|sbrowser" to listOf("Kya dhoond rahe the itni der?", "History mitane se sach nahi mitta"),
        "twitter" to listOf("Duniya ke jhagre hal kiye, bartan nahi dhoye", "Bohat raaye hai, kaam koi nahi"),
        "spotify|music" to listOf("Gaane yaad hain, sabaq nahi", "Earphone utaro, ammi bula rahi hai"),
        "daraz|foodpanda|temu" to listOf("Ghar mein khana bana hua hai", "Sab kuch cart mein, jaib khaali"),
        "claude|openai|chatgpt|gemini" to listOf("Assignment khud bhi kar liya karo", "Machine parh rahi hai, tum kab parho ge?"),
        "clash|supercell|roblox|minecraft|game|candy|subway|carrom|8ball|miniclip" to listOf("Level barha, number nahi", "Isi mein degree kar lo phir")
    ).map { Regex(it.first) to it.second }
    private val other = listOf("Ye bhi chalti rehti hai?", "Mujhe to iska naam bhi nahi aata", "Is ka hisaab alag se hoga", "Chalo, ye kuch theek hai", "Samajh nahi aayi, magar zyada hai")

    fun card(name: String, d: Digest, label: (String) -> String, week: Int): Card {
        val used = HashSet<String>()
        fun pick(l: List<String>, i: Int): String = (l.indices.map { l[(it + i) % l.size] }.firstOrNull { it !in used } ?: l[i % l.size]).also { used.add(it) }
        val rows = d.apps.filter { it.second >= 5 * 60_000L }.take(5).mapIndexed { i, (p, t) ->
            Row(label(p).take(16), span(t), pick(remarks.firstOrNull { it.first.containsMatchIn(p) }?.second ?: other, week + i))
        }
        val perDay = d.total / d.covered.coerceAtLeast(1)
        val hours = perDay / 3_600_000.0
        val (grade, verdict) = when {
            hours < 2 -> "A+" to "Shabash beta! Tabiyat to theek hai na?"
            hours < 3.5 -> "B" to "Theek hai, magar Ali ke bete ne A liya hai"
            hours < 5 -> "C" to "Aur mehnat karo. Phone par nahi, parhai par"
            hours < 7 -> "D" to "Abbu ko aane do, phir baat hogi"
            else -> "FAIL" to "Phone zabt! Bas, faisla ho gaya"
        }
        val notes = mutableListOf<String>()
        if (d.late >= 20 * 60_000L) notes.add("Raat 12 ke baad ${span(d.late)}. Isi liye aankhein laal hain!")
        if (d.unlocks >= 20) notes.add("${d.unlocks} dafa phone khola. Itni dafa kitaab kholte to topper hote.")
        val worst = d.days.indices.maxByOrNull { d.days[it] }
        if (worst != null && d.days[worst] >= 3 * 3_600_000L) notes.add("Sab se bura din: ${span(d.days[worst])}.")
        val top = rows.firstOrNull()
        val speech = buildString {
            append(if (name.isBlank()) "Suno beta! " else "$name beta, suno! ")
            append("${if (d.covered >= 7) "Is hafte" else "Pichle ${d.covered} din mein"} tum ne ${spoken(d.total)} phone chalaya. ")
            if (top != null) append("Sirf ${top.subject} par ${spoken(d.apps.first { label(it.first).take(16) == top.subject }.second)}. ${top.remark}. ")
            if (d.late >= 20 * 60_000L) append("Raat barah ke baad bhi phone chal raha tha, mujhe sab pata hai. ")
            append(if (grade == "FAIL") "Result, fail! " else if (grade == "A+") "Result, A plus! " else "Result, $grade grade! ")
            append(verdict).append(if (verdict.last() in "?!.") "" else ".")
        }
        return Card(name.ifBlank { "Beta" }, rows, span(d.total), span(perDay), grade, verdict, notes, speech, d.days, d.covered)
    }

    private val ask = Regex("^(?:(?:meri |mera |my )?ammi (?:ki |ka )?(?:report|report card|result)(?: (?:dikhao|sunao|batao|kholo|banao|do|card))?|(?:meri |my )?(?:screen time|phone time)(?: report)?(?: dikhao| batao| kitna hai)?|(?:meri )?(?:weekly |haftawar |hafte ki )report(?: (?:dikhao|sunao|do))?|(?:maine |main ne )?(?:kitna|kitni der) (?:phone|mobile) (?:chalaya|use kiya|dekha|istemal kiya)(?: hai)?|(?:maine )?(?:phone|mobile) (?:kitna|kitni der) (?:chalaya|use kiya|dekha)(?: hai)?|(?:show |tell |open )?(?:me )?(?:my )?(?:ammi report|screen time)|how (?:long|much) (?:have i used|did i use) my phone(?: this week)?|roast me|meri be?izzati karo|mujhe roast karo)$")
    fun parse(t: String): Cmd? = if (ask.matches(t)) Cmd.AmmiReport else null
}
