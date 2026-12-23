package com.skyla.assistant.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.service.SkylaService

class AssistActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Prefs.setupDone && hasPerm(this, Manifest.permission.RECORD_AUDIO)) {
            SkylaService.send(this, SkylaService.ACTION_LISTEN, assistantEntry = true)
        } else {
            startActivity(Intent(this, SetupActivity::class.java).putExtra("force", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
        overridePendingTransition(0, 0)
    }
}
