package com.skyla.assistant.ui

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.skyla.assistant.ears.VoiceEnrollment
import com.skyla.assistant.ears.VoiceStore
import com.skyla.assistant.core.ArmourAudio
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.service.SkylaService
import com.skyla.assistant.ui.theme.Sky
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun VoiceAdmin(enabled: Boolean, onChanged: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val step by VoiceEnrollment.state.collectAsState()
    var remove by rememberSaveable { mutableStateOf(false) }
    var bluetooth by rememberSaveable { mutableStateOf(false) }
    var hasBluetooth by remember { mutableStateOf(Prefs.bluetoothVoiceEnabled) }
    val micReady by VoiceEnrollment.micReady.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    fun refresh() = SkylaService.send(ctx, SkylaService.ACTION_VOICE_SETUP)
    fun close() {
        if (VoiceEnrollment.active) {
            VoiceEnrollment.cancel()
            refresh()
        }
    }

    fun persist(deleting: Boolean) {
        if (busy) return
        if (!deleting && (VoiceEnrollment.bluetooth != bluetooth || UnlockGate.needsUnlock(ctx))) return
        val target = bluetooth
        val profile = if (deleting) null else VoiceEnrollment.profile() ?: return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    if (deleting) VoiceStore.forget(target) else VoiceStore.save(checkNotNull(profile), target)
                } catch (_: Exception) {
                    false
                }
            }
            busy = false
            if (ok) {
                VoiceEnrollment.cancel()
                hasBluetooth = Prefs.bluetoothVoiceEnabled
                onChanged(Prefs.ownerVoiceEnabled)
                message = when {
                    target && deleting -> "Bluetooth profile removed. Your phone profile is unchanged."
                    target -> "Bluetooth profile active. Your phone profile is unchanged."
                    deleting -> "Voice profiles removed."
                    else -> "Your phone voice profile is active."
                }
                refresh()
            } else {
                message = "Could not update your voice profile. Please try again."
                close()
            }
        }
    }

    val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            message = "Authentication cancelled. No changes made."
        } else if (remove) {
            persist(true)
        } else {
            VoiceEnrollment.begin(bluetooth)
            refresh()
        }
    }

    @Suppress("DEPRECATION") // System credential confirmation is supported down to API 26.
    fun authorize(deleting: Boolean, watch: Boolean = false) {
        if (busy || VoiceEnrollment.active) return
        if (watch && !Prefs.ownerVoiceEnabled) return
        if (!deleting && !com.skyla.assistant.core.Models.has(ctx, com.skyla.assistant.core.Models.LOCK)) {
            message = "Get \"Voice lock\" under Downloads in settings first."
            return
        }
        if (watch && !deleting && !ArmourAudio.enabled(ctx)) {
            message = "Turn on Bluetooth mic and speaker in Zero Armour first."
            return
        }
        if (!deleting && ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            message = "Enable microphone access in Setup first."
            return
        }
        val lock = ctx.getSystemService(KeyguardManager::class.java)
        val intent = if (lock?.isDeviceSecure == true) lock.createConfirmDeviceCredentialIntent(
            (if (deleting) "Remove " else "Set up ") + (if (watch) "Bluetooth voice profile" else "Skyla voice profile"),
            when {
                watch -> "Your existing phone voice profile stays in place."
                deleting -> "This removes both profiles. Anyone will be able to use voice commands."
                hasBluetooth -> "Replacing the phone profile will also clear the Bluetooth profile."
                else -> "Verify your identity before recording."
            }
        ) else null
        if (intent == null) {
            message = "Set a secure screen lock on this phone before managing your voice."
            return
        }
        remove = deleting
        bluetooth = watch
        message = ""
        try {
            confirm.launch(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            message = "Android could not open the screen lock check."
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { close() }
    DisposableEffect(Unit) { onDispose { close() } }
    LaunchedEffect(step) {
        val pending = step ?: return@LaunchedEffect
        if (pending.recording) {
            delay(12_000)
            if (VoiceEnrollment.state.value === pending) {
                VoiceEnrollment.fail(pending, "Microphone unavailable. Check access and try again.")
                refresh()
            }
        } else {
            if (VoiceEnrollment.bluetooth && (pending.index > 0 || pending.error != null)) refresh()
            delay(90_000)
            close()
        }
    }

    Section("ADMIN  ·  OWNER VOICE") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (enabled) "Owner voice active" else "Recognize my voice",
                color = Sky.Text, fontFamily = Sky.Rajdhani, fontSize = 18.sp)
            Text("Check my voice before waking and during commands. Uses offline recognition. Only an encrypted voice profile is saved on this device. Voice matching can make mistakes or accept recordings.",
                color = Sky.TextDim, fontFamily = Sky.Rajdhani, fontSize = 15.sp)
            if (busy) Text("Updating…", color = Sky.Cyan)
            else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SkyButton(if (enabled) "Re-record" else "Set up my voice") { authorize(false) }
                if (enabled) SkyButton("Remove") { authorize(true) }
            }
            if (enabled && android.os.Build.VERSION.SDK_INT >= 31 && !busy) {
                Text("Bluetooth voice · " + (if (hasBluetooth) "Active" else "Optional"),
                    color = Sky.Text, fontFamily = Sky.Rajdhani, fontSize = 18.sp)
                Text("Train your voice through Armour for Bluetooth assistant sessions. The profile applies to any single call headset. Replacing the phone profile clears this one.",
                    color = Sky.TextDim, fontFamily = Sky.Rajdhani, fontSize = 15.sp)
                SkyButton(if (hasBluetooth) "Re-record Bluetooth voice" else "Set up Bluetooth voice") { authorize(false, true) }
                if (hasBluetooth) SkyButton("Remove Bluetooth profile") { authorize(true, true) }
            }
            if (message.isNotBlank()) Text(message, color = Sky.Cyan, fontFamily = Sky.Rajdhani)
        }
    }

    val sample = step ?: return
    val prompt = VoiceEnrollment.phrases.getOrNull(sample.index)
    AlertDialog(
        onDismissRequest = { if (!busy) close() },
        title = { Text((if (bluetooth) "Bluetooth · " else "") + if (prompt == null) "Voice profile ready" else "Sample ${sample.index + 1} of ${VoiceEnrollment.phrases.size}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (prompt == null) {
                    Text(if (bluetooth) "Save this encrypted profile for Bluetooth commands and confirmations. Your phone profile will stay in place."
                    else "Save to use your voice for wake words, commands and confirmations. You can re-record or remove it after authenticating.")
                } else {
                    Text(when {
                        bluetooth && !sample.recording -> "Keep only Armour connected for calls. Tap Record, then wait for Listening."
                        bluetooth && !micReady -> "Connecting to Bluetooth… Wait before speaking."
                        bluetooth -> "Listening… Say this phrase into Armour now."
                        sample.recording -> "Listening… Say this phrase now."
                        else -> "Find a quiet spot. Tap Record and say the phrase naturally."
                    })
                    Text("“$prompt”", fontSize = 22.sp)
                    sample.error?.let { Text(it) }
                    Text("These practice commands will not run.")
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !sample.recording && !busy, onClick = {
                if (prompt == null) persist(false) else {
                    VoiceEnrollment.record()
                    refresh()
                }
            }) { Text(if (prompt == null) "Save profile" else if (sample.recording) "Listening…" else "Record") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { close() }) { Text("Cancel") } }
    )
}
