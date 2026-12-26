package com.skyla.assistant.brain

sealed class Cmd {
    data class OpenApp(val name: String) : Cmd()
    data class Call(val who: String) : Cmd() {
        var check = false
    }
    data class Sms(val who: String, val body: String?, val combined: Boolean = false) : Cmd()
    data class WhatsApp(val who: String, val body: String?, val combined: Boolean = false) : Cmd()
    object ReadSms : Cmd()
    data class Alarm(val time: ClockTime?, val inSeconds: Int?, val label: String?) : Cmd()
    object ShowAlarms : Cmd()
    data class Timer(val seconds: Int?) : Cmd()
    data class Reminder(val text: String?, val time: ClockTime?, val inSeconds: Int?) : Cmd()
    object ListReminders : Cmd()
    object CancelReminders : Cmd()
    data class CancelReminder(val text: String) : Cmd()
    data class Note(val text: String?) : Cmd()
    object ReadNotes : Cmd()
    object ClearNotes : Cmd()
    data class Flashlight(val on: Boolean?) : Cmd()
    data class Volume(val op: String, val value: Int? = null) : Cmd()
    data class Brightness(val op: String, val value: Int? = null) : Cmd()
    data class Toggle(val what: String, val on: Boolean?) : Cmd()
    data class Ringer(val mode: String) : Cmd()
    data class Media(val op: String) : Cmd()
    data class PlayMusic(val query: String) : Cmd()
    data class Status(val what: String) : Cmd()
    data class Global(val what: String) : Cmd()
    object ReadNotifications : Cmd()
    object ClearNotifications : Cmd()
    data class Click(val target: String) : Cmd()
    data class Scroll(val dir: String) : Cmd()
    data class TypeText(val text: String) : Cmd()
    object ReadScreen : Cmd()
    data class WebSearch(val query: String) : Cmd()
    data class YouTube(val query: String) : Cmd()
    data class Navigate(val place: String) : Cmd()
    data class Weather(val place: String?) : Cmd()
    data class WhoWhat(val query: String) : Cmd()
    data class Calculate(val expr: String) : Cmd()
    data class OpenSettings(val page: String) : Cmd()
    data class Camera(val selfie: Boolean, val video: Boolean = false) : Cmd()
    data class Routine(val name: String) : Cmd()
    data class Chat(val kind: String, val extra: String = "") : Cmd()
    data class SetName(val name: String) : Cmd()
    data class Control(val what: String) : Cmd()
    data class WaCall(val who: String, val video: Boolean) : Cmd() {
        var check = false
    }
    data class InApp(val app: String, val goal: String) : Cmd()
    data class PlanAdd(val text: String) : Cmd()
    data class PlanAsk(val what: String) : Cmd()
    data class PlanRemove(val text: String) : Cmd()
    data class RunRoutine(val name: String) : Cmd()
    data class Email(val who: String, val about: String?, val body: String?) : Cmd()
    data class Ride(val place: String?) : Cmd()
    data class ReadChats(val who: String?) : Cmd()
    data class ReplyChat(val who: String?, val body: String?) : Cmd()
    data class TeachName(val who: String?) : Cmd()
    data class Namaz(val what: String) : Cmd()
    data class Udhaar(val op: String, val who: String = "", val amount: Int = 0) : Cmd()
    data class Spend(val op: String, val what: String, val amount: Int = 0) : Cmd()
    data class PowerCut(val op: String, val from: Int = 0, val to: Int = 0) : Cmd()
    data class Medicine(val op: String, val name: String = "", val times: List<Int> = emptyList()) : Cmd()
    data class Fasting(val op: String, val lead: Int? = null) : Cmd()
    data class Cricket(val team: String) : Cmd()
    data class Study(val op: String) : Cmd()
    data class Mode(val name: String, val on: Boolean) : Cmd()
    data class Clip(val text: String) : Cmd()
    data class Guard(val op: String) : Cmd()
    data class Focus(val op: String, val until: Int = -1, val minutes: Int = 0, val part: String = "") : Cmd()
    data class Scam(val op: String) : Cmd()
    data class CallHelp(val on: Boolean) : Cmd()
    data class Bill(val op: String, val name: String = "") : Cmd()
    data class Party(val game: String) : Cmd()
    object AmmiReport : Cmd()
    object Madad : Cmd()
    object Cancel : Cmd()

    val desi: Boolean
        get() = this is Namaz || this is Udhaar || this is Spend || this is PowerCut || this is Medicine || this is Fasting || this is Cricket || this is Study || this is Mode || this is Clip || this === Madad ||
            this is Guard || this is Focus || this is Scam || this is CallHelp || this is Bill || this is Party || this === AmmiReport

    val conversational: Boolean
        get() = this is WhoWhat || (this is Chat && kind in setOf("sad", "bored", "tired", "love", "sing"))
}

data class Reply(
    val say: String,
    val expectReply: Boolean = false,
    val post: (() -> Unit)? = null,
    val pending: Pending? = null,
    val done: Boolean = false
)

sealed class DeleteTarget(val description: String) {
    object Notes : DeleteTarget("all your notes")
    object Reminders : DeleteTarget("all your reminders")
    object Notifications : DeleteTarget("all dismissible notifications")
    data class Lesson(val item: com.skyla.assistant.brain.Lesson) : DeleteTarget("${item.name} on ${Planner.dayName(item.day)}")
    data class Due(val item: com.skyla.assistant.brain.Due) : DeleteTarget(item.name)
    data class Reminder(val id: Int, val text: String) : DeleteTarget("the reminder to $text")
}

sealed class Pending {
    val created = System.currentTimeMillis()
    open val life = 45_000L
    fun expired() = System.currentTimeMillis() - created > life

    data class SmsBody(val name: String, val number: String) : Pending()
    data class SmsConfirm(val name: String, val number: String, val body: String) : Pending()
    data class WaBody(val name: String, val number: String) : Pending()
    data class WaConfirm(val name: String, val number: String, val body: String) : Pending()
    class CallWho : Pending()
    data class SmsWho(val body: String?) : Pending()
    data class WaWho(val body: String?) : Pending()
    data class AlarmTime(val label: String?) : Pending()
    class TimerLength : Pending()
    data class ReminderTime(val text: String) : Pending()
    data class ReminderText(val at: Long) : Pending()
    class NoteText : Pending()
    class AgentConfirm : Pending()
    data class OpenConfirm(val key: String, val label: String, val heard: String = "") : Pending()
    data class ShareConfirm(val endpoint: String, val cmd: Cmd.InApp) : Pending()
    data class DeleteConfirm(val target: DeleteTarget) : Pending()
    data class CallConfirm(val name: String, val number: String, val video: Boolean? = null, val heard: String = "") : Pending()
    data class MeantConfirm(val english: String, val heard: String) : Pending()
    data class ChatOffer(val key: String, val title: String, val rest: List<String>) : Pending() {
        override val life = 90_000L
    }
    data class ChatBody(val key: String, val title: String) : Pending()
    data class ChatConfirm(val key: String, val title: String, val body: String) : Pending()
    class PlanText : Pending()
    data class MedicineName(val times: List<Int>) : Pending()
    data class MedicineTimes(val name: String) : Pending()
    data class QuizAnswer(val cards: List<Quiz.Card>, val index: Int, val score: Int) : Pending() {
        override val life = 120_000L
    }
    data class FocusStop(val minutesLeft: Int) : Pending()
    class TeachWho : Pending()
    data class TeachSample(val name: String, val left: Int, val learned: Int) : Pending()
    data class ClickConfirm(val pkg: String, val label: String) : Pending()
    data class WaCallWho(val video: Boolean) : Pending()
    data class InAppBody(val app: String, val goal: String) : Pending()
    data class ContactPick(val action: String, val options: List<Pair<String, String>>, val body: String?, val heard: String = "") : Pending()
}
