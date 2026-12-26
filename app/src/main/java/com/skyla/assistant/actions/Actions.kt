package com.skyla.assistant.actions

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.SearchManager
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.StatFs
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.skyla.assistant.access.SkylaAccessibilityService
import com.skyla.assistant.access.Chat
import com.skyla.assistant.access.ChatInbox
import com.skyla.assistant.access.SkylaNotificationListener
import com.skyla.assistant.brain.ChatTalk
import com.skyla.assistant.brain.Due
import com.skyla.assistant.brain.Lesson
import com.skyla.assistant.brain.RoutineBook
import com.skyla.assistant.brain.Planner
import com.skyla.assistant.brain.NameBook
import com.skyla.assistant.brain.Calc
import com.skyla.assistant.brain.ClockTime
import com.skyla.assistant.brain.Cmd
import com.skyla.assistant.brain.CommandPolicy
import com.skyla.assistant.brain.SoundMatch
import com.skyla.assistant.brain.DeleteTarget
import com.skyla.assistant.brain.Pending
import com.skyla.assistant.brain.Persona
import com.skyla.assistant.brain.Reply
import com.skyla.assistant.brain.Words
import com.skyla.assistant.core.Net
import com.skyla.assistant.core.Prefs
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.overlay.SkylaOverlay
import com.skyla.assistant.ui.UnlockGate
import com.skyla.assistant.ui.SettingsActivity
import com.skyla.assistant.ui.WallpaperMaker
import com.skyla.assistant.voice.SkylaVoice
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.roundToInt

object Actions {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var deferredSession = Any()

    fun cancelDeferred() {
        deferredSession = Any()
        SkylaAccessibilityService.pendingWhatsAppSend = null
    }
    @Volatile private var torchOn = false
    @Volatile var dryRun = false

    private fun dry(what: String): Boolean {
        if (dryRun) SkylaLog.add("DRYRUN", what)
        return dryRun
    }


    private var torchRegistered = false

    fun granted(ctx: Context, perm: String) = ContextCompat.checkSelfPermission(ctx, perm) == PackageManager.PERMISSION_GRANTED

    fun start(ctx: Context, intent: Intent): Boolean {
        if (UnlockGate.needsUnlock(ctx)) return false
        return launchDirect(ctx, intent)
    }

    fun launchDirect(ctx: Context, intent: Intent): Boolean {
        if (UnlockGate.needsUnlock(ctx)) return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            val acc = SkylaAccessibilityService.instance
            if (acc != null) acc.startActivity(intent) else ctx.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            SkylaLog.add("ACTION", "no app can handle ${intent.action}")
            false
        } catch (_: SecurityException) {
            try {
                ctx.startActivity(intent)
                true
            } catch (t: Throwable) {
                SkylaLog.error("ACTION", t)
                false
            }
        } catch (t: Throwable) {
            SkylaLog.error("ACTION", t)
            false
        }
    }

    private fun acc(): SkylaAccessibilityService? = SkylaAccessibilityService.instance

    private val informational = setOf(
        Cmd.Status::class, Cmd.Weather::class, Cmd.ReadNotifications::class, Cmd.ReadScreen::class,
        Cmd.ReadSms::class, Cmd.ListReminders::class, Cmd.ReadNotes::class, Cmd.Calculate::class, Cmd.WhoWhat::class, Cmd.PlanAsk::class, Cmd.Namaz::class, Cmd.Udhaar::class, Cmd.Spend::class, Cmd.PowerCut::class, Cmd.Medicine::class, Cmd.Fasting::class, Cmd.Cricket::class,
        Cmd.Bill::class, Cmd.Focus::class, Cmd.Scam::class, Cmd.Guard::class
    )

    fun isInformational(cmd: Cmd) = informational.contains(cmd::class)

    fun execute(ctx: Context, cmd: Cmd): Reply {
        if (UnlockGate.needsUnlock(ctx) && !CommandPolicy.allowedWhileLocked(cmd)) return CommandPolicy.unlockRequired()
        return try {
            run(ctx, cmd)
        } catch (t: Throwable) {
            SkylaLog.error("ACTION", t)
            Reply(Persona.error())
        }
    }

    private fun run(ctx: Context, cmd: Cmd): Reply = when (cmd) {
        is Cmd.OpenApp -> openApp(ctx, cmd.name)
        is Cmd.Call -> call(ctx, cmd.who, cmd.check)
        is Cmd.Sms -> sms(ctx, cmd)
        is Cmd.WhatsApp -> whatsapp(ctx, cmd)
        is Cmd.WaCall -> waCall(ctx, cmd.who, cmd.video, cmd.check)
        is Cmd.InApp -> inApp(ctx, cmd)
        is Cmd.ReadSms -> readSms(ctx)
        is Cmd.Alarm -> alarm(ctx, cmd)
        is Cmd.Namaz -> DayBook.namaz(ctx, cmd.what)
        is Cmd.Udhaar -> DayBook.udhaar(cmd)
        is Cmd.Spend -> DayBook.spend(cmd)
        is Cmd.PowerCut -> DayBook.power(ctx, cmd)
        is Cmd.Medicine -> CareBook.medicine(ctx, cmd)
        is Cmd.Fasting -> CareBook.fasting(ctx, cmd)
        is Cmd.Cricket -> CareBook.cricket(ctx, cmd.team)
        is Cmd.Study -> CareBook.study(ctx, cmd)
        is Cmd.Mode -> CareBook.mode(ctx, cmd)
        is Cmd.Clip -> CareBook.clip(ctx, cmd.text)
        Cmd.Madad -> CareBook.madad(ctx)
        is Cmd.Guard -> HomeBook.guard(ctx, cmd.op)
        is Cmd.Focus -> HomeBook.focus(ctx, cmd)
        is Cmd.Scam -> HomeBook.scam(ctx, cmd.op)
        is Cmd.CallHelp -> HomeBook.callHelp(ctx, cmd.on)
        is Cmd.Bill -> HomeBook.bill(ctx, cmd)
        is Cmd.Party -> HomeBook.party(ctx, cmd.game)
        Cmd.AmmiReport -> HomeBook.report(ctx)
        is Cmd.ShowAlarms -> {
            start(ctx, Intent(AlarmClock.ACTION_SHOW_ALARMS))
            Reply("Here are your alarms!")
        }
        is Cmd.Timer -> timer(ctx, cmd.seconds)
        is Cmd.Reminder -> reminder(ctx, cmd)
        is Cmd.ListReminders -> listReminders()
        is Cmd.CancelReminders -> confirmDelete(DeleteTarget.Reminders)
        is Cmd.CancelReminder -> {
            val match = Reminders.upcoming().singleOrNull {
                cmd.text.isBlank() || it.text.equals(youify(cmd.text), ignoreCase = true)
            }
            if (match == null) Reply("Please give the exact text of one upcoming reminder. Nothing was deleted.")
            else confirmDelete(DeleteTarget.Reminder(match.id, match.text))
        }
        is Cmd.Note -> note(cmd.text)
        is Cmd.ReadNotes -> readNotes()
        is Cmd.ClearNotes -> confirmDelete(DeleteTarget.Notes)
        is Cmd.Flashlight -> flashlight(ctx, cmd.on)
        is Cmd.Volume -> volume(ctx, cmd)
        is Cmd.Brightness -> brightness(ctx, cmd)
        is Cmd.Toggle -> toggle(ctx, cmd.what, cmd.on)
        is Cmd.Ringer -> ringer(ctx, cmd.mode)
        is Cmd.Media -> media(ctx, cmd.op)
        is Cmd.PlayMusic -> playMusic(ctx, cmd.query)
        is Cmd.Status -> status(ctx, cmd.what).also { result ->
            com.skyla.assistant.core.Armour.status(ctx, cmd.what, result.say)
        }
        is Cmd.Global -> global(ctx, cmd.what)
        is Cmd.ReadNotifications -> readNotifications(ctx)
        is Cmd.ClearNotifications -> confirmDelete(DeleteTarget.Notifications)
        is Cmd.Click -> click(cmd.target)
        is Cmd.Scroll -> {
            val a = acc()
            if (a == null) Reply(Persona.needAccess()) else {
                a.scroll(cmd.dir)
                Reply("")
            }
        }
        is Cmd.TypeText -> {
            val a = acc()
            when {
                a == null -> Reply(Persona.needAccess())
                a.typeText(cmd.text) -> Reply("Typed it!")
                else -> Reply("I can't find a text box to type in. Tap one first!")
            }
        }
        is Cmd.ReadScreen -> {
            val a = acc()
            if (a == null) Reply(Persona.needAccess()) else {
                val text = a.readScreen()
                if (text.isBlank()) Reply("I don't see any text on the screen right now.") else Reply("Here's what's on screen. $text")
            }
        }
        is Cmd.WebSearch -> {
            val i = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, cmd.query)
            if (!start(ctx, i)) start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Net.enc(cmd.query))))
            Reply("Searching for ${cmd.query}!")
        }
        is Cmd.YouTube -> youtube(ctx, cmd.query)
        is Cmd.Navigate -> navigate(ctx, cmd.place)
        is Cmd.Weather -> {
            if (!Net.isOnline(ctx)) Reply("I need the internet to check the weather, and we're offline right now.")
            else try {
                Reply(Knowledge.weather(ctx, cmd.place))
            } catch (_: Throwable) {
                Reply("The weather service isn't answering right now. Try again in a bit?")
            }
        }
        is Cmd.WhoWhat -> whoWhat(ctx, cmd.query)
        is Cmd.Calculate -> {
            val r = Calc.evaluate(cmd.expr)
            if (r == null) Reply("Hmm, I couldn't work that one out. Try saying it a bit differently?")
            else Reply("${r.first.replace("*", " times ").replace("/", " divided by ")} is ${Calc.format(r.second)}")
        }
        is Cmd.OpenSettings -> openSettings(ctx, cmd.page)
        is Cmd.Camera -> camera(ctx, cmd.selfie, cmd.video)
        is Cmd.Routine -> routine(ctx, cmd.name)
        is Cmd.Chat -> chat(cmd)
        is Cmd.SetName -> {
            Prefs.userName = cmd.name
            Reply("Love it! I'll call you ${cmd.name} from now on.")
        }
        is Cmd.PlanAdd -> planAdd(ctx, cmd.text)
        is Cmd.PlanAsk -> Reply(Planner.describe(cmd.what))
        is Cmd.PlanRemove -> when (val hit = Planner.match(cmd.text)) {
            is Lesson -> confirmDelete(DeleteTarget.Lesson(hit))
            is Due -> confirmDelete(DeleteTarget.Due(hit))
            else -> Reply("I couldn't find ${cmd.text} in your classes or deadlines.")
        }
        is Cmd.RunRoutine -> runRoutine(ctx, cmd.name)
        is Cmd.Email -> email(ctx, cmd)
        is Cmd.Ride -> ride(ctx, cmd.place)
        is Cmd.ReadChats -> readChats(ctx, cmd.who)
        is Cmd.ReplyChat -> replyChat(ctx, cmd.who, cmd.body)
        is Cmd.TeachName -> teach(ctx, cmd.who)
        is Cmd.Control -> control(ctx, cmd.what)
        is Cmd.Cancel -> { AppAgent.stop(); Reply(Persona.cancelled()) }
    }

    private fun confirmDelete(target: DeleteTarget) = Reply(
        "Clear ${target.description}? Say yes to confirm.",
        expectReply = true, pending = Pending.DeleteConfirm(target)
    )

    fun deleteConfirmed(ctx: Context, target: DeleteTarget): Reply {
        if (UnlockGate.needsUnlock(ctx)) return CommandPolicy.unlockRequired()
        when (target) {
            DeleteTarget.Notes -> Notes.clear()
            DeleteTarget.Reminders -> Reminders.clear(ctx)
            DeleteTarget.Notifications -> {
                val listener = SkylaNotificationListener.instance ?: return Reply(Persona.notAllowed("notification access"))
                if (!dry("clear notifications")) listener.clearAll()
            }
            is DeleteTarget.Lesson -> {
                Planner.remove(target.item)
                PlannerAlarms.schedule(ctx)
            }
            is DeleteTarget.Due -> {
                Planner.remove(target.item)
                PlannerAlarms.schedule(ctx)
            }
            is DeleteTarget.Reminder -> {
                if (!Reminders.cancel(ctx, target.id, target.text)) return Reply("That reminder changed. Nothing was deleted.")
            }
        }
        return Reply("Cleared ${target.description}.")
    }

    private fun openApp(ctx: Context, name: String): Reply {
        val n = name.lowercase().trim()
        if (n in setOf("camera", "the camera")) return camera(ctx, false, false)
        if (n in setOf("skyla", "your settings")) return control(ctx, "settings")
        if (n in setOf("settings", "phone settings")) return openSettings(ctx, "")
        val hit = AppIndex.ranked(ctx, n) ?: AppIndex.all(ctx, force = true).let { AppIndex.ranked(ctx, n) }
        if (hit != null) {
            val (app, score) = hit
            if (score < 0.74f) return Reply("Did you mean ${app.label}?", expectReply = true, pending = Pending.OpenConfirm(app.key, app.label, n))
            start(ctx, AppIndex.launchIntent(ctx, app))
            return Reply("Opening ${app.label}!")
        }
        if (Net.isOnline(ctx)) {
            return Reply("I don't see $name on your phone. Let me open the Play Store so you can grab it!", post = {
                start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Net.enc(name))))
            })
        }
        return Reply("Hmm, I couldn't find an app called $name.")
    }

    fun openConfirmed(ctx: Context, p: Pending.OpenConfirm): Reply {
        val app = AppIndex.all(ctx).firstOrNull { it.key == p.key } ?: return Reply("I can't find ${p.label} any more.")
        if (p.heard.isNotBlank()) NameBook.learn("app:" + app.label, p.heard, AppIndex.all(ctx).filter { it.key != app.key }.map { it.label })
        start(ctx, AppIndex.launchIntent(ctx, app))
        return Reply("Opening ${app.label}!")
    }

    private fun pickContact(ctx: Context, who: String, action: String, body: String?): Any {
        val hits = ContactFinder.find(ctx, who)
        if (hits.isEmpty()) return Reply("I couldn't find $who in your contacts. Try saying their full name?")
        if (hits.size > 1 && hits[0].score - hits[1].score < SoundMatch.GAP && hits[0].name != hits[1].name) {
            val options = hits.take(2).map { it.name to it.number }
            return Reply(
                "Did you mean ${options[0].first} or ${options[1].first}?",
                expectReply = true,
                pending = Pending.ContactPick(action, options, body, who)
            )
        }
        return hits[0]
    }

    fun remember(ctx: Context, name: String, heard: String) {
        if (heard.isNotBlank() && NameBook.learn(name, heard, ContactFinder.names(ctx))) SkylaLog.add("NAMES", "learned how a name sounds")
    }

    fun teach(ctx: Context, who: String?): Reply {
        if (!ContactFinder.hasPermission(ctx)) return Reply(Persona.notAllowed("your contacts"))
        if (who.isNullOrBlank()) return Reply("Whose name should I learn? If I get it wrong, pick them in my settings under Names.", expectReply = true, pending = Pending.TeachWho())
        val hit = ContactFinder.best(ctx, who) ?: return Reply("I couldn't find them. Open my settings, go to Names, and pick them there.")
        return teachExact(hit.name)
    }

    fun teachExact(name: String) =
        Reply("Let's learn $name. Say, call $name.", expectReply = true, pending = Pending.TeachSample(name, 3, 0))

    fun teachSample(ctx: Context, p: Pending.TeachSample, raw: String): Reply {
        val heard = NameBook.extract(raw)
        val ok = NameBook.learn(p.name, heard, ContactFinder.names(ctx))
        val learned = p.learned + if (ok) 1 else 0
        val left = p.left - 1
        if (left > 0) return Reply(if (ok) "Again." else "That sounded like something else. Once more.", expectReply = true, pending = Pending.TeachSample(p.name, left, learned))
        return Reply(if (learned > 0) "Got it! I know how you say ${p.name} now." else "I couldn't learn that one. Try again somewhere quieter?")
    }

    fun waCall(ctx: Context, who: String, video: Boolean, check: Boolean = false): Reply {
        if (whatsappPackage(ctx) == null) return Reply("WhatsApp isn't installed on this phone.")
        if (who.isBlank()) return Reply("Who should I call on WhatsApp?", expectReply = true, pending = Pending.WaCallWho(video))
        if (!ContactFinder.hasPermission(ctx)) return Reply(Persona.notAllowed("your contacts"))
        val r = pickContact(ctx, who, if (video) "wavideo" else "wacall", null)
        if (r is Reply) return r
        val hit = r as ContactHit
        return callNow(ctx, hit, video, who, check)
    }

    private fun callNow(ctx: Context, hit: ContactHit, video: Boolean?, heard: String, check: Boolean): Reply =
        if (!check && !Prefs.confirmCalls && hit.score >= SoundMatch.SURE) placeConfirmedCall(ctx, Pending.CallConfirm(hit.name, hit.number, video))
        else confirmCall(hit.name, hit.number, video, if (check || hit.score < SoundMatch.SURE) heard else "")

    fun confirmCall(name: String, number: String, video: Boolean? = null, heard: String = ""): Reply {
        val kind = when (video) {
            null -> "Call"
            true -> "Make a WhatsApp video call to"
            false -> "Make a WhatsApp voice call to"
        }
        return Reply("$kind $name?",
            expectReply = true, pending = Pending.CallConfirm(name, number, video, heard))
    }

    fun placeConfirmedCall(ctx: Context, call: Pending.CallConfirm): Reply {
        if (UnlockGate.needsUnlock(ctx)) return CommandPolicy.unlockRequired()
        val (name, number, video, heard) = call
        remember(ctx, name, heard)
        if (video == null) return dial(ctx, name, number)
        val pkg = whatsappPackage(ctx) ?: return Reply("WhatsApp isn't installed on this phone.")
        val base = if (pkg == "com.whatsapp.w4b") "vnd.android.cursor.item/vnd.com.whatsapp.w4b" else "vnd.android.cursor.item/vnd.com.whatsapp"
        val mime = base + if (video) ".video.call" else ".voip.call"
        val rowId = whatsappDataRow(ctx, name, number, mime) ?: return Reply("I can't see $name on WhatsApp. Want me to place a normal call instead? Just say call $name.")
        val kind = if (video) "Video calling" else "Calling"
        return Reply("$kind $name on WhatsApp!", post = {
            if (!dry("whatsapp ${if (video) "video" else "voice"} call")) {
                val i = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(android.content.ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, rowId), mime)
                    .setPackage(pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                start(ctx, i)
            }
        })
    }

    private fun whatsappDataRow(ctx: Context, name: String, number: String, mime: String): Long? {
        val digits = number.replace(Regex("[^0-9]"), "").takeLast(9)
        return try {
            ctx.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data._ID, ContactsContract.Data.DISPLAY_NAME, ContactsContract.Data.DATA1),
                "${ContactsContract.Data.MIMETYPE}=?", arrayOf(mime), null
            )?.use { c ->
                var byName: Long? = null
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    val dn = c.getString(1) ?: ""
                    val d1 = (c.getString(2) ?: "").replace(Regex("[^0-9]"), "")
                    if (digits.length >= 7 && d1.endsWith(digits)) return@use id
                    if (byName == null && dn.equals(name, ignoreCase = true)) byName = id
                }
                byName
            }
        } catch (t: Throwable) {
            SkylaLog.error("WHATSAPP", t)
            null
        }
    }

    private fun inApp(ctx: Context, cmd: Cmd.InApp): Reply {
        val app = AppIndex.match(ctx, cmd.app) ?: return Reply("I couldn't find ${cmd.app} on your phone.")
        if (OrbitLayers.isBankingApp(app)) return Reply("I don't work inside banking or payment apps, for your safety. I can open ${app.label} for you though.")
        if (com.skyla.assistant.access.SkylaAccessibilityService.instance == null) return Reply("I need my accessibility access to work inside apps. Turn it on in my setup, then ask again!")
        if (com.skyla.assistant.brain.OnlineBrain.coolingDown()) return Reply("This AI provider is cooling down. Try later or select another provider in Settings.")
        if (!Prefs.aiEnabled || Prefs.aiKey.isBlank() || !com.skyla.assistant.core.Net.isOnline(ctx)) {
            return Reply("Working inside ${app.label} needs my online brain, and it isn't available right now. I'll just open ${app.label}.", post = { start(ctx, AppIndex.launchIntent(ctx, app)) })
        }
        Regex("^send a message to (.+)$").find(cmd.goal)?.let { m ->
            if (!cmd.goal.contains(" saying ")) return Reply("What should I say to ${m.groupValues[1]}?", expectReply = true, pending = Pending.InAppBody(cmd.app, cmd.goal))
        }
        val endpoint = Prefs.aiBaseUrl
        if (!Prefs.canShareScreen(endpoint)) return Reply(
            "To work inside apps I send the text on that screen to your AI provider. Is that okay?",
            expectReply = true, pending = Pending.ShareConfirm(endpoint, cmd)
        )
        SkylaLog.add("AGENT", "starting approved app task")
        return Reply("On it! Doing that in ${app.label}.", post = { AppAgent.start(ctx, app, cmd.goal, endpoint) })
    }

    fun shareConfirmed(ctx: Context, p: Pending.ShareConfirm): Reply {
        if (Prefs.aiBaseUrl != p.endpoint) return Reply("Your AI provider changed, so I left it off.")
        Prefs.shareScreen = true
        return inApp(ctx, p.cmd)
    }

    fun call(ctx: Context, who: String, check: Boolean = false): Reply {
        if (who.isBlank()) return Reply("Sure! Who should I call?", expectReply = true, pending = Pending.CallWho())
        if (!granted(ctx, Manifest.permission.CALL_PHONE)) return Reply(Persona.notAllowed("phone calls"))
        if (!ContactFinder.hasPermission(ctx) && who.replace(Regex("[^0-9]"), "").length < 5) return Reply(Persona.notAllowed("your contacts"))
        val r = pickContact(ctx, who, "call", null)
        if (r is Reply) return r
        val hit = r as ContactHit
        return callNow(ctx, hit, null, who, check)
    }

    private fun dial(ctx: Context, name: String, number: String): Reply {
        return Reply("Calling $name!", post = {
            if (!UnlockGate.needsUnlock(ctx) && !dry("call")) {
                val ok = try {
                    val tm = ctx.getSystemService(TelecomManager::class.java)
                    tm.placeCall(Uri.fromParts("tel", number, null), Bundle())
                    true
                } catch (t: Throwable) {
                    SkylaLog.error("CALL", t)
                    false
                }
                if (!ok) start(ctx, Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number))))
            }
        })
    }

    private fun sms(ctx: Context, cmd: Cmd.Sms): Reply {
        if (!ContactFinder.hasPermission(ctx)) return Reply(Persona.notAllowed("your contacts"))
        var body = cmd.body
        val hit: ContactHit
        if (cmd.combined) {
            val split = ContactFinder.splitNameAndBody(ctx, cmd.who) ?: return Reply("Who should I text? I couldn't match a contact there.", expectReply = true, pending = Pending.SmsWho(null))
            hit = split.first
            body = split.second
        } else {
            if (cmd.who.isBlank()) return Reply("Sure! Who should I text?", expectReply = true, pending = Pending.SmsWho(body))
            val r = pickContact(ctx, cmd.who, "sms", body)
            if (r is Reply) return r
            hit = r as ContactHit
        }
        return smsTo(ctx, hit.name, hit.number, body)
    }

    fun smsTo(ctx: Context, name: String, number: String, body: String?): Reply {
        if (body.isNullOrBlank()) return Reply("What should I say to $name?", expectReply = true, pending = Pending.SmsBody(name, number))
        return Reply("Texting $name: $body. Should I send it?", expectReply = true, pending = Pending.SmsConfirm(name, number, body))
    }

    fun sendSms(ctx: Context, name: String, number: String, body: String): Reply {
        if (UnlockGate.needsUnlock(ctx)) return CommandPolicy.unlockRequired()
        if (!granted(ctx, Manifest.permission.SEND_SMS)) return Reply(Persona.notAllowed("sending texts"))
        if (dry("sms")) return Reply("Sent to $name!")
        return try {
            val sm: SmsManager = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else {
                @Suppress("DEPRECATION")
                SmsManager.getDefault()
            }
            val parts = sm.divideMessage(body)
            sm.sendMultipartTextMessage(number, null, parts, null, null)
            Reply("Sent to $name!")
        } catch (_: Throwable) {
            start(ctx, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", body))
            Reply("I couldn't send it directly, so I opened your messages with the text ready.")
        }
    }

    private fun whatsappPackage(ctx: Context): String? {
        val pm = ctx.packageManager
        return listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pm.getLaunchIntentForPackage(it) != null }
    }

    private fun whatsapp(ctx: Context, cmd: Cmd.WhatsApp): Reply {
        if (whatsappPackage(ctx) == null) return Reply("WhatsApp isn't installed on this phone.")
        if (!ContactFinder.hasPermission(ctx)) return Reply(Persona.notAllowed("your contacts"))
        var body = cmd.body
        val hit: ContactHit
        if (cmd.combined) {
            val split = ContactFinder.splitNameAndBody(ctx, cmd.who) ?: return Reply("Who should I WhatsApp?", expectReply = true, pending = Pending.WaWho(null))
            hit = split.first
            body = split.second
        } else {
            if (cmd.who.isBlank()) return Reply("Who should I WhatsApp?", expectReply = true, pending = Pending.WaWho(body))
            val r = pickContact(ctx, cmd.who, "whatsapp", body)
            if (r is Reply) return r
            hit = r as ContactHit
        }
        return waTo(ctx, hit.name, hit.number, body)
    }

    fun waTo(ctx: Context, name: String, number: String, body: String?): Reply {
        if (body.isNullOrBlank()) return Reply("What should I send $name on WhatsApp?", expectReply = true, pending = Pending.WaBody(name, number))
        return Reply("WhatsApp to $name: $body. Send it?", expectReply = true, pending = Pending.WaConfirm(name, number, body))
    }

    fun sendWa(ctx: Context, name: String, number: String, body: String): Reply {
        if (UnlockGate.needsUnlock(ctx)) return CommandPolicy.unlockRequired()
        val pkg = whatsappPackage(ctx) ?: return Reply("WhatsApp isn't installed on this phone.")
        val intl = ContactFinder.internationalize(ctx, number)
        val auto = acc() != null
        if (dry("whatsapp draft")) return Reply("Opening WhatsApp for $name. Check the draft if it stays unsent.")
        return Reply(if (auto) "Opening WhatsApp for $name. Check the draft if it stays unsent." else "Opening WhatsApp with your message to $name. Just hit send!", post = {
            if (auto) SkylaAccessibilityService.pendingWhatsAppSend = SkylaAccessibilityService.WhatsAppDraft(pkg, name, body, System.currentTimeMillis())
            start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$intl&text=" + Uri.encode(body))).setPackage(pkg))
        })
    }

    private fun contactName(ctx: Context, number: String): String {
        if (!ContactFinder.hasPermission(ctx)) return number
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            ctx.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: number
        } catch (_: Throwable) {
            number
        }
    }

    private fun readChats(ctx: Context, who: String?): Reply {
        if (SkylaNotificationListener.instance == null) return Reply(Persona.notAllowed("notification access"))
        val chats = ChatInbox.all()
        if (chats.isEmpty()) return Reply("No unread WhatsApp messages.")
        if (who != null) {
            val chat = ChatInbox.find(who) ?: return Reply("I don't see an unread WhatsApp message from $who.")
            return offerChat(chat, emptyList())
        }
        val lead = if (chats.size > 1) "${chats.size} chats. " else ""
        return offerChat(chats[0], chats.drop(1).map { it.key }, lead)
    }

    fun offerChat(chat: Chat, rest: List<String>, lead: String = ""): Reply {
        ChatInbox.opened(chat)
        val ask = when {
            chat.reply == null && rest.isEmpty() -> return Reply(lead + chat.script())
            chat.reply == null -> "Next one?"
            rest.isEmpty() -> "Want to reply?"
            else -> "Reply, or next?"
        }
        return Reply("$lead${chat.script()} $ask", expectReply = true, pending = Pending.ChatOffer(chat.key, chat.title, rest))
    }

    fun answerChat(ctx: Context, p: Pending.ChatOffer, raw: String): Reply {
        fun next(): Reply {
            val keys = p.rest.dropWhile { ChatInbox.byKey(it) == null }
            val chat = keys.firstOrNull()?.let { ChatInbox.byKey(it) } ?: return Reply("That's everything.", done = true)
            return offerChat(chat, keys.drop(1))
        }
        return when (val a = ChatTalk.answer(raw)) {
            ChatTalk.Answer.Yes -> if (ChatInbox.byKey(p.key)?.reply == null) next() else chatBody(p.key, p.title)
            is ChatTalk.Answer.Say -> confirmChat(p.key, p.title, a.body)
            ChatTalk.Answer.Next -> next()
            ChatTalk.Answer.Again -> ChatInbox.byKey(p.key)?.let { offerChat(it, p.rest) } ?: Reply("That message is gone now.", done = true)
            ChatTalk.Answer.No -> Reply("Okay.", done = true)
            ChatTalk.Answer.Other -> Reply("", done = true)
        }
    }

    private fun chatBody(key: String, title: String) =
        Reply("What should I tell ${ChatTalk.speakable(title, 40)}?", expectReply = true, pending = Pending.ChatBody(key, title))

    fun confirmChat(key: String, title: String, body: String): Reply {
        val text = body.trim().replaceFirstChar { it.uppercase() }
        return Reply("Reply to ${ChatTalk.speakable(title, 40)}: $text. Send it?", expectReply = true, pending = Pending.ChatConfirm(key, title, text))
    }

    private fun replyChat(ctx: Context, who: String?, body: String?): Reply {
        if (SkylaNotificationListener.instance == null) return Reply(Persona.notAllowed("notification access"))
        val chat = if (who == null) ChatInbox.recent() else ChatInbox.find(who)
        if (chat?.reply == null) return if (who == null) Reply("There's no unread WhatsApp message to reply to.") else whatsapp(ctx, Cmd.WhatsApp(who, body))
        ChatInbox.opened(chat)
        return if (body.isNullOrBlank()) chatBody(chat.key, chat.title) else confirmChat(chat.key, chat.title, body)
    }

    fun sendChat(ctx: Context, p: Pending.ChatConfirm): Reply {
        if (UnlockGate.needsUnlock(ctx)) return CommandPolicy.unlockRequired()
        if (dry("whatsapp reply")) return Reply("Test mode. I didn't send it.")
        return if (ChatInbox.send(ctx, p.key, p.title, p.body)) Reply("Sent!")
        else Reply("That notification is gone, so I didn't send it. Say, WhatsApp ${ChatTalk.speakable(p.title, 40)}, and I'll do it the long way.")
    }

    private fun readSms(ctx: Context): Reply {
        if (!granted(ctx, Manifest.permission.READ_SMS)) return Reply(Persona.notAllowed("reading your texts"))
        val items = mutableListOf<Triple<String, String, Boolean>>()
        ctx.contentResolver.query(Uri.parse("content://sms/inbox"), arrayOf("address", "body", "read"), null, null, "date DESC")?.use { c ->
            while (c.moveToNext() && items.size < 3) {
                items.add(Triple(c.getString(0) ?: "Unknown", c.getString(1) ?: "", c.getInt(2) == 0))
            }
        }
        if (items.isEmpty()) return Reply("Your inbox is empty!")
        val unread = items.count { it.third }
        val lead = if (unread > 0) "You've got $unread unread. " else "Here are your latest texts. "
        val body = items.joinToString(" ") { "From ${contactName(ctx, it.first)}: ${it.second.take(140)}." }
        return Reply(lead + body)
    }

    private fun alarm(ctx: Context, cmd: Cmd.Alarm): Reply {
        val cal: Calendar = when {
            cmd.inSeconds != null -> Calendar.getInstance().apply { add(Calendar.SECOND, cmd.inSeconds) }
            cmd.time != null -> Words.resolve(cmd.time)
            else -> return Reply("Sure! What time should I set it for?", expectReply = true, pending = Pending.AlarmTime(cmd.label))
        }
        val i = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, cal.get(Calendar.HOUR_OF_DAY))
            putExtra(AlarmClock.EXTRA_MINUTES, cal.get(Calendar.MINUTE))
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            putExtra(AlarmClock.EXTRA_MESSAGE, cmd.label?.replaceFirstChar { it.uppercase() } ?: "Skyla alarm")
        }
        if (!dry("alarm ${cal.get(Calendar.HOUR_OF_DAY)}:${cal.get(Calendar.MINUTE)} ${Words.spokenDay(cal)}")) {
            if (!start(ctx, i)) return Reply("Hmm, your clock app didn't let me set that. Try opening the clock?")
        }
        return Reply("Alarm set for ${Words.spokenTime(cal)} ${Words.spokenDay(cal)}!")
    }

    private fun timer(ctx: Context, seconds: Int?): Reply {
        if (seconds == null || seconds <= 0) return Reply("For how long?", expectReply = true, pending = Pending.TimerLength())
        val i = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Skyla timer")
        }
        if (!dry("timer $seconds s")) {
            if (!start(ctx, i)) return Reply("Your clock app didn't take the timer. Weird!")
        }
        return Reply("Timer set for ${Words.spokenDuration(seconds)}. Go!")
    }

    fun youify(s: String): String {
        return " $s ".replace(Regex(" my ", RegexOption.IGNORE_CASE), " your ")
            .replace(Regex(" i'm ", RegexOption.IGNORE_CASE), " you're ")
            .replace(Regex(" i am ", RegexOption.IGNORE_CASE), " you are ")
            .replace(Regex(" i ", RegexOption.IGNORE_CASE), " you ")
            .replace(Regex(" me ", RegexOption.IGNORE_CASE), " you ")
            .replace(Regex(" mine ", RegexOption.IGNORE_CASE), " yours ")
            .trim()
    }

    private fun reminder(ctx: Context, cmd: Cmd.Reminder): Reply {
        val at: Long? = when {
            cmd.inSeconds != null -> System.currentTimeMillis() + cmd.inSeconds * 1000L
            cmd.time != null -> Words.resolve(cmd.time).timeInMillis
            else -> null
        }
        val text = cmd.text
        if (text == null) return Reply("Sure! What should I remind you about?", expectReply = true, pending = Pending.ReminderText(at ?: -1L))
        if (at == null) return Reply("When should I remind you?", expectReply = true, pending = Pending.ReminderTime(text))
        return addReminder(ctx, text, at)
    }

    fun addReminder(ctx: Context, text: String, at: Long): Reply {
        val spoken = youify(text)
        Reminders.add(ctx, spoken, at)
        val cal = Calendar.getInstance().apply { timeInMillis = at }
        val mins = ((at - System.currentTimeMillis()) / 60000).toInt()
        val whenStr = if (mins in 1..59) "in $mins minute" + (if (mins > 1) "s" else "") else "at ${Words.spokenTime(cal)} ${Words.spokenDay(cal)}"
        return Reply("Got it! I'll remind you to $spoken $whenStr.")
    }

    private fun listReminders(): Reply {
        val items = Reminders.upcoming()
        if (items.isEmpty()) return Reply("You don't have any reminders coming up!")
        val parts = items.take(4).map {
            val c = Calendar.getInstance().apply { timeInMillis = it.at }
            "${it.text} at ${Words.spokenTime(c)} ${Words.spokenDay(c)}"
        }
        return Reply("You have ${items.size} reminder${if (items.size > 1) "s" else ""}: ${parts.joinToString(", and ")}.")
    }

    fun note(text: String?): Reply {
        if (text.isNullOrBlank()) return Reply("Sure! What should I write down?", expectReply = true, pending = Pending.NoteText())
        Notes.add(text)
        return Reply("Noted! I wrote down: $text")
    }

    private fun readNotes(): Reply {
        val n = Notes.list()
        if (n.isEmpty()) return Reply("You don't have any notes yet. Say, take a note, and tell me what to remember!")
        val last = n.takeLast(5).reversed()
        return Reply("Your notes: " + last.joinToString(". ") { it.second } + ".")
    }

    private fun flashlight(ctx: Context, on: Boolean?): Reply {
        val cm = ctx.getSystemService(CameraManager::class.java) ?: return Reply("I can't reach the flashlight.")
        if (!torchRegistered) {
            cm.registerTorchCallback(object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    torchOn = enabled
                }
            }, main)
            torchRegistered = true
            Thread.sleep(150)
        }
        val id = cm.cameraIdList.firstOrNull {
            cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: return Reply("This phone doesn't seem to have a flashlight!")
        val target = on ?: !torchOn
        return try {
            cm.setTorchMode(id, target)
            torchOn = target
            Reply(if (target) "Flashlight on!" else "Flashlight off!")
        } catch (t: Throwable) {
            SkylaLog.error("TORCH", t)
            Reply("The flashlight is busy right now. Is the camera open?")
        }
    }

    private fun volume(ctx: Context, cmd: Cmd.Volume): Reply {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return Reply(Persona.error())
        val s = AudioManager.STREAM_MUSIC
        val max = am.getStreamMaxVolume(s)
        fun pct() = (am.getStreamVolume(s) * 100f / max).roundToInt()
        return when (cmd.op) {
            "mute" -> Reply("Muting!", post = { am.adjustStreamVolume(s, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI) })
            "unmute" -> {
                am.adjustStreamVolume(s, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
                Reply("Sound's back on!")
            }
            "max" -> {
                am.setStreamVolume(s, max, AudioManager.FLAG_SHOW_UI)
                Reply("Volume all the way up!")
            }
            "set" -> {
                val v = ((cmd.value ?: 50) * max / 100f).roundToInt().coerceIn(0, max)
                am.setStreamVolume(s, v, AudioManager.FLAG_SHOW_UI)
                Reply("Volume at ${pct()} percent!")
            }
            "down" -> {
                repeat(2) { am.adjustStreamVolume(s, AudioManager.ADJUST_LOWER, if (it == 1) AudioManager.FLAG_SHOW_UI else 0) }
                Reply("Turned it down. ${pct()} percent.")
            }
            else -> {
                repeat(2) { am.adjustStreamVolume(s, AudioManager.ADJUST_RAISE, if (it == 1) AudioManager.FLAG_SHOW_UI else 0) }
                Reply("Turned it up! ${pct()} percent.")
            }
        }
    }

    private fun brightness(ctx: Context, cmd: Cmd.Brightness): Reply {
        if (!Settings.System.canWrite(ctx)) {
            start(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.packageName)))
            return Reply("I need permission to change system settings for that. Flip the switch on this screen for me!")
        }
        val cr = ctx.contentResolver
        if (cmd.op == "auto") {
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC)
            return Reply("Auto brightness on!")
        }
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        val cur = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        val curPct = (Math.sqrt(cur / 255.0) * 100).roundToInt()
        val pct = when (cmd.op) {
            "set" -> cmd.value ?: 50
            "max" -> 100
            "min" -> 3
            "down" -> (curPct - 20).coerceAtLeast(3)
            else -> (curPct + 20).coerceAtMost(100)
        }
        val v = (Math.pow(pct / 100.0, 2.0) * 255).roundToInt().coerceIn(1, 255)
        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, v)
        return Reply("Brightness at $pct percent!")
    }

    private val tileLabels = mapOf(
        "wifi" to listOf("Wi-Fi", "Wi‑Fi", "WiFi", "Wifi", "Internet"),
        "bluetooth" to listOf("Bluetooth"),
        "data" to listOf("Mobile data", "Mobile Data", "Data", "Mobile network"),
        "location" to listOf("Location", "GPS"),
        "airplane" to listOf("Airplane mode", "Flight mode", "Aeroplane mode"),
        "hotspot" to listOf("Mobile Hotspot", "Hotspot", "Mobile hotspot"),
        "nfc" to listOf("NFC"),
        "dark" to listOf("Dark mode", "Dark theme"),
        "saver" to listOf("Power saving", "Battery Saver", "Power mode", "Battery saver")
    )

    private val niceName = mapOf(
        "wifi" to "Wi-Fi", "bluetooth" to "Bluetooth", "data" to "Mobile data", "location" to "Location",
        "airplane" to "Airplane mode", "hotspot" to "Hotspot", "nfc" to "NFC", "dnd" to "Do Not Disturb",
        "rotate" to "Auto rotate", "dark" to "Dark mode", "saver" to "Power saving"
    )

    fun state(ctx: Context, what: String): Boolean? = try {
        when (what) {
            "wifi" -> ctx.applicationContext.getSystemService(WifiManager::class.java)?.isWifiEnabled
            "bluetooth" -> ctx.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled
            "data" -> if (granted(ctx, Manifest.permission.READ_PHONE_STATE)) ctx.getSystemService(TelephonyManager::class.java)?.isDataEnabled else null
            "location" -> if (Build.VERSION.SDK_INT >= 28) ctx.getSystemService(LocationManager::class.java)?.isLocationEnabled else null
            "airplane" -> Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
            "nfc" -> NfcAdapter.getDefaultAdapter(ctx)?.isEnabled
            "dnd" -> ctx.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter?.let { it != NotificationManager.INTERRUPTION_FILTER_ALL }
            "rotate" -> Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
            "dark" -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            "saver" -> ctx.getSystemService(PowerManager::class.java)?.isPowerSaveMode
            else -> null
        }
    } catch (_: Throwable) {
        null
    }

    private fun toggle(ctx: Context, what: String, on: Boolean?): Reply {
        val name = niceName[what] ?: what
        val cur = state(ctx, what)
        val target = on ?: cur?.not() ?: true
        if (cur != null && cur == target) return Reply("$name is already ${if (target) "on" else "off"}!")
        val word = if (target) "on" else "off"
        when (what) {
            "dnd" -> {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                if (nm == null || !nm.isNotificationPolicyAccessGranted) {
                    start(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    return Reply("I need Do Not Disturb access first. Turn on Skyla on this screen!")
                }
                nm.setInterruptionFilter(if (target) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL)
                return Reply("Do Not Disturb $word!")
            }
            "rotate" -> {
                if (!Settings.System.canWrite(ctx)) {
                    start(ctx, Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.packageName)))
                    return Reply("I need permission to change system settings first. Flip the switch for me!")
                }
                Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (target) 1 else 0)
                return Reply("Auto rotate $word!")
            }
        }
        if (dry("system toggle")) return Reply("Test mode. Settings unchanged.")
        val a = acc()
        val labels = tileLabels[what]
        if (a != null && labels != null && cur != null) {
            val session = deferredSession
            fun active() = session === deferredSession && !UnlockGate.needsUnlock(ctx)
            return Reply("I'll try turning $name $word.", post = {
                thread(name = "skyla-toggle") {
                    val ok = try {
                        a.toggleQuickTile(labels, ::active) { state(ctx, what)?.let { it == target } }
                    } catch (e: Exception) {
                        SkylaLog.error("TILE", e)
                        false
                    }
                    if (!ok) main.post {
                        if (active()) {
                            openPanel(ctx, what)
                            SkylaVoice.speak(ctx, "I couldn't verify $name. Please check the switch.")
                        }
                    }
                }
            })
        }
        openPanel(ctx, what)
        return Reply("Android needs you to tap this one. I opened $name for you!")
    }

    private fun openPanel(ctx: Context, what: String) {
        val i = when (what) {
            "wifi" -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_WIFI) else Intent(Settings.ACTION_WIFI_SETTINGS)
            "data" -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)
            "nfc" -> if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_NFC) else Intent(Settings.ACTION_NFC_SETTINGS)
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "location" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            "airplane" -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            "dark" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "saver" -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            else -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
        }
        if (!start(ctx, i)) start(ctx, Intent(Settings.ACTION_SETTINGS))
    }

    private fun ringer(ctx: Context, mode: String): Reply {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return Reply(Persona.error())
        val nm = ctx.getSystemService(NotificationManager::class.java)
        return try {
            when (mode) {
                "silent" -> {
                    if (nm != null && !nm.isNotificationPolicyAccessGranted) {
                        am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                        Reply("Put you on vibrate! For full silent I need Do Not Disturb access.")
                    } else {
                        am.ringerMode = AudioManager.RINGER_MODE_SILENT
                        Reply("Shh, phone's on silent.")
                    }
                }
                "vibrate" -> {
                    am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                    Reply("Vibrate mode on!")
                }
                else -> {
                    am.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    Reply("Ringer's back on!")
                }
            }
        } catch (_: SecurityException) {
            start(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            Reply("I need Do Not Disturb access for that. Turn on Skyla on this screen!")
        }
    }

    private fun mediaKey(ctx: Context, code: Int) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }

    private fun media(ctx: Context, op: String): Reply = when (op) {
        "pause" -> {
            mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PAUSE)
            Reply("Paused!")
        }
        "next" -> {
            mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT)
            Reply("Skipping!")
        }
        "previous" -> {
            mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            Reply("Going back!")
        }
        else -> {
            mediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY)
            Reply("Playing!")
        }
    }

    private fun playMusic(ctx: Context, query: String): Reply {
        val audioPerm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        if (granted(ctx, audioPerm)) {
            val q = query.lowercase()
            var best: Pair<Long, String>? = null
            var bestScore = 0f
            ctx.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST),
                MediaStore.Audio.Media.IS_MUSIC + "!=0", null, null
            )?.use { c ->
                while (c.moveToNext()) {
                    val title = c.getString(1) ?: continue
                    val artist = c.getString(2) ?: ""
                    val s = maxOf(
                        Words.similarity(Words.squash(title), Words.squash(q)),
                        if (title.lowercase().contains(q) && q.length > 3) 0.9f else 0f,
                        Words.similarity(Words.squash("$title $artist"), Words.squash(q))
                    )
                    if (s > bestScore) {
                        bestScore = s
                        best = c.getLong(0) to title
                    }
                }
            }
            val b = best
            if (b != null && bestScore >= 0.72f) {
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, b.first)
                start(ctx, Intent(Intent.ACTION_VIEW).setDataAndType(uri, "audio/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                return Reply("Playing ${b.second}!")
            }
        }
        if (!Net.isOnline(ctx)) return Reply("I couldn't find $query on your phone, and we're offline so I can't stream it.")
        run {
            val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                putExtra(SearchManager.QUERY, query)
            }
            val handler = ctx.packageManager.queryIntentActivities(i, 0).firstOrNull { it.activityInfo.packageName != "com.google.android.googlequicksearchbox" }
            if (handler != null) {
                i.setPackage(handler.activityInfo.packageName)
                if (!start(ctx, i)) youtubeIntent(ctx, query)
            } else youtubeIntent(ctx, query)
        }
        return Reply("Playing $query!")
    }

    private fun youtubeIntent(ctx: Context, q: String) {
        val i = Intent(Intent.ACTION_SEARCH).setPackage("com.google.android.youtube").putExtra("query", q)
        if (!start(ctx, i)) start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Net.enc(q))))
    }

    private fun youtube(ctx: Context, q: String): Reply {
        youtubeIntent(ctx, q)
        return Reply("Here's $q on YouTube!")
    }

    private fun navigate(ctx: Context, place: String): Reply {
        val maps = "com.google.android.apps.maps"
        val hasMaps = ctx.packageManager.getLaunchIntentForPackage(maps) != null
        val nearby = place.contains("near") || place.startsWith("nearest") || place.startsWith("closest")
        val uri = if (hasMaps && !nearby) Uri.parse("google.navigation:q=" + Uri.encode(place) + if (Prefs.bikeMode) "&mode=l" else "") else Uri.parse("geo:0,0?q=" + Uri.encode(place))
        val i = Intent(Intent.ACTION_VIEW, uri)
        if (hasMaps) i.setPackage(maps)
        if (!start(ctx, i)) start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/" + Uri.encode(place))))
        return Reply(if (nearby) "Here's $place!" else "Let's go! Directions to $place.")
    }

    private fun whoWhat(ctx: Context, q: String): Reply {
        if (!Net.isOnline(ctx)) return Reply(Persona.offlineUnknown())
        val a = try {
            Knowledge.quickAnswer(q)
        } catch (_: Throwable) {
            null
        }
        if (a != null) return Reply(a)
        return Reply("Let me look that up for you!", post = {
            start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Net.enc(q))))
        })
    }

    private fun worldTime(city: String): Reply {
        val zone = com.skyla.assistant.brain.WorldClock.zone(city) ?: return Reply("I don't know the time zone for $city.")
        val fmt = SimpleDateFormat("h:mm a, EEEE", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone(zone) }
        return Reply("In ${city.split(" ").joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }} it's ${fmt.format(java.util.Date())}.")
    }

    private fun status(ctx: Context, what: String): Reply {
        val now = Date()
        if (what.startsWith("clock:")) return worldTime(what.removePrefix("clock:"))
        return when (what) {
            "time" -> Reply("It's ${SimpleDateFormat("h:mm a", Locale.US).format(now)}.")
            "date" -> {
                val c = Calendar.getInstance()
                val day = c.get(Calendar.DAY_OF_MONTH)
                val suffix = if (day in 11..13) "th" else when (day % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
                Reply("Today is ${SimpleDateFormat("EEEE, MMMM", Locale.US).format(now)} $day$suffix, ${c.get(Calendar.YEAR)}.")
            }
            "battery" -> {
                val bm = ctx.getSystemService(BatteryManager::class.java)
                val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                val charging = bm?.isCharging == true
                val extra = when {
                    charging -> " and charging!"
                    pct in 0..15 -> ". That's low, plug me in soon!"
                    pct >= 90 -> ". Full of energy!"
                    else -> "."
                }
                Reply("You're at $pct percent$extra")
            }
            "storage" -> {
                val st = StatFs(Environment.getDataDirectory().path)
                val free = st.availableBytes / 1_000_000_000.0
                val total = st.totalBytes / 1_000_000_000.0
                Reply("You've got ${free.roundToInt()} gigabytes free out of ${total.roundToInt()}.")
            }
            "ram" -> {
                val am = ctx.getSystemService(ActivityManager::class.java)
                val mi = ActivityManager.MemoryInfo()
                am?.getMemoryInfo(mi)
                Reply("${(mi.availMem / 1_000_000_000.0 * 10).roundToInt() / 10.0} gigabytes of RAM free out of ${(mi.totalMem / 1_000_000_000.0).roundToInt()}.")
            }
            "network" -> Reply(if (Net.isOnline(ctx)) "Yep, we're online!" else "Nope, we're offline right now. I still work though!")
            "song" -> {
                val s = SkylaNotificationListener.nowPlaying(ctx)
                Reply(if (s != null) "That's $s!" else "I can't tell what's playing. Turn on notification access for me in setup!")
            }
            "alarm" -> {
                val next = ctx.getSystemService(AlarmManager::class.java)?.nextAlarmClock
                if (next == null) Reply("You don't have any alarms set.") else {
                    val c = Calendar.getInstance().apply { timeInMillis = next.triggerTime }
                    Reply("Your next alarm is at ${Words.spokenTime(c)} ${Words.spokenDay(c)}.")
                }
            }
            else -> {
                val s = state(ctx, what)
                val name = niceName[what] ?: what
                if (s == null) Reply("I can't check $name from here.") else Reply("$name is ${if (s) "on" else "off"}.")
            }
        }
    }

    private fun global(ctx: Context, what: String): Reply {
        val a = acc()
        if ((what == "screenshot" || what == "lock") && Build.VERSION.SDK_INT < 28) {
            return Reply("That needs Android 9 or newer.")
        }
        val action = when (what) {
            "home" -> AccessibilityService.GLOBAL_ACTION_HOME
            "back" -> AccessibilityService.GLOBAL_ACTION_BACK
            "recents" -> AccessibilityService.GLOBAL_ACTION_RECENTS
            "notifications" -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            "quicksettings" -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
            "screenshot" -> AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT
            "lock" -> AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN
            "power" -> AccessibilityService.GLOBAL_ACTION_POWER_DIALOG
            "split" -> AccessibilityService.GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN
            else -> AccessibilityService.GLOBAL_ACTION_HOME
        }
        if (a == null) {
            when (what) {
                "home" -> {
                    start(ctx, Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                    return Reply("")
                }
                "notifications", "quicksettings" -> {
                    expandStatusBar(ctx, what == "quicksettings")
                    return Reply("")
                }
            }
            return Reply(Persona.needAccess())
        }
        val say = when (what) {
            "screenshot" -> "Snap! Screenshot taken."
            "lock" -> "Locking up! See you soon."
            else -> ""
        }
        return when (what) {
            "lock", "power", "screenshot" -> if (dry("global $what")) {
                Reply("Test mode. No action taken.")
            } else Reply(say, post = {
                SkylaOverlay.current?.hide()
                val session = deferredSession
                main.postDelayed({
                    if (session === deferredSession && !UnlockGate.needsUnlock(ctx)) a.global(action)
                }, 450)
            })
            else -> {
                a.global(action)
                Reply(say)
            }
        }
    }

    fun expandStatusBar(ctx: Context, settings: Boolean) {
        try {
            @android.annotation.SuppressLint("WrongConstant")
            val sb = ctx.getSystemService("statusbar")
            val cls = Class.forName("android.app.StatusBarManager")
            cls.getMethod(if (settings) "expandSettingsPanel" else "expandNotificationsPanel").invoke(sb)
        } catch (_: Throwable) {
            SkylaAccessibilityService.instance?.global(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
        }
    }

    private fun readNotifications(ctx: Context): Reply {
        val l = SkylaNotificationListener.instance ?: return Reply(Persona.notAllowed("notification access"))
        val items = l.recent(5)
        if (items.isEmpty()) return Reply("You're all caught up! No new notifications.")
        val spoken = items.take(4).joinToString(" ") { n ->
            val who = if (n.title.isNotBlank() && n.title != n.app) "${n.app}, ${n.title}" else n.app
            "$who: ${n.text.take(120)}."
        }
        return Reply("You've got ${items.size} notification${if (items.size > 1) "s" else ""}. $spoken")
    }

    private fun click(target: String): Reply {
        val a = acc() ?: return Reply(Persona.needAccess())
        val pkg = a.currentPackage()
        if (!a.canClick(pkg, target)) return Reply("I couldn't verify that button on this screen.")
        return Reply("Tap $target in $pkg? Say yes to confirm.", true, pending = Pending.ClickConfirm(pkg, target))
    }

    fun clickConfirmed(p: Pending.ClickConfirm): Reply {
        if (dry("click confirmed")) return Reply("Test mode. I didn't tap.")
        return if (acc()?.clickText(p.pkg, p.label) == true) Reply("") else Reply("The screen changed, so I stopped.")
    }

    private fun openSettings(ctx: Context, page: String): Reply {
        val p = page.lowercase()
        val action = when {
            p.isBlank() -> Settings.ACTION_SETTINGS
            p.contains("wi") && p.contains("fi") -> Settings.ACTION_WIFI_SETTINGS
            p.contains("bluetooth") -> Settings.ACTION_BLUETOOTH_SETTINGS
            p.contains("display") || p.contains("bright") || p.contains("screen") -> Settings.ACTION_DISPLAY_SETTINGS
            p.contains("sound") || p.contains("volume") || p.contains("ring") -> Settings.ACTION_SOUND_SETTINGS
            p.contains("battery") || p.contains("power") -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            p.contains("location") || p.contains("gps") -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            p.contains("app") -> Settings.ACTION_APPLICATION_SETTINGS
            p.contains("accessib") -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            p.contains("storage") -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            p.contains("date") || p.contains("time") -> Settings.ACTION_DATE_SETTINGS
            p.contains("language") || p.contains("keyboard") -> Settings.ACTION_LOCALE_SETTINGS
            p.contains("security") || p.contains("lock") || p.contains("finger") -> Settings.ACTION_SECURITY_SETTINGS
            p.contains("developer") -> Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS
            p.contains("about") -> Settings.ACTION_DEVICE_INFO_SETTINGS
            p.contains("nfc") -> Settings.ACTION_NFC_SETTINGS
            p.contains("notification") -> "android.settings.NOTIFICATION_SETTINGS"
            p.contains("data") || p.contains("network") || p.contains("mobile") || p.contains("hotspot") -> Settings.ACTION_WIRELESS_SETTINGS
            p.contains("skyla") -> return control(ctx, "settings")
            else -> Settings.ACTION_SETTINGS
        }
        if (!start(ctx, Intent(action))) start(ctx, Intent(Settings.ACTION_SETTINGS))
        return Reply(if (p.isBlank()) "Opening settings!" else "Opening $page settings!")
    }

    private fun camera(ctx: Context, selfie: Boolean, video: Boolean): Reply {
        val i = Intent(if (video) MediaStore.INTENT_ACTION_VIDEO_CAMERA else MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        if (selfie) {
            i.putExtra("android.intent.extras.CAMERA_FACING", 1)
            i.putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
            i.putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
            i.putExtra("camerafacing", "front")
        }
        start(ctx, i)
        return Reply(if (selfie) "Selfie time! Say cheese!" else if (video) "Lights, camera, action!" else "Say cheese!")
    }

    fun plan(text: String): String? {
        val t = text.lowercase()
        val lessonFirst = Regex("\\b(class|classes|lecture|every)\\b").containsMatchIn(t)
        val due = if (lessonFirst) null else Planner.readDue(text)
        if (due != null) {
            Planner.add(due)
            return "Added ${due.name}, ${Planner.whenDue(due, Calendar.getInstance())}."
        }
        val lessons = Planner.readLesson(text)
        if (lessons.isNotEmpty()) {
            Planner.add(lessons)
            val l = lessons.first()
            return "Added ${l.name}, ${lessons.joinToString(" and ") { Planner.dayName(it.day) }} at ${Planner.time(l)}${l.room?.let { ", $it" } ?: ""}."
        }
        val late = Planner.readDue(text) ?: return null
        Planner.add(late)
        return "Added ${late.name}, ${Planner.whenDue(late, Calendar.getInstance())}."
    }

    fun planAdd(ctx: Context, text: String): Reply {
        if (text.isBlank()) return Reply("Tell me the class or deadline with its day and time, like, DAA on Monday at nine.", expectReply = true, pending = Pending.PlanText())
        val done = plan(text) ?: return Reply("I need a name, a day and a time. Like, CN quiz on Friday at ten.", expectReply = true, pending = Pending.PlanText())
        PlannerAlarms.schedule(ctx)
        return Reply(done)
    }

    private fun runRoutine(ctx: Context, name: String): Reply {
        val steps = RoutineBook.all[name] ?: return Reply("I couldn't find that routine.")
        val said = mutableListOf<String>()
        val posts = mutableListOf<() -> Unit>()
        for ((i, step) in steps.withIndex()) {
            val cmd = RoutineBook.understand(step)
            if (cmd == null || cmd is Cmd.RunRoutine || cmd is Cmd.Routine) {
                said.add("I skipped $step.")
                continue
            }
            val r = execute(ctx, cmd)
            r.post?.let { posts.add(it) }
            if (r.pending != null) {
                val rest = steps.size - i - 1
                return r.copy(say = (said + r.say).joinToString(" "), post = { posts.forEach { it() } }).also { if (rest > 0) SkylaLog.add("ROUTINE", "stopped at a question, $rest left") }
            }
            if (isInformational(cmd) || Regex("\\b(need|can't|couldn't|isn't)\\b").containsMatchIn(r.say)) said.add(r.say)
        }
        return Reply((listOf("${name.replaceFirstChar { it.uppercase() }}, done.") + said).joinToString(" "), post = if (posts.isEmpty()) null else ({ posts.forEach { it() } }))
    }

    private fun email(ctx: Context, cmd: Cmd.Email): Reply {
        val name = if (cmd.who.isBlank()) null else ContactFinder.best(ctx, cmd.who)?.name ?: cmd.who
        val address = when {
            cmd.who.contains("@") -> cmd.who.replace(" ", "")
            name != null -> ContactFinder.email(ctx, name)
            else -> null
        }
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(address.orEmpty(), "@")))
            .putExtra(Intent.EXTRA_SUBJECT, cmd.about?.replaceFirstChar { it.uppercase() }.orEmpty())
            .putExtra(Intent.EXTRA_TEXT, cmd.body?.replaceFirstChar { it.uppercase() }.orEmpty())
        if (dry("email draft")) return Reply("Test mode. I didn't open the draft.")
        start(ctx, i)
        return Reply(if (address != null || name == null) "Here's the draft. Check it and tap send." else "Here's the draft. I don't have an email for $name, so add that yourself.")
    }

    private fun ride(ctx: Context, place: String?): Reply {
        val app = listOf("inDrive", "Yango", "Careem", "Uber", "Bykea").firstNotNullOfOrNull { n -> AppIndex.ranked(ctx, n.lowercase())?.takeIf { it.second >= 0.95f }?.first }
            ?: return Reply("I don't see a ride app on this phone.")
        start(ctx, AppIndex.launchIntent(ctx, app))
        return Reply("Opening ${app.label}. ${if (place != null) "Set your drop-off to $place and confirm" else "Pick your drop-off and confirm"} the ride yourself.")
    }

    private fun remember(ctx: Context) {
        if (Prefs.beforeNight.isNotBlank() || dryRun) return
        val cr = ctx.contentResolver
        val mode = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 1)
        val level = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
        val filter = ctx.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter ?: 1
        Prefs.beforeNight = "$mode|$level|$filter"
    }

    private fun night(ctx: Context): Reply {
        val parts = mutableListOf("Good night${if (Prefs.userName.isNotBlank()) ", ${Prefs.userName}" else ""}!")
        if (dry("night routine")) return Reply("Test mode. I didn't change your settings.")
        remember(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm != null && nm.isNotificationPolicyAccessGranted) {
            val alarmsRing = Build.VERSION.SDK_INT < 28 || ((runCatching { nm.notificationPolicy?.priorityCategories }.getOrNull() ?: 0) and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS) != 0
            nm.setInterruptionFilter(if (alarmsRing) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALARMS)
            parts.add("Do Not Disturb is on, alarms still ring.")
        } else parts.add("I can't silence the phone until you allow Do Not Disturb access.")
        if (Settings.System.canWrite(ctx)) {
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 8)
            parts.add("Screen dimmed.")
        }
        val now = Calendar.getInstance()
        val day = if (now.get(Calendar.HOUR_OF_DAY) < 5) Planner.today(now) else Planner.today(now) % 7 + 1
        Planner.on(day).firstOrNull()?.let { parts.add("Your first class is ${Planner.line(it)}.") }
        val next = ctx.getSystemService(AlarmManager::class.java)?.nextAlarmClock
        if (next != null && next.triggerTime - System.currentTimeMillis() < 16 * 3_600_000L) {
            parts.add("Your alarm is at ${Planner.time(next.triggerTime)}. Sleep well!")
            return Reply(parts.joinToString(" "))
        }
        parts.add("There's no alarm set. What time should I wake you?")
        return Reply(parts.joinToString(" "), expectReply = true, pending = Pending.AlarmTime("Wake up"))
    }

    private fun briefing(ctx: Context): String {
        val parts = mutableListOf<String>()
        val now = Calendar.getInstance()
        if (!dryRun) {
            Prefs.lastBriefDay = now.get(Calendar.DAY_OF_YEAR)
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val old = Prefs.beforeNight.split("|").mapNotNull { it.toIntOrNull() }
            if (old.size == 3) {
                if (Settings.System.canWrite(ctx)) {
                    Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, old[1])
                    Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, old[0])
                }
                if (nm != null && nm.isNotificationPolicyAccessGranted) nm.setInterruptionFilter(old[2].coerceAtLeast(1))
                Prefs.beforeNight = ""
            }
        }
        parts.add(Persona.greeting().substringBefore("!") + "!")
        parts.add(status(ctx, "time").say)
        if (Net.isOnline(ctx)) runCatching { parts.add(Knowledge.weather(ctx, null)) }
        if (Planner.lessons.isNotEmpty()) {
            val minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
            val left = Planner.on(Planner.today(now)).filter { it.start > minute }
            parts.add(if (Planner.on(Planner.today(now)).isEmpty()) "No classes today." else if (left.isEmpty()) "No more classes today." else "${left.size} ${if (left.size == 1) "class" else "classes"} today, first is ${Planner.line(left.first())}.")
        }
        val soon = Planner.open().filter { it.at - now.timeInMillis < 3 * 86_400_000L }
        if (soon.isNotEmpty()) parts.add("Coming up: ${soon.take(3).joinToString(", ") { "${it.name} ${Planner.whenDue(it, now)}" }}.")
        val reminders = Reminders.upcoming().filter { it.at - now.timeInMillis < 18 * 3_600_000L }
        if (reminders.isNotEmpty()) parts.add("${reminders.size} reminder${if (reminders.size > 1) "s" else ""}, first is ${reminders[0].text}.")
        SkylaNotificationListener.instance?.let { l ->
            val missed = l.missedCalls().filter { it.isNotBlank() }
            if (missed.isNotEmpty()) parts.add("You missed a call from ${missed.distinct().take(3).joinToString(" and ")}.")
            val chats = l.chats().size
            if (chats > 0) parts.add("$chats unread WhatsApp ${if (chats == 1) "chat" else "chats"}.")
        }
        parts.add(status(ctx, "battery").say)
        return parts.joinToString(" ")
    }

    private fun routine(ctx: Context, name: String): Reply {
        return when (name) {
            "morning" -> Reply(briefing(ctx))
            "night" -> night(ctx)
            "focus" -> {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                val dnd = nm != null && nm.isNotificationPolicyAccessGranted
                if (dnd) nm!!.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                Reply(
                    (if (dnd) "Focus mode on! Notifications are hushed. " else "Focus mode! ") + "How long do you want to focus?",
                    expectReply = true,
                    pending = Pending.TimerLength()
                )
            }
            "driving" -> Reply("Driving mode! Eyes on the road, I've got the phone. Just say Skyla for calls, texts or directions.")
            else -> Reply(Persona.ack())
        }
    }

    private fun chat(cmd: Cmd.Chat): Reply = when (cmd.kind) {
        "greet" -> Reply(Persona.greeting())
        "howareyou" -> Reply(Persona.howAreYou())
        "thanks" -> Reply(Persona.thanks())
        "joke" -> Reply(Persona.joke())
        "whoareyou" -> Reply(Persona.whoAreYou())
        "capabilities" -> Reply(Persona.capabilities())
        "love" -> Reply(Persona.love())
        "bye" -> Reply(Persona.bye())
        "compliment" -> Reply(Persona.compliment())
        "creator" -> Reply(Persona.creator())
        "age" -> Reply(Persona.age())
        "sing" -> Reply(Persona.sing())
        "coin" -> Reply(if ((0..1).random() == 0) "It's heads!" else "It's tails!")
        "dice" -> Reply("You rolled a ${(1..6).random()}!")
        "random" -> {
            val nums = cmd.extra.split(",").mapNotNull { it.toIntOrNull() }
            val lo = if (nums.size >= 2) minOf(nums[0], nums[1]) else 1
            val hi = if (nums.size >= 2) maxOf(nums[0], nums[1]) else nums.firstOrNull() ?: 100
            Reply("How about ${(lo..hi).random()}?")
        }
        "bored" -> Reply(Persona.bored())
        "sad" -> Reply(Persona.sad())
        "tired" -> Reply(Persona.tired())
        "there" -> Reply("I'm right here! What do you need?", expectReply = true)
        "myname" -> Reply(if (Prefs.userName.isBlank()) "You haven't told me yet! Just say, my name is, and then your name." else "You're ${Prefs.userName}, obviously! My favorite human.")
        else -> Reply(Persona.greeting())
    }

    private fun control(ctx: Context, what: String): Reply = when (what) {
        "eco_on", "eco_off", "eco_auto" -> {
            Prefs.saverMode = if (what == "eco_on") "always" else what.removePrefix("eco_")
            com.skyla.assistant.service.SkylaService.send(ctx, com.skyla.assistant.service.SkylaService.ACTION_REFRESH)
            Reply(when (Prefs.saverMode) {
                "always" -> "Eco mode on. I'll only listen for my name while the screen is on."
                "off" -> "Eco mode off."
                else -> "Eco mode is automatic. It starts at 20 percent."
            })
        }
        "live" -> Reply(com.skyla.assistant.live.LiveTalk.problem(ctx).orEmpty())
        "wake_off" -> {
            Prefs.wakeEnabled = false
            Reply("Okay, I'll stop listening for my name. Tap my orb whenever you need me!")
        }
        "wake_on" -> {
            Prefs.wakeEnabled = true
            Reply("I'm back! Just say Skyla anytime.")
        }
        "quiet" -> {
            SkylaVoice.stop()
            Reply("")
        }
        "repeat" -> Reply(SkylaVoice.lastSpoken.ifBlank { "I haven't said anything yet!" })
        "wallpaper" -> Reply("Ooh, makeover time! Applying my wallpaper now.", post = {
            if (!dry("apply wallpaper")) thread { WallpaperMaker.apply(ctx) }
        })
        "settings", "voice" -> {
            start(ctx, Intent(ctx, SettingsActivity::class.java))
            Reply(if (what == "voice") "Pick a voice you love!" else "Here are my settings!")
        }
        "faster" -> {
            Prefs.voiceSpeed = (Prefs.voiceSpeed + 0.1f).coerceAtMost(1.6f)
            Reply("Okay, talking a little faster now!")
        }
        "slower" -> {
            Prefs.voiceSpeed = (Prefs.voiceSpeed - 0.1f).coerceAtLeast(0.7f)
            Reply("Sure, I'll slow it down.")
        }
        else -> Reply(Persona.ack())
    }

    fun alarmAt(ctx: Context, ct: ClockTime, label: String?): Reply = alarm(ctx, Cmd.Alarm(ct, null, label))
    fun timerFor(ctx: Context, seconds: Int?): Reply = timer(ctx, seconds)
}
