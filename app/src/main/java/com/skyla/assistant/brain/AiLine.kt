package com.skyla.assistant.brain

import com.skyla.assistant.core.Net
import java.net.HttpURLConnection
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

internal class AiShape {
    data class Form(val effort: String?, val json: Boolean)

    private val efforts = ConcurrentHashMap<String, Int>()
    private val plain = ConcurrentHashMap.newKeySet<String>()

    fun form(endpoint: String, model: String): Form {
        val tag = "$endpoint|$model"
        return Form(levels(endpoint, model).getOrNull(efforts[tag] ?: 0), tag !in plain)
    }

    fun refused(endpoint: String, model: String, was: Form, why: String): Boolean {
        val tag = "$endpoint|$model"
        val text = why.lowercase()
        val aboutThinking = "reason" in text || "think" in text || "effort" in text
        if (was.effort != null && (aboutThinking || !was.json)) {
            efforts[tag] = levels(endpoint, model).indexOf(was.effort) + 1
            return true
        }
        if (was.json) {
            plain.add(tag)
            return true
        }
        return false
    }

    companion object {
        const val GOOGLE = "generativelanguage.googleapis.com"
        const val QUICK = "gemini-flash-lite-latest"

        fun levels(endpoint: String, model: String): List<String> = when {
            GOOGLE !in endpoint -> emptyList()
            "lite" in model -> listOf("minimal", "low")
            else -> listOf("low")
        }

        fun backup(endpoint: String, model: String): String? = QUICK.takeIf { GOOGLE in endpoint && "lite" !in model }
    }
}

internal class AiLine(private val shape: AiShape) {
    fun post(
        endpoint: String, model: String, headers: Map<String, String>, deadline: Long, allowed: () -> Boolean,
        opened: (HttpURLConnection) -> Unit = {}, body: (AiShape.Form) -> String
    ): String? {
        while (true) {
            if (!allowed()) return null
            val form = shape.form(endpoint, model)
            val left = deadline - System.currentTimeMillis()
            if (left < 300) throw java.net.SocketTimeoutException("out of time")
            try {
                return Net.postJson(endpoint.trimEnd('/') + "/chat/completions", body(form), headers, left.toInt(), opened)
            } catch (e: Net.HttpError) {
                if (e.code != 400 && e.code != 422 || !shape.refused(endpoint, model, form, e.body)) throw e
            }
        }
    }
}

internal object AiRace {
    class Won<T>(val value: T, val runner: Int)

    fun <T : Any> run(first: () -> T?, second: (() -> T?)?, waitMs: Long, totalMs: Long, alive: () -> Boolean): Won<T>? {
        val end = System.currentTimeMillis() + totalMs
        val results = LinkedBlockingQueue<Pair<Int, Result<T?>>>()
        fun go(id: Int, job: () -> T?) = Thread({ results.add(id to runCatching(job)) }, "skyla-ai-$id").start()
        go(0, first)
        var running = 1
        var backup = second
        var error: Throwable? = null
        val turn = System.currentTimeMillis() + waitMs
        while (alive()) {
            val now = System.currentTimeMillis()
            if (now >= end) break
            if (backup != null && (now >= turn || running == 0)) {
                go(1, backup)
                backup = null
                running++
            }
            if (running == 0) break
            val nap = minOf(end - now, if (backup != null) turn - now else 150L, 150L).coerceAtLeast(1L)
            val (id, r) = results.poll(nap, TimeUnit.MILLISECONDS) ?: continue
            running--
            val v = r.getOrNull()
            if (v != null) return Won(v, id)
            r.exceptionOrNull()?.let { if (error == null || id == 0) error = it }
        }
        if (!alive()) return null
        throw error ?: java.net.SocketTimeoutException("no answer in $totalMs ms")
    }
}
