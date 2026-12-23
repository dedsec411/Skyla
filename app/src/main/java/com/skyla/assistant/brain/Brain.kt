package com.skyla.assistant.brain

import com.skyla.assistant.actions.AppAgent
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


    fun lastCommand(): Cmd? = lastCmd

    private val no = Regex("^(no|nope|nah|don't|do not|cancel|stop|never ?mind|wait|not now|nahi|nhi)\\b")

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
        val r = try {
            handleInner(context, raw, followUp, active)
        } catch (t: Throwable) {
            SkylaLog.error("BRAIN", t)
            Reply(Persona.error())
        }
        SkylaLog.add("SAY", if (r.expectReply) "waiting for reply" else "response ready")
        return r
    }

    private fun handleInner(context: Context, raw: String, followUp: Pending?, active: () -> Boolean): Reply {
        if (!active()) return Reply("")
        val text = CommandParser.clean(raw)
        if (followUp != null) {
            if (text.isBlank() || followUp.expired() || UnlockGate.needsUnlock(context)) {
                if (followUp is Pending.AgentConfirm) AppAgent.stop()
                return if (UnlockGate.needsUnlock(context)) CommandPolicy.unlockRequired() else Reply("Cancelled.")
            }
            resolve(context, followUp, text, raw)?.let { return it }
        }
        if (text.isBlank()) return if (raw.isBlank()) Reply(Persona.didntCatch()) else Reply(Persona.wakeReply(), expectReply = true)
        val parsed = CommandParser.parse(text)
        if (UnlockGate.needsUnlock(context) && !CommandPolicy.allowedWhileLocked(parsed)) return CommandPolicy.unlockRequired()
        val cmd = resolveAppTask(context, text, parsed.takeUnless { it is Cmd.WhoWhat && !meaty(it.query) })
        lastCmd = cmd
        val online = Net.isOnline(context)
        val aiReady = (cmd == null || cmd.conversational) && !UnlockGate.needsUnlock(context) && OnlineBrain.ready(context)
        SkylaLog.add("CMD", if (cmd is Cmd.Status) cmd.toString() else cmd?.javaClass?.simpleName ?: "no offline match")
        if (!active()) return Reply("")
        if (cmd != null && !(cmd.conversational && aiReady)) {
            return Actions.execute(context, cmd)
        }
        if (aiReady && !UnlockGate.needsUnlock(context)) {
            try {
                val ai = OnlineBrain.ask(context, raw.trim(), active)
                if (!active()) return Reply("")
                if (ai != null) {
                    return runAi(context, ai, active)
                }
            } catch (t: Throwable) {
                SkylaLog.error("AI", t)
            }
        }
        if (!active()) return Reply("")
        if (cmd != null) return Actions.execute(context, cmd)
        if (!looksLikeQuestion(text)) {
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
        return Reply(Persona.offlineUnknown())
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
        if (p !is Pending.AgentConfirm && text.matches(Regex("^(cancel|never ?mind|forget it|stop)$"))) return Reply(Persona.cancelled())
        return when (p) {
            is Pending.WaCallWho -> Actions.waCall(context, text, p.video)
            is Pending.InAppBody -> Actions.execute(context, Cmd.InApp(p.app, "${p.goal} saying \"$text\""))
            is Pending.AgentConfirm -> {
                com.skyla.assistant.actions.AppAgent.confirmation?.complete(isYes)
                Reply("")
            }
            is Pending.DeleteConfirm -> if (isYes) Actions.deleteConfirmed(context, p.target) else Reply("Nothing was deleted.")
            is Pending.CallConfirm -> if (isYes) Actions.placeConfirmedCall(context, p) else Reply("I won't call.")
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
