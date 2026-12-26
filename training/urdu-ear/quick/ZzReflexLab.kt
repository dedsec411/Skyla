package com.skyla.assistant.brain
import org.junit.Test
import java.io.File
class ZzReflexLab {
    private val apps = "whatsapp instagram facebook youtube snapchat tiktok telegram messenger chrome gmail maps camera gallery calculator settings spotify daraz easypaisa jazzcash capcut pubg netflix calendar clock contacts notes linkedin github discord".split(" ") + "play store"
    private fun app(n: String) = apps.maxOf { if (it.replace(" ", "") == n.replace(" ", "")) 1f else SoundMatch.name(n, it) }
    @Test fun lab() {
        val f = File("/tmp/tiny.tsv"); if (!f.exists()) return
        Devanagari.load(File("src/main/assets/models/urdu_words.txt").readText())
        val t = HashMap<String, IntArray>(); val bad = mutableListOf<String>(); val miss = mutableListOf<String>()
        for (l in f.readLines()) { val (w, lab, de) = l.split("\t"); val h = Devanagari.roman(de); val got = Reflex.sure(h, ::app); val want = if (lab == "-") null else Reflex.sure(lab, ::app)
            val r = t.getOrPut(w) { IntArray(5) }; r[0]++; if (want != null) r[1]++; if (got != null && got == want) r[2]++; if (got != null && got != want) { r[3]++; bad.add("$w [$lab] <$h> $got") }; if (want != null && got == null) { r[4]++; if (miss.size < 60) miss.add("$w [$lab] <$h>") } }
        println("LAB set: clips, fast commands, fast right, WRONG, waited"); t.forEach { (k, v) -> println("LAB $k ${v.toList()}") }; bad.take(40).forEach { println("LAB BAD $it") }; miss.forEach { println("LAB MISS $it") }
    }
}
