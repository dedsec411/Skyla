package com.skyla.assistant.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.skyla.assistant.actions.Reminders
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.ui.AssistActivity
import android.content.BroadcastReceiver
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

class SkylaTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.let {
            it.state = if (SkylaService.running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            it.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (SkylaService.running) {
            SkylaService.send(this, SkylaService.ACTION_LISTEN)
            return
        }
        val i = Intent(this, AssistActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 9, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(i)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Reminders.rescheduleAll(context)
        com.skyla.assistant.actions.PlannerAlarms.schedule(context)
        if (!Prefs.setupDone) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        try {
            SkylaService.send(context, SkylaService.ACTION_START)
        } catch (_: Throwable) {
        }
    }
}
