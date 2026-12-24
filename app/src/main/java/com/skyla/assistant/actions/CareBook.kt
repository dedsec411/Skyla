package com.skyla.assistant.actions

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import com.skyla.assistant.brain.Cmd
import com.skyla.assistant.brain.Cricket
import com.skyla.assistant.brain.Madad
import com.skyla.assistant.brain.Medicines
import com.skyla.assistant.brain.Pending
import com.skyla.assistant.brain.Planner
import com.skyla.assistant.brain.PowerCuts
import com.skyla.assistant.brain.Quiz
import com.skyla.assistant.brain.Ramzan
import com.skyla.assistant.brain.Reply
import com.skyla.assistant.core.Net
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.ui.BikeActivity
import com.skyla.assistant.ui.ClipActivity
import com.skyla.assistant.ui.HomeActivity
import com.skyla.assistant.ui.LockHud
import com.skyla.assistant.ui.MadadActivity
import com.skyla.assistant.ui.StudyActivity
import org.json.JSONObject
import java.util.Calendar

object CareBook {
    const val CRICKET = "https://api.cricapi.com/v1"
    private const val TEST = "Test mode. Nothing was changed."

    private fun clocks(l: List<Int>) = l.map { PowerCuts.clock(it) }.let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString(", ") + " and " + it.last() }

    fun addMedicine(ctx: Context, name: String, times: List<Int>): Reply {
        if (Actions.dryRun) return Reply(TEST)
        val m = Medicines.add(name, times)
        PlannerAlarms.schedule(ctx)
        return Reply("Okay, I'll remind you to take ${m.name} every day at ${clocks(m.times)}.")
    }

    fun medicine(ctx: Context, cmd: Cmd.Medicine): Reply {
        val now = Calendar.getInstance()
        return when (cmd.op) {
            "add" -> if (cmd.name.isBlank()) Reply("What's the medicine called?", expectReply = true, pending = Pending.MedicineName(cmd.times)) else addMedicine(ctx, cmd.name, cmd.times)
            "ask" -> if (cmd.name.isBlank()) Reply("Tell me the medicine and its times, like, Panadol at 8 in the morning and 9 at night.", expectReply = true, pending = Pending.MedicineName(emptyList()))
                else Reply("What time should I remind you about ${cmd.name}?", expectReply = true, pending = Pending.MedicineTimes(cmd.name))
            "taken" -> {
                if (Actions.dryRun) return Reply(TEST)
                val done = Medicines.take(now, cmd.name.ifBlank { null })
                PlannerAlarms.schedule(ctx)
                if (done.isEmpty()) Reply("No medicine is due right now.") else Reply("Good! I marked ${done.joinToString(" and ") { it.med.name }} as taken.")
            }
            "remove" -> {
                val m = Medicines.find(cmd.name) ?: return Reply(if (Medicines.all.isEmpty()) "You have no medicines saved." else "Which one? You have ${Medicines.all.joinToString(", ") { it.name }}.")
                if (Actions.dryRun) return Reply(TEST)
                Medicines.remove(m)
                PlannerAlarms.schedule(ctx)
                Reply("I won't remind you about ${m.name} any more.")
            }
            else -> {
                if (Medicines.all.isEmpty()) return Reply("You have no medicines saved.")
                val next = Medicines.next(now)
                Reply(Medicines.all.joinToString(" ") { "${it.name} at ${clocks(it.times)}." } + if (next != null && Medicines.all.sumOf { it.times.size } > 1) " Next is ${next.med.name} at ${PowerCuts.clock(next.minute)}." else "")
            }
        }
    }

    fun fasting(ctx: Context, cmd: Cmd.Fasting): Reply {
        if (cmd.op == "when") return Reply(Ramzan.answer(java.time.LocalDate.now()))
        if (Actions.dryRun) return Reply(TEST)
        if (cmd.op == "off") {
            Prefs.fastingAlarms = false
            PlannerAlarms.schedule(ctx)
            return Reply("Sehri and iftar alarms are off.")
        }
        cmd.lead?.let { Prefs.sehriLead = it }
        if (DayBook.place(ctx) == null) return Reply("Tell me your city first. Set your home city in my settings, and I'll know your prayer times.")
        Prefs.fastingAlarms = true
        PlannerAlarms.schedule(ctx)
        return Reply("Sehri and iftar alarms are on. I'll wake you ${Prefs.sehriLead} minutes before sehri ends.")
    }

    fun matches(json: String): List<Cricket.Match> {
        val data = JSONObject(json).optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).mapNotNull { i ->
            val o = data.optJSONObject(i) ?: return@mapNotNull null
            val teams = o.optJSONArray("teams")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
            val scores = o.optJSONArray("score")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { s -> Cricket.Score(s.optString("inning"), s.optInt("r"), s.optInt("w"), s.optString("o")) } }.orEmpty()
            Cricket.Match(o.optString("name"), teams, o.optString("status"), scores, o.optBoolean("matchStarted"), o.optBoolean("matchEnded"))
        }
    }

    fun cricket(ctx: Context, team: String): Reply {
        val who = team.ifBlank { "Pakistan" }
        fun search() = Actions.execute(ctx, Cmd.WebSearch("$who cricket live score")).copy(say = "Let me look up the $who score.")
        if (!Net.isOnline(ctx)) return Reply("I need internet for cricket scores.")
        val key = Prefs.keyFor(CRICKET).ifBlank { return search() }
        return try {
            val m = Cricket.pick(matches(Net.get("$CRICKET/currentMatches?apikey=${Net.enc(key)}&offset=0", timeoutMs = 7000)), team)
            if (m == null) Reply("No $who match is on right now.") else Reply(Cricket.say(m))
        } catch (t: Throwable) {
            SkylaLog.error("CRICKET", t)
            search()
        }
    }

    private fun go(ctx: Context, to: Class<*>, op: String? = null): () -> Unit = {
        if (!Actions.dryRun) Actions.launchDirect(ctx, Intent(ctx, to).apply { if (op != null) putExtra("op", op) }.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    fun mode(ctx: Context, cmd: Cmd.Mode): Reply {
        if (cmd.name == "easy") {
            if (!Actions.dryRun) Prefs.easyMode = cmd.on
            return Reply(if (cmd.on) "Ammi Abbu mode is on. Big buttons, one tap." else "Back to the normal screen.", post = go(ctx, HomeActivity::class.java))
        }
        if (Actions.dryRun) return Reply(TEST)
        Prefs.bikeMode = cmd.on
        if (!cmd.on) {
            BikeActivity.close()
            return Reply("Ride mode is off.")
        }
        ctx.getSystemService(AudioManager::class.java)?.let { am ->
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (am.getStreamVolume(AudioManager.STREAM_MUSIC) < max * 6 / 10) runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, max * 7 / 10, 0) }
        }
        return Reply("Ride mode is on. I'll read your messages and callers aloud. Keep the phone mounted, and use one earbud only.", post = go(ctx, BikeActivity::class.java))
    }

    fun study(ctx: Context, cmd: Cmd.Study): Reply = when (cmd.op) {
        "quiz" -> quiz(ctx)
        "timetable" -> Reply("Choose a photo of your timetable.", post = go(ctx, StudyActivity::class.java, "timetable"))
        else -> Reply("Here are your study notes.", post = go(ctx, StudyActivity::class.java))
    }

    fun quiz(ctx: Context): Reply {
        val cards = StudyBook.cards().shuffled().take(8)
        if (cards.isEmpty()) return Reply("Add your notes first, then I can quiz you.", post = go(ctx, StudyActivity::class.java))
        return Reply("${cards.size} questions. Say pass to skip, or stop to finish. ${cards[0].ask}", expectReply = true, pending = Pending.QuizAnswer(cards, 0, 0))
    }

    fun answer(p: Pending.QuizAnswer, said: String): Reply {
        val total = p.cards.size
        val stop = Regex("^(stop|bas|bas karo|finish|end|end quiz|stop quiz|quit|khatam|cancel)$").matches(said)
        if (stop) return Reply(if (p.index == 0) "Okay, no quiz." else "You got ${p.score} of ${p.index}.")
        val card = p.cards[p.index]
        val skipped = said.isBlank() || Regex("^(pass|skip|next|agla|pata nahi|i don'?t know|no idea|nahi pata)$").matches(said)
        val ok = !skipped && Quiz.right(card, said)
        val next = p.index + 1
        val verdict = if (ok) "Right!" else "It's ${card.answer}."
        val score = p.score + if (ok) 1 else 0
        if (next >= total) return Reply("$verdict You got $score of $total.")
        return Reply("$verdict ${p.cards[next].ask}", expectReply = true, pending = Pending.QuizAnswer(p.cards, next, score))
    }

    fun clip(ctx: Context, text: String) = Reply("Type what you want me to say, then share it.", post = {
        if (!Actions.dryRun) Actions.launchDirect(ctx, Intent(ctx, ClipActivity::class.java).putExtra("text", text))
    })

    fun madad(ctx: Context): Reply {
        if (Actions.dryRun) return Reply("Test mode. Nobody was contacted.")
        LockHud.openOwn(ctx, Intent(ctx, MadadActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), "madad screen")
        return Reply(if (Madad.people.isEmpty()) "You haven't chosen family contacts yet. You can call Rescue 1122 from the screen." else "Calling for help. Press cancel if you're okay.", done = true)
    }

    fun alerts(ctx: Context, now: Calendar): List<Planner.Alert> {
        val out = Medicines.alerts(now).toMutableList()
        if (Prefs.fastingAlarms) DayBook.place(ctx)?.let { (lat, lng) -> out.addAll(Ramzan.alerts(lat, lng, now, Prefs.sehriLead, Prefs.asrHanafi)) }
        return out
    }
}
