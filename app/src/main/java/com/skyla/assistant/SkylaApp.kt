package com.skyla.assistant

import android.app.Application
import com.skyla.assistant.core.Notifs
import com.skyla.assistant.core.Prefs

class SkylaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        Prefs.init(this)
        Notifs.createChannels(this)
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
