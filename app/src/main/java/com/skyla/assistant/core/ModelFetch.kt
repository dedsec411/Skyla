package com.skyla.assistant.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

object ModelFetch {
    data class State(val running: Boolean = false, val pack: String = "", val done: Long = 0L, val total: Long = 0L, val note: String = "", val ready: Int = 0)

    val state = MutableStateFlow(State())
    @Volatile private var stop = false
    private class Halt(message: String) : Exception(message)

    private fun wifi(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val c = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    internal fun pull(url: String, to: File, size: Long, sha: String, open: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection }, check: () -> Unit, got: (Long) -> Unit) {
        if (to.exists() && to.length() == size && Models.sha(to) == sha) {
            got(size)
            return
        }
        if (to.length() > size || to.length() == size) to.delete()
        to.parentFile?.mkdirs()
        var have = to.length()
        got(have)
        if (have < size) {
            val c = open(url)
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("Accept-Encoding", "identity")
            if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
            try {
                val code = c.responseCode
                if (code == 200 && have > 0) {
                    to.delete()
                    got(-have)
                    have = 0
                } else if (code != 200 && code != 206) throw IOException("server said $code")
                c.inputStream.use { input ->
                    FileOutputStream(to, have > 0).use { out ->
                        val b = ByteArray(1 shl 16)
                        while (true) {
                            check()
                            val n = input.read(b)
                            if (n < 0) break
                            out.write(b, 0, n)
                            have += n
                            got(n.toLong())
                            if (have > size) throw IOException("too long")
                        }
                    }
                }
            } finally {
                c.disconnect()
            }
        }
        if (to.length() < size) throw IOException("cut short")
        if (Models.sha(to) != sha) {
            to.delete()
            got(-size)
            throw IOException("wrong file")
        }
    }

    internal fun join(from: List<File>, to: File) {
        to.parentFile?.mkdirs()
        to.delete()
        if (!from[0].renameTo(to)) from[0].copyTo(to, true).also { from[0].delete() }
        if (from.size == 1) return
        RandomAccessFile(to, "rw").use { out ->
            out.seek(out.length())
            val b = ByteArray(1 shl 16)
            for (f in from.drop(1)) {
                f.inputStream().use { i ->
                    while (true) {
                        val n = i.read(b)
                        if (n < 0) break
                        out.write(b, 0, n)
                    }
                }
                f.delete()
            }
        }
    }

    fun halt() {
        stop = true
    }

    fun start(context: Context, packs: List<String>, onData: Boolean, open: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection }, changed: () -> Unit = {}) {
        val ctx = context.applicationContext
        if (state.value.running) return
        val todo = packs.filterNot { Models.has(ctx, it) }
        if (todo.isEmpty()) return
        stop = false
        val total = todo.sumOf { Models.size(ctx, it) }
        state.value = State(true, todo.first(), 0L, total, "", state.value.ready)
        Thread({
            val lock = runCatching { ctx.getSystemService(android.os.PowerManager::class.java)?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "skyla:download")?.apply { setReferenceCounted(false); acquire(45 * 60_000L) } }.getOrNull()
            var done = 0L
            var shown = 0L
            fun check() {
                if (stop) throw Halt("Ruk gaya. Baad mein yahin se chalega.")
                if (!onData && !wifi(ctx)) throw Halt("Wi-Fi nahi mila. Wi-Fi aane par dobara dabayein.")
            }
            var note = ""
            try {
                val need = total + 200_000_000L
                if (ctx.noBackupFilesDir.usableSpace < need) throw Halt("Jagah kam hai. ${need / 1_000_000} MB khaali karein.")
                for (pack in todo) {
                    state.value = state.value.copy(pack = pack)
                    val parts = Models.parts(ctx, pack)
                    val dir = File(Models.home(ctx), "part")
                    val got = LinkedHashMap<String, MutableList<File>>()
                    for (p in parts) {
                        val f = File(dir, p.sha.take(20))
                        var tries = 0
                        while (true) try {
                            check()
                            pull(Models.url(ctx, p), f, p.size, p.sha, open, ::check) { n ->
                                done += n
                                val now = android.os.SystemClock.elapsedRealtime()
                                if (now - shown > 250) {
                                    shown = now
                                    state.value = state.value.copy(done = done)
                                }
                            }
                            break
                        } catch (e: IOException) {
                            done -= f.length()
                            if (++tries >= 5) throw e
                            Thread.sleep(1500L * tries)
                        }
                        got.getOrPut(p.target) { mutableListOf() }.add(f)
                    }
                    for ((target, files) in got) join(files, File(Models.home(ctx), target))
                    Models.done(ctx, pack)
                    SkylaLog.add("PACKS", "$pack ready")
                    state.value = state.value.copy(done = done, ready = state.value.ready + 1)
                    changed()
                }
                note = "Sab tayyar hai!"
            } catch (h: Halt) {
                note = h.message.orEmpty()
            } catch (t: Throwable) {
                SkylaLog.error("PACKS", t)
                note = "Download ruk gaya. Internet dekh kar dobara dabayein, wahin se chalega."
            } finally {
                runCatching { lock?.release() }
                state.value = state.value.copy(running = false, note = note)
            }
        }, "skyla-packs").start()
    }
}
