package com.skyla.assistant.brain
import org.junit.Test
import java.io.File
class ZzReflexLab {
    private val apps = "whatsapp instagram facebook youtube snapchat tiktok telegram messenger chrome gmail maps camera gallery calculator settings spotify daraz easypaisa jazzcash capcut pubg netflix calendar clock contacts notes linkedin github discord".split(" ") + "play store"
    private fun app(n: String) = apps.maxOf { if (it.replace(" ", "") == n.replace(" ", "")) 1f else SoundMatch.name(n, it) }
    @Test fun sim() {
        val f = File("/tmp/sim.tsv"); if (!f.exists()) return
        Devanagari.load(File("src/main/assets/models/urdu_words.txt").readText())
        val by = LinkedHashMap<String, MutableList<List<String>>>(); f.readLines().map { it.split("\t") }.forEach { by.getOrPut(it[4]) { mutableListOf() }.add(it) }
        val times = mutableListOf<Double>(); var early = 0
        for ((file, rows) in by) { val lab = rows[0][0]; val want = Reflex.sure(lab, ::app); var hit: List<String>? = null; var c: Cmd? = null
            for (r in rows) if (r[1] != "#END") { c = Reflex.sure(Devanagari.roman(r[1]), ::app); if (c != null) { hit = r; break } }
            val held = if (file.endsWith("_0.wav")) "" else " (unheard take)"
            if (hit != null) { val same = c == want || c is Cmd.OpenApp && want is Cmd.OpenApp && SoundMatch.name(c.name, want.name) > .8f; if (same) times.add(hit[2].toDouble()); println("SIM ${if (same) "right" else "WRONG"} [$lab]$held $c at ${hit[2]}s, ear ${hit[3]} ms <${Devanagari.roman(hit[1])}>") }
            else if (want != null) println("SIM wait [$lab]$held <${rows.dropLast(1).lastOrNull()?.get(1)?.let { Devanagari.roman(it) }}>") }
        times.sort(); println("SIM count ${times.size} median ${times[times.size / 2]} worst ${times.last()} first ${times.first()}")
    }
    @Test fun grid() {
        val f = File("/tmp/tiny.tsv"); if (!f.exists()) return
        Devanagari.load(File("src/main/assets/models/urdu_words.txt").readText())
        val L = f.readLines().map { it.split("\t") }.map { Triple(it[0], it[1], Devanagari.roman(it[2])) }
        Reflex.least = 2f; Reflex.appLeast = 0.95f; val want = L.map { if (it.second == "-") null else Reflex.sure(it.second, ::app) }
        for (a in listOf(2f, .9f, .85f, .8f, .75f, .7f)) for (g in listOf(.06f, .12f, .18f)) for (p in listOf(.95f, .86f, .8f, .74f)) { if (a == 2f && g > .06f) continue; Reflex.least = a; Reflex.apart = g; Reflex.appLeast = p
            val r = HashMap<String, IntArray>(); L.forEachIndexed { i, x -> val got = Reflex.sure(x.third, ::app); val k = r.getOrPut(if (x.first == "me") "me" else if (x.first == "talk") "talk" else "voices") { IntArray(3) }; if (want[i] != null) k[0]++; if (got != null) { if (got == want[i] || got is Cmd.OpenApp && want[i] is Cmd.OpenApp && SoundMatch.name(got.name, (want[i] as Cmd.OpenApp).name) > .8f) k[1]++ else k[2]++ } }
            println("GRID near $a gap $g app $p " + r.map { (k, v) -> "$k ${v[1]}/${v[0]} wrong ${v[2]}" }) }
    }
    @Test fun lab() {
        val f = File("/tmp/tiny.tsv"); if (!f.exists()) return
        Devanagari.load(File("src/main/assets/models/urdu_words.txt").readText())
        val t = HashMap<String, IntArray>(); val bad = mutableListOf<String>(); val miss = mutableListOf<String>()
        for (l in f.readLines()) { val (w, lab, de) = l.split("\t"); val h = Devanagari.roman(de); val got = Reflex.sure(h, ::app); val want = if (lab == "-") null else Reflex.sure(lab, ::app)
            val r = t.getOrPut(w) { IntArray(5) }; r[0]++; if (want != null) r[1]++; if (got != null && got == want) r[2]++; if (got != null && got != want) { r[3]++; bad.add("$w [$lab] <$h> $got") }; if (want != null && got == null) { r[4]++; if (miss.size < 60) miss.add("$w [$lab] <$h>") } }
        println("LAB set: clips, fast commands, fast right, WRONG, waited"); t.forEach { (k, v) -> println("LAB $k ${v.toList()}") }; bad.take(40).forEach { println("LAB BAD $it") }; miss.forEach { println("LAB MISS $it") }
    }
}
