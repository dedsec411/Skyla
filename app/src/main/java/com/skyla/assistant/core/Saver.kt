package com.skyla.assistant.core

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.PowerManager

object Saver {
    @Volatile var active = false
        private set

    fun update(context: Context, battery: Intent?): Boolean {
        val before = active
        active = when (Prefs.saverMode) {
            "always" -> true
            "off" -> false
            else -> {
                val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, 100) ?: 100
                val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
                val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
                val limit = if (before) 25 else 20
                !plugged && (level * 100 / scale <= limit || context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true)
            }
        }
        return active != before
    }
}
