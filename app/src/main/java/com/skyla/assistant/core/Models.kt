package com.skyla.assistant.core

import android.content.Context
import android.content.res.AssetManager
import java.io.File
import java.security.MessageDigest

object Models {
    const val URDU = "urdu"
    const val ENGLISH = "english"
    const val VOICE = "voice"
    const val LOCK = "lock"

    class Part(val pack: String, val target: String, val source: String, val size: Long, val sha: String)
    class From(val assets: AssetManager?, private val root: String) {
        fun at(path: String) = root + path
    }

    @Volatile private var base = ""
    @Volatile private var parts: List<Part> = emptyList()
    private val inside = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    internal fun read(text: String): Pair<String, List<Part>> {
        val l = text.lines().filter { it.isNotBlank() }
        return l.first() to l.drop(1).map { it.split("\t") }.filter { it.size == 5 }.map { Part(it[0], it[1], it[2], it[3].toLong(), it[4]) }
    }

    @Synchronized private fun load(ctx: Context) {
        if (parts.isNotEmpty()) return
        val (b, p) = read(ctx.assets.open("models/packs.txt").bufferedReader().readText())
        base = b
        parts = p
    }

    fun parts(ctx: Context, pack: String): List<Part> {
        load(ctx)
        return parts.filter { it.pack == pack }
    }

    fun url(ctx: Context, p: Part): String {
        load(ctx)
        return base + p.source
    }

    fun home(ctx: Context) = File(ctx.noBackupFilesDir, "packs")
    fun size(ctx: Context, pack: String) = parts(ctx, pack).sumOf { it.size }

    fun bundled(ctx: Context, pack: String): Boolean = inside.getOrPut(pack) {
        parts(ctx, pack).map { it.target }.distinct().all { p -> runCatching { ctx.assets.open(p).close() }.isSuccess }
    }

    private fun mark(ctx: Context, pack: String) = File(home(ctx), "$pack.ok")
    internal fun stamp(p: List<Part>) = p.joinToString("\n") { it.sha }

    fun fetched(ctx: Context, pack: String): Boolean = runCatching { mark(ctx, pack).readText() == stamp(parts(ctx, pack)) }.getOrDefault(false)
    fun has(ctx: Context, pack: String) = bundled(ctx, pack) || fetched(ctx, pack)
    fun done(ctx: Context, pack: String) = mark(ctx, pack).writeText(stamp(parts(ctx, pack)))

    fun from(ctx: Context, pack: String): From? = when {
        bundled(ctx, pack) -> From(ctx.assets, "")
        fetched(ctx, pack) -> From(null, home(ctx).absolutePath + "/")
        else -> null
    }

    fun missing(ctx: Context): List<String> = listOf(URDU, ENGLISH, VOICE, LOCK).filterNot { has(ctx, it) }
    fun small(ctx: Context) = listOf(URDU, ENGLISH, VOICE, LOCK).any { !bundled(ctx, it) }

    fun sha(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i ->
            val b = ByteArray(1 shl 16)
            while (true) {
                val n = i.read(b)
                if (n < 0) break
                d.update(b, 0, n)
            }
        }
        return d.digest().joinToString("") { "%02x".format(it) }
    }
}
