package com.skyla.assistant.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.skyla.assistant.actions.Actions
import com.skyla.assistant.actions.AppIndex
import com.skyla.assistant.brain.CommandParser
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.core.SkylaState
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.voice.SkylaVoice

class TestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val text = intent.getStringExtra("text") ?: ""
        when (intent.action) {
            "com.skyla.test.TEXT" -> {
                SkylaLog.add("TEST", "typed: $text")
                SkylaService.send(context, SkylaService.ACTION_TEXT, text)
            }
            "com.skyla.test.PARSE" -> {
                val c = CommandParser.clean(text)
                SkylaLog.add("PARSE", "\"$text\" -> \"$c\" -> ${CommandParser.parse(c)}")
            }
            "com.skyla.test.AUDIO" -> {
                val path = intent.getStringExtra("path") ?: return
                SkylaService.send(context, SkylaService.ACTION_INJECT, path)
            }
            "com.skyla.test.LISTEN" -> SkylaService.send(context, SkylaService.ACTION_LISTEN)
            "com.skyla.test.CANCEL" -> SkylaService.send(context, SkylaService.ACTION_CANCEL)
            "com.skyla.test.DRYRUN" -> {
                Actions.dryRun = intent.getBooleanExtra("on", true)
                SkylaLog.add("TEST", "safe mode ${if (Actions.dryRun) "ON" else "OFF"}")
            }
            "com.skyla.test.SPEAK" -> {
                SkylaLog.add("TEST", "speak test")
                SkylaVoice.speak(context, text)
            }
            "com.skyla.test.PREF" -> {
                val key = intent.getStringExtra("key") ?: return
                val value = intent.getStringExtra("value") ?: return
                when (key) {
                    "speech_mode" -> Prefs.speechMode = value
                    "wake_sensitivity" -> Prefs.wakeSensitivity = value.toFloat()
                    "wake_enabled" -> Prefs.wakeEnabled = value.toBoolean()
                    "end_pause_ms" -> Prefs.endPauseMs = value.toInt()
                    "listen_wait_sec" -> Prefs.listenWaitSec = value.toInt()
                    "ai_enabled" -> Prefs.aiEnabled = value.toBoolean()
                    "confirm_messages" -> Prefs.confirmMessages = value.toBoolean()
                    "setup_done" -> Prefs.setupDone = value.toBoolean()
                    "user_name" -> Prefs.userName = value
                    "home_city" -> Prefs.homeCity = value
                }
                SkylaLog.add("TEST", "pref $key=$value")
                SkylaService.send(context, SkylaService.ACTION_REFRESH)
            }
            "com.skyla.test.STATE" -> {
                val st = SkylaState.status.value
                SkylaLog.add(
                    "STATE",
                    "mode=${st.mode} online=${st.online} heard=\"${st.heard}\" reply=\"${st.reply.take(80)}\" service=${SkylaService.running} " +
                        "apps=${AppIndex.all(context).size} speech=${Prefs.speechMode} wake=${Prefs.wakeEnabled} sens=${Prefs.wakeSensitivity} " +
                        "pause=${Prefs.endPauseMs} wait=${Prefs.listenWaitSec} ai=${Prefs.aiEnabled && Prefs.aiKey.isNotBlank()} voice=${Prefs.voiceId} dry=${Actions.dryRun}"
                )
            }
        }
    }
}
