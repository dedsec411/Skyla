package com.skyla.assistant.brain

object CommandParser {

    private val wake = Regex("^(hey|hi|high|ok|okay|hello|yo|a|k)?\\s*(skyl[a-z']{1,4}|sky la|sky lah|schiler|schiller|skil[a-z]{1,3}|scala|kyla|kayla)\\b[\\s,]*")
    private val wakeTokens = setOf("skyla", "skylar", "skyler", "skylah", "skila", "scala", "kyla", "kayla", "skylas", "schiller", "schiler", "skyller", "skylla", "skayla", "skilla", "skaila", "iskaila", "iskayla", "iskyla", "eskyla", "guyla", "gayla", "kaila", "caila", "sokyla", "skailaa", "skaela", "skeila")
    private val wakeTails = setOf("la", "lah", "lar", "ler", "yla", "kyla", "ah")
    private val firstWordFix = mapOf(
        "said" to "set", "sat" to "set", "sit" to "set", "sad" to "set", "sets" to "set",
        "opened" to "open", "oppen" to "open", "opens" to "open", "often" to "open",
        "gaul" to "call", "gall" to "call", "goal" to "call", "cole" to "call", "coal" to "call", "col" to "call",
        "kol" to "call", "coh" to "call", "cold" to "call", "cal" to "call", "kall" to "call", "colt" to "call", "caul" to "call", "called" to "call", "calls" to "call",
        "hext" to "text", "tex" to "text", "texed" to "text", "taxed" to "text", "tax" to "text", "texts" to "text",
        "played" to "play", "plays" to "play", "pray" to "play", "place" to "play",
        "red" to "read", "reed" to "read", "reads" to "read",
        "turned" to "turn", "tarn" to "turn", "tern" to "turn", "turns" to "turn",
        "sent" to "send", "sand" to "send", "sends" to "send",
        "wots" to "what's", "whats" to "what's"
    )

    @Volatile var alsoJaan = false
    private val jaan = Regex("^(?:hey |o |oye |ae )?(?:meri|mary|marry|merry|mere|very|maybe|many|marie) (?:jaan|jan|john|jon|jhon|jaane|jana|don|done)\\b[\\s,.!?]*+(?!ko\\b)", RegexOption.IGNORE_CASE)

    fun stripWake(text: String): String {
        if (alsoJaan) jaan.find(text.trim())?.let { return text.trim().substring(it.range.last + 1).trim() }
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return ""
        val norm = words.map { it.lowercase().replace(Regex("[^a-z]"), "") }
        val limit = minOf(norm.size, 8)
        for (i in 0 until limit) {
            val w = norm[i]
            if (isWakeToken(w)) return words.drop(i + 1).joinToString(" ").trimStart(',', '.', '!', '?', ' ', ';')
            if ((w == "sky" && i + 1 < norm.size && norm[i + 1] in setOf("la", "lah", "lar", "ler", "lab", "love", "low", "lo", "law", "lu", "laugh")) ||
                (i < 2 && w == "guy" && i + 1 < norm.size && norm[i + 1] in setOf("la", "lah", "love", "law"))) {
                return words.drop(i + 2).joinToString(" ").trimStart(',', '.', '!', '?', ' ', ';')
            }
        }
        if (norm[0] in wakeTails && words.size > 1) return words.drop(1).joinToString(" ").trimStart(',', '.', '!', '?', ' ', ';')
        val first = norm[0]
        if (words.size > 1 && first.length in 4..7) {
            val dist = minOf(lev(first, "skyla"), lev(first, "skyler"))
            val vocative = words[0].endsWith(",")
            if (dist <= 2 || (vocative && dist <= 3)) return words.drop(1).joinToString(" ").trimStart(',', '.', '!', '?', ' ', ';')
        }
        return text.trim()
    }

    private fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]
            d[0] = i
            for (j in 1..b.length) {
                val tmp = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return d[b.length]
    }

    private fun isWakeToken(w: String): Boolean =
        w in wakeTokens || (w.startsWith("skyl") && w.length in 5..8) || (w.startsWith("skil") && w.length in 5..7)

    private fun fixAsr(t: String): String {
        val sp = t.indexOf(' ')
        val first = if (sp < 0) t else t.substring(0, sp)
        val fixed = firstWordFix[first] ?: return t
        if (sp < 0) return t
        return fixed + t.substring(sp)
    }
    private val politeLead = Regex("^(please|can you|could you|would you|will you|i want you to|i need you to|i'd like you to|i would like you to|kindly|just|and|so|um|uh|hmm|okay|ok|yeah|yes)\\s+")
    private val bodyComing = Regex("\\b(saying|say|says|reply|respond|with the message)$")
    private val politeTail = Regex("\\s+(please|for me|right now|thanks|thank you|okay|ok)$")

    fun clean(raw: String): String {
        var t = raw.lowercase().replace('’', '\'').replace('‘', '\'')
        t = t.replace(Regex("[,!?;\"“”]"), " ")
        t = t.replace(Regex("\\.(?=\\s|$)"), " ")
        t = t.replace(Regex("\\s+"), " ").trim()
        repeat(2) { t = t.replace(wake, "").trim() }
        repeat(4) { t = t.replace(politeLead, "").trim() }
        repeat(2) {
            val cut = t.replace(politeTail, "").trim()
            if (!bodyComing.containsMatchIn(cut)) t = cut
        }
        t = fixAsr(t)
        t = t.replace(Regex("\\b(you tube|u tube)\\b"), "youtube")
        t = t.replace(Regex("\\b(open|on|launch|start|in) (you to|you two|you tub|youtub)$"), "$1 youtube")
        t = t.replace(Regex("^((take|make|write) (a |down a |down )?note( down)?|note down|add a note|jot down) by\\b"), "$1 buy")
        return t
    }

    private fun has(t: String, re: String) = Regex(re).containsMatchIn(t)
    private fun find(t: String, re: String) = Regex(re).find(t)

    private fun onOff(t: String): Boolean? = when {
        has(t, "\\b(off|disable|deactivate|disconnect|kill|shut)\\b") -> false
        has(t, "\\b(on|enable|activate|connect|start)\\b") -> true
        else -> null
    }

    private fun stripArticles(s: String) = s.trim().replace(Regex("^(the|my|a|an|to)\\s+"), "").trim()

    fun parse(text: String): Cmd? {
        val t = text.trim()
        if (t.isEmpty()) return null

        if (has(t, "^(cancel|never ?mind|forget it|forget that|stop that|no never ?mind|nothing|cancel that|no thanks)$")) return Cmd.Cancel
        // Reject negated instructions before any local match or cloud fallback.
        if (has(t, "^(don't|dont|do not|never|no|please don't|please do not)\\b") &&
            !has(t, "^(do not disturb|don't disturb|don't listen|do not listen)\\b")) return Cmd.Cancel
        // Treat the body as dictation even when it contains a command.
        notes(t)?.let { return it }
        if (has(t, "^(cancel|delete|clear|remove|erase|dismiss)\\b")) {
            if (t.matches(Regex("(clear|dismiss|remove|delete) (all )?(my |the )?notifications"))) return Cmd.ClearNotifications
            if (t.matches(Regex("(cancel|delete|clear|remove) (all )?(my |the )?reminders"))) return Cmd.CancelReminders
            find(t, "^(?:cancel|delete|clear|remove) (?:my |the |a )?reminder(?: (?:to |for )?(.+))?$")?.let {
                return Cmd.CancelReminder(it.groupValues[1].trim())
            }
        }

        find(t, "^(?:open|launch|go to) (.+?)(?:,| and then| and| then) (.{4,})$")?.let {
            val app = it.groupValues[1].trim().removePrefix("the ").removePrefix("my ")
            if (!has(app, "^(flashlight|torch|camera|front camera|back camera|wifi|wi-fi|bluetooth|notifications?|recents?|recent apps|quick settings)$")) {
                return Cmd.InApp(appName(app.removeSuffix(" app")), it.groupValues[2].trim())
            }
        }
        RoutineBook.find(t)?.let { return Cmd.RunRoutine(it) }
        Modes.parse(t)?.let { return it }
        Desi.parse(t)?.let { return it }
        planner(t)?.let { return it }
        chats(t)?.let { return it }
        control(t)?.let { return it }
        routine(t)?.let { return it }
        notificationsAndGlobal(t)?.let { return it }
        screen(t)?.let { return it }
        reminders(t)?.let { return it }
        alarmsTimers(t)?.let { return it }
        flashlight(t)?.let { return it }
        settingsPage(t)?.let { return it }
        toggles(t)?.let { return it }
        brightness(t)?.let { return it }
        ringer(t)?.let { return it }
        volume(t)?.let { return it }
        media(t)?.let { return it }
        inApp(t)?.let { return it }
        whatsapp(t)?.let { return it }
        sms(t)?.let { return it }
        call(t)?.let { return it }
        camera(t)?.let { return it }
        status(t)?.let { return it }
        weather(t)?.let { return it }
        navigate(t)?.let { return it }
        youtube(t)?.let { return it }
        if (Calc.looksLikeMath(t) || has(t, "^(calculate|compute|solve)\\b")) return Cmd.Calculate(t)
        search(t)?.let { return it }
        openApp(t)?.let { return it }
        chat(t)?.let { return it }
        whoWhat(t)?.let { return it }
        return null
    }

    private val weekday = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"

    private fun planner(t: String): Cmd? {
        if (has(t, "^(brief me|(give me )?(my )?(morning |daily )?briefing|what('s| is) my day( look(ing)?)? like|how('s| is) my day( looking)?)( today)?$")) return Cmd.Routine("morning")
        if (has(t, "^(what('s| is)|when('s| is)|tell me|do i have a)? ?(my |the )?next (class|lecture)$|^where is my next (class|lecture)$")) return Cmd.PlanAsk("next")
        if (has(t, "^(what('s| is) due|(what are|show|list|tell me|read)( me)? (my )?(deadlines|assignments|quizzes|exams)|(my )?deadlines|(any|do i have any) (deadlines|quizzes|assignments|exams|quiz|assignment)|what (deadlines|quizzes|assignments|exams) do i have)( this week| coming up| soon| left)?$")) return Cmd.PlanAsk("due")
        find(t, "^(?:what (?:classes|lectures) do i have|do i have (?:any )?(?:class|classes|lectures)|(?:what('s| is)|show|tell me|show me) my (?:schedule|timetable|classes)|(?:my )?(?:schedule|timetable|classes)|what are my classes|any classes)(?: for)?(?: on)?(?: (today|tomorrow|$weekday))?$")?.let { return Cmd.PlanAsk(it.groupValues[2].ifEmpty { "today" }) }
        find(t, "^(?:remove|delete|cancel|drop) (?:the |my )?(?:class|lecture|deadline) (?:of |for )?(.+)$")?.let { return Cmd.PlanRemove(it.groupValues[1]) }
        find(t, "^(?:remove|delete|cancel) (?:the |my )?(.+? (?:class|lecture|${Planner.KINDS}))$")?.let { return Cmd.PlanRemove(it.groupValues[1].removeSuffix(" class").removeSuffix(" lecture")) }
        find(t, "^i(?: have|'ve)? (?:finished|submitted|completed|done)(?: with)? (?:the |my )?(.+? (?:${Planner.KINDS}))$")?.let { return Cmd.PlanRemove(it.groupValues[1]) }
        if (has(t, "^(add|new) (a |my )?(class|classes|lecture|deadline|quiz|assignment|exam)$")) return Cmd.PlanAdd("")
        if (has(t, "^add (a |an |my |the )?") && (has(t, "\\b(class|lecture)\\b") || has(t, "\\b(${Planner.KINDS})\\b")) && !has(t, "\\bnote\\b")) return Cmd.PlanAdd(t.replace(Regex("^add (a |an |my |the )?"), ""))
        if (has(t, "^(i have|i've got|there is|there's) ") && (Planner.readDue(t) != null || (has(t, "\\b(class|lecture|every)\\b") && Planner.readLesson(t).isNotEmpty()))) return Cmd.PlanAdd(t.replace(Regex("^(i have|i've got|there is|there's) (a |an |my |the )?"), ""))
        find(t, "^(?:write|draft|send|compose|start)(?: me)? (?:a |an )?(?:new )?e ?-?mail(?: to (.+?))?(?: about (.+?))?(?: (?:saying|that says) (.+))?$")?.let { return Cmd.Email(it.groupValues[1].trim(), it.groupValues[2].ifBlank { null }, it.groupValues[3].ifBlank { null }) }
        find(t, "^email (.+?)(?: about (.+?))?(?: (?:saying|that) (.+))?$")?.let { return Cmd.Email(it.groupValues[1].trim(), it.groupValues[2].ifBlank { null }, it.groupValues[3].ifBlank { null }) }
        find(t, "^(?:book|get|call|order)(?: me)? (?:a |an )?(?:ride|cab|taxi|rickshaw|uber|careem|yango|indrive)(?: to (?:the |my )?(.+))?$")?.let { return Cmd.Ride(it.groupValues[1].ifBlank { null }) }
        return null
    }

    private fun chats(t: String): Cmd? {
        val w = t.replace(Regex("(whats ?app|what's app|whatsup)"), "whatsapp")
        if (has(w, "^(read|check|show|any|hear)( me)?( my| the)?( new| unread| latest| last| recent)* whatsapp( messages?| texts?| chats?)?$") ||
            has(w, "^(read|check|show|any|do i have|have i got|are there)( me)?( any)?( my| the)?( new| unread| latest| last)* (messages?|texts?|chats?)( from| on| in) whatsapp$") ||
            has(w, "^(who|did (anyone|someone|anybody)) (messaged?|text(ed)?) me on whatsapp$|^do i have( any)?( new)? whatsapp messages$")) return Cmd.ReadChats(null)
        find(w, "^(?:read|check|show)(?: me)?(?: the| my)?(?: new| last| latest)?(?: whatsapp)? messages? (?:from|of) (.+?)(?: on whatsapp)?$")?.let { return Cmd.ReadChats(stripArticles(it.groupValues[1])) }
        find(w, "^what did (.+?) (?:send|text|message|whatsapp) me(?: on whatsapp)?$")?.let { return Cmd.ReadChats(stripArticles(it.groupValues[1])) }
        if (has(w, "^(reply|respond)( back)?( to (the |that |this |my )?((last|latest) )?(message|whatsapp|whatsapp message|him|her|them|it))?$")) return Cmd.ReplyChat(null, null)
        find(w, "^(?:reply|respond) to (?:him|her|them|that|the last message) (?:saying|that|with|and say) (.+)$")?.let { return Cmd.ReplyChat(null, it.groupValues[1]) }
        find(w, "^(?:reply|respond) to (.+?)(?: on whatsapp)?(?: (?:saying|that|with|and say) (.+))?$")?.let { return Cmd.ReplyChat(stripArticles(it.groupValues[1]), it.groupValues[2].ifBlank { null }) }
        find(w, "^(?:reply|respond)(?: back)?(?: (?:saying|that|with|and say))? (.+)$")?.let { return Cmd.ReplyChat(null, it.groupValues[1]) }
        return null
    }

    private fun control(t: String): Cmd? {
        find(t, "^(?:turn |switch |set )?(?:(on|off|auto) )?eco mode(?: to)?(?: (on|off|auto|automatic))?$")?.let {
            return Cmd.Control("eco_" + it.groupValues[1].ifEmpty { it.groupValues[2] }.ifEmpty { "on" }.removeSuffix("matic"))
        }
        if (has(t, "^(learn|teach you|let me teach you|i want to teach you) (a |my |some )?(new )?(contact )?names?$|^learn my contacts$")) return Cmd.TeachName(null)
        find(t, "^(?:learn|teach you|let me teach you) (?:how (?:i say|to say) |the name (?:of )?|to say )(.+)$")?.let { return Cmd.TeachName(stripArticles(it.groupValues[1])) }
        if (has(t, "^(stop listening|go to sleep|sleep mode|don't listen|do not listen|stop the wake word|(turn off|disable|pause) (the |your )?wake ?word|mute yourself|take a break)$")) return Cmd.Control("wake_off")
        if (has(t, "^(start listening|wake ?word on|(turn on|enable|resume) (the |your )?wake ?word|wake up)$")) return Cmd.Control("wake_on")
        if (has(t, "^(stop|shut up|be quiet|quiet|enough|stop talking|silence|hush|okay stop|stop it)$")) return Cmd.Control("quiet")
        if (has(t, "^(repeat( that)?|say (that|it) again|what did you say|come again|pardon|sorry what)$")) return Cmd.Control("repeat")
        if (has(t, "(change|set|apply|use|put) (the |my )?(wallpaper|background)|skyla wallpaper|your wallpaper")) return Cmd.Control("wallpaper")
        if (has(t, "^(open )?(your|skyla's|skyla) settings$|^skyla settings$")) return Cmd.Control("settings")
        if (has(t, "(change|switch) (your )?voice")) return Cmd.Control("voice")
        if (has(t, "(speak|talk) (a bit )?(faster|quicker)|speed up")) return Cmd.Control("faster")
        if (has(t, "(speak|talk) (a bit )?slower|slow down")) return Cmd.Control("slower")
        if (has(t, "^(what's|what is|whats) my name$|^who am i$|^do you know my name$")) return Cmd.Chat("myname")
        find(t, "^(my name is|call me|i am called|i'm called|you can call me) ([a-z][a-z ]{0,30})$")?.let {
            return Cmd.SetName(it.groupValues[2].trim().split(" ").joinToString(" ") { w -> w.replaceFirstChar { c -> c.uppercase() } })
        }
        return null
    }

    private fun routine(t: String): Cmd? {
        if (has(t, "^good ?morning$")) return Cmd.Routine("morning")
        if (has(t, "^(good ?night|i'm going to (sleep|bed)|im going to (sleep|bed)|i am going to (sleep|bed)|bed ?time|night mode on|sleep time)$")) return Cmd.Routine("night")
        if (has(t, "(focus mode|study mode|work mode|i need to (focus|study)|help me focus)")) return Cmd.Routine("focus")
        if (has(t, "(driving mode|i'm driving|i am driving)")) return Cmd.Routine("driving")
        return null
    }

    private fun notificationsAndGlobal(t: String): Cmd? {
        if (has(t, "((read|what are|check|show me|tell me|any)( me)?( my| the)?( new)? notifications|what did i miss|anything new)")) return Cmd.ReadNotifications
        if (has(t, "^(go )?(to )?(the )?home( screen)?$|^go home$")) return Cmd.Global("home")
        if (has(t, "^(go )?back$|^go back$|^back$")) return Cmd.Global("back")
        if (has(t, "(recent apps|^recents$|app switcher|^multitask|show (my )?recent( apps)?|open recents)")) return Cmd.Global("recents")
        if (has(t, "((open|show|pull down|expand) (the |my )?notification|notification (panel|shade|bar))")) return Cmd.Global("notifications")
        if (has(t, "(quick settings|control (center|panel))")) return Cmd.Global("quicksettings")
        if (has(t, "(screenshot|screen shot|capture (the |my )?screen|grab the screen)")) return Cmd.Global("screenshot")
        if (has(t, "^lock( the| my)?( phone| screen| device)?$|lock (the |my )?(phone|screen|device)")) return Cmd.Global("lock")
        if (has(t, "(power menu|power options|(turn off|switch off|restart|reboot) (the |my )?phone)")) return Cmd.Global("power")
        if (has(t, "split ?screen")) return Cmd.Global("split")
        return null
    }

    private fun notes(t: String): Cmd? {
        if (has(t, "^(read|what are|show|list|tell me)( me)? (all )?(my |the )?notes$")) return Cmd.ReadNotes
        if (t.matches(Regex("(delete|clear|erase|remove) (all )?(my |the )?notes"))) return Cmd.ClearNotes
        find(t, "^(take|make|write|jot|add)( down)? (a )?note( that| saying| to| of)?\\s*(.*)$")?.let {
            return Cmd.Note(it.groupValues[5].ifBlank { null })
        }
        find(t, "^note (that |down )?(.+)$")?.let { return Cmd.Note(it.groupValues[2]) }
        find(t, "^(remember|write down|jot down) (that )?(.+)$")?.let { return Cmd.Note(it.groupValues[3]) }
        return null
    }

    private fun screen(t: String): Cmd? {
        if (has(t, "((read|what's on|what is on|whats on|describe) (the |my |this )?screen|read (this|it) (to me|out)|read this$|read this page)")) return Cmd.ReadScreen
        find(t, "^(click|tap|press|hit|select|tap on|click on|press on|choose) (on )?(the )?(.+?)( button| option| icon)?$")?.let {
            val target = it.groupValues[4].trim()
            if (target == "home") return Cmd.Global("home")
            if (target == "back") return Cmd.Global("back")
            return Cmd.Click(target)
        }
        if (has(t, "^(scroll|swipe|page)( the page| this)?( down| up| left| right)?( a bit| more)?$|^go (down|up)$")) {
            val dir = when {
                has(t, "\\bup\\b") -> "up"
                has(t, "\\bleft\\b") -> "left"
                has(t, "\\bright\\b") -> "right"
                else -> "down"
            }
            return Cmd.Scroll(dir)
        }
        if (!has(t, "(message|text to|\\bsms\\b|\\bnote\\b|whatsapp|email|reminder)")) {
            find(t, "^(type|enter|input|write) (in |out )?(.+)$")?.let { return Cmd.TypeText(it.groupValues[3]) }
        }
        return null
    }

    private val timePhrases = listOf(
        Regex("\\bin \\d+(\\.\\d+)? (seconds?|secs?|minutes?|mins?|hours?|hrs?|days?)( and \\d+ (minutes?|seconds?))?"),
        Regex("\\b(at|by|around|for|on) \\d{1,2}(:\\d{2}| \\d{2})?\\s*(am|pm|oclock)?"),
        Regex("\\b\\d{1,2}(:\\d{2})?\\s*(am|pm)\\b"),
        Regex("\\b(half|quarter|\\d{1,2}) (past|to) \\d{1,2}\\s*(am|pm)?"),
        Regex("\\b(tomorrow|tonight|today|this (morning|evening|afternoon)|in the (morning|evening|afternoon)|at night)\\b"),
        Regex("\\b(at )?(noon|midnight|midday)\\b")
    )

    fun stripTime(s: String): String {
        var r = s
        for (re in timePhrases) r = r.replace(re, " ")
        return r.replace(Regex("\\s+"), " ").trim()
    }

    private fun reminders(t: String): Cmd? {
        if (has(t, "((what are|list|show|read|tell me)( me)? (all )?(my )?reminders|any reminders|do i have (any )?reminders)")) return Cmd.ListReminders
        if (!has(t, "^(?:(?:set|create|add|make) (?:a |an )?)?(?:remind|reminder)\\b")) return null
        val n = Words.normalizeNumbers(t)
        val inSec = if (has(n, "\\bin \\d")) Words.parseDurationSeconds(n) else null
        val clock = if (inSec == null) Words.parseClock(n) else null
        var body = n.replace(Regex("^(set |create |add |make )?(a |an )?(reminder|remind me|remind)( for me)?( to\\b| that\\b| about\\b| of\\b| for\\b)?\\s*"), "")
        body = stripTime(body)
        body = body.replace(Regex("^(to|that|about|of)\\s+"), "").replace(Regex("\\s+(to|that)$"), "").trim()
        return Cmd.Reminder(body.ifBlank { null }, clock, inSec)
    }

    private fun alarmsTimers(t: String): Cmd? {
        if (has(t, "((when|what time) is my (next )?alarm|next alarm|do i have an alarm)")) return Cmd.Status("alarm")
        if (has(t, "((cancel|delete|remove|turn off|stop|dismiss|disable) (my |the |all |all my )?alarms?|(show|list|see|open)( me)? (my |the )?alarms?)")) return Cmd.ShowAlarms
        if (has(t, "((cancel|stop|delete|show|open) (the |my )?timers?)")) return Cmd.OpenApp("clock")
        val n = Words.normalizeNumbers(t)
        if (has(t, "\\b(timer|countdown|count down)\\b")) return Cmd.Timer(Words.parseDurationSeconds(n))
        if (has(t, "(\\balarm\\b|wake me)")) {
            val label = find(n, "\\b(called|named|labell?ed|label) (.+)$")?.groupValues?.get(2)
            if (has(n, "\\bin \\d")) return Cmd.Alarm(null, Words.parseDurationSeconds(n), label)
            return Cmd.Alarm(Words.parseClock(n), null, label)
        }
        return null
    }

    private fun flashlight(t: String): Cmd? {
        if (!has(t, "(flash ?light|torch|\\bflash\\b)")) return null
        if (has(t, "(take|camera|photo)")) return null
        return Cmd.Flashlight(onOff(t))
    }

    private fun settingsPage(t: String): Cmd? {
        if (has(t, "^(open |go to |show |show me |launch )?(the |my )?(phone |system )?settings$")) return Cmd.OpenSettings("")
        find(t, "^(open|go to|show|show me|launch)( the| my)? (.+?) settings$")?.let { return Cmd.OpenSettings(it.groupValues[3]) }
        find(t, "^(.+?) settings$")?.let {
            if (it.groupValues[1].split(" ").size <= 3) return Cmd.OpenSettings(it.groupValues[1].replace(Regex("^(open|go to|show) "), ""))
        }
        if (has(t, "^(open |go to |show )?(the |my )?(phone )?settings$")) return Cmd.OpenSettings("")
        return null
    }

    private val toggleWords = linkedMapOf(
        "airplane" to "(air ?plane|aeroplane|flight) mode|\\bairplane\\b",
        "hotspot" to "hot ?spot|tethering",
        "wifi" to "wi ?-?fi\\b|wifi|why fi|\\bwireless\\b",
        "bluetooth" to "blue ?tooth",
        "data" to "mobile data|cellular data|data connection|mobile internet|\\bdata\\b",
        "location" to "\\blocation\\b|\\bgps\\b",
        "nfc" to "\\bnfc\\b|\\bn f c\\b",
        "dnd" to "do not disturb|don't disturb|\\bdnd\\b|d n d",
        "rotate" to "auto ?-?rotat|screen rotation|\\brotation\\b",
        "dark" to "dark mode|dark theme|night mode|light mode",
        "saver" to "power sav|battery sav|power saving|low power mode"
    )

    private fun toggles(t: String): Cmd? {
        for ((key, re) in toggleWords) {
            if (has(t, re)) {
                if (has(t, "^(is|are|am|check)\\b|status|turned on\\?$")) return Cmd.Status(key)
                var on = onOff(t)
                if (key == "dark" && has(t, "light mode")) on = if (on == null) false else !on
                val verb = has(t, "\\b(turn|switch|put|toggle|enable|disable|on|off|activate|deactivate|connect|disconnect|start|stop)\\b")
                if (!verb && on == null) {
                    if (has(t, "^(is|are|am)\\b|status")) return Cmd.Status(key)
                    return Cmd.Toggle(key, null)
                }
                return Cmd.Toggle(key, on)
            }
        }
        return null
    }

    private fun brightness(t: String): Cmd? {
        if (!has(t, "(bright|\\bdim\\b|dimmer|screen light)")) return null
        val n = Words.normalizeNumbers(t)
        Words.firstNumber(n)?.let { return Cmd.Brightness("set", it.toInt().coerceIn(1, 100)) }
        return when {
            has(t, "(auto|adaptive|automatic)") -> Cmd.Brightness("auto")
            has(t, "(max|maximum|full|highest|brightest)") -> Cmd.Brightness("max")
            has(t, "(min|minimum|lowest|dimmest)") -> Cmd.Brightness("min")
            has(t, "(\\bdim\\b|dimmer|down|lower|decrease|reduce|less|darker)") -> Cmd.Brightness("down")
            else -> Cmd.Brightness("up")
        }
    }

    private fun ringer(t: String): Cmd? {
        if (has(t, "((turn|switch|take|get) (it |my phone |the phone )?off (of )?(the )?(silent|vibrat)|(disable|exit|stop|leave|cancel|no more) (the )?(silent|vibrat)|(silent|vibrat\\w*)( mode)? off|off (of )?(silent|vibrat))")) return Cmd.Ringer("normal")
        if (has(t, "(silent mode|silence (my |the )?phone|(put|turn|set) (my |the )?phone (on|to) silent|^silent$|mute (my |the )?phone|on silent)")) return Cmd.Ringer("silent")
        if (has(t, "(vibrat(e|ion) mode|(put|set|turn) (my |the )?phone (on|to) vibrat|^vibrate$|on vibrate)")) return Cmd.Ringer("vibrate")
        if (has(t, "(ring mode|sound mode|normal mode|ringer on|turn (on|off) silent|unmute (my |the )?phone|(turn )?off silent|disable silent)")) return Cmd.Ringer("normal")
        return null
    }

    private fun volume(t: String): Cmd? {
        if (!has(t, "(volume|\\bsound\\b|louder|quieter|softer|turn it (up|down)|turn (up|down)|\\bunmute\\b|^mute$|mute (the )?(music|sound|media|volume))")) return null
        if (has(t, "\\bunmute\\b")) return Cmd.Volume("unmute")
        if (has(t, "\\bmute\\b")) return Cmd.Volume("mute")
        val n = Words.normalizeNumbers(t)
        Words.firstNumber(n)?.let { v ->
            val pct = if (v <= 15 && !has(n, "%|percent")) (v * 100 / 15).toInt() else v.toInt()
            return Cmd.Volume("set", pct.coerceIn(0, 100))
        }
        return when {
            has(t, "(max|maximum|full|highest|all the way up)") -> Cmd.Volume("max")
            has(t, "(min|minimum|lowest)") -> Cmd.Volume("set", 7)
            has(t, "(down|decrease|lower|quieter|softer|reduce|less)") -> Cmd.Volume("down")
            else -> Cmd.Volume("up")
        }
    }

    private val genericMusic = setOf("music", "some music", "my music", "songs", "a song", "something", "the music", "it", "song", "some songs", "my songs", "playlist", "my playlist")

    private fun media(t: String): Cmd? {
        if (has(t, "^(pause|stop|stop the|pause the)( the)?( music| song| playback| video| audio)?$|^(pause|stop) (the )?(music|song|video)")) return Cmd.Media("pause")
        if (has(t, "^(resume|continue|unpause|play)( the)?( music| song| playback| video)?$|^resume")) return Cmd.Media("play")
        if (has(t, "(next (song|track|video)|skip( this)?( song| track)?$|^next$|play (the )?next)")) return Cmd.Media("next")
        if (has(t, "(previous (song|track|video)|last song|go back a song|^previous$|play (the )?previous|play (the )?last song)")) return Cmd.Media("previous")
        if (has(t, "(what('s| is) (this song|playing|the song|this)|what song is (this|playing)|who sings this|name of (this|the) song)")) return Cmd.Status("song")
        find(t, "^play (.+?)( on (spotify|youtube music|youtube|yt music))?$")?.let {
            val q = it.groupValues[1].trim()
            if (q in genericMusic) return Cmd.Media("play")
            if (it.groupValues[3] == "youtube") return Cmd.YouTube(q)
            return Cmd.PlayMusic(q)
        }
        if (has(t, "^(put on|listen to) (.+)")) {
            val q = t.replace(Regex("^(put on|listen to)\\s+"), "")
            return if (q in genericMusic) Cmd.Media("play") else Cmd.PlayMusic(q)
        }
        return null
    }

    private val sayDelims = "(?: saying| that says| and say| that| say| and tell (?:him|her|them)| telling (?:him|her|them)| with the message| message)"

    private const val SOCIAL = "(instagram|insta|ig|facebook|fb|messenger|snapchat|snap|telegram|signal|imo|viber|skype|discord|twitter|threads|linkedin|teams|tiktok)"

    private fun appName(raw: String): String = when (raw.trim()) {
        "insta", "ig" -> "instagram"
        "fb" -> "facebook"
        "snap" -> "snapchat"
        "x" -> "twitter"
        else -> raw.trim()
    }

    private fun inApp(t: String): Cmd? {
        val w = t.replace(Regex("(whats ?app|what's app|whatsup)"), "whatsapp")
        find(w, "^(?:make (?:a |an )?|start (?:a |an )?|place (?:a |an )?|do (?:a |an )?)?(video |voice |audio )?call(?: to| with)? (.+?) (?:on|via|using|through|over|in|with|from) (?:whatsapp|wa)(?: (video|voice|audio))?(?: call)?$")?.let {
            return Cmd.WaCall(stripArticles(it.groupValues[2]), it.groupValues[1].trim() == "video" || it.groupValues[3] == "video")
        }
        find(w, "^(?:make (?:a |an )?|start (?:a |an )?|do (?:a |an )?)?whatsapp (video |voice |audio )?call(?: to| with)? (.+)$")?.let {
            return Cmd.WaCall(stripArticles(it.groupValues[2]), it.groupValues[1].trim() == "video")
        }
        find(w, "^(?:make (?:a |an )?|start (?:a |an )?|do (?:a |an )?)?video call(?: to| with)? (.+?)$")?.let {
            if (!has(it.groupValues[1], "\\b(on|via|using|in) $SOCIAL$")) return Cmd.WaCall(stripArticles(it.groupValues[1]), true)
        }
        find(w, "^(video |voice |audio )?call(?: to| with)? (.+?) (?:on|via|using|through|over|in|from) $SOCIAL$")?.let {
            val app = appName(it.groupValues[3])
            return Cmd.InApp(app, "${it.groupValues[1].trim().let { v -> if (v.isEmpty()) "" else "$v " }}call ${stripArticles(it.groupValues[2])}")
        }
        find(w, "^(?:send |write |drop )?(?:a |an )?(?:message|msg|dm|text|direct message|note)(?: to)? (.+?) (?:on|via|using|through|in|over) $SOCIAL(?:$sayDelims\\s+(.+))?$")?.let {
            val who = stripArticles(it.groupValues[1])
            val body = it.groupValues[3].trim()
            return Cmd.InApp(appName(it.groupValues[2]), "send a message to $who" + if (body.isNotEmpty()) " saying \"$body\"" else "")
        }
        find(w, "^(?:message|msg|dm|text|tell) (.+?) (?:on|via|using|in|over) $SOCIAL(?:$sayDelims?\\s*(.+))?$")?.let {
            val who = stripArticles(it.groupValues[1])
            val body = it.groupValues[3].trim()
            return Cmd.InApp(appName(it.groupValues[2]), "send a message to $who" + if (body.isNotEmpty()) " saying \"$body\"" else "")
        }
        find(w, "^(?:on|in|using) $SOCIAL,? (.+)$")?.let { return Cmd.InApp(appName(it.groupValues[1]), it.groupValues[2]) }
        find(w, "^(?:open|launch|go to|start) (.+?)(?:,| and then| and| then) (.{4,})$")?.let {
            val app = it.groupValues[1].trim()
            if (!has(app, "^(the )?(flashlight|torch|camera|settings|wifi|bluetooth)$")) return Cmd.InApp(appName(app.removePrefix("the ")), it.groupValues[2].trim())
        }
        find(w, "^(.{4,}?) (?:on|in) $SOCIAL$")?.let {
            if (!has(it.groupValues[1], "^(open|launch|start|go to|show)\\b")) return Cmd.InApp(appName(it.groupValues[2]), it.groupValues[1])
        }
        return null
    }

    private fun whatsapp(t: String): Cmd? {
        if (!has(t, "(whats ?app|what's app|whatsup|whats up message)")) return null
        if (has(t, "^(open|launch|start|go to|show)\\b") && !has(t, "(message|text|send|saying)")) return null
        if (has(t, "^(call|video call|voice call)")) return null
        val w = t.replace(Regex("(whats ?app|what's app|whatsup)"), "whatsapp")
        find(w, "^(?:send |write )?(?:a |an )?(?:whatsapp)(?: message| text| msg)?(?: to)? (.+?)$sayDelims\\s+(.+)$")?.let {
            return Cmd.WhatsApp(stripArticles(it.groupValues[1]), it.groupValues[2])
        }
        find(w, "^(?:send |write )?(?:a |an )?(?:message|text|msg) (?:to )?(.+?) on whatsapp$sayDelims?\\s*(.*)$")?.let {
            return Cmd.WhatsApp(stripArticles(it.groupValues[1]), it.groupValues[2].ifBlank { null })
        }
        find(w, "^(?:whatsapp|message|text) (.+?) on whatsapp$sayDelims?\\s*(.*)$")?.let {
            return Cmd.WhatsApp(stripArticles(it.groupValues[1]), it.groupValues[2].ifBlank { null })
        }
        find(w, "^(?:send |write )?(?:a |an )?whatsapp(?: message| text| msg)? to (.+)$")?.let {
            return Cmd.WhatsApp(stripArticles(it.groupValues[1]), null)
        }
        find(w, "^whatsapp (.+)$")?.let { return Cmd.WhatsApp(it.groupValues[1], null, combined = true) }
        find(w, "^(?:send )?(?:a )?whatsapp(?: message)?$")?.let { return Cmd.WhatsApp("", null) }
        return null
    }

    private fun sms(t: String): Cmd? {
        if (has(t, "((read|check|show|open)( me)? (my )?(new |latest |last |recent )?(text messages|texts|messages|sms|inbox)|any new (messages|texts)|did (anyone|someone|anybody) (text|message) me|who texted me)")) return Cmd.ReadSms
        find(t, "^(?:send |write )?(?:a |an )?(?:text|message|sms|msg)(?: message)? to (.+?)$sayDelims\\s+(.+)$")?.let {
            return Cmd.Sms(stripArticles(it.groupValues[1]), it.groupValues[2])
        }
        find(t, "^(?:send |write )?(?:a |an )?(?:text|message|sms|msg)(?: message)? to (.+)$")?.let {
            return Cmd.Sms(stripArticles(it.groupValues[1]), null)
        }
        find(t, "^(?:text|message|sms|msg) (.+?)$sayDelims\\s+(.+)$")?.let {
            return Cmd.Sms(stripArticles(it.groupValues[1]), it.groupValues[2])
        }
        find(t, "^(?:text|message|sms|msg) (.+)$")?.let { return Cmd.Sms(it.groupValues[1].replace(Regex("^my "), ""), null, combined = true) }
        find(t, "^tell (.+?) (?:that )(.+)$")?.let {
            val who = it.groupValues[1]
            if (who != "me" && who != "us") return Cmd.Sms(stripArticles(who), it.groupValues[2])
        }
        if (has(t, "^(send )?(a )?(text|message|sms)( message)?$")) return Cmd.Sms("", null)
        return null
    }

    private fun call(t: String): Cmd? {
        find(t, "^(?:call|phone|dial|ring|video call|voice call|make a call to|make a phone call to|place a call to|call up) (.+?)(?: on (?:the )?(?:phone|mobile|speaker|whatsapp|whats app|speakerphone))?$")?.let {
            return Cmd.Call(stripArticles(it.groupValues[1]))
        }
        find(t, "^give (.+?) a (call|ring|buzz)$")?.let { return Cmd.Call(stripArticles(it.groupValues[1])) }
        if (has(t, "^(call|make a call|make a phone call|dial|phone call)$")) return Cmd.Call("")
        return null
    }

    private fun camera(t: String): Cmd? {
        if (has(t, "((take|click|snap|capture) (a |an |me a )?(picture|photo|pic|selfie|photograph)|open (the )?(front |back )?camera|^camera$|^selfie$|selfie mode|record (a )?video|start recording|video mode)")) {
            return Cmd.Camera(selfie = has(t, "(selfie|front)"), video = has(t, "(video|recording)"))
        }
        return null
    }

    private fun status(t: String): Cmd? {
        find(t, "^(?:what(?: is|'s|s)? ?(?:the )?(?:current )?time(?: is it)?(?: right now| now)?|time) in ([a-z][a-z .'-]{2,30}?)(?: right now| now)?$")?.let { return Cmd.Status("clock:" + it.groupValues[1].trim()) }
        if (has(t, "(what time|what's the time|whats the time|tell me the time|current time|^time$|time is it|time now|^the time$|what is the time)")) return Cmd.Status("time")
        if (has(t, "(what('s| is) (the |today's |todays )?date|today's date|todays date|what day|which day|^date$|what's today|whats today|what is today|what('s| is) the day)")) return Cmd.Status("date")
        if (has(t, "(battery|charge level|how much charge|percent left|am i charging|is (it|the phone) charging)")) return Cmd.Status("battery")
        if (has(t, "(storage|space (left|free|available)|how much space)")) return Cmd.Status("storage")
        if (has(t, "(\\bram\\b|memory (usage|left|free))")) return Cmd.Status("ram")
        if (has(t, "(am i (online|connected)|internet (connection|status)|connected to (the )?internet|network status|which network|what network|is (the )?internet working)")) return Cmd.Status("network")
        return null
    }

    private fun weather(t: String): Cmd? {
        if (!has(t, "(weather|temperature|forecast|is it (going to )?rain|will it rain|going to rain|how (hot|cold|warm) is it|is it (hot|cold|sunny|raining|windy)|umbrella|humid)")) return null
        val cleaned = t.replace(Regex("\\b(today|tomorrow|right now|now|outside|this week|currently)\\b"), "").replace(Regex("\\s+"), " ").trim()
        val place = find(cleaned, "\\b(?:in|at|for) ([a-z][a-z .'-]{1,40})$")?.groupValues?.get(1)?.trim()
        return Cmd.Weather(place?.takeIf { it !in setOf("the", "me", "here", "my area", "my city") })
    }

    private fun navigate(t: String): Cmd? {
        find(t, "^(?:navigate|directions|get directions|take me|drive|route|go|walk) (?:me )?to (.+)$")?.let { return Cmd.Navigate(stripArticles(it.groupValues[1])) }
        find(t, "^how (?:do|can) i (?:get|go) to (.+)$")?.let { return Cmd.Navigate(stripArticles(it.groupValues[1])) }
        find(t, "^(?:where is|where's|find|show me|search for|take me to)? ?(?:the |a )?((?:nearest|closest) .+)$")?.let { return Cmd.Navigate(it.groupValues[1]) }
        find(t, "^(?:show me )?(.+) (?:near me|nearby|around me)$")?.let { return Cmd.Navigate(it.groupValues[1] + " near me") }
        find(t, "^(?:show me|find) (.+) on (?:the )?map$")?.let { return Cmd.Navigate(it.groupValues[1]) }
        return null
    }

    private fun youtube(t: String): Cmd? {
        find(t, "^(?:play|search|find|watch|show me|open)? ?(.+?) on (?:youtube|you tube)$")?.let { return Cmd.YouTube(it.groupValues[1]) }
        find(t, "^(?:search )?(?:youtube|you tube) (?:for )?(.+)$")?.let {
            val q = it.groupValues[1]
            if (q !in setOf("app", "music")) return Cmd.YouTube(q)
        }
        find(t, "^watch (.+)$")?.let { return Cmd.YouTube(it.groupValues[1]) }
        return null
    }

    private fun search(t: String): Cmd? {
        find(t, "^(?:search(?: the web| google| online| the internet)?(?: for)?|google|look up|look it up|find out|search up) (.+)$")?.let { return Cmd.WebSearch(it.groupValues[1]) }
        return null
    }

    private fun openApp(t: String): Cmd? {
        find(t, "^(?:open|launch|start|run|go to|show me|switch to|bring up|load|fire up|open up)\\s+(?:the |my )?(.+?)(?: app| application)?$")?.let {
            return Cmd.OpenApp(it.groupValues[1].trim())
        }
        find(t, "^(.+?) app$")?.let { return Cmd.OpenApp(it.groupValues[1].trim()) }
        return null
    }

    private fun chat(t: String): Cmd? {
        return when {
            has(t, "^(hi|hello|hey|hey there|hi there|yo|sup|what's up|whats up|wassup|hiya|howdy|salam|assalam ?o ?alaikum|assalamualaikum|as-salamu alaykum|aoa|hello there|heya|hey hey)$") -> Cmd.Chat("greet")
            has(t, "(how are you|how're you|how's it going|hows it going|how you doing|how do you do|you good|how have you been)") -> Cmd.Chat("howareyou")
            has(t, "^(thank you|thanks|thank u|thx|thanks a lot|shukriya|thank you so much|ty|cheers)") -> Cmd.Chat("thanks")
            has(t, "(joke|make me laugh|something funny|cheer me up)") -> Cmd.Chat("joke")
            has(t, "(who are you|what('s| is) your name|introduce yourself|tell me about yourself|whats your name)") -> Cmd.Chat("whoareyou")
            has(t, "(what can you do|what do you do|^help$|help me out|your features|what are you capable|what are your skills|show me what you can do)") -> Cmd.Chat("capabilities")
            has(t, "(i love you|love you|i like you|marry me)") -> Cmd.Chat("love")
            has(t, "^(bye|goodbye|see you|see ya|later|good bye|talk later|that's all|thats all|that is all|bye bye)") -> Cmd.Chat("bye")
            has(t, "(you('re| are) (so |really )?(awesome|amazing|great|cute|smart|the best|cool|beautiful|funny|sweet|clever)|good (job|girl)|well done|nice work|you rock)") -> Cmd.Chat("compliment")
            has(t, "(who (made|created|built|designed|programmed) you|who's your (creator|maker)|who is your (creator|maker))") -> Cmd.Chat("creator")
            has(t, "(how old are you|your age)") -> Cmd.Chat("age")
            has(t, "(sing (me )?(a )?song|can you sing|sing something)") -> Cmd.Chat("sing")
            has(t, "(flip a coin|toss a coin|coin flip|coin toss|heads or tails)") -> Cmd.Chat("coin")
            has(t, "(roll (a )?(die|dice)|dice roll)") -> Cmd.Chat("dice")
            has(t, "(random number|pick a number)") -> {
                val n = Words.normalizeNumbers(t)
                Cmd.Chat("random", Regex("\\d+").findAll(n).map { it.value }.joinToString(","))
            }
            has(t, "^(i'm|im|i am) (so |really |very )?bored") -> Cmd.Chat("bored")
            has(t, "^(i'm|im|i am) (so |really |very |feeling )?(sad|upset|lonely|down|depressed|stressed)") -> Cmd.Chat("sad")
            has(t, "^(i'm|im|i am) (so |really |very )?(tired|sleepy|exhausted)") -> Cmd.Chat("tired")
            has(t, "^(are you there|you there|can you hear me|are you listening|skyla)$") -> Cmd.Chat("there")
            else -> null
        }
    }

    private fun whoWhat(t: String): Cmd? {
        if (has(t, "^(who|what|where|when|why|how|which|is|are|does|do|can|tell me|define|explain|meaning)\\b")) return Cmd.WhoWhat(t)
        return null
    }
}
