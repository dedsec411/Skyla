package com.skyla.assistant.actions

import com.skyla.assistant.brain.Quiz
import com.skyla.assistant.core.Prefs
import org.json.JSONArray
import org.json.JSONObject

object StudyBook {
    fun cards(): List<Quiz.Card> {
        val made = runCatching {
            val a = JSONArray(Prefs.studyCards)
            (0 until a.length()).map { a.getJSONObject(it) }.map { Quiz.Card(it.getString("q"), it.getString("a"), "") }
        }.getOrDefault(emptyList())
        return made.ifEmpty { Quiz.cards(Prefs.studyNotes, 40) }
    }

    fun keep(cards: List<Quiz.Card>) {
        Prefs.studyCards = JSONArray().apply { cards.forEach { put(JSONObject().put("q", it.ask).put("a", it.answer)) } }.toString()
    }

    fun notes(text: String) {
        if (text.trim() != Prefs.studyNotes.trim()) Prefs.studyCards = "[]"
        Prefs.studyNotes = text.take(30_000)
    }

    fun read(content: String): List<Quiz.Card> {
        val a = content.indexOf('[')
        val b = content.lastIndexOf(']')
        if (a < 0 || b <= a) return emptyList()
        return runCatching {
            val arr = JSONArray(content.substring(a, b + 1))
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { Quiz.Card(it.optString("q").trim(), it.optString("a").trim(), "") }.filter { it.ask.length > 5 && it.answer.isNotBlank() && it.answer.length < 60 }
        }.getOrDefault(emptyList())
    }
}
