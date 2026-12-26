package com.skyla.assistant.brain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.util.Calendar
import java.util.TimeZone
import kotlin.random.Random

class SixTest {
    private fun cmd(s: String) = CommandParser.parse(CommandParser.clean(s))
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, min, 0) }

    @Before fun reset() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Karachi"))
        Bills.load("") {}
        UrduSay.load(File("src/main/assets/say_ur.txt").readText(), File("src/main/assets/roman_urdu.tsv").readText())
        Party.load(File("src/main/assets/party.txt").readText())
    }

    @Test fun findAndGuard() {
        for (s in listOf("kahan ho", "Skyla kahan ho?", "tum kahan ho", "mera phone kahan hai", "phone nahi mil raha", "where is my phone", "find my phone", "Skyla, kahan ho tum", "awaz do")) assertEquals(s, Cmd.Guard("find"), cmd(s))
        for (s in listOf("pehra do", "pehra dena", "phone ka pehra do", "guard my phone", "chor alarm lagao", "phone par nazar rakho", "pehra shuru karo")) assertEquals(s, Cmd.Guard("arm"), cmd(s))
        for (s in listOf("pehra khatam", "pehra band karo", "guard mode off", "stop guarding my phone")) assertEquals(s, Cmd.Guard("off"), cmd(s))
        for (s in listOf("ali kahan hai", "where is lahore", "ammi kahan hain", "phone band karo", "security guard ka number", "nazar kya hoti hai", "awaz kam karo", "awaz barhao")) assertFalse(s, cmd(s) is Cmd.Guard)
        assertTrue(CommandPolicy.allowedWhileLocked(Cmd.Guard("find")))
        assertTrue(CommandPolicy.allowedWhileLocked(Cmd.Guard("arm")))
        assertFalse(CommandPolicy.allowedWhileLocked(Cmd.Guard("off")))
        for (c in listOf(Cmd.AmmiReport, Cmd.Party(""), Cmd.Bill("list"), Cmd.Scam("off"), Cmd.CallHelp(true), Cmd.Focus("stop"), Cmd.Focus("start"), Cmd.Namaz("hush_off"))) assertFalse("$c", CommandPolicy.allowedWhileLocked(c))
    }

    @Test fun motion() {
        val r = Random(3)
        fun still(s: Pehra.Sense, n: Int, x: Float = 0f, y: Float = 0f, z: Float = 9.8f) = (0 until n).any { s.offer(x + r.nextFloat() * 0.12f, y + r.nextFloat() * 0.12f, z + r.nextFloat() * 0.12f) }
        val s = Pehra.Sense()
        assertFalse("lying still for five minutes", still(s, 1500))
        assertFalse("one knock on the table", s.offer(0.4f, 0.3f, 13.5f) || still(s, 20))
        var hit = false
        for (i in 0 until 12) hit = hit || s.offer(0f, 9.8f * kotlin.math.sin(i * 0.09f), 9.8f * kotlin.math.cos(i * 0.09f))
        assertTrue("picked up and tilted", hit)
        val g = Pehra.Sense()
        still(g, 30)
        hit = false
        for (i in 0 until 6) hit = hit || g.offer(if (i % 2 == 0) 4f else -4f, 1f, 9.8f)
        assertTrue("shaken flat", hit)
    }

    @Test fun hush() {
        for (s in listOf("namaz ke waqt silent karo", "namaz ke waqt phone silent kar dena", "jamaat ke waqt phone silent karo", "namaz silent on", "auto namaz silent")) assertEquals(s, Cmd.Namaz("hush_on"), cmd(s))
        for (s in listOf("namaz silent off", "namaz silent band karo", "namaz ke waqt silent band karo")) assertEquals(s, Cmd.Namaz("hush_off"), cmd(s))
        assertTrue(cmd("phone silent karo") !is Cmd.Namaz)
        val friday = at(2027, 1, 1, 9, 0)
        val w = Hush.windows(34.0151, 71.5249, friday, Hush.read(""), 20, true)
        val zuhr = w.first { it.name == "Zuhr" }
        assertEquals(60, ((zuhr.to - zuhr.from) / 60_000L).toInt())
        val asr = w.first { it.name == "Asr" }
        assertEquals(20, ((asr.to - asr.from) / 60_000L).toInt())
        assertEquals("Zuhr", Hush.inside(w, zuhr.from + 60_000L)?.name)
        assertNull(Hush.inside(w, zuhr.from - 60_000L))
        assertEquals(zuhr.from, Hush.edge(w, zuhr.from - 60_000L))
        assertEquals(zuhr.to, Hush.edge(w, zuhr.from + 1))
        assertTrue(Hush.windows(34.0151, 71.5249, friday, Hush.read("Asr=-1"), 20, true).none { it.name == "Asr" })
        val night = at(2027, 1, 2, 0, 5)
        assertTrue("an Isha window past midnight still counts", Hush.inside(Hush.windows(34.0151, 71.5249, night, Hush.read("Isha=180") + ("Isha" to 310), 60, true), night.timeInMillis) != null)
        assertEquals(Hush.read(""), Hush.read(Hush.write(Hush.usual)))
    }

    @Test fun focusTalk() {
        val now = at(2026, 12, 26, 17, 30)
        fun end(s: String): String {
            val c = cmd(s) as Cmd.Focus
            assertEquals(s, "start", c.op)
            val e = Calendar.getInstance().apply { timeInMillis = Focus.end(c, now) }
            return "%d %02d:%02d".format(e.get(Calendar.DAY_OF_MONTH), e.get(Calendar.HOUR_OF_DAY), e.get(Calendar.MINUTE))
        }
        assertEquals("26 20:00", end("8 baje tak parhna hai"))
        assertEquals("26 20:00", end("mujhe aath baje tak parhna hai"))
        assertEquals("26 21:30", end("sarhe nau baje tak parhai karni hai"))
        assertEquals("26 22:00", end("raat 10 baje tak parhna hai"))
        assertEquals("27 06:00", end("subah 6 baje tak parhna hai"))
        assertEquals("26 19:30", end("2 ghante parhna hai"))
        assertEquals("26 19:30", end("do ghante parhna hai"))
        assertEquals("26 18:15", end("45 minute parhna hai"))
        assertEquals("26 19:00", end("dedh ghanta parhna hai"))
        assertEquals("26 18:15", end("focus mode on"))
        assertEquals("26 20:00", end("study until 8 pm"))
        assertEquals("26 18:30", end("focus for one hour"))
        assertEquals(Cmd.Focus("break", minutes = 5), cmd("5 minute ka break chahiye"))
        assertEquals(Cmd.Focus("break", minutes = 5), cmd("break chahiye"))
        assertEquals(Cmd.Focus("break", minutes = 10), cmd("give me a 10 minute break"))
        for (s in listOf("parhai khatam", "focus mode off", "stop studying", "parhai band karo")) assertEquals(s, Cmd.Focus("stop"), cmd(s))
        for (s in listOf("parhai kitni baqi hai", "kitni parhai baqi hai")) assertEquals(s, Cmd.Focus("left"), cmd(s))
        for (s in listOf("8 baje ka alarm lagao", "2 ghante ka timer lagao", "bijli do baje se chaar baje tak jati hai", "agli class kab hai", "do baje tak kya hua")) assertFalse(s, cmd(s) is Cmd.Focus)
        for (p in listOf("com.instagram.android", "com.zhiliaoapp.musically", "com.google.android.youtube", "com.tencent.ig")) assertTrue(p, Focus.tempts(p, false))
        for (p in listOf("com.samsung.android.dialer", "com.google.android.dialer", "com.whatsapp", "com.samsung.android.messaging", "com.android.settings", "com.sec.android.app.clockpackage", "com.skyla.assistant")) assertFalse(p, Focus.tempts(p, false))
        for (p in listOf("com.samsung.android.dialer", "com.android.settings", "com.sec.android.app.launcher", "com.skyla.assistant")) assertFalse(p, Focus.mayBlock(p))
    }

    @Test fun callAnswers() {
        for (s in listOf("haan", "haan utha lo", "ji uthao", "yes", "pick it up", "haan ji")) assertEquals(s, CallTalk.Answer.YES, CallTalk.decide(s))
        for (s in listOf("nahi", "nahi mat uthao", "kaat do", "no", "don't pick up", "abhi nahi", "baad mein", "reject karo", "cut")) assertEquals(s, CallTalk.Answer.NO, CallTalk.decide(s))
        for (s in listOf("", "kaun hai", "ammi khana de do", "acha main keh raha tha ke kal ham log bazaar jayein ge aur wapas aayein ge")) assertEquals(s, CallTalk.Answer.UNSURE, CallTalk.decide(s))
        assertEquals("An unknown number", CallTalk.caller("+92 300 1234567"))
        assertEquals("Ammi", CallTalk.caller("Ammi ❤"))
        assertEquals(Cmd.CallHelp(true), cmd("hands free calls on"))
        assertEquals(Cmd.CallHelp(false), cmd("hands free calls off"))
    }

    private fun lines(name: String) = File("src/test/resources/$name").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.substringBefore("|").trim() to it.substringAfter("|").trim() }

    @Test fun scams() {
        val bad = lines("scams.txt")
        val good = lines("normal.txt")
        val missed = bad.filterNot { Fraud.check(it.first, it.second).bad }
        val wrong = good.filter { Fraud.check(it.first, it.second).bad }
        println("SCAMS caught ${bad.size - missed.size} of ${bad.size}, false alarms ${wrong.size} of ${good.size}")
        for (m in missed) println("MISSED ${Fraud.check(m.first, m.second)} $m")
        for (m in wrong) println("WRONG ${Fraud.check(m.first, m.second)} $m")
        assertTrue("caught ${bad.size - missed.size} of ${bad.size}", missed.size * 20 <= bad.size)
        assertEquals(emptyList<Any>(), wrong)
        assertTrue(Fraud.isCode("Your OTP is 482913. Do not share it."))
        assertFalse(Fraud.isCode("Kal 2 baje milte hain"))
        for (s in listOf("ye message fraud hai", "is this a scam", "ye fraud to nahi", "fraud check karo")) assertEquals(s, Cmd.Scam("check"), cmd(s))
        assertEquals(Cmd.Scam("on"), cmd("fraud guard on"))
        assertEquals(Cmd.Scam("off"), cmd("fraud guard off"))
    }

    @Test fun freshMessages() {
        var missed = 0
        var wrong = 0
        for (n in listOf("2", "3", "4")) fresh(n).let { (m, w) ->
            missed += m
            wrong += w
        }
        assertTrue("missed $missed", missed <= 4)
        assertEquals(0, wrong)
    }

    private fun fresh(n: String): Pair<Int, Int> {
        val bad = lines("scams$n.txt")
        val good = lines("normal$n.txt")
        val missed = bad.filterNot { Fraud.check(it.first, it.second).bad }
        val wrong = good.filter { Fraud.check(it.first, it.second).bad }
        println("FRESH $n caught ${bad.size - missed.size} of ${bad.size}, false alarms ${wrong.size} of ${good.size}")
        for (m in missed) println("MISSED ${Fraud.check(m.first, m.second)} $m")
        for (m in wrong) println("WRONG ${Fraud.check(m.first, m.second)} $m")
        return missed.size to wrong.size
    }

    private fun box(t: String, x: Int, y: Int) = Timetable.Box(t, x, y, x + t.length * 14, y + 28)

    @Test fun billPhotos() {
        val today = LocalDate.of(2026, 12, 26)
        val pesco = listOf(
            box("PESHAWAR ELECTRIC SUPPLY COMPANY", 200, 20), box("ELECTRICITY CONSUMER BILL", 240, 60), box("CONNECTION DATE", 20, 110), box("BILL MONTH", 300, 110), box("READING DATE", 480, 110), box("ISSUE DATE", 700, 110), box("DUE DATE", 900, 110),
            box("12 MAR 19", 20, 145), box("DEC 26", 300, 145), box("10 DEC 26", 480, 145), box("18 DEC 26", 700, 145), box("04 JAN 27", 900, 145),
            box("REFERENCE NO", 20, 200), box("14 26111 0123456 U", 20, 235), box("UNITS CONSUMED", 20, 300), box("212", 320, 300), box("GST", 20, 340), box("1,204", 320, 340),
            box("PAYABLE WITHIN DUE DATE", 20, 500), box("8,456", 420, 502), box("L.P. SURCHARGE", 20, 540), box("676", 420, 542), box("PAYABLE AFTER DUE DATE", 20, 580), box("9,132", 420, 582)
        )
        assertEquals(Bills.Found("Bijli (PESCO)", 8456, LocalDate.of(2027, 1, 4), 9132), Bills.read(pesco, today))
        val gas = listOf(box("SUI NORTHERN GAS PIPELINES LIMITED", 100, 10), box("Due Date: 09-01-2027", 600, 60), box("Issue Date: 22-12-2026", 600, 95), box("Amount Payable within Due Date", 40, 300), box("Rs. 1,340", 640, 300), box("Amount Payable after Due Date", 40, 340), box("Rs. 1,420", 640, 340))
        assertEquals(Bills.Found("Gas (SNGPL)", 1340, LocalDate.of(2027, 1, 9), 1420), Bills.read(gas, today))
        val ptcl = listOf(box("PTCL", 40, 10), box("Total Payable", 40, 200), box("3,150", 40, 240), box("Due Date", 400, 200), box("15 Jan, 2027", 400, 240), box("Phone 0915812345", 700, 10))
        assertEquals(Bills.Found("Internet (PTCL)", 3150, LocalDate.of(2027, 1, 15), 0), Bills.read(ptcl, today))
        val fee = listOf(box("FEE CHALLAN", 200, 10), box("Last Date: 10 January 2027", 40, 80), box("Tuition Fee 145,000", 40, 140), box("Total Amount 152,300", 40, 200))
        assertEquals(Bills.Found("Fees", 152300, LocalDate.of(2027, 1, 10), 0), Bills.read(fee, today))
        val junk = Bills.read(listOf(box("Hello world", 0, 0)), today)
        assertEquals(0, junk.amount)
        assertNull(junk.due)
        assertEquals(LocalDate.of(2027, 1, 15), Bills.date("15/01/2027"))
        assertNull(Bills.date("40/13/2027"))
    }

    @Test fun billReminders() {
        val now = at(2026, 12, 26, 12, 0)
        val b = Bills.add("Bijli (PESCO)", 8456, LocalDate.of(2027, 1, 4), 9132)
        assertEquals(listOf("Your Bijli bill is due in two days, 8456 rupees.", "Today is the last day for your Bijli bill, 8456 rupees."), Bills.alerts(now).sortedBy { it.at }.map { it.text })
        assertEquals(b, Bills.find("light"))
        assertEquals(b, Bills.find("electricity"))
        assertNull(Bills.find("gas"))
        assertEquals(Cmd.Bill("paid", "bijli"), cmd("bijli ka bill de diya"))
        assertEquals(Cmd.Bill("paid"), cmd("bill jama kar diya"))
        assertEquals(Cmd.Bill("list", "bijli"), cmd("bijli ka bill kab hai"))
        assertEquals(Cmd.Bill("list"), cmd("kaun se bill baqi hain"))
        assertEquals(Cmd.Bill("scan"), cmd("bill scan karo"))
        assertEquals(Cmd.Bill("scan"), cmd("scan my bill"))
        for (s in listOf("who is bill gates", "bilal ko call karo", "bijli kab jayegi")) assertFalse(s, cmd(s) is Cmd.Bill)
        Bills.pay(b)
        assertTrue(Bills.alerts(now).isEmpty())
        var saved = ""
        Bills.load("") { saved = it }
        Bills.add("Gas", 1340, LocalDate.now().plusDays(5), 0)
        Bills.load(saved) {}
        assertEquals("Gas", Bills.open().single().name)
    }

    @Test fun ammiReport() {
        for (s in listOf("ammi report", "ammi ki report", "ammi report dikhao", "maine kitna phone chalaya", "screen time", "roast me")) assertEquals(s, Cmd.AmmiReport, cmd(s))
        for (s in listOf("ammi ko call karo", "weather report", "ammi mode on")) assertFalse(s, cmd(s) === Cmd.AmmiReport)
        val now = at(2026, 12, 26, 22, 0)
        val start = Ammi.midnight(now) - 6 * Ammi.DAY
        val h = 3_600_000L
        val ev = mutableListOf<Ammi.Ev>()
        for (d in 0..5) {
            val m = start + d * Ammi.DAY
            ev += Ammi.Ev("x", m + 9 * h, Ammi.UNLOCK)
            ev += Ammi.Ev("com.instagram.android", m + 10 * h, Ammi.OPEN)
            ev += Ammi.Ev("com.tencent.ig", m + 12 * h, Ammi.OPEN)
            ev += Ammi.Ev("com.instagram.android", m + 12 * h + 1, Ammi.CLOSE)
            ev += Ammi.Ev("com.tencent.ig", m + 13 * h, Ammi.CLOSE)
            ev += Ammi.Ev("launcher", m + 13 * h, Ammi.OPEN)
            ev += Ammi.Ev("x", m + 14 * h, Ammi.SCREEN_OFF)
        }
        ev += Ammi.Ev("com.google.android.youtube", start + 3 * Ammi.DAY - h, Ammi.OPEN)
        ev += Ammi.Ev("com.google.android.youtube", start + 3 * Ammi.DAY + 2 * h, Ammi.CLOSE)
        val d = Ammi.digest(ev, start, now.timeInMillis) { it == "launcher" }
        assertEquals(listOf("com.instagram.android" to 12 * h, "com.tencent.ig" to 6 * h, "com.google.android.youtube" to 3 * h), d.apps)
        assertEquals(21 * h, d.total)
        assertEquals(2 * h, d.late)
        assertEquals(6, d.unlocks)
        assertEquals(listOf(3 * h, 3 * h, 4 * h, 5 * h, 3 * h, 3 * h, 0L), d.days)
        assertEquals(7, d.covered)
        val c = Ammi.card("Wasiq", d, { mapOf("com.instagram.android" to "Instagram", "com.tencent.ig" to "PUBG MOBILE", "com.google.android.youtube" to "YouTube")[it] ?: it }, 52)
        assertEquals("B", c.grade)
        assertEquals(3, c.rows.size)
        assertEquals(c.rows.size, c.rows.map { it.remark }.distinct().size)
        println("SPEECH ${c.speech}")
        assertTrue(c.speech, c.speech.startsWith("Wasiq beta, suno! Is hafte tum ne 21 ghante phone chalaya."))
        assertEquals(2, Ammi.digest(listOf(Ammi.Ev("a", now.timeInMillis - 26 * h, Ammi.OPEN), Ammi.Ev("a", now.timeInMillis - 25 * h, Ammi.CLOSE)), start, now.timeInMillis).covered)
    }

    @Test fun party() {
        for ((s, g) in listOf("party mode" to "", "truth or dare khelte hain" to "truth", "sach ya himmat" to "truth", "bait bazi khelte hain" to "bait", "roast battle" to "roast", "team quiz shuru karo" to "quiz")) assertEquals(s, Cmd.Party(g), cmd(s))
        assertFalse(cmd("quiz me") is Cmd.Party)
        assertTrue(Party.truths.size >= 30 && Party.dares.size >= 30 && Party.quiz.size >= 50 && Party.roasts.size >= 30)
        assertTrue(Party.roasts.all { "{a}" in it })
        for (l in listOf(Party.truths, Party.dares, Party.roasts, Party.quiz.map { it.q })) assertEquals(l.size, l.distinct().size)
        val d = Party.Deck(listOf(1, 2, 3), Random(1))
        assertEquals(setOf(1, 2, 3), setOf(d.next(), d.next(), d.next()))
        assertNotNull(d.next())
    }

    @Test fun everyNewLineHasUrdu() {
        val said = listOf(
            "I'm right here! Follow the sound.", "Someone moved your phone 2 times while you were away.", "Someone moved your phone 1 time while you were away.",
            "Okay, I'll quiet your phone at jamaat time and turn the sound back on after 20 minutes. Set your mosque's times in my settings.",
            "Study mode is on till 8:30 PM. Touch Instagram and I'll know!", "Study mode is off. You studied for 45 minutes. I caught you 3 times.", "Study time is over! You studied for 45 minutes. You never opened a blocked app. I'm proud of you!",
            "Really? 12 minutes are left. Should I stop?", "Okay, 5 minutes only. I'm watching the clock!", "Ammi is calling. Should I pick up?", "An unknown number is calling. Should I pick up?", "Yes or no?",
            "Your Bijli bill is due tomorrow, 8456 rupees.", "Your Gas bill is due on Friday, 900 rupees. Your Bijli bill was due 3 days ago, 8456 rupees.", "Your Fees bill is due on 15 January, 900 rupees.", "Today is the last day for your Bijli bill, 8456 rupees.",
            "Good! I marked the Bijli bill as paid.", "Your Ammi report is ready.", "Party time! Add your names and pick a game."
        ) + Fraud.Kind.entries.map { "Careful! A new message looks like a scam. ${it.why}" } + Focus.scolds
        for (s in said) {
            val l = UrduSay.line(s)
            assertNotNull(s, l)
            println("LINE ${l!!.roman}")
            assertFalse(s + " -> " + l.roman, Regex("\\b(the|your|you|and|is|are|was|for|times|minutes)\\b").containsMatchIn(l.roman))
        }
    }

    @Test fun asTheUrduEarWritesIt() {
        Devanagari.load(File("src/main/assets/models/urdu_words.txt").readText())
        val want = listOf(
            "कहाँ हो" to Cmd.Guard("find"), "कहां हो" to Cmd.Guard("find"), "तुम कहाँ हो" to Cmd.Guard("find"), "मेरा फ़ोन कहाँ है" to Cmd.Guard("find"), "मेरा फोन कहां है" to Cmd.Guard("find"), "आवाज़ दो" to Cmd.Guard("find"),
            "पहरा दो" to Cmd.Guard("arm"), "पेहरा दो" to Cmd.Guard("arm"), "फोन का पहरा दो" to Cmd.Guard("arm"), "पहरा खत्म" to Cmd.Guard("off"), "पहरा बंद करो" to Cmd.Guard("off"),
            "अम्मी रिपोर्ट" to Cmd.AmmiReport, "अम्मी की रिपोर्ट दिखाओ" to Cmd.AmmiReport, "मैंने कितना फोन चलाया" to Cmd.AmmiReport,
            "पार्टी मोड" to Cmd.Party(""), "बैत बाज़ी" to Cmd.Party("bait"), "सच या हिम्मत" to Cmd.Party("truth"), "रोस्ट बैटल" to Cmd.Party("roast"),
            "बिजली का बिल दे दिया" to Cmd.Bill("paid", "bijli"), "बिजली का बिल कब है" to Cmd.Bill("list", "bijli"), "बिल स्कैन करो" to Cmd.Bill("scan"),
            "पढ़ाई खत्म" to Cmd.Focus("stop"), "पढ़ाई ख़त्म" to Cmd.Focus("stop"), "ये मैसेज फ्रॉड है" to Cmd.Scam("check"), "नमाज़ के वक़्त फ़ोन साइलेंट करो" to Cmd.Namaz("hush_on")
        )
        val off = want.filter { cmd(Devanagari.roman(it.first)) != it.second }.map { "${it.first} = ${Devanagari.roman(it.first)} => ${cmd(Devanagari.roman(it.first))}" }
        for (s in listOf("आठ बजे तक पढ़ना है", "दो घंटे पढ़ना है", "साढ़े नौ बजे तक पढ़ना है", "पैंतालीस मिनट पढ़ना है")) println("EAR $s = ${Devanagari.roman(s)} => ${cmd(Devanagari.roman(s))}")
        for (o in off) println("OFF $o")
        assertEquals(emptyList<String>(), off)
    }

    @Test fun unknownWords() {
        val all = listOf("say_ur.txt" to File("src/main/assets/say_ur.txt").readLines().takeLast(100).map { it.substringAfter("=>") }, "party" to Party.truths + Party.dares + Party.roasts.map { it.replace("{a}", "") } + Party.quiz.flatMap { listOf(it.q, it.a) } + listOf<String>(),
            "ammi" to File("src/main/java/com/skyla/assistant/brain/Ammi.kt").readText().let { t -> Regex("\"([A-Z][^\"$\\\\]{8,})\"").findAll(t).map { it.groupValues[1] }.toList() })
        val gone = all.flatMap { (_, l) -> l.flatMap { Regex("[A-Za-z]+(?:['’-][A-Za-z]+)*").findAll(it.replace(Regex("\\{\\w+\\}"), "")).map { m -> m.value }.toList() } }.filter { UrduSay.word(it) == null }.map { it.lowercase() }.distinct().sorted()
        println("UNKNOWN ${gone.size}: ${gone.joinToString(" ")}")
    }
}
