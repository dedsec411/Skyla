package com.skyla.assistant

import android.app.Application
import com.skyla.assistant.core.Notifs
import com.skyla.assistant.core.Prefs

class SkylaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        Prefs.init(this)
        kotlin.concurrent.thread(name = "skyla-heard-model") {
            runCatching { com.skyla.assistant.brain.HeardModel.load(assets.open("models/heard.bin")) }.onFailure { com.skyla.assistant.core.SkylaLog.error("MODEL", it) }
        }
        Notifs.createChannels(this)
        val packages = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) = com.skyla.assistant.actions.AppIndex.invalidate()
        }
        androidx.core.content.ContextCompat.registerReceiver(this, packages, android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_PACKAGE_ADDED)
            addAction(android.content.Intent.ACTION_PACKAGE_REMOVED)
            addAction(android.content.Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }, androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        if (BuildConfig.DEBUG) {
            try {
                getExternalFilesDir("tests")
            } catch (_: Exception) {
                // Test storage is optional.
            }
        }
    }

    companion object {
        lateinit var instance: SkylaApp
            private set
    }
}
