package com.skyla.assistant.voice

import android.content.Context
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

object ReadyVoice {
    private const val LIMIT = 60L * 1024 * 1024
    private val disk = Executors.newSingleThreadExecutor { r -> Thread(r, "skyla-voice-disk").apply { isDaemon = true; priority = Thread.MIN_PRIORITY } }
    @Volatile private var dir: File? = null

    fun open(context: Context) {
        if (dir == null) dir = File(context.filesDir, "ready_voice").apply { mkdirs() }
    }

    private val table = ShortArray(256) { i ->
        val v = (i and 127) / 127.0
        val s = ((256.0.pow(v) - 1) / 255 * 32767).toInt()
        (if (i >= 128) -s else s).toShort()
    }

    internal fun pack(pcm: ShortArray) = ByteArray(pcm.size) { i ->
        val x = pcm[i].toInt()
        val v = (ln(1 + 255 * abs(x) / 32768.0) / ln(256.0) * 127 + 0.5).toInt().coerceAtMost(127)
        (if (x < 0) v or 128 else v).toByte()
    }

    internal fun unpack(b: ByteArray) = ShortArray(b.size) { table[b[it].toInt() and 255] }

    internal fun name(voice: String, text: String): String =
        MessageDigest.getInstance("SHA-1").digest("$voice|$text".toByteArray()).joinToString("") { "%02x".format(it) }.take(24) + ".pcm"

    fun has(voice: String, text: String): Boolean = dir?.let { File(it, name(voice, text)).length() > 0 } == true

    fun read(voice: String, text: String): ShortArray? {
        val f = File(dir ?: return null, name(voice, text))
        return try {
            if (!f.exists()) return null
            val b = f.readBytes()
            f.setLastModified(System.currentTimeMillis())
            unpack(b)
        } catch (_: Throwable) {
            null
        }
    }

    fun write(voice: String, text: String, pcm: ShortArray) {
        val d = dir ?: return
        if (pcm.isEmpty()) return
        disk.execute {
            try {
                val f = File(d, name(voice, text))
                if (f.exists()) return@execute
                val tmp = File(d, f.name + ".tmp")
                tmp.writeBytes(pack(pcm))
                tmp.renameTo(f)
                trim(d)
            } catch (_: Throwable) {
            }
        }
    }

    internal fun trim(d: File, limit: Long = LIMIT) {
        val files = d.listFiles()?.filter { it.name.endsWith(".pcm") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= limit) return
        for (f in files.sortedBy { it.lastModified() }) {
            total -= f.length()
            f.delete()
            if (total <= limit * 8 / 10) break
        }
    }
}
