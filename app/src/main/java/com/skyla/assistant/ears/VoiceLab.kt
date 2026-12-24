package com.skyla.assistant.ears

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.skyla.assistant.core.SkylaLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.sqrt

object VoiceLab {
    const val RATE = 16_000
    const val FRAME = 480
    const val EXPORT = "Skyla-voice.zip"

    @Volatile var active = false

    enum class Ending { LISTENING, DONE, SILENT }

    class Endpoint {
        private var frames = 0
        private var floor = Float.MAX_VALUE
        private var voiced = 0
        private var quiet = 0
        var spoke = false
            private set

        private var loud = 0f
        private var burst = 0

        fun feed(rms: Float): Ending {
            if (rms < 0.0001f && floor == Float.MAX_VALUE) return Ending.LISTENING
            frames++
            floor = if (floor == Float.MAX_VALUE) rms else if (rms < floor) floor * 0.7f + rms * 0.3f else floor * 0.998f + rms * 0.002f
            loud = maxOf(rms, loud * 0.9995f)
            val gate = maxOf(0.006f, minOf(floor * 3f, 0.03f), if (spoke) loud * 0.2f else 0f)
            if (rms > gate) {
                voiced++
                burst++
                if (burst >= 4 || !spoke) quiet = 0 else quiet++
                if (voiced >= 6) spoke = true
            } else {
                quiet++
                burst = 0
                if (!spoke && quiet > 10) voiced = 0
            }
            val ms = frames * FRAME * 1000 / RATE
            return when {
                spoke && quiet * FRAME * 1000 / RATE >= 1000 -> Ending.DONE
                ms >= 11_000 -> if (spoke) Ending.DONE else Ending.SILENT
                !spoke && ms >= 7_000 -> Ending.SILENT
                else -> Ending.LISTENING
            }
        }
    }

    enum class Result { SAVED, SILENT, TOO_LOUD, STOPPED, NO_MIC }

    fun lines(ctx: Context): List<String> = ctx.assets.open("voice_lines.txt").bufferedReader().readLines().map { it.trim() }.filter { it.isNotEmpty() }

    private fun folder(ctx: Context) = File(ctx.noBackupFilesDir, "voicelab").apply { mkdirs() }

    private fun clip(ctx: Context, round: Int, index: Int) = File(folder(ctx), "r%d_%02d.wav".format(round, index + 1))

    fun has(ctx: Context, round: Int, index: Int) = clip(ctx, round, index).length() > 44

    fun count(ctx: Context, round: Int, total: Int) = (0 until total).count { has(ctx, round, it) }

    fun next(ctx: Context, round: Int, total: Int, from: Int = 0): Int? = (from until total).firstOrNull { !has(ctx, round, it) } ?: (0 until from.coerceAtMost(total)).firstOrNull { !has(ctx, round, it) }

    fun forget(ctx: Context) {
        folder(ctx).listFiles()?.forEach { it.delete() }
    }

    fun header(bytes: Int): ByteArray = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray())
        .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        .put("data".toByteArray()).putInt(bytes).array()

    fun record(ctx: Context, round: Int, index: Int, keepGoing: () -> Boolean, level: (Float) -> Unit): Result {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return Result.NO_MIC
        var mic: AudioRecord? = null
        return try {
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 4, 12_800))
            if (mic.state != AudioRecord.STATE_INITIALIZED) return Result.NO_MIC
            mic.startRecording()
            val endpoint = Endpoint()
            val out = ByteArrayOutputStream()
            val frame = ShortArray(FRAME)
            var clipped = 0
            while (keepGoing()) {
                var got = 0
                while (got < FRAME) {
                    val n = mic.read(frame, got, FRAME - got)
                    if (n <= 0) return Result.NO_MIC
                    got += n
                }
                var sum = 0.0
                val bytes = ByteBuffer.allocate(FRAME * 2).order(ByteOrder.LITTLE_ENDIAN)
                for (s in frame) {
                    sum += s.toDouble() * s
                    if (abs(s.toInt()) >= 32_700) clipped++
                    bytes.putShort(s)
                }
                out.write(bytes.array())
                val rms = (sqrt(sum / FRAME) / 32_768).toFloat()
                level(rms)
                when (endpoint.feed(rms)) {
                    Ending.LISTENING -> Unit
                    Ending.SILENT -> return Result.SILENT
                    Ending.DONE -> {
                        if (clipped > 400) return Result.TOO_LOUD
                        val data = out.toByteArray()
                        val target = clip(ctx, round, index)
                        val part = File(target.path + ".part")
                        part.outputStream().use {
                            it.write(header(data.size))
                            it.write(data)
                        }
                        return if (part.renameTo(target)) Result.SAVED else Result.NO_MIC
                    }
                }
            }
            Result.STOPPED
        } catch (t: Throwable) {
            SkylaLog.error("VOICELAB", t)
            Result.NO_MIC
        } finally {
            runCatching { mic?.stop() }
            mic?.release()
        }
    }

    fun pack(files: List<File>, lines: List<String>, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("lines.txt"))
            zip.write(lines.joinToString("\n").toByteArray())
            zip.closeEntry()
            for (f in files) {
                zip.putNextEntry(ZipEntry(f.name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    fun export(ctx: Context): Boolean = try {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) throw IOException("needs Android 10")
        val files = folder(ctx).listFiles { f -> f.name.endsWith(".wav") }.orEmpty().sortedBy { it.name }
        val store = ctx.contentResolver
        val uri = store.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, EXPORT)
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }) ?: throw IOException("no download folder")
        try {
            (store.openOutputStream(uri) ?: throw IOException("no output")).use { pack(files, lines(ctx), it) }
            true
        } catch (t: Throwable) {
            store.delete(uri, null, null)
            throw t
        }
    } catch (t: Throwable) {
        SkylaLog.error("VOICELAB", t)
        false
    }
}
