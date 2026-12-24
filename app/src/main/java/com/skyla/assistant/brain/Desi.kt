package com.skyla.assistant.brain

object Desi {
    private val prayer = mapOf(
        "Fajr" to "fajr|fajar|fajir|sehri|sehar|suhoor|sehr", "Sunrise" to "sunrise|tulu|suraj nikalne", "Zuhr" to "zuhr|zuhar|zohr|zohar|dhuhr|duhr|juma|jumma|jummah|jummay",
        "Asr" to "asr|asar", "Maghrib" to "maghrib|magrib|maghreb|iftar|iftari|aftar|aftari", "Isha" to "isha|esha|ishaa"
    )
    private val any = prayer.values.joinToString("|")
    private val asks = "(?:kab|waqt|time|kitne|kya|when|what|timing|timings|baje|batao|bata do|next|agli)"
    private const val PRAY = "(?:namaz|namaaz|nimaz|prayer|prayers|salah|salat|azan|azaan|adhan)"

    private fun which(t: String) = prayer.entries.firstOrNull { Regex("\\b(?:${it.value})\\b").containsMatchIn(t) }?.key

    private fun namaz(t: String): Cmd? {
        val named = which(t)
        val pray = Regex("\\b$PRAY\\b").containsMatchIn(t)
        if (!pray && named == null) return null
        if (pray && Regex("\\b(alert|alerts|reminder|reminders|yaad)\\b").containsMatchIn(t)) {
            if (Regex("\\b(off|band|stop|hatao|disable|mat)\\b").containsMatchIn(t)) return Cmd.Namaz("alerts_off")
            if (Regex("\\b(on|lagao|laga do|start|enable|chalao|karo|dilana|dilao|dila do|dilaya karo)\\b").containsMatchIn(t)) return Cmd.Namaz("alerts_on")
        }
        if (!Regex("\\b$asks\\b").containsMatchIn(t) && t.split(" ").size > 3) return null
        if (Regex("\\b(ko|tell|message|call|remind|yaad|alarm|timer|note)\\b").containsMatchIn(t)) return null
        if (named != null) return if (pray || Regex("\\b$asks\\b").containsMatchIn(t) || t == named.lowercase()) Cmd.Namaz(if (Regex("\\b(iftar|iftari|aftar|aftari)\\b").containsMatchIn(t)) "iftar" else if (Regex("\\b(sehri|sehar|suhoor|sehr)\\b").containsMatchIn(t)) "sehri" else named) else null
        if (Regex("\\b(next|agli|kab)\\b").containsMatchIn(t)) return Cmd.Namaz("next")
        return Cmd.Namaz("all")
    }

    private val m = Khata.money
    private const val DEBT = "(?:udhaar|udhar|udaar|udhaari|qarz|karz|qarza|loan)"
    private const val GAVE = "(?:diye|diya|diye hain|diya hai|diye the|de diye|de diya)"
    private const val TOOK = "(?:liye|liya|liye hain|liya hai|liye the|le liye|le liya)"
    private const val BACK = "(?:wapas|wapis|vapas|lota|lauta|loata)"
    private const val W = "([a-z][a-z .'-]{1,30}?)"

    private val lent = listOf(
        Regex("^(?:maine |main ne |mein ne )?$W ko ($m) (?:ka |ke |ki )?$DEBT $GAVE$"), Regex("^(?:maine |main ne |mein ne )?$W ko $DEBT (?:mein )?($m) $GAVE$"),
        Regex("^$W ne (?:mujh se |mujhse |mere se )?($m) (?:ka |ke |ki )?$DEBT (?:$TOOK|mange)$"), Regex("^$W ne (?:mujh se |mujhse |mere se )?$DEBT (?:mein )?($m) $TOOK$"), Regex("^$W ne (?:mujh se |mujhse |mere se )($m) $TOOK$"),
        Regex("^$W (?:ne|ko|se) (?:mujhe |mere )?($m) (?:dene|deny|lene|leny) hain? (?:mujhe )?(?:mere )?$"), Regex("^i (?:lent|loaned|gave) $W ($m)(?: as a loan| on loan)?$"), Regex("^$W (?:owes|borrowed) (?:me )?($m)(?: from me)?$")
    )
    private val owed = listOf(
        Regex("^(?:maine |main ne |mein ne )$W se ($m) (?:ka |ke |ki )?(?:$DEBT )?$TOOK$"), Regex("^$W se ($m) (?:ka |ke |ki )?$DEBT $TOOK$"), Regex("^$W se $DEBT (?:mein )?($m) $TOOK$"),
        Regex("^$W ne mujhe ($m) (?:ka |ke |ki )?$DEBT $GAVE$"), Regex("^(?:mujhe |maine )$W ko ($m) (?:dene|deny) hain?$"), Regex("^i owe $W ($m)$")
    )
    private val borrowed = Regex("^i (?:borrowed|took) ($m) from $W$")
    private val paidMe = listOf(Regex("^$W ne (?:mujhe |mere )?($m) $BACK (?:kiye|kiya|kar diye|kar diya|de diye|de diya|diye|di|kardiye)$"), Regex("^$W (?:paid|gave|returned) me back ($m)$"), Regex("^$W (?:paid me back|paid back|returned|paid me) ($m)$"))
    private val paidThem = listOf(Regex("^(?:maine |main ne |mein ne )$W ko ($m) $BACK (?:kiye|kiya|kar diye|kar diya|de diye|de diya|diye)$"), Regex("^i (?:paid back|paid|returned) $W ($m)(?: back)?$"), Regex("^i paid $W back ($m)$"))
    private val askAll = Regex("^(?:(?:mera |mere |saara |sara |poora )?$DEBT(?: ka)?(?: hisaab| hisab| khata| list)? (?:batao|bata do|dikhao|sunao|kitna hai|kya hai)|kis (?:kis )?(?:ka|ke|ki|ne) $DEBT (?:hai|hain|dena hai|lena hai)|kis kis ne paise dene hain|kis ne paise dene hain|who owes me(?: money)?|who do i owe(?: money)?|(?:show|read|tell me) (?:my )?(?:debts|loans|udhaar)|my debts|(?:mera )?khata (?:batao|dikhao|sunao))$")
    private val askOne = listOf(Regex("^$W ka (?:kitna )?(?:$DEBT|hisaab|hisab|khata)(?: kitna)?(?: hai| batao| bata do| kitna hai| kya hai)?$"), Regex("^$W ne (?:mujhe )?kitne (?:paise )?dene hain$"), Regex("^(?:how much does|what does) $W owe me$"), Regex("^how much do i owe $W$"))
    private val clearOne = listOf(Regex("^$W ka (?:$DEBT|hisaab|hisab|khata) (?:khatam|clear|saaf|barabar|zero|mita|delete) (?:karo|kar do|do|hai|ho gaya)$"), Regex("^(?:clear|delete|remove) $W(?:'s)? (?:debt|loan|udhaar)$"))
    private val notWho = setOf("maine", "mera", "meri", "mere", "mujhe", "aaj", "kal", "is", "us", "math", "maths", "bijli", "time", "phone")

    private fun khata(t: String): Cmd? {
        if (askAll.matches(t)) return Cmd.Udhaar("list")
        fun hit(list: List<Regex>) = list.firstNotNullOfOrNull { it.find(t) }?.let { g -> Khata.amount(g.groupValues[2])?.let { a -> g.groupValues[1].trim().takeIf { w -> w !in notWho }?.let { w -> w to a } } }
        hit(paidMe)?.let { return Cmd.Udhaar("paid_me", it.first, it.second) }
        hit(paidThem)?.let { return Cmd.Udhaar("paid_them", it.first, it.second) }
        borrowed.find(t)?.let { g -> Khata.amount(g.groupValues[1])?.let { return Cmd.Udhaar("owe", g.groupValues[2].trim(), it) } }
        hit(lent)?.let { return Cmd.Udhaar("lent", it.first, it.second) }
        hit(owed)?.let { return Cmd.Udhaar("owe", it.first, it.second) }
        for (r in clearOne) r.find(t)?.let { return Cmd.Udhaar("clear", it.groupValues[1].trim()) }
        for (r in askOne) r.find(t)?.let { g -> g.groupValues[1].trim().takeIf { it !in notWho && it.split(" ").size <= 3 }?.let { return Cmd.Udhaar("one", it) } }
        return null
    }

    private const val COST = "(?:kharcha|kharch|kharche|kharcho|expense|expenses)"
    private val spendIn = listOf(
        Regex("^$COST (?:likho|likh lo|likh do|note karo|note|add karo|add|karo) ($m)(?: ka| ke| ki| for| on)? (.+)$") to true, Regex("^(.+?) (?:ka|ke|ki|par|pe) ($m) $COST (?:likho|likh lo|likh do|note karo|add karo|hua|hue|kiya)$") to false,
        Regex("^($m) (?:ka|ke|ki) (.+?) (?:$COST )?(?:likho|likh lo|likh do|note karo)$") to true, Regex("^(?:maine |main ne |aaj )?(.+?) (?:par|pe|per) ($m) (?:kharch|kharcha|laga|lagay|lage|lagaye)(?: kiye| kiya| hue| hua| diye| hain)?$") to false,
        Regex("^(?:i )?spent ($m) (?:on|for) (.+)$") to true, Regex("^(?:add|note|log|record)(?: an| my)? expense(?: of)? ($m)(?: for| on)? (.+)$") to true, Regex("^(?:add|note|log|record)(?: an| my)? expense (.+?) ($m)$") to false
    )
    private val spendAsk = Regex("^(?:(aaj|kal|is hafte|is haftay|is mahine|is mahinay|today|yesterday|this week|this month)(?: ka| ke| ki| mera| kitna)*)? ?(?:mera |total |kitna )*(?:$COST|kharcha hua)(?: kitna)?(?: hai| hua| hua hai| batao| bata do| kiya| ho gaya)?$")
    private val spendAskEn = Regex("^(?:how much (?:did i spend|have i spent)|(?:what are|show|tell me) my expenses|my expenses)(?: (today|yesterday|this week|this month))?$")

    private fun spend(t: String): Cmd? {
        spendAskEn.find(t)?.let { return Cmd.Spend("ask", span(it.groupValues[1])) }
        if (Regex("\\b$COST\\b").containsMatchIn(t)) {
            if (Regex("^(?:last |akhri |aakhri )$COST (?:hatao|mitao|delete karo|delete|cancel karo)$").matches(t)) return Cmd.Spend("undo", "")
            spendAsk.find(t)?.let { return Cmd.Spend("ask", span(it.groupValues[1])) }
        }
        for ((r, first) in spendIn) r.find(t)?.let { g ->
            val a = Khata.amount(g.groupValues[if (first) 1 else 2]) ?: return@let
            val w = g.groupValues[if (first) 2 else 1].replace(Regex("^(?:ka|ke|ki|for|on) "), "").trim()
            if (w.isNotEmpty() && w.length <= 40) return Cmd.Spend("add", w, a)
        }
        return null
    }

    private fun span(s: String) = when (s) {
        "kal", "yesterday" -> "yesterday"
        "is hafte", "is haftay", "this week" -> "week"
        "is mahine", "is mahinay", "this month" -> "month"
        else -> "today"
    }

    private val power = Regex("\\b(bijli|bijlee|load ?shedding|loadshedding|power cut|power cuts|light (?:jati|jaati|jayegi|jaegi|jaye gi|jati hai|kab))\\b")

    private fun bijli(t: String): Cmd? {
        if (!power.containsMatchIn(t)) return null
        if (Regex("\\b(hatao|hata do|mitao|delete|remove|clear|khatam|band karo)\\b").containsMatchIn(t)) return Cmd.PowerCut("clear")
        PowerCuts.read(t)?.let { return Cmd.PowerCut("add", it.from, it.to) }
        if (Regex("\\b(kab|schedule|when|next|batao|time|timing|waqt)\\b").containsMatchIn(t)) return Cmd.PowerCut("ask")
        return null
    }

    fun parse(text: String): Cmd? {
        val t = text.trim().replace(Regex("[?!.]+$"), "").replace(Regex("\\b(namaz|azan) ke time\\b"), "$1 ka time")
        if (t.length < 3 || t.length > 90) return null
        return khata(t) ?: spend(t) ?: bijli(t) ?: namaz(t)
    }
}
