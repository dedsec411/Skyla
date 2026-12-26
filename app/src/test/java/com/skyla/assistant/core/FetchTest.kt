package com.skyla.assistant.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.ServerSocket
import java.nio.file.Files

class FetchTest {
    private val data = ByteArray(700_000) { (it * 31 + it / 257).toByte() }
    private val asked = java.util.concurrent.CopyOnWriteArrayList<String>()

    private fun serve(cutAt: Int = -1, ranges: Boolean = true, body: ByteArray = data, code: Int = 0): String {
        val s = ServerSocket(0)
        var first = true
        Thread {
            while (true) {
                val k = runCatching { s.accept() }.getOrNull() ?: break
                runCatching {
                    val r = k.getInputStream().bufferedReader()
                    var from = 0
                    while (true) {
                        val h = r.readLine() ?: break
                        if (h.isEmpty()) break
                        if (h.startsWith("Range", true)) from = h.substringAfter("bytes=").substringBefore("-").trim().toInt()
                    }
                    asked.add("from $from")
                    val at = if (ranges) from else 0
                    val o = k.getOutputStream()
                    o.write("HTTP/1.1 ${if (code > 0) code else if (at > 0) 206 else 200} X\r\nContent-Length: ${body.size - at}\r\nConnection: close\r\n\r\n".toByteArray())
                    val end = if (first && cutAt > 0) cutAt else body.size
                    first = false
                    o.write(body, at, end - at)
                    o.flush()
                }
                k.close()
            }
        }.apply { isDaemon = true }.start()
        return "http://127.0.0.1:${s.localPort}/x"
    }

    private fun dir() = Files.createTempDirectory("fetch").toFile()
    private fun sha(b: ByteArray) = File(dir(), "s").apply { writeBytes(b) }.let { Models.sha(it) }

    @Test fun resumesAfterACut() {
        val f = File(dir(), "a")
        val url = serve(cutAt = 300_000)
        var got = 0L
        var failed = false
        try {
            ModelFetch.pull(url, f, data.size.toLong(), sha(data), check = {}) { got += it }
        } catch (_: IOException) {
            failed = true
        }
        assertTrue(failed)
        assertTrue(f.length() in 1..300_000)
        got -= f.length()
        ModelFetch.pull(url, f, data.size.toLong(), sha(data), check = {}) { got += it }
        assertArrayEquals(data, f.readBytes())
        assertEquals(data.size.toLong(), got)
        assertTrue("$asked", asked.last() != "from 0")
        ModelFetch.pull("http://127.0.0.1:1/none", f, data.size.toLong(), sha(data), check = {}) { }
    }

    @Test fun startsOverWhenResumeIsNotSupported() {
        val f = File(dir(), "a").apply { writeBytes(data.copyOf(1000)) }
        ModelFetch.pull(serve(ranges = false), f, data.size.toLong(), sha(data), check = {}) { }
        assertArrayEquals(data, f.readBytes())
    }

    @Test fun neverKeepsAChangedFile() {
        for (bad in listOf(data.copyOf().also { it[500] = 1 }, ByteArray(data.size + 10))) {
            val f = File(dir(), "a")
            var failed = false
            try {
                ModelFetch.pull(serve(body = bad), f, data.size.toLong(), sha(data), check = {}) { }
            } catch (_: IOException) {
                failed = true
            }
            assertTrue(failed)
            assertFalse(f.exists() && Models.sha(f) == sha(data))
        }
        val g = File(dir(), "b")
        assertTrue(runCatching { ModelFetch.pull(serve(code = 404), g, data.size.toLong(), sha(data), check = {}) { } }.isFailure)
    }

    @Test fun joinsInOrder() {
        val d = dir()
        val parts = listOf(0 until 200_000, 200_000 until 500_000, 500_000 until data.size).mapIndexed { i, r -> File(d, "p$i").apply { writeBytes(data.copyOfRange(r.first, r.last + 1)) } }
        val out = File(d, "x/y/model.onnx")
        ModelFetch.join(parts, out)
        assertArrayEquals(data, out.readBytes())
        assertTrue(parts.none { it.exists() })
    }

    @Test fun packList() {
        val (base, parts) = Models.read(File("src/main/assets/models/packs.txt").readText())
        assertTrue(base, base.startsWith("https://raw.githubusercontent.com/dedsec411/Skyla/") && Regex("/[0-9a-f]{40}/$").containsMatchIn(base))
        assertEquals(setOf("urdu", "english", "voice", "lock"), parts.map { it.pack }.toSet())
        assertEquals(listOf("model.part00", "model.part01", "model.part02"), parts.filter { it.target == "models/urdu/model.onnx" }.map { File(it.source).name })
        for (p in parts) assertTrue(p.source, p.sha.length == 64 && p.size > 0)
    }
}
