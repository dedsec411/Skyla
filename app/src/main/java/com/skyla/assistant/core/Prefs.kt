package com.skyla.assistant.core

import android.content.Context
import android.content.SharedPreferences

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(context: Context) {
        sp = context.getSharedPreferences("skyla", Context.MODE_PRIVATE)
        val originalEndpoint = aiBaseUrl
        com.skyla.assistant.brain.Planner.load(str("planner", "")) { putStr("planner", it) }
        com.skyla.assistant.brain.Khata.load(str("khata", "")) { putStr("khata", it) }
        com.skyla.assistant.brain.PowerCuts.load(str("power_cuts", "")) { putStr("power_cuts", it) }
        com.skyla.assistant.brain.Medicines.load(str("medicines", "")) { putStr("medicines", it) }
        com.skyla.assistant.brain.Madad.load(str("madad", "")) { putStr("madad", it) }
        com.skyla.assistant.brain.Bills.load(str("bills", "")) { putStr("bills", it) }
        com.skyla.assistant.brain.RoutineBook.load(str("routines", "")) { putStr("routines", it) }
        com.skyla.assistant.brain.NameBook.load(str("name_book", "")) { putStr("name_book", it) }
        com.skyla.assistant.ui.theme.Palettes.choose(theme)
        com.skyla.assistant.brain.CommandParser.alsoJaan = wakeName == "jaan"
        kotlin.concurrent.thread(name = "skyla-key-migration") {
            ProviderKeys.migrate(sp, originalEndpoint)
        }
        if (sp.getInt("prefs_version", 1) < 2) {
            sp.edit()
                .putString("speech_mode", "offline")
                .putBoolean("hud_icons", false)
                .putFloat("wake_sensitivity", 0.65f)
                .putInt("prefs_version", 2)
                .apply()
        }
    }

    private fun str(key: String, def: String) = sp.getString(key, def) ?: def
    private fun putStr(key: String, v: String) = sp.edit().putString(key, v).apply()
    private fun bool(key: String, def: Boolean) = sp.getBoolean(key, def)
    private fun putBool(key: String, v: Boolean) = sp.edit().putBoolean(key, v).apply()
    private fun flt(key: String, def: Float) = sp.getFloat(key, def)
    private fun putFlt(key: String, v: Float) = sp.edit().putFloat(key, v).apply()

    var setupDone: Boolean
        get() = bool("setup_done", false)
        set(v) = putBool("setup_done", v)

    // This preferences file is excluded from cloud backups and device transfer.
    val ownerVoiceEnabled: Boolean get() = sp.contains("voice_profile_v1")
    internal val sealedVoice: String? get() = sp.getString("voice_profile_v1", null)
    internal val sealedBluetoothVoice: String? get() = sp.getString("voice_bluetooth_v1", null)
    internal val bluetoothVoiceEnabled: Boolean get() = ownerVoiceEnabled && sp.contains("voice_bluetooth_v1")

    @Synchronized internal fun storeVoice(value: String?, bluetooth: Boolean = false): Boolean {
        if (bluetooth && !ownerVoiceEnabled) return false
        val old = sealedVoice
        val oldBluetooth = sealedBluetoothVoice
        val edit = sp.edit()
        // Replacing or removing the primary owner invalidates the companion profile.
        if (bluetooth) edit.putString("voice_bluetooth_v1", value)
        else edit.putString("voice_profile_v1", value).remove("voice_bluetooth_v1")
        if (edit.commit()) return true
        sp.edit().putString("voice_profile_v1", old).putString("voice_bluetooth_v1", oldBluetooth).apply()
        return false
    }

    var wakeEnabled: Boolean
        get() = bool("wake_enabled", true)
        set(v) = putBool("wake_enabled", v)

    var keepTalking: Boolean
        get() = bool("keep_talking", true)
        set(v) = putBool("keep_talking", v)

    var romanUrdu: Boolean
        get() = bool("roman_urdu", true)
        set(v) = putBool("roman_urdu", v)

    var replyLang: String
        get() = str("reply_lang", "auto")
        set(v) = putStr("reply_lang", v)

    var lastUrdu: Boolean
        get() = bool("last_urdu", false)
        set(v) = putBool("last_urdu", v)

    var urduVoice: String
        get() = str("urdu_voice", "")
        set(v) = putStr("urdu_voice", v)

    var urduEngine: String
        get() = str("urdu_engine", "skyla")
        set(v) = putStr("urdu_engine", v)

    var urduMood: String
        get() = str("urdu_mood", "")
        set(v) = putStr("urdu_mood", v)

    var urduPitch: Float
        get() = sp.getFloat("urdu_pitch", 1.1f)
        set(v) = sp.edit().putFloat("urdu_pitch", v).apply()

    var namazAlerts: Boolean
        get() = bool("namaz_alerts", false)
        set(v) = putBool("namaz_alerts", v)

    var fastingAlarms: Boolean
        get() = bool("fasting_alarms", false)
        set(v) = putBool("fasting_alarms", v)

    var sehriLead: Int
        get() = sp.getInt("sehri_lead", 45)
        set(v) = sp.edit().putInt("sehri_lead", v.coerceIn(15, 150)).apply()

    var easyMode: Boolean
        get() = bool("easy_mode", false)
        set(v) = putBool("easy_mode", v)

    var bikeMode: Boolean
        get() = bool("bike_mode", false)
        set(v) = putBool("bike_mode", v)

    var studyNotes: String
        get() = str("study_notes", "")
        set(v) = putStr("study_notes", v)

    var studyCards: String
        get() = str("study_cards", "[]")
        set(v) = putStr("study_cards", v)

    var theme: String
        get() = str("theme", "arc")
        set(v) = putStr("theme", v)

    var wakeName: String
        get() = str("wake_name", "skyla")
        set(v) {
            putStr("wake_name", v)
            com.skyla.assistant.brain.CommandParser.alsoJaan = v == "jaan"
        }

    var asrHanafi: Boolean
        get() = bool("asr_hanafi", true)
        set(v) = putBool("asr_hanafi", v)

    var saverMode: String
        get() = str("saver_mode", "auto")
        set(v) = putStr("saver_mode", v)

    var classLead: Int
        get() = sp.getInt("class_lead", 10)
        set(v) = sp.edit().putInt("class_lead", v).apply()

    var autoBrief: Boolean
        get() = bool("auto_brief", false)
        set(v) = putBool("auto_brief", v)

    var lastBriefDay: Int
        get() = sp.getInt("last_brief_day", -1)
        set(v) = sp.edit().putInt("last_brief_day", v).apply()

    var beforeNight: String
        get() = str("before_night", "")
        set(v) = putStr("before_night", v)

    var scamGuard: Boolean
        get() = bool("scam_guard", false)
        set(v) = putBool("scam_guard", v)

    var callHelp: String
        get() = str("call_help", "off")
        set(v) = putStr("call_help", v)

    var ammiWeekly: Boolean
        get() = bool("ammi_weekly", false)
        set(v) = putBool("ammi_weekly", v)

    var namazHush: Boolean
        get() = bool("namaz_hush", false)
        set(v) = putBool("namaz_hush", v)

    var hushSilent: Boolean
        get() = bool("hush_silent", false)
        set(v) = putBool("hush_silent", v)

    var hushMinutes: Int
        get() = sp.getInt("hush_minutes", 20)
        set(v) = sp.edit().putInt("hush_minutes", v).apply()

    var hushAfter: String
        get() = str("hush_after", "")
        set(v) = putStr("hush_after", v)

    var hushOld: Int
        get() = sp.getInt("hush_old", -1)
        set(v) = sp.edit().putInt("hush_old", v).apply()

    var hushSet: Int
        get() = sp.getInt("hush_set", -1)
        set(v) = sp.edit().putInt("hush_set", v).apply()

    var alarmVolumeOld: Int
        get() = sp.getInt("alarm_volume_old", -1)
        set(v) = sp.edit().putInt("alarm_volume_old", v).apply()

    var ringVolumeOld: Int
        get() = sp.getInt("ring_volume_old", -1)
        set(v) = sp.edit().putInt("ring_volume_old", v).apply()

    var focusApps: String
        get() = str("focus_apps", "")
        set(v) = putStr("focus_apps", v)

    var focusFrom: Long
        get() = sp.getLong("focus_from", 0L)
        set(v) = sp.edit().putLong("focus_from", v).apply()

    var focusUntil: Long
        get() = sp.getLong("focus_until", 0L)
        set(v) = sp.edit().putLong("focus_until", v).apply()

    var focusBreak: Long
        get() = sp.getLong("focus_break", 0L)
        set(v) = sp.edit().putLong("focus_break", v).apply()

    var focusCaught: Int
        get() = sp.getInt("focus_caught", 0)
        set(v) = sp.edit().putInt("focus_caught", v).apply()

    var partyNames: String
        get() = str("party_names", "")
        set(v) = putStr("party_names", v)

    var seenSix: Boolean
        get() = bool("seen_six", false)
        set(v) = putBool("seen_six", v)

    var fetchOnData: Boolean
        get() = bool("fetch_on_data", false)
        set(v) = putBool("fetch_on_data", v)

    var announceChats: String
        get() = str("announce_chats", "headphones")
        set(v) = putStr("announce_chats", v)

    var announceGroups: Boolean
        get() = bool("announce_groups", false)
        set(v) = putBool("announce_groups", v)

    var announceLocked: Boolean
        get() = bool("announce_locked", false)
        set(v) = putBool("announce_locked", v)

    var confirmCalls: Boolean
        get() = bool("confirm_calls", false)
        set(v) = putBool("confirm_calls", v)

    var lockNotes: Boolean
        get() = bool("lock_notes", true)
        set(v) = putBool("lock_notes", v)

    var skylaLock: Boolean
        get() = bool("skyla_lock", true)
        set(v) = putBool("skyla_lock", v)

    var wakeReply: Boolean
        get() = bool("wake_reply", false)
        set(v) = putBool("wake_reply", v)
    var talkOver: Boolean
        get() = bool("talk_over", true)
        set(v) = putBool("talk_over", v)
    var fastAnswers: Boolean
        get() = bool("fast_answers", true)
        set(v) = putBool("fast_answers", v)
    var liveTalk: Boolean
        get() = bool("live_talk", false)
        set(v) = putBool("live_talk", v)
    var liveOnWake: Boolean
        get() = bool("live_on_wake", false)
        set(v) = putBool("live_on_wake", v)
    var liveVoice: String
        get() = str("live_voice", "Leda")
        set(v) = putStr("live_voice", v)
    var liveModel: String
        get() = str("live_model", "")
        set(v) = putStr("live_model", v)
    var wakeDoubleCheck: Boolean
        get() = bool("wake_double_check", true)
        set(v) = putBool("wake_double_check", v)
    var appControlSeen: Boolean
        get() = bool("app_control_seen", false)
        set(v) = putBool("app_control_seen", v)
    var wakeSensitivity: Float
        get() = flt("wake_sensitivity", 0.65f)
        set(v) = putFlt("wake_sensitivity", v)

    var voiceId: String
        get() = str("voice_id", VOICE_BUILTIN)
        set(v) = putStr("voice_id", v)

    var voiceSpeed: Float
        get() = flt("voice_speed", 1.08f)
        set(v) = putFlt("voice_speed", v)

    var voicePitch: Float
        get() = flt("voice_pitch", 1.04f)
        set(v) = putFlt("voice_pitch", v)

    var speechMode: String
        get() = str("speech_mode", "offline")
        set(v) = putStr("speech_mode", v)

    var aiProvider: String
        get() = str("ai_provider", "gemini")
        set(v) = putStr("ai_provider", v)

    var aiBaseUrl: String
        get() = str("ai_base_url", "https://generativelanguage.googleapis.com/v1beta/openai")
        set(v) = putStr("ai_base_url", v.trimEnd('/'))

    var aiModel: String
        get() = str("ai_model", "gemini-flash-latest")
        set(v) = putStr("ai_model", v.trim())

    val aiKey: String get() = keyFor(aiBaseUrl)

    fun keyFor(baseUrl: String): String =
        if (ProviderEndpoint.valid(baseUrl)) ProviderKeys.read(sp, baseUrl) else ""

    fun hasKey(baseUrl: String): Boolean = ProviderKeys.has(sp, baseUrl)
    fun saveKey(baseUrl: String, key: String): Boolean =
        (key.isBlank() || ProviderEndpoint.valid(baseUrl)) && ProviderKeys.save(sp, baseUrl, key)

    var shareScreen: Boolean
        get() = bool("share_screen@$aiBaseUrl", false)
        set(v) = putBool("share_screen@$aiBaseUrl", v)

    fun canShareScreen(endpoint: String) = ProviderEndpoint.mayShareScreen(
        endpoint, aiBaseUrl, aiEnabled, bool("share_screen@$endpoint", false)
    )

    var aiEnabled: Boolean
        get() = bool("ai_enabled", true)
        set(v) = putBool("ai_enabled", v)

    var userName: String
        get() = str("user_name", "")
        set(v) = putStr("user_name", v.trim())

    var homeCity: String
        get() = str("home_city", "")
        set(v) = putStr("home_city", v.trim())

    var countryCode: String
        get() = str("country_code", "")
        set(v) = putStr("country_code", v.trim())

    var hudIcons: Boolean
        get() = bool("hud_icons", false)
        set(v) = putBool("hud_icons", v)

    var overlayEnabled: Boolean
        get() = bool("overlay_enabled", true)
        set(v) = putBool("overlay_enabled", v)

    var haptics: Boolean
        get() = bool("haptics", true)
        set(v) = putBool("haptics", v)

    var dockApps: List<String>
        get() = str("dock_apps", "").split("|").filter { it.isNotBlank() }
        set(v) = putStr("dock_apps", v.joinToString("|"))

    var layerOverrides: String
        get() = str("layer_overrides", "{}")
        set(v) = putStr("layer_overrides", v)

    var activeLayer: Int
        get() = sp.getInt("active_layer", 0)
        set(v) = sp.edit().putInt("active_layer", v).apply()

    var hiddenApps: Set<String>
        get() = str("hidden_apps", "").split("|").filter { it.isNotBlank() }.toSet()
        set(v) = putStr("hidden_apps", v.joinToString("|"))

    var notesJson: String
        get() = str("notes_json", "[]")
        set(v) = putStr("notes_json", v)

    var remindersJson: String
        get() = str("reminders_json", "[]")
        set(v) = putStr("reminders_json", v)

    var logWords: Boolean
        get() = bool("log_words", false)
        set(v) = putBool("log_words", v)

    var listenWaitSec: Int
        get() = sp.getInt("listen_wait_sec", 8)
        set(v) = sp.edit().putInt("listen_wait_sec", v).apply()

    var endPauseMs: Int
        get() = sp.getInt("end_pause_ms", 750)
        set(v) = sp.edit().putInt("end_pause_ms", v).apply()

    var wakeLockEnabled: Boolean
        get() = bool("wake_lock", true)
        set(v) = putBool("wake_lock", v)

    var lastGreetDay: Int
        get() = sp.getInt("last_greet_day", -1)
        set(v) = sp.edit().putInt("last_greet_day", v).apply()

    const val VOICE_BUILTIN = "builtin:en_US-hfc_female-medium"
}
