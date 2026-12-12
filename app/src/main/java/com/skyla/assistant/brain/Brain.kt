package com.skyla.assistant.brain

import com.skyla.assistant.core.Prefs
import android.content.Context
import com.skyla.assistant.actions.Actions
import com.skyla.assistant.actions.ContactFinder
import com.skyla.assistant.actions.Knowledge
import com.skyla.assistant.core.Net
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ui.UnlockGate

object Brain {
    @Volatile private var pending: Pending? = null
    @Volatile private var lastCmd: Cmd? = null
    @Volatile var understood = true
        private set

    fun lastCommand(): Cmd? = lastCmd

    private val yes = Regex("^(yes|yeah|yep|yup|ya|yea|sure|ok|okay|send|send it|do it|go ahead|correct|right|confirm|of course|please do|haan|han|ji|absolutely|definitely|perfect|sounds good|that's right|thats right)\\b")
    private val no = Regex("^(no|nope|nah|don't|do not|cancel|stop|never ?mind|wait|not now|nahi|nhi)\\b")

    fun hasPending() = pending?.expired() == false

    fun setPending(p: Pending) {
        pending = p
    }

    fun clearPending() {
        pending = null
    }

    fun handle(context: Context, raw: String): Reply {
        UnlockGate.queuedThisTurn = false
        lastCmd = null
        understood = true
        val r = try {
            handleInner(context, raw)
        } catch (t: Throwable) {
            SkylaLog.error("BRAIN", t)
            Reply(Persona.error())
        }
        val needsUnlock = UnlockGate.queuedThisTurn
        val out = if (needsUnlock && !r.say.contains("unlock", true)) r.copy(say = (r.say + " Unlock your phone and I'll finish it.").trim()) else r
        val isPrivate = Actions.dryRun && (lastCmd is Cmd.ReadSms || lastCmd is Cmd.ReadNotifications || lastCmd is Cmd.ReadScreen)
        val shown = if (isPrivate) "[private, ${out.say.length} chars]" else out.say.ifBlank { "(silent)" }
        SkylaLog.add("SAY", shown + if (out.expectReply) "  [waiting for reply]" else "")
        return out
    }

    private fun handleInner(context: Context, raw: String): Reply {
        val text = CommandParser.clean(raw)
        SkylaLog.add("INPUT", "\"$raw\" -> \"$text\"")
        if (text.isBlank()) {
            pending = null
            return if (raw.isBlank()) Reply(Persona.didntCatch()) else Reply(Persona.wakeReply(), expectReply = true)
        }
        val p = pending
        if (p != null) {
            pending = null
            if (!p.expired()) {
                val r = resolve(context, p, text)
                if (r != null) return remember(r)
            }
        }
        var cmd = CommandParser.parse(text)
        if (cmd is Cmd.WhoWhat && !meaty(cmd.query)) cmd = null
        if (cmd == null || cmd is Cmd.WebSearch || cmd is Cmd.WhoWhat) {
            Regex("^(.{3,}?) (?:on|in|using|with) (?:the |my )?([a-z0-9][a-z0-9 .&+'-]{1,24}?)(?: app)?$").find(text)?.let { m ->
                val name = m.groupValues[2].trim()
                if (!Regex("^(google|chrome|the web|web|internet|browser|youtube|maps|google maps|phone|my phone|english|urdu|hindi|arabic)$").matches(name)) {
                    val app = com.skyla.assistant.actions.AppIndex.match(context, name)
                    if (app != null && app.pkg != context.packageName && app.label.lowercase().startsWith(name.take(3))) cmd = Cmd.InApp(app.label, m.groupValues[1])
                }
            }
        }
        lastCmd = cmd
        val online = Net.isOnline(context)
        val aiReady = OnlineBrain.ready(context)
        SkylaLog.add("CMD", (cmd?.toString() ?: "no offline match") + if (aiReady) " | AI ready" else if (!online) " | offline" else if (Prefs.aiEnabled && Prefs.aiKey.isNotBlank()) " | AI resting" else " | online, no AI key")
        if (cmd != null && !(cmd.conversational && aiReady)) {
            return remember(Actions.execute(context, cmd))
        }
        if (aiReady) {
            try {
                val ai = OnlineBrain.ask(context, raw.trim())
                if (ai != null) {
                    SkylaLog.add("AI", "say=\"${ai.say}\" actions=${ai.actions}")
                    return remember(runAi(context, ai))
                }
            } catch (t: Throwable) {
                SkylaLog.error("AI", t)
            }
            if (cmd != null) return remember(Actions.execute(context, cmd))
        }
        if (cmd != null) return remember(Actions.execute(context, cmd))
        if (!looksLikeQuestion(text)) {
            understood = false
            return Reply(Persona.notACommand(text))
        }
        if (online) {
            val ans = try {
                Knowledge.quickAnswer(text)
            } catch (_: Throwable) {
                null
            }
            if (ans != null) return Reply(ans)
            return Actions.execute(context, Cmd.WebSearch(text)).copy(say = "I'm not sure, so let me search that for you!")
        }
        understood = false
        return Reply(Persona.offlineUnknown())
    }

    private val questionStart = Regex("^(who|whom|whose|what|what's|whats|when|where|why|how|which|is|are|was|were|do|does|did|can|could|should|will|would|tell me|define|explain|meaning|search|look up|google|find|show me|give me)\\b")

    private val stop = setOf("is", "it", "the", "a", "an", "of", "to", "in", "on", "and", "or", "that", "this", "what", "who", "how", "was", "are", "be", "i", "you", "me", "my", "we", "he", "she", "they", "so", "oh", "um", "uh", "yeah", "hmm")

    private fun meaty(q: String): Boolean = q.lowercase().split(Regex("[^a-z0-9']+")).any { it.length >= 4 && it !in stop }

    fun wouldUnderstand(raw: String): Boolean {
        val t = CommandParser.clean(raw)
        if (t.isBlank()) return false
        val c = CommandParser.parse(t)
        val words = t.split(" ").size
        if (c is Cmd.WhoWhat) return meaty(c.query) && words in 3..12 && questionStart.containsMatchIn(t)
        if (c is Cmd.WebSearch) return words <= 14 && Regex("^(search|google|look up|find)\\b").containsMatchIn(t)
        if (c != null) return true
        return questionStart.containsMatchIn(t) && words in 3..14 && meaty(t)
    }

    private fun looksLikeQuestion(text: String): Boolean {
        if (!meaty(text)) return false
        if (questionStart.containsMatchIn(text)) return true
        val n = Words.normalizeNumbers(text).trim()
        if (Regex("^(and |for |in |about )?[\\d\\s.:,]+((minutes?|mins?|hours?|hrs?|seconds?|secs?|am|pm|a m|p m|percent|%|and|o'clock|oclock)\\s*)*$").matches(n)) return false
        if (Regex("^(yes|no|yeah|yep|nope|nah|ok|okay|hmm+|uh+|um+|hello|hey|hi|thanks|done|nothing|never ?mind|sure|fine|cool|nice|wow)( \\w+)?$").matches(text)) return false
        return text.trim().endsWith("?") || text.trim().split(Regex("\\s+")).size >= 4
    }

    private fun remember(r: Reply): Reply {
        pending = r.pending
        return r
    }

    private fun runAi(context: Context, ai: AiResult): Reply {
        if (ai.actions.isEmpty()) return Reply(ai.say.ifBlank { Persona.ack() })
        val infos = mutableListOf<String>()
        val posts = mutableListOf<() -> Unit>()
        var expect = false
        var pend: Pending? = null
        for (c in ai.actions) {
            val r = Actions.execute(context, c, fromAi = true)
            r.post?.let { posts.add(it) }
            if (r.pending != null) {
                pend = r.pending
                expect = true
                infos.add(r.say)
            } else if (Actions.isInformational(c) || r.say.contains("need", true) || r.say.contains("couldn't", true) || r.say.contains("can't", true)) {
                if (r.say.isNotBlank()) infos.add(r.say)
            }
        }
        val say = listOf(ai.say, infos.joinToString(" ")).filter { it.isNotBlank() }.joinToString(" ")
        return Reply(
            say.ifBlank { Persona.done() },
            expectReply = expect,
            post = if (posts.isEmpty()) null else ({ posts.forEach { it() } }),
            pending = pend
        )
    }

    private fun resolve(context: Context, p: Pending, text: String): Reply? {
        val isYes = yes.containsMatchIn(text)
        val isNo = no.containsMatchIn(text)
        if (text.matches(Regex("^(cancel|never ?mind|forget it|stop)$"))) return Reply(Persona.cancelled())
        return when (p) {
            is Pending.WaCallWho -> Actions.waCall(context, text, p.video)
            is Pending.InAppBody -> Actions.execute(context, Cmd.InApp(p.app, "${p.goal} saying \"$text\""))
            is Pending.AgentConfirm -> when {
                isYes || Regex("\\b(send|post|do it|go ahead|call)\\b").containsMatchIn(text) -> {
                    com.skyla.assistant.actions.AppAgent.confirmation?.complete(true)
                    Reply("On it!")
                }
                isNo -> {
                    com.skyla.assistant.actions.AppAgent.confirmation?.complete(false)
                    Reply("")
                }
                else -> {
                    com.skyla.assistant.actions.AppAgent.confirmation?.complete(false)
                    Reply("")
                }
            }
            is Pending.SmsConfirm -> when {
                isYes -> Actions.sendSms(context, p.name, p.number, p.body)
                isNo -> Reply("Okay, I won't send it.")
                text.startsWith("change it to ") || text.startsWith("say ") -> Actions.smsTo(context, p.name, p.number, text.removePrefix("change it to ").removePrefix("say "), false)
                else -> null
            }
            is Pending.WaConfirm -> when {
                isYes -> Actions.sendWa(context, p.name, p.number, p.body)
                isNo -> Reply("Okay, not sending it.")
                text.startsWith("change it to ") || text.startsWith("say ") -> Actions.waTo(context, p.name, p.number, text.removePrefix("change it to ").removePrefix("say "), false)
                else -> null
            }
            is Pending.SmsBody -> Actions.smsTo(context, p.name, p.number, text, false)
            is Pending.WaBody -> Actions.waTo(context, p.name, p.number, text, false)
            is Pending.CallWho -> Actions.call(context, text.removePrefix("call ").removePrefix("my "))
            is Pending.SmsWho -> {
                val hit = ContactFinder.best(context, text.removePrefix("to ").removePrefix("my ")) ?: return Reply("I still can't find them. Try their full name?")
                Actions.smsTo(context, hit.name, hit.number, p.body, false)
            }
            is Pending.WaWho -> {
                val hit = ContactFinder.best(context, text.removePrefix("to ").removePrefix("my ")) ?: return Reply("I still can't find them. Try their full name?")
                Actions.waTo(context, hit.name, hit.number, p.body, false)
            }
            is Pending.ContactPick -> {
                val idx = when {
                    Regex("\\b(first|one|1st|former)\\b").containsMatchIn(text) -> 0
                    Regex("\\b(second|two|2nd|latter|other)\\b").containsMatchIn(text) -> 1
                    else -> p.options.indexOfFirst { Regex("\\b" + Regex.escape(it.first.lowercase().split(" ").first()) + "\\b").containsMatchIn(text) }
                }
                if (idx !in p.options.indices) return null
                val (name, number) = p.options[idx]
                when (p.action) {
                    "call" -> Actions.dial(context, name, number)
                    "wacall" -> Actions.waCallTo(context, name, number, false)
                    "wavideo" -> Actions.waCallTo(context, name, number, true)
                    "sms" -> Actions.smsTo(context, name, number, p.body, false)
                    else -> Actions.waTo(context, name, number, p.body, false)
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
