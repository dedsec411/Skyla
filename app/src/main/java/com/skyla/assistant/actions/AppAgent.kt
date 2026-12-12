package com.skyla.assistant.actions

import android.accessibilityservice.AccessibilityService
import android.content.Context
import com.skyla.assistant.access.SkylaAccessibilityService
import com.skyla.assistant.brain.OnlineBrain
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.core.SkylaState
import com.skyla.assistant.service.SkylaService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.concurrent.thread

object AppAgent {

    @Volatile var running = false
        private set
    @Volatile private var stopFlag = false
    @Volatile var confirmation: CompletableDeferred<Boolean>? = null

    private val risky = Regex("\\b(send|post|share|publish|submit|reply|call|video call|voice call|dial|follow|unfollow|delete|remove|block|report|upload|tweet|story)\\b", RegexOption.IGNORE_CASE)
    private val forbidden = Regex("\\b(pay|payment|purchase|buy|checkout|transfer|send money|withdraw|deposit|place order|subscribe|log ?out|sign ?out|delete account|password)\\b", RegexOption.IGNORE_CASE)

    fun stop() {
        stopFlag = true
        confirmation?.complete(false)
    }

    private fun system(app: String) = """
You are Skyla's hands inside the Android app "$app". You see the current screen as a numbered list of elements and you choose ONE next step toward the user's goal.
Reply with JSON only, one of:
{"action":"tap","id":N,"why":"..."}
{"action":"type","id":N,"text":"...","why":"..."}   (id of an input field; text replaces the field)
{"action":"scroll","dir":"down|up","why":"..."}
{"action":"back","why":"..."}
{"action":"wait","why":"..."}
{"action":"confirm","id":N,"say":"short question for the user, e.g. Send hi to Azan on Instagram?","why":"..."}   (use this INSTEAD of tap for any final send, post, call, delete, follow or share)
{"action":"done","say":"short friendly summary of what you did"}
{"action":"fail","say":"short reason, e.g. I couldn't find Azan in your Instagram messages"}
Rules: never type passwords, codes or payment details; never pay, buy or transfer money; if a login screen appears, fail. Prefer search fields to find people or content. Use the person's name exactly as the user said it. Keep "say" under 20 words and casual.
""".trimIndent()

    fun start(ctx: Context, app: AppEntry, goal: String) {
        if (running) stop()
        stopFlag = false
        running = true
        thread(name = "skyla-agent") {
            val say: String = try {
                loop(ctx, app, goal)
            } catch (t: Throwable) {
                SkylaLog.error("AGENT", t)
                "Something went wrong in ${app.label}, sorry!"
            } finally {
                running = false
                confirmation = null
            }
            SkylaLog.add("AGENT", "finished: $say")
            if (say.isNotBlank()) SkylaService.say(ctx, say)
        }
    }

    private fun loop(ctx: Context, app: AppEntry, goal: String): String {
        val acc = SkylaAccessibilityService.instance ?: return "I need my accessibility access to work inside apps. Turn it on in my setup."
        if (OrbitLayers.isBankingApp(app)) return "I don't operate banking or payment apps for safety. You'll have to do that one yourself."
        val history = mutableListOf<String>()
        var confirmed = false
        Actions.launchDirect(ctx, AppIndex.launchIntent(ctx, app))
        Thread.sleep(2200)
        var lastCall = 0L
        for (step in 1..16) {
            if (stopFlag) return "Okay, I stopped."
            val pkg = acc.currentPackage()
            val screen = acc.describeScreen()
            if (screen.any { it.password }) return "${app.label} is asking for a password. You'll need to log in yourself."
            val user = buildString {
                append("Goal: ").append(goal).append('\n')
                append("App: ").append(app.label).append(" (now showing package ").append(pkg).append(")\n")
                if (history.isNotEmpty()) append("Steps so far:\n").append(history.takeLast(8).joinToString("\n")).append('\n')
                if (confirmed) append("The user already confirmed the final step, so now tap it.\n")
                append("Screen:\n").append(screen.joinToString("\n") { it.line }.ifBlank { "(empty screen, maybe still loading)" })
            }
            val gap = System.currentTimeMillis() - lastCall
            if (gap < 1500) Thread.sleep(1500 - gap)
            lastCall = System.currentTimeMillis()
            SkylaState.reply("Working in ${app.label}… step $step")
            val o: JSONObject = try {
                OnlineBrain.rawJson(system(app.label), user) ?: return "My online brain didn't answer, so I stopped."
            } catch (t: Throwable) {
                SkylaLog.error("AGENT", t)
                return if (t is com.skyla.assistant.core.Net.HttpError && t.code == 429) "My AI key has hit its free limit for now. Try again later, or add a free Groq key in my settings for more room."
                else "My online brain is busy right now. Try again in a minute?"
            }
            val action = o.optString("action")
            val id = if (o.has("id")) o.optInt("id", -1) else -1
            val el = screen.getOrNull(id)
            SkylaLog.add("AGENT", "step $step: $action ${if (el != null) "[${el.label.take(40)}]" else ""} ${o.optString("why").take(80)}")
            when (action) {
                "done" -> return o.optString("say", "Done!").ifBlank { "Done!" }
                "fail" -> return o.optString("say", "I couldn't finish that.").ifBlank { "I couldn't finish that." }
                "back" -> {
                    acc.global(AccessibilityService.GLOBAL_ACTION_BACK)
                    history.add("$step. pressed back")
                }
                "wait" -> {
                    Thread.sleep(1500)
                    history.add("$step. waited")
                }
                "scroll" -> {
                    acc.scroll(o.optString("dir", "down"))
                    history.add("$step. scrolled ${o.optString("dir", "down")}")
                }
                "type" -> {
                    val text = o.optString("text")
                    if (forbidden.containsMatchIn(el?.label.orEmpty()) || el?.password == true) return "That field looks sensitive, so I stopped."
                    val ok = acc.typeInto(el, text)
                    history.add("$step. typed \"$text\" into [${el?.label?.take(30) ?: "focused field"}] ${if (ok) "ok" else "FAILED"}")
                }
                "tap", "confirm" -> {
                    if (el == null) {
                        history.add("$step. tried to tap missing element $id")
                    } else {
                        if (forbidden.containsMatchIn(el.label)) return "That button looks like a payment or account change, so I stopped there."
                        val needsOk = (action == "confirm" || risky.containsMatchIn(el.label)) && !confirmed
                        if (needsOk) {
                            val question = o.optString("say").ifBlank { "Should I tap ${el.label.take(30)} in ${app.label}?" }
                            if (Actions.dryRun) {
                                SkylaLog.add("DRYRUN", "agent would ask: $question and then tap [${el.label.take(30)}]")
                                return "Test mode: I got right up to the last step and stopped before tapping ${el.label.take(30)}."
                            }
                            val ok = ask(ctx, question)
                            if (ok != true) return if (ok == null) "I didn't hear a yes, so I left it unsent." else "Okay, I won't."
                            confirmed = true
                        }
                        val ok = acc.tapElement(el)
                        history.add("$step. tapped [${el.label.take(40)}] ${if (ok) "ok" else "FAILED"}")
                        if (needsOk || (confirmed && risky.containsMatchIn(el.label))) {
                            Thread.sleep(1200)
                            return o.optString("say").let { if (action == "confirm") "Done!" else it.ifBlank { "Done!" } }
                        }
                    }
                }
                else -> history.add("$step. (unknown action $action)")
            }
            Thread.sleep(1100)
        }
        return "That took too many steps, so I stopped. You can finish it from here."
    }

    private fun ask(ctx: Context, question: String): Boolean? {
        val d = CompletableDeferred<Boolean>()
        confirmation = d
        SkylaService.ask(ctx, question)
        return runBlocking { withTimeoutOrNull(30_000) { d.await() } }.also { confirmation = null }
    }
}
