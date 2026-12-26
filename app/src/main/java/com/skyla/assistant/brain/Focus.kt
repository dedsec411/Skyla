package com.skyla.assistant.brain

import java.util.Calendar

object Focus {
    private const val STUDY = "(?:parhna|padhna|parna|parhai|padhai|parhayi|study|focus|kaam|assignment)"
    private val hours = mapOf("ek" to 1, "aik" to 1, "do" to 2, "teen" to 3, "chaar" to 4, "char" to 4, "paanch" to 5, "panch" to 5, "chay" to 6, "chhe" to 6, "saat" to 7, "aath" to 8, "nau" to 9, "das" to 10, "gyarah" to 11, "barah" to 12)
    private val amounts = hours + mapOf("adha" to 0, "aadha" to 0, "dedh" to 0, "derh" to 0, "dhai" to 0, "pandrah" to 15, "bees" to 20, "pachees" to 25, "tees" to 30, "chalees" to 40, "paintalees" to 45, "pentalees" to 45, "paintalis" to 45, "pachaas" to 50, "pachas" to 50, "saath" to 60)
    private val num = "(\\d{1,3}|${amounts.keys.joinToString("|")})"
    private val lead = "(?:(?:mujhe|mujh ko|maine|main ne|ab|aaj|chalo|acha|mein|main) )*"
    private val tail = "(?: (?:hai|he|hoon|hun|karni hai|karna hai|karunga|karungi|karoonga|karoongi|karni|karna|karo|karein|shuru|shuru karo|mode|mode on|on|kar do|time|laga do|lagao|dunga))*"

    private val until = Regex("^$lead(?:$STUDY(?: mode)? )?(?:(subah|dopehar|shaam|sham|raat)(?: ke)? )?(sarhe |sawa |paune )?(\\d{1,2}|${hours.keys.joinToString("|")})(?::(\\d{2}))? (?:baje|bajay) tak(?: $STUDY)?$tail$")
    private val untilEn = Regex("^(?:i (?:need|have|want) to |let me |start |make me )?(?:study|focus|focus mode|study mode|work)(?: mode)? (?:until|till|til) (\\d{1,2})(?::(\\d{2}))? ?(am|pm|o'?clock)?$")
    private val length = Regex("^$lead(?:$STUDY(?: mode)? )?$num (ghanta|ghante|ghantay|minute|minutes|min|hour|hours)(?: (?:ke liye|tak|ki))?(?: $STUDY)$tail$|^$lead$STUDY(?: mode)? $num (ghanta|ghante|ghantay|minute|minutes|min|hour|hours)(?: (?:ke liye|tak))?$tail$")
    private val lengthEn = Regex("^(?:i (?:need|have|want) to |let me |start |make me |turn on )?(?:study|focus|focus mode|study mode|a focus)(?: mode)? for (?:an? |$num )?(minute|minutes|hour|hours|half an hour)$")
    private val plain = Regex("^$lead(?:(?:strict|sakht) (?:ammi )?focus(?: mode)?(?: on| shuru| karo)?|focus mode(?: on| shuru| karo| chalao)?|study mode(?: on)?|parhai (?:shuru|shuru karo|mode|mode on|ka waqt|ka time)|mujhe parhne do|parhne baith gaya|parhne baith gayi|(?:start|turn on) (?:focus|study)(?: mode)?)$")
    private val stop = Regex("^(?:(?:parhai|padhai|focus|focus mode|study mode)(?: mode)? (?:khatam|khatam karo|khatam ho gayi|band|band karo|off|off karo|hatao|stop|ho gayi)|(?:stop|end|turn off|exit|cancel) (?:the )?(?:focus|study|studying|focus mode|study mode)|parh liya|maine parh liya|i'?m done studying)$")
    private val rest = Regex("^(?:(?:(?:mujhe |ek |aik |thora |thora sa |chota sa |chhota sa )*(?:$num (?:minute|min|minutes)(?: ka| ki)? )?break (?:chahiye|chahye|do|de do|lena hai|le loon|le lun|leni hai|lagao))|(?:give me |i need |take |can i have |let me take )(?:a |an )?(?:$num[ -]?(?:minute|min|minutes) )?break)$")
    private val left = Regex("^(?:(?:kitni |kitna )?(?:parhai|padhai|focus)(?: ka)?(?: time| waqt)? (?:kitni |kitna )?(?:baqi|baki|reh gayi|reh gaya|bachi|bacha)(?: hai)?|(?:abhi )?(?:kitni|kitna) (?:der|time|waqt) (?:aur )?(?:parhna|parhai|focus)(?: baqi)?(?: hai)?|how (?:long|much) (?:is )?(?:left|more)(?: (?:of|in|to) (?:focus|study|studying))?|how much focus time is left)$")

    private fun amount(word: String, unit: String): Int {
        val hour = unit.startsWith("g") || unit.startsWith("h")
        val half = mapOf("adha" to 30, "aadha" to 30, "dedh" to 90, "derh" to 90, "dhai" to 150)
        half[word]?.let { return if (hour) it else 0 }
        val n = word.toIntOrNull() ?: amounts[word] ?: 0
        return if (hour) n * 60 else n
    }

    fun parse(raw: String): Cmd? {
        val t = Words.normalizeNumbers(raw).trim()
        if (stop.matches(raw)) return Cmd.Focus("stop")
        if (left.matches(raw)) return Cmd.Focus("left")
        (rest.find(raw) ?: rest.find(t))?.let { m ->
            val n = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.let { amount(it, "minute") } ?: 5
            return Cmd.Focus("break", minutes = n.coerceIn(1, 30))
        }
        for (s in listOf(raw, t)) {
            until.find(s)?.let { m ->
                if (!Regex("\\b$STUDY\\b").containsMatchIn(s)) return@let
                val g = m.groupValues
                var h = g[3].toIntOrNull() ?: hours[g[3]] ?: return@let
                var min = g[4].toIntOrNull() ?: 0
                if (h !in 1..23 || min > 59) return@let
                when (g[2].trim()) {
                    "sarhe" -> min = 30
                    "sawa" -> min = 15
                    "paune" -> {
                        h = if (h == 1) 12 else h - 1
                        min = 45
                    }
                }
                return Cmd.Focus("start", until = h * 60 + min, part = g[1])
            }
            untilEn.find(s)?.let { m ->
                val h = m.groupValues[1].toInt()
                val min = m.groupValues[2].toIntOrNull() ?: 0
                if (h !in 1..23 || min > 59) return@let
                return Cmd.Focus("start", until = h * 60 + min, part = m.groupValues[3].takeIf { it == "am" || it == "pm" }.orEmpty())
            }
            length.find(s)?.let { m ->
                val g = m.groupValues.drop(1).filter { it.isNotEmpty() }
                val n = if (g.size >= 2) amount(g[0], g[1]) else 0
                if (n in 5..480) return Cmd.Focus("start", minutes = n)
            }
            lengthEn.find(s)?.let { m ->
                val u = m.groupValues[2]
                val n = if (u.startsWith("half")) 30 else amount(m.groupValues[1].ifEmpty { "1" }, u)
                if (n in 5..480) return Cmd.Focus("start", minutes = n)
            }
        }
        if (plain.matches(raw)) return Cmd.Focus("start")
        return null
    }

    fun end(cmd: Cmd.Focus, now: Calendar): Long {
        if (cmd.until < 0) return now.timeInMillis + (if (cmd.minutes > 0) cmd.minutes else 45) * 60_000L
        var h = cmd.until / 60
        val m = cmd.until % 60
        val part = cmd.part
        if (h <= 12 && part.isNotEmpty()) h = when (part) {
            "subah", "am" -> h % 12
            "raat" -> if (h % 12 in 5..11) h % 12 + 12 else h % 12
            else -> h % 12 + 12
        }
        fun at(hour: Int, plus: Int) = (now.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, plus)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val options = if (part.isNotEmpty() || h > 12) listOf(at(h, 0), at(h, 1)) else listOf(at(h % 12, 0), at(h % 12 + 12, 0), at(h % 12, 1), at(h % 12 + 12, 1))
        return options.filter { it > now.timeInMillis + 60_000L }.min()
    }

    private val never = Regex("dialer|incallui|telecom|messaging|\\.mms|contacts|clock|deskclock|emergency|systemui|settings|calculator|camera|inputmethod|keyboard|launcher|permissioncontroller|com\\.skyla")
    private val fun1 = Regex("instagram|tiktok|musically|trill|facebook\\.katana|facebook\\.lite|snapchat|youtube|netflix|twitter|pinterest|reddit|tencent\\.ig|pubg|freefire|ludo|roblox|supercell|activision|garena|likee|twitch|threads|barcelona|bigo|tango|spotify|tapmad|tamasha|myco")

    fun tempts(pkg: String, game: Boolean) = !never.containsMatchIn(pkg) && (game || fun1.containsMatchIn(pkg))
    fun mayBlock(pkg: String) = !never.containsMatchIn(pkg)

    val scolds = listOf("Put it away and study!", "Again? Books first!", "I saw that. Back to your books!", "This app will still be there after your exam.", "Is this what you call studying?")
}
