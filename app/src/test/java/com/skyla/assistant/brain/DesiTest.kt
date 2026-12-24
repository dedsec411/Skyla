package com.skyla.assistant.brain

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class DesiTest {
    private val zone = TimeZone.getDefault()

    @Before fun pakistan() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Karachi"))
        Khata.load("") {}
        PowerCuts.load("") {}
    }

    @After fun back() = TimeZone.setDefault(zone)

    private fun at(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0) = Calendar.getInstance().apply {
        clear()
        set(y, m - 1, d, h, min)
    }

    @Test fun prayer_times_match_a_known_library() {
        val known = mapOf(
            "peshawar 2026 12 25" to PESHAWAR_WINTER, "karachi 2026 6 21" to KARACHI_SUMMER, "gilgit 2027 9 23" to GILGIT_AUTUMN, "peshawar 2026 3 5" to PESHAWAR_SPRING
        )
        for ((k, want) in known) {
            val p = k.split(" ")
            val (lat, lng) = Namaz.town(p[0])!!
            val got = Namaz.day(lat, lng, at(p[1].toInt(), p[2].toInt(), p[3].toInt()))!!
            for ((g, w) in got.zip(want)) {
                val c = Calendar.getInstance().apply { timeInMillis = g.at }
                val minute = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
                val should = w.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
                assertTrue("$k ${g.name} $minute $should", kotlin.math.abs(minute - should) <= 1)
            }
        }
    }

    @Test fun the_next_prayer_rolls_over_midnight() {
        val (lat, lng) = Namaz.town("Peshawar")!!
        val n = Namaz.next(lat, lng, at(2026, 12, 25, 23, 0))!!
        assertEquals("Fajr", n.name)
        assertEquals(26, Calendar.getInstance().apply { timeInMillis = n.at }.get(Calendar.DAY_OF_MONTH))
    }

    @Test fun prayer_questions() {
        for ((t, w) in mapOf("maghrib kab hai" to "Maghrib", "fajr ka time kya hai" to "Fajr", "namaz ka waqt batao" to "all", "agli namaz kab hai" to "next", "when is maghrib" to "Maghrib", "prayer times" to "all", "iftar kab hai" to "iftar", "sehri ka time" to "sehri", "asar ki namaz ka waqt" to "Asr", "namaz ke alert lagao" to "alerts_on", "turn off prayer alerts" to "alerts_off", "isha ka waqt kya hai" to "Isha", "namaz yaad dilaya karo" to "alerts_on"))
            assertEquals(t, Cmd.Namaz(w), CommandParser.parse(CommandParser.clean(t)))
        for (t in listOf("remind me to pray at five", "call asr khan", "ammi ko message karo ke maghrib kab hai")) assertTrue(t, CommandParser.parse(t) !is Cmd.Namaz)
    }

    @Test fun money_words() {
        for ((t, n) in mapOf("500" to 500, "paanch sau" to 500, "dhai hazar" to 2500, "derh sau" to 150, "sarhe teen hazar" to 3500, "do hazar paanch sau" to 2500, "1,500 rupay" to 1500, "das hazar" to 10000, "ek lakh" to 100000, "five hundred" to 500, "2k" to 2000, "hazar" to 1000)) assertEquals(t, n, Khata.amount(t))
        assertNull(Khata.amount("chai"))
    }

    @Test fun udhaar_talk() {
        val want = mapOf(
            "ali ko 500 udhaar diye" to Cmd.Udhaar("lent", "ali", 500), "maine hassan ko do hazar rupay udhaar diye" to Cmd.Udhaar("lent", "hassan", 2000), "ali ne mujh se 500 udhaar liye" to Cmd.Udhaar("lent", "ali", 500),
            "maine bilal se 1000 udhaar liye" to Cmd.Udhaar("owe", "bilal", 1000), "bilal se hazar rupay udhaar liye" to Cmd.Udhaar("owe", "bilal", 1000), "ali ne 200 wapas kiye" to Cmd.Udhaar("paid_me", "ali", 200), "maine bilal ko 300 wapas de diye" to Cmd.Udhaar("paid_them", "bilal", 300),
            "udhaar batao" to Cmd.Udhaar("list"), "ali ka udhaar kitna hai" to Cmd.Udhaar("one", "ali"), "ali ka hisaab batao" to Cmd.Udhaar("one", "ali"), "ali ka udhaar khatam karo" to Cmd.Udhaar("clear", "ali"),
            "i lent ali 500" to Cmd.Udhaar("lent", "ali", 500), "ali owes me 500" to Cmd.Udhaar("lent", "ali", 500), "i owe ali 500 rupees" to Cmd.Udhaar("owe", "ali", 500), "i borrowed 700 from sana" to Cmd.Udhaar("owe", "sana", 700), "who owes me money" to Cmd.Udhaar("list"), "ali paid me back 200" to Cmd.Udhaar("paid_me", "ali", 200)
        )
        for ((t, w) in want) assertEquals(t, w, CommandParser.parse(CommandParser.clean(t)))
    }

    @Test fun udhaar_sums() {
        assertEquals("Ali" to 500, Khata.add("ali", 500))
        assertEquals("Ali" to 300, Khata.add("ali", -200))
        Khata.add("sana", -700)
        assertEquals(listOf("Sana" to -700, "Ali" to 300), Khata.open())
        Khata.clear("Ali")
        assertEquals(listOf("Sana" to -700), Khata.open())
    }

    @Test fun expenses() {
        assertEquals(Cmd.Spend("add", "chai", 250), CommandParser.parse("kharcha likho 250 chai"))
        assertEquals(Cmd.Spend("add", "petrol", 1000), CommandParser.parse("petrol par hazar rupay kharch kiye"))
        assertEquals(Cmd.Spend("add", "chai", 150), CommandParser.parse("derh sau rupay ki chai likh lo"))
        assertEquals(Cmd.Spend("add", "lunch", 450), CommandParser.parse("i spent 450 on lunch"))
        assertEquals(Cmd.Spend("ask", "today"), CommandParser.parse("aaj ka kharcha batao"))
        assertEquals(Cmd.Spend("ask", "month"), CommandParser.parse("is mahine ka kharcha kitna hua"))
        assertEquals(Cmd.Spend("ask", "month"), CommandParser.parse("how much did i spend this month"))
        assertEquals(Cmd.Spend("undo", ""), CommandParser.parse("last kharcha hatao"))
    }

    @Test fun load_shedding() {
        assertEquals(Cmd.PowerCut("add", 14 * 60, 16 * 60), CommandParser.parse("bijli do baje se chaar baje tak jati hai"))
        assertEquals(Cmd.PowerCut("add", 8 * 60, 10 * 60), CommandParser.parse("subah aath baje se das baje tak load shedding hoti hai"))
        assertEquals(Cmd.PowerCut("add", 18 * 60 + 30, 20 * 60), CommandParser.parse("load shedding is from 6:30 pm to 8 pm"))
        assertEquals(Cmd.PowerCut("add", 23 * 60, 60), CommandParser.parse("bijli raat gyarah baje se ek baje tak jayegi"))
        assertEquals(Cmd.PowerCut("ask"), CommandParser.parse("bijli kab jayegi"))
        assertEquals(Cmd.PowerCut("clear"), CommandParser.parse("load shedding hata do"))
        PowerCuts.add(PowerCuts.Cut(14 * 60, 16 * 60))
        assertEquals(14 * 60, PowerCuts.current(at(2026, 12, 25, 15, 0))!!.from)
        assertNull(PowerCuts.current(at(2026, 12, 25, 17, 0)))
        assertEquals(at(2026, 12, 25, 13, 45).timeInMillis, PowerCuts.alerts(at(2026, 12, 25, 9, 0))[0].at)
        assertEquals(at(2026, 12, 26, 13, 45).timeInMillis, PowerCuts.alerts(at(2026, 12, 25, 13, 50))[0].at)
    }

    @Test fun everyday_commands_are_left_alone() {
        for (t in listOf("call ali", "set an alarm for five", "torch on karo", "light band karo", "whatsapp kholo", "ali ko call karo", "ammi ko message karo ke 500 bhej dein", "what is my next class", "play music", "take a note buy milk", "ali ko 5 baje call karo", "time batao", "what time is it", "how much battery", "remind me to pay ali 500")) assertNull(t, Desi.parse(t))
    }

    @Test fun follow_up_times() {
        assertEquals("7 am", UrduGrammar.follow("subah saat baje"))
        assertEquals("8 pm tomorrow", UrduGrammar.follow("kal raat aath baje"))
        assertEquals("in 10 minutes", UrduGrammar.follow("das minute baad"))
        assertEquals("20 minutes", UrduGrammar.follow("bees minute"))
        assertNull(UrduGrammar.follow("ammi ko call karo"))
    }

    private companion object {
        val PESHAWAR_WINTER = listOf("05:47", "07:17", "12:15", "15:33", "17:11", "18:40")
        val KARACHI_SUMMER = listOf("04:14", "05:43", "12:35", "17:16", "19:24", "20:53")
        val GILGIT_AUTUMN = listOf("04:25", "05:51", "11:56", "16:14", "17:59", "19:24")
        val PESHAWAR_SPRING = listOf("05:15", "06:38", "12:26", "16:33", "18:13", "19:36")
    }
}
