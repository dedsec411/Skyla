package com.skyla.assistant.brain

import com.skyla.assistant.actions.AppAgent
import android.content.Context
import com.skyla.assistant.actions.Actions
import com.skyla.assistant.actions.ContactFinder
import com.skyla.assistant.actions.Knowledge
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.Net
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ui.UnlockGate

object Brain {
    @Volatile private var pending: Pending? = null
    @Volatile private var lastCmd: Cmd? = null
    @Volatile var understood = true
        private set
    @Volatile var struggled = false
        private set
    private val helper = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r, "skyla-lookup").apply { isDaemon = true } }
    @Volatile private var afterUnlock: String? = null

    fun takeAfterUnlock(): String? = afterUnlock.also { afterUnlock = null }


    fun lastCommand(): Cmd? = lastCmd

    private val no = Regex("^(no|nope|nah|don't|do not|cancel|stop|never ?mind|wait|not now|nahi|nahin|nhi|mat karo|rehne do)\\b")

    fun hasPending() = pending?.expired() == false

    fun setPending(p: Pending) {
        pending = p
    }

    fun clearPending() {
        pending = null
    }

    fun takePending(): Pending? = pending.also { pending = null }

    fun handle(context: Context, raw: String, followUp: Pending?, active: () -> Boolean): Reply {
        lastCmd = null
        understood = true
        struggled = false
        afterUnlock = null
        SkylaLog.words("you", raw)
        val r = try {
            handleInner(context, raw, followUp, active)
        } catch (t: Throwable) {
            SkylaLog.error("BRAIN", t)
            Reply(Persona.error())
        }
        SkylaLog.add("SAY", if (r.expectReply) "waiting for reply" else "response ready")
        SkylaLog.words("skyla", r.say)
        return r
    }

    private fun handleInner(context: Context, raw: String, followUp: Pending?, active: () -> Boolean): Reply {
        if (!active()) return Reply("")
        var text = CommandParser.clean(raw)
        noticeLanguage(context, text)
        if (followUp != null) {
            if (followUp is Pending.QuizAnswer && text.isBlank() && !followUp.expired() && !UnlockGate.needsUnlock(context)) return com.skyla.assistant.actions.CareBook.answer(followUp, "")
            if (followUp is Pending.ChatOffer && (text.isBlank() || followUp.expired())) return Reply("", done = true)
            if (text.isBlank() || followUp.expired() || UnlockGate.needsUnlock(context)) {
                if (followUp is Pending.AgentConfirm) AppAgent.stop()
                return if (UnlockGate.needsUnlock(context)) CommandPolicy.unlockRequired() else Reply("Cancelled.")
            }
            val timed = followUp is Pending.AlarmTime || followUp is Pending.ReminderTime || followUp is Pending.TimerLength
            resolve(context, followUp, if (timed && Prefs.romanUrdu) UrduGrammar.follow(text) ?: text else text, raw)?.let { return it }
        }
        if (text.isBlank()) return if (raw.isBlank()) Reply(Persona.didntCatch()) else Reply(Persona.wakeReply(), expectReply = true)
        var parsed = CommandParser.parse(text)
        urdu(context, text, parsed)?.let {
            SkylaLog.add("CMD", if (it.sure) "roman urdu" else "roman urdu, checking")
            if (!it.sure && !UnlockGate.needsUnlock(context) && !it.english.contains("call ") && !it.english.contains("message to"))
                return Reply("Did you mean, ${it.english}?", expectReply = true, pending = Pending.MeantConfirm(it.english, text))
            text = it.english
            val c = CommandParser.parse(it.english)
            if (c is Cmd.Call) c.check = !it.sure
            if (c is Cmd.WaCall) c.check = !it.sure
            parsed = c
        }
        if (UnlockGate.needsUnlock(context) && !CommandPolicy.allowedWhileLocked(parsed)) {
            if (parsed == null && !looksLikeQuestion(text) && SoundMatch.repairs(text).none { CommandParser.parse(it) != null }) {
                understood = false
                return Reply(Persona.notACommand(text))
            }
            afterUnlock = raw
            return Reply("Unlock your phone and I'll do it.")
        }
        if (parsed == null || parsed is Cmd.WhoWhat || parsed is Cmd.WebSearch || parsed is Cmd.OpenApp) {
            repaired(context, text, parsed)?.let {
                SkylaLog.add("CMD", "matched by sound")
                parsed = it
            }
        }
        val cmd = resolveAppTask(context, text, parsed.takeUnless { it is Cmd.WhoWhat && !meaty((it as Cmd.WhoWhat).query) })
        lastCmd = cmd
        val online = Net.isOnline(context)
        val aiReady = (cmd == null || cmd.conversational) && !UnlockGate.needsUnlock(context) && OnlineBrain.ready(context)
        SkylaLog.add("CMD", if (cmd is Cmd.Status) cmd.toString() else cmd?.javaClass?.simpleName ?: "no offline match")
        if (!active()) return Reply("")
        if (cmd != null && !(cmd.conversational && aiReady)) {
            return Actions.execute(context, cmd)
        }
        if (aiReady && !UnlockGate.needsUnlock(context)) {
            val done = java.util.concurrent.atomic.AtomicBoolean(false)
            val spare = if (cmd == null && looksLikeQuestion(text)) helper.submit<String?> {
                Thread.sleep(3500)
                if (done.get() || !active()) null else runCatching { Knowledge.quickAnswer(text) }.getOrNull()
            } else null
            try {
                val ai = OnlineBrain.ask(context, raw.trim(), active)
                if (!active()) return Reply("")
                if (ai != null) {
                    done.set(true)
                    return runAi(context, ai, active)
                }
            } catch (t: Throwable) {
                SkylaLog.error("AI", t)
            }
            struggled = true
            if (!active()) return Reply("")
            val found = spare?.let { runCatching { it.get(3, java.util.concurrent.TimeUnit.SECONDS) }.getOrNull() }
            if (found != null) return Reply(found)
            if (cmd == null) return Reply("My online brain is too slow right now. Say it once more?")
        }
        if (!active()) return Reply("")
        if (cmd != null) return Actions.execute(context, cmd)
        if (!looksLikeQuestion(text)) {
            understood = false
            struggled = true
            return Reply(Persona.notACommand(text))
        }
        if (UnlockGate.needsUnlock(context)) return CommandPolicy.unlockRequired()
        if (online) {
            val ans = try {
                Knowledge.quickAnswer(text)
            } catch (_: Throwable) {
                null
            }
            if (!active()) return Reply("")
            if (ans != null) return Reply(ans)
            return Actions.execute(context, Cmd.WebSearch(text)).copy(say = "I'm not sure, so let me search that for you!")
        }
        understood = false
        return Reply(Persona.offlineUnknown())
    }

    private fun repaired(context: Context, text: String, first: Cmd?): Cmd? {
        fun score(c: Cmd?): Float = when (c) {
            is Cmd.Call -> ContactFinder.best(context, c.who)?.score ?: 0f
            is Cmd.WaCall -> ContactFinder.best(context, c.who)?.score ?: 0f
            is Cmd.Sms -> if (c.combined) 0f else ContactFinder.best(context, c.who)?.score ?: 0f
            is Cmd.WhatsApp -> if (c.combined) 0f else ContactFinder.best(context, c.who)?.score ?: 0f
            is Cmd.OpenApp -> com.skyla.assistant.actions.AppIndex.ranked(context, c.name)?.second ?: 0f
            else -> 0f
        }
        val base = score(first)
        val best = SoundMatch.repairs(text).mapNotNull { CommandParser.parse(it) }.map { it to score(it) }.maxByOrNull { it.second } ?: return null
        return best.first.takeIf { best.second >= 0.62f && best.second > base + 0.05f }
    }

    private fun noticeLanguage(context: Context, text: String) {
        val words = text.split(" ").size
        if (text.isBlank()) return
        if (Hearing.isUrdu(text) && (words > 1 || Hearing.urduShare(text) == 1f)) Prefs.lastUrdu = true
        else if (words >= 2 && Hearing.urduShare(text) < 0.34f) {
            val c = CommandParser.parse(text)
            if (c?.desi == true) {
                if (!Regex("\\b(what|when|who|how|i|me|my|the|is|show|time|prayer|owes?)\\b").containsMatchIn(text)) Prefs.lastUrdu = true else Prefs.lastUrdu = false
            } else Prefs.lastUrdu = urdu(context, text, c)?.let { it.sure && it.trust >= 0.85f } == true
        }
    }

    fun urdu(context: Context, text: String, first: Cmd?): RomanUrdu.Heard? {
        if (!Prefs.romanUrdu || first?.desi == true) return null
        return RomanUrdu.take(text, first, RomanUrdu.translate(
            text,
            person = { ContactFinder.best(context, it)?.score ?: 0f },
            app = { com.skyla.assistant.actions.AppIndex.ranked(context, it)?.second ?: 0f }
        ))
    }

    fun rehearse(context: Context) {
        for (t in listOf("torch on karo", "bilal ko call karo", "open youtube")) {
            val c = CommandParser.parse(CommandParser.clean(t))
            urdu(context, t, c)
            CommandEndpoint.complete(t)
        }
        ContactFinder.best(context, "bilal")
        com.skyla.assistant.actions.AppIndex.ranked(context, "youtube")
        com.skyla.assistant.voice.UrduVoice.line("Opening YouTube!")
    }

    fun saysThanks(raw: String): Boolean {
        val t = CommandParser.clean(raw)
        return Prefs.romanUrdu && CommandParser.parse(t) == null && RomanUrdu.translate(t)?.let { it.sure && it.trust >= 0.7f && it.english == "thank you" } == true
    }

    fun wouldUnderstand(context: Context, raw: String): Boolean {
        val t = CommandParser.clean(raw)
        if (t.isBlank()) return false
        val c = CommandParser.parse(t)
        if (urdu(context, t, c)?.let { it.sure && it.trust >= 0.85f } == true) return true
        val words = t.split(" ").size
        if (c is Cmd.WhoWhat) return meaty(c.query) && words in 3..12 && questionStart.containsMatchIn(t)
        if (c is Cmd.WebSearch) return words <= 14 && Regex("^(search|google|look up|find)\\b").containsMatchIn(t)
        if (c != null) return true
        if (SoundMatch.repairs(t).any { CommandParser.parse(it) != null } && words <= 5) return true
        return questionStart.containsMatchIn(t) && words in 3..14 && meaty(t)
    }

    private fun resolveAppTask(context: Context, text: String, cmd: Cmd?): Cmd? {
        if (cmd == null || cmd is Cmd.WebSearch || cmd is Cmd.WhoWhat) {
            Regex("^(.{3,}?) (?:on|in|using|with) (?:the |my )?([a-z0-9][a-z0-9 .&+'-]{1,24}?)(?: app)?$").find(text)?.let { m ->
                val name = m.groupValues[2].trim()
                if (!Regex("^(google|chrome|the web|web|internet|browser|youtube|maps|google maps|phone|my phone|english|urdu|hindi|arabic)$").matches(name)) {
                    val app = com.skyla.assistant.actions.AppIndex.match(context, name)
                    if (app != null && app.pkg != context.packageName && app.label.lowercase().startsWith(name.take(3))) return Cmd.InApp(app.label, m.groupValues[1])
                }
            }
        }
        return cmd
    }

    private val questionStart = Regex("^(who|whom|whose|what|what's|whats|when|where|why|how|which|is|are|was|were|do|does|did|can|could|should|will|would|tell me|define|explain|meaning|search|look up|google|find|show me|give me)\\b")

    private val stop = setOf("is", "it", "the", "a", "an", "of", "to", "in", "on", "and", "or", "that", "this", "what", "who", "how", "was", "are", "be", "i", "you", "me", "my", "we", "he", "she", "they", "so", "oh", "um", "uh", "yeah", "hmm")

    private fun meaty(q: String): Boolean = q.lowercase().split(Regex("[^a-z0-9']+")).any { it.length >= 4 && it !in stop }


    private fun looksLikeQuestion(text: String): Boolean {
        if (!meaty(text)) return false
        if (questionStart.containsMatchIn(text)) return true
        val n = Words.normalizeNumbers(text).trim()
        if (Regex("^(and |for |in |about )?[\\d\\s.:,]+((minutes?|mins?|hours?|hrs?|seconds?|secs?|am|pm|a m|p m|percent|%|and|o'clock|oclock)\\s*)*$").matches(n)) return false
        if (Regex("^(yes|no|yeah|yep|nope|nah|ok|okay|hmm+|uh+|um+|hello|hey|hi|thanks|done|nothing|never ?mind|sure|fine|cool|nice|wow)( \\w+)?$").matches(text)) return false
        return text.trim().endsWith("?") || text.trim().split(Regex("\\s+")).size >= 4
    }

    private fun runAi(context: Context, ai: AiResult, active: () -> Boolean): Reply {
        UrduSay.remember(ai.say, ai.urdu)
        if (ai.actions.isEmpty()) return Reply(ai.say.ifBlank { Persona.ack() })
        val infos = mutableListOf<String>()
        val posts = mutableListOf<() -> Unit>()
        for (c in ai.actions) {
            if (!active()) return Reply("")
            if (UnlockGate.needsUnlock(context)) return CommandPolicy.unlockRequired()
            val r = Actions.execute(context, c)
            r.post?.let { posts.add(it) }
            if (r.pending != null) {
                // Never overwrite a question or let a model announce success before approval.
                return r
            } else if (Actions.isInformational(c) || r.say.contains("need", true) || r.say.contains("couldn't", true) || r.say.contains("can't", true)) {
                if (r.say.isNotBlank()) infos.add(r.say)
            }
        }
        val say = listOf(ai.say, infos.joinToString(" ")).filter { it.isNotBlank() }.joinToString(" ")
        return Reply(
            say.ifBlank { Persona.done() },
            post = if (posts.isEmpty()) null else ({ posts.forEach { it() } })
        )
    }

    private fun resolve(context: Context, p: Pending, text: String, raw: String): Reply? {
        val isYes = Confirmation.approved(raw)
        val isNo = no.containsMatchIn(text)
        if (p is Pending.QuizAnswer) return com.skyla.assistant.actions.CareBook.answer(p, text)
        if (p !is Pending.AgentConfirm && p !is Pending.ChatOffer && text.matches(Regex("^(cancel|never ?mind|forget it|stop)$"))) return Reply(Persona.cancelled())
        return when (p) {
            is Pending.WaCallWho -> Actions.waCall(context, text, p.video)
            is Pending.InAppBody -> Actions.execute(context, Cmd.InApp(p.app, "${p.goal} saying \"$text\""))
            is Pending.AgentConfirm -> {
                com.skyla.assistant.actions.AppAgent.confirmation?.complete(isYes)
                Reply("")
            }
            is Pending.OpenConfirm -> when {
                isYes -> Actions.openConfirmed(context, p)
                isNo -> Reply("Okay, my mistake. Say it once more?")
                else -> null
            }
            is Pending.ShareConfirm -> if (isYes) Actions.shareConfirmed(context, p) else Reply("Okay, I'll leave that off.")
            is Pending.DeleteConfirm -> if (isYes) Actions.deleteConfirmed(context, p.target) else Reply("Nothing was deleted.")
            is Pending.CallConfirm -> when {
                isYes -> Actions.placeConfirmedCall(context, p)
                isNo -> Reply("Okay, I won't call.")
                else -> when (CommandParser.parse(text)) {
                    is Cmd.Call, is Cmd.WaCall -> null
                    else -> Reply("I won't call.")
                }
            }
            is Pending.ClickConfirm -> if (isYes) Actions.clickConfirmed(p) else Reply("Cancelled.")
            is Pending.SmsConfirm -> when {
                isYes -> Actions.sendSms(context, p.name, p.number, p.body)
                isNo -> Reply("Okay, I won't send it.")
                text.startsWith("change it to ") || text.startsWith("say ") -> Actions.smsTo(context, p.name, p.number, text.removePrefix("change it to ").removePrefix("say "))
                else -> Reply("I left it unsent.")
            }
            is Pending.WaConfirm -> when {
                isYes -> Actions.sendWa(context, p.name, p.number, p.body)
                isNo -> Reply("Okay, not sending it.")
                text.startsWith("change it to ") || text.startsWith("say ") -> Actions.waTo(context, p.name, p.number, text.removePrefix("change it to ").removePrefix("say "))
                else -> Reply("I left it unsent.")
            }
            is Pending.SmsBody -> Actions.smsTo(context, p.name, p.number, text)
            is Pending.WaBody -> Actions.waTo(context, p.name, p.number, text)
            is Pending.MeantConfirm -> when {
                isYes -> {
                    NameBook.learnPhrase(p.english, p.heard)
                    lastCmd = CommandParser.parse(p.english)
                    lastCmd?.let { Actions.execute(context, it) }
                }
                isNo -> Reply("Okay, my mistake. Say it once more?")
                else -> null
            }
            is Pending.ChatOffer -> Actions.answerChat(context, p, raw)
            is Pending.ChatBody -> Actions.confirmChat(p.key, p.title, raw)
            is Pending.ChatConfirm -> when {
                isYes -> Actions.sendChat(context, p)
                isNo -> Reply("Okay, not sending it.")
                text.startsWith("change it to ") || text.startsWith("say ") -> Actions.confirmChat(p.key, p.title, text.removePrefix("change it to ").removePrefix("say "))
                else -> Reply("I left it unsent.")
            }
            is Pending.QuizAnswer -> null
            is Pending.FocusStop -> if (isYes) com.skyla.assistant.actions.HomeBook.focusOver(context) else Reply("Good. Back to your books!")
            is Pending.MedicineName -> {
                val (at, _) = Medicines.times(text)
                val c = Medicines.parse(if (Regex("\\b(dawai|medicine|tablet)\\b").containsMatchIn(text)) text else "medicine $text")
                val name = (c as? Cmd.Medicine)?.name?.ifBlank { null } ?: text
                if (at.isNotEmpty() || p.times.isNotEmpty()) com.skyla.assistant.actions.CareBook.addMedicine(context, name, at.ifEmpty { p.times })
                else Reply("What time should I remind you about $name?", expectReply = true, pending = Pending.MedicineTimes(name))
            }
            is Pending.MedicineTimes -> {
                val at = Medicines.times(text).first.ifEmpty { Medicines.times("at $text").first }
                if (at.isEmpty()) return if (isNo) Reply(Persona.cancelled()) else null
                com.skyla.assistant.actions.CareBook.addMedicine(context, p.name, at)
            }
            is Pending.PlanText -> Actions.planAdd(context, text)
            is Pending.TeachWho -> Actions.teach(context, text)
            is Pending.TeachSample -> Actions.teachSample(context, p, raw)
            is Pending.CallWho -> Actions.call(context, text.removePrefix("call ").removePrefix("my "))
            is Pending.SmsWho -> {
                val hit = ContactFinder.best(context, text.removePrefix("to ").removePrefix("my ")) ?: return Reply("I still can't find them. Try their full name?")
                Actions.smsTo(context, hit.name, hit.number, p.body)
            }
            is Pending.WaWho -> {
                val hit = ContactFinder.best(context, text.removePrefix("to ").removePrefix("my ")) ?: return Reply("I still can't find them. Try their full name?")
                Actions.waTo(context, hit.name, hit.number, p.body)
            }
            is Pending.ContactPick -> {
                val idx = when {
                    Regex("\\b(first|one|1st|former)\\b").containsMatchIn(text) -> 0
                    Regex("\\b(second|two|2nd|latter|other)\\b").containsMatchIn(text) -> 1
                    else -> p.options.indexOfFirst { Regex("\\b" + Regex.escape(it.first.lowercase().split(" ").first()) + "\\b").containsMatchIn(text) }
                }
                if (idx !in p.options.indices) return null
                val (name, number) = p.options[idx]
                Actions.remember(context, name, p.heard)
                when (p.action) {
                    "call" -> Actions.confirmCall(name, number)
                    "wacall" -> Actions.confirmCall(name, number, false)
                    "wavideo" -> Actions.confirmCall(name, number, true)
                    "sms" -> Actions.smsTo(context, name, number, p.body)
                    else -> Actions.waTo(context, name, number, p.body)
                }
            }
            is Pending.AlarmTime -> {
                val n = Words.normalizeNumbers(text)
                if (Regex("\\bin \\d").containsMatchIn(n)) {
                    Actions.execute(context, Cmd.Alarm(null, Words.parseDurationSeconds(n), p.label))
                } else {
                    val ct = Words.parseClock("at $n") ?: Words.parseClock(n) ?: return if (isNo) Reply(Persona.cancelled()) else null
                    Actions.alarmAt(context, ct, p.label)
                }
            }
            is Pending.TimerLength -> {
                val n = Words.normalizeNumbers(text)
                var secs = Words.parseDurationSeconds(n)
                if (secs == null) Words.firstNumber(n)?.let { secs = (it * 60).toInt() }
                if (secs == null) return if (isNo) Reply("Okay, no timer then!") else null
                Actions.timerFor(context, secs)
            }
            is Pending.ReminderTime -> {
                val n = Words.normalizeNumbers(text)
                val at = if (Regex("\\bin \\d").containsMatchIn(n)) {
                    Words.parseDurationSeconds(n)?.let { System.currentTimeMillis() + it * 1000L }
                } else {
                    (Words.parseClock("at $n") ?: Words.parseClock(n))?.let { Words.resolve(it).timeInMillis }
                }
                if (at == null) return null
                Actions.addReminder(context, p.text, at)
            }
            is Pending.ReminderText -> {
                val body = CommandParser.stripTime(Words.normalizeNumbers(text)).removePrefix("to ").trim()
                if (p.at > 0) Actions.addReminder(context, body, p.at)
                else Reply("When should I remind you?", expectReply = true, pending = Pending.ReminderTime(body))
            }
            is Pending.NoteText -> Actions.note(text)
        }
    }
}
