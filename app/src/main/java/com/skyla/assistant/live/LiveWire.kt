package com.skyla.assistant.live

import com.skyla.assistant.brain.Cmd
import org.json.JSONArray
import org.json.JSONObject

object LiveWire {
    const val ENDPOINT = "https://generativelanguage.googleapis.com/v1beta/openai"
    const val SOCKET = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    val models = listOf("gemini-live-1", "gemini-4-live", "gemini-3.8-live", "gemini-3.1-flash-live-preview")

    data class Call(val id: String, val name: String, val args: JSONObject)
    class News(
        val ready: Boolean = false, val audio: List<String> = emptyList(), val user: String = "", val skyla: String = "",
        val interrupted: Boolean = false, val turnDone: Boolean = false, val calls: List<Call> = emptyList(), val leaving: Boolean = false
    )

    private val actions = listOf(
        "open_app", "call", "sms", "whatsapp", "alarm", "timer", "reminder", "note", "flashlight", "volume", "brightness", "toggle", "ringer",
        "media", "play_music", "youtube", "web_search", "navigate", "weather", "global", "open_settings", "camera", "status"
    )

    private fun field(type: String, about: String) = JSONObject().put("type", type).put("description", about)

    private fun tools(): JSONArray {
        val p = JSONObject()
            .put("type", JSONObject().put("type", "STRING").put("enum", JSONArray(actions)))
            .put("name", field("STRING", "App for open_app. For toggle: wifi, bluetooth, data, location, airplane, hotspot, nfc, dnd, rotate, dark or saver."))
            .put("contact", field("STRING", "Person for call, sms or whatsapp."))
            .put("message", field("STRING", "Text for sms or whatsapp."))
            .put("text", field("STRING", "Text for reminder or note."))
            .put("query", field("STRING", "For play_music, youtube or web_search."))
            .put("destination", field("STRING", "For navigate."))
            .put("place", field("STRING", "For weather. Leave out for here."))
            .put("state", field("STRING", "on or off, for flashlight and toggle."))
            .put("level", field("INTEGER", "0 to 100, for volume or brightness."))
            .put("change", field("STRING", "up, down, mute or unmute for volume; up, down or auto for brightness."))
            .put("mode", field("STRING", "silent, vibrate or normal, for ringer."))
            .put("command", field("STRING", "play, pause, next or previous, for media."))
            .put("action", field("STRING", "home, back, recents, screenshot or lock, for global."))
            .put("what", field("STRING", "time, date, battery, storage or network, for status."))
            .put("page", field("STRING", "Settings page, for open_settings."))
            .put("selfie", field("BOOLEAN", "For camera."))
            .put("hour", field("INTEGER", "0 to 23, for alarm or reminder."))
            .put("minute", field("INTEGER", "0 to 59."))
            .put("seconds", field("INTEGER", "For timer."))
            .put("minutes_from_now", field("INTEGER", "For reminder."))
            .put("tomorrow", field("BOOLEAN", "For reminder."))
        val phone = JSONObject().put("name", "phone_action")
            .put("description", "Does one thing on the user's phone. Use it only when the user asks for it. Calls and messages are checked with the user by the phone itself.")
            .put("parameters", JSONObject().put("type", "OBJECT").put("properties", p).put("required", JSONArray().put("type")))
        val bye = JSONObject().put("name", "end_talk").put("description", "Ends this voice talk. Use it when the user says bye, bas, khuda hafiz or that they are done.")
        return JSONArray().put(JSONObject().put("functionDeclarations", JSONArray().put(phone).put(bye)))
    }

    fun setup(model: String, voice: String, about: String): String = JSONObject().put("setup", JSONObject()
        .put("model", "models/$model")
        .put("generationConfig", JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)))))
        .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", about))))
        .put("tools", tools())
        .put("realtimeInputConfig", JSONObject().put("automaticActivityDetection", JSONObject().put("prefixPaddingMs", 100).put("silenceDurationMs", 500)))
        .put("inputAudioTranscription", JSONObject())
        .put("outputAudioTranscription", JSONObject())
    ).toString()

    fun audio(base64: String): String =
        "{\"realtimeInput\":{\"audio\":{\"data\":\"$base64\",\"mimeType\":\"audio/pcm;rate=16000\"}}}"

    fun answer(call: Call, result: String): String = JSONObject().put("toolResponse", JSONObject().put("functionResponses", JSONArray().put(
        JSONObject().put("id", call.id).put("name", call.name).put("response", JSONObject().put("result", result))
    ))).toString()

    fun read(text: String): News {
        val o = JSONObject(text)
        if (o.has("setupComplete")) return News(ready = true)
        if (o.has("goAway")) return News(leaving = true)
        o.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { a ->
            return News(calls = (0 until a.length()).mapNotNull { i ->
                a.optJSONObject(i)?.let { Call(it.optString("id"), it.optString("name"), it.optJSONObject("args") ?: JSONObject()) }
            })
        }
        val c = o.optJSONObject("serverContent") ?: return News()
        val parts = c.optJSONObject("modelTurn")?.optJSONArray("parts")
        val sound = (0 until (parts?.length() ?: 0)).mapNotNull { i ->
            parts?.optJSONObject(i)?.optJSONObject("inlineData")?.takeIf { it.optString("mimeType", "audio/pcm").startsWith("audio") }?.optString("data")?.takeIf { it.isNotEmpty() }
        }
        return News(
            audio = sound,
            user = c.optJSONObject("inputTranscription")?.optString("text").orEmpty(),
            skyla = c.optJSONObject("outputTranscription")?.optString("text").orEmpty(),
            interrupted = c.optBoolean("interrupted"),
            turnDone = c.optBoolean("turnComplete")
        )
    }

    enum class Rule { DO, HAND_OVER, REFUSE }

    fun rule(c: Cmd?): Rule = when (c) {
        is Cmd.Call, is Cmd.Sms, is Cmd.WhatsApp, is Cmd.WaCall, is Cmd.Email -> Rule.HAND_OVER
        is Cmd.OpenApp, is Cmd.Alarm, is Cmd.Timer, is Cmd.Reminder, is Cmd.Note, is Cmd.Flashlight, is Cmd.Volume, is Cmd.Brightness, is Cmd.Toggle, is Cmd.Ringer,
        is Cmd.Media, is Cmd.PlayMusic, is Cmd.YouTube, is Cmd.WebSearch, is Cmd.Navigate, is Cmd.Weather, is Cmd.OpenSettings, is Cmd.Camera, is Cmd.Status -> Rule.DO
        is Cmd.Global -> if (c.what in setOf("home", "back", "recents", "screenshot", "lock")) Rule.DO else Rule.REFUSE
        else -> Rule.REFUSE
    }
}

class EchoGate(private val headphones: Boolean) {
    private var echo = 0.0
    private var learning = 8
    private var loud = 0
    private var openFor = 0

    fun pass(rms: Double, playing: Boolean): Boolean {
        if (headphones || !playing) {
            loud = 0
            openFor = 0
            learning = 8
            return true
        }
        if (learning > 0) {
            echo = if (learning == 8) rms else maxOf(echo, rms)
            learning--
            return false
        }
        if (openFor > 0) {
            openFor--
            return true
        }
        if (rms > maxOf(0.03, echo * 2.2)) loud++ else {
            loud = 0
            echo = echo * 0.92 + rms * 0.08
        }
        if (loud < 3) return false
        loud = 0
        openFor = 20
        return true
    }
}
