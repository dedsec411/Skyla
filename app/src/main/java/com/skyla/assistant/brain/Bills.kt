package com.skyla.assistant.brain

import java.time.LocalDate
import java.util.Calendar
import kotlin.math.abs

object Bills {
    data class Bill(val name: String, val amount: Int, val due: Long, val late: Int, val paid: Boolean = false) {
        val date: LocalDate get() = LocalDate.ofEpochDay(due)
        val short get() = name.substringBefore(" (")
    }
    data class Found(val name: String, val amount: Int, val due: LocalDate?, val late: Int)

    @Volatile var all: List<Bill> = emptyList()
        private set
    @Volatile private var save: (String) -> Unit = {}

    fun load(text: String, onSave: (String) -> Unit) {
        save = onSave
        all = text.lines().map { it.split("\t") }.filter { it.size == 5 }.mapNotNull { p ->
            Bill(p[0], p[1].toIntOrNull() ?: 0, p[2].toLongOrNull() ?: return@mapNotNull null, p[3].toIntOrNull() ?: 0, p[4] == "1")
        }
    }

    @Synchronized private fun put(l: List<Bill>) {
        val floor = LocalDate.now().toEpochDay() - 120
        all = l.filter { !it.paid || it.due > floor }.sortedBy { it.due }.takeLast(60)
        save(all.joinToString("\n") { "${it.name}\t${it.amount}\t${it.due}\t${it.late}\t${if (it.paid) 1 else 0}" })
    }

    fun add(name: String, amount: Int, due: LocalDate, late: Int): Bill {
        val b = Bill(name.trim().replace(Regex("[\\t\\n]"), " ").ifBlank { "Bill" }.take(40), amount.coerceAtLeast(0), due.toEpochDay(), late.coerceAtLeast(0))
        put(all.filterNot { it.name.equals(b.name, true) && it.due == b.due } + b)
        return b
    }

    fun remove(b: Bill) = put(all - b)
    fun pay(b: Bill) = put(all.map { if (it == b) it.copy(paid = true) else it })
    fun open() = all.filter { !it.paid }

    private val kinds = listOf(
        "Bijli" to Regex("\\b(bijli|bijlee|electric|electricity|light|wapda|pesco|lesco|iesco|fesco|mepco|gepco|hesco|k-?electric)\\b"),
        "Gas" to Regex("\\b(gas|sui|sngpl|ssgc)\\b"),
        "Pani" to Regex("\\b(pani|water|wasa)\\b"),
        "Internet" to Regex("\\b(internet|ptcl|wifi|nayatel|stormfiber|transworld|net)\\b"),
        "Fees" to Regex("\\b(fee|fees|challan|university|school|college)\\b")
    )

    fun find(name: String): Bill? {
        val t = name.lowercase().trim()
        val list = open()
        if (t.isEmpty()) return list.firstOrNull()
        val kind = kinds.firstOrNull { it.second.containsMatchIn(t) }?.first
        return list.firstOrNull { b -> kind != null && b.name.startsWith(kind, true) } ?: list.firstOrNull { t in it.name.lowercase() || SoundMatch.similarity(t, it.name.lowercase()) >= 0.72f }
    }

    fun day(d: LocalDate, today: LocalDate): String = when (val n = d.toEpochDay() - today.toEpochDay()) {
        0L -> "today"
        1L -> "tomorrow"
        in 2L..6L -> "on " + d.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }
        else -> if (n < 0) "${-n} days ago" else "on ${d.dayOfMonth} ${d.month.name.lowercase().replaceFirstChar { it.uppercase() }}"
    }

    fun alerts(now: Calendar): List<Planner.Alert> {
        val out = mutableListOf<Planner.Alert>()
        for (b in open()) for (before in listOf(2L, 0L)) {
            val d = b.date.minusDays(before)
            val at = (now.clone() as Calendar).apply {
                clear()
                set(d.year, d.monthValue - 1, d.dayOfMonth, 10, 0, 0)
            }.timeInMillis
            if (at > now.timeInMillis) out.add(Planner.Alert(at, if (before == 0L) "Today is the last day for your ${b.short} bill, ${b.amount} rupees." else "Your ${b.short} bill is due in two days, ${b.amount} rupees."))
        }
        return out
    }

    private val companies = listOf(
        "Bijli (LESCO)" to "\\bLESCO\\b|LAHORE ELECTRIC", "Bijli (IESCO)" to "\\bIESCO\\b|ISLAMABAD ELECTRIC", "Bijli (PESCO)" to "\\bPESCO\\b|PESHAWAR ELECTRIC", "Bijli (FESCO)" to "\\bFESCO\\b|FAISALABAD ELECTRIC",
        "Bijli (MEPCO)" to "\\bMEPCO\\b|MULTAN ELECTRIC", "Bijli (GEPCO)" to "\\bGEPCO\\b|GUJRANWALA ELECTRIC", "Bijli (HESCO)" to "\\bHESCO\\b|HYDERABAD ELECTRIC", "Bijli (SEPCO)" to "\\bSEPCO\\b|SUKKUR ELECTRIC",
        "Bijli (QESCO)" to "\\bQESCO\\b|QUETTA ELECTRIC", "Bijli (TESCO)" to "\\bTESCO\\b|TRIBAL.{0,8}ELECTRIC", "Bijli (K-Electric)" to "K-? ?ELECTRIC|KARACHI ELECTRIC",
        "Gas (SNGPL)" to "\\bSNGPL\\b|SUI NORTHERN", "Gas (SSGC)" to "\\bSSGC\\b|SUI SOUTHERN", "Internet (PTCL)" to "\\bPTCL\\b|PAKISTAN TELECOM", "Internet (Nayatel)" to "NAYATEL", "Internet (StormFiber)" to "STORM ?FIBER", "Internet (Transworld)" to "TRANSWORLD",
        "Pani" to "\\bWASA\\b|\\bKW&?SC?B?\\b|WATER (?:AND|&) S|WATER SUPPLY", "Fees" to "FEE CHALLAN|FEE VOUCHER|TUITION|UNIVERSITY|\\bCOLLEGE\\b|\\bSCHOOL\\b|CHALLAN", "Bijli" to "ELECTRIC|\\bKWH\\b|WAPDA", "Gas" to "\\bGAS\\b|\\bHM3\\b|MMBTU"
    ).map { it.first to Regex(it.second) }

    private const val MON = "JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC"
    private val dayFirst = Regex("\\b(\\d{1,2})(?:ST|ND|RD|TH)?[ .,/-]*($MON)[A-Z]*[ .,/'-]*(\\d{4}|\\d{2})\\b")
    private val monthFirst = Regex("\\b($MON)[A-Z]*[ .-]*(\\d{1,2})(?:ST|ND|RD|TH)?[ .,/-]+(\\d{4}|\\d{2})\\b")
    private val numbers = Regex("(?<![\\d/.-])(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4}|\\d{2})(?![\\d/-])")

    fun date(text: String): LocalDate? {
        val t = text.uppercase()
        fun make(d: String, m: Int, y: String): LocalDate? = runCatching { LocalDate.of(y.toInt().let { if (it < 100) it + 2000 else it }, m, d.toInt()) }.getOrNull()?.takeIf { it.year in 2015..2099 }
        dayFirst.find(t)?.let { m -> make(m.groupValues[1], MON.split("|").indexOf(m.groupValues[2]) + 1, m.groupValues[3])?.let { return it } }
        monthFirst.find(t)?.let { m -> make(m.groupValues[2], MON.split("|").indexOf(m.groupValues[1]) + 1, m.groupValues[3])?.let { return it } }
        numbers.find(t)?.let { m -> make(m.groupValues[1], m.groupValues[2].toInt(), m.groupValues[3])?.let { return it } }
        return null
    }

    private val cash = Regex("(?<![\\d,.])(\\d{1,3}(?:,\\d{2,3})+|\\d{2,6})(?:\\.\\d{1,2})?(?![\\d,])")
    private fun sum(text: String): Int? {
        var t = text.uppercase()
        for (re in listOf(dayFirst, monthFirst, numbers)) t = t.replace(re, " ")
        if (Regex("[A-Z]{2,}\\d|\\d{7,}|%|KWH|UNITS|HM3").containsMatchIn(t)) return null
        return cash.findAll(t).mapNotNull { it.groupValues[1].replace(",", "").toIntOrNull() }.filter { it in 50..999_999 }.lastOrNull()
    }

    private val dueWord = Regex("DUE ?DATE|LAST DATE|PAY(?:ABLE)? BY|VALID (?:TILL|UPTO|UP TO)|DATE OF PAYMENT")
    private val within = Regex("WITHIN ?DUE|WITHIN DATE|BEFORE DUE|BY DUE DATE|UP ?TO DUE|TILL DUE")
    private val after = Regex("AFTER ?DUE|AFTER DATE|LATE PAYMENT|WITH (?:LATE|FINE)|AFTER [0-9]")
    private val total = Regex("AMOUNT PAYABLE|NET PAYABLE|TOTAL PAYABLE|PAYABLE AMOUNT|AMOUNT DUE|GRAND TOTAL|TOTAL AMOUNT|TOTAL DUE|CURRENT BILL|BILL AMOUNT|\\bPAYABLE\\b")

    private fun <T : Any> near(label: Timetable.Box, boxes: List<Timetable.Box>, read: (String) -> T?): T? {
        val h = (label.bottom - label.top).coerceAtLeast(1)
        read(label.text)?.let { return it }
        return boxes.filter { it !== label }.mapNotNull { b ->
            val v = read(b.text) ?: return@mapNotNull null
            val midL = (label.top + label.bottom) / 2
            val midB = (b.top + b.bottom) / 2
            val row = abs(midL - midB) < h * 0.9f
            val gapX = b.left - label.right
            val overlap = minOf(b.right, label.right) - maxOf(b.left, label.left)
            val gapY = b.top - label.bottom
            val cost = when {
                row && gapX > -h -> gapX.coerceAtLeast(0).toFloat()
                overlap > 0 && gapY > -h / 2 && gapY < h * 6 -> gapY.coerceAtLeast(0) * 1.6f + h * 0.5f
                else -> return@mapNotNull null
            }
            v to cost
        }.minByOrNull { it.second }?.first
    }

    fun read(boxes: List<Timetable.Box>, today: LocalDate): Found {
        val up = boxes.map { it.copy(text = it.text.uppercase()) }
        val everything = up.joinToString("\n") { it.text }
        val name = companies.firstOrNull { it.second.containsMatchIn(everything) }?.first ?: "Bill"
        val dueLabels = up.filter { dueWord.containsMatchIn(it.text) && !within.containsMatchIn(it.text) && !after.containsMatchIn(it.text) }
        val soon = { d: LocalDate -> d.isAfter(today.minusDays(45)) && d.isBefore(today.plusDays(120)) }
        val due = dueLabels.firstNotNullOfOrNull { l -> near(l, up) { s -> date(s)?.takeIf(soon) } }
            ?: up.mapNotNull { date(it.text) }.filter(soon).maxOrNull()
        val amount = up.filter { within.containsMatchIn(it.text) }.firstNotNullOfOrNull { l -> near(l, up, ::sum) }
            ?: total.let { re -> up.filter { re.containsMatchIn(it.text) && !after.containsMatchIn(it.text) }.firstNotNullOfOrNull { l -> near(l, up, ::sum) } }
        val late = up.filter { after.containsMatchIn(it.text) }.firstNotNullOfOrNull { l -> near(l, up, ::sum) }
        return Found(name, amount ?: 0, due, late?.takeIf { it >= (amount ?: 0) } ?: 0)
    }

    private const val B = "(?:bill|bills|challan)"
    private val scan = Regex("^(?:(?:scan|read|add) (?:my |a |the )?(?:electricity |gas |water |light |internet )?$B|(?:naya |mera |ye |yeh )?(?:bijli |gas |pani |internet )?(?:ka |ki )?$B (?:scan karo|scan|parho|add karo|dekho|ki photo lo|ki tasveer lo|lagao)|$B ki (?:photo|tasveer) (?:lo|lagao|parho)|open (?:my )?bills|bills? (?:dikhao|kholo))$")
    private val list = Regex("^(?:(?:mera |mere |my )?(?:(bijli|light|gas|pani|water|internet|electricity) ?(?:ka |ke |ki )?)?$B (?:kab|kitna|kitne|kitni|kab tak|kab hai|baqi|batao|bata do)(?: (?:hai|hain|he|dena|dene|deni|jama karna|jama|tak|ka|aaya|aya|baqi)){0,4}|(?:when (?:is|are) my|what are my|do i have any|any) (?:(electricity|gas|water|internet) )?(?:unpaid |pending )?$B(?: due)?|(?:kaun se|kaunse|konse|kon se) $B (?:baqi hain|dene hain|baqi)|(?:meri )?agli bill kab hai)$")
    private val paid = Regex("^(?:maine |main ne |i |i have |i've )?(?:paid (?:my |the )?(?:(electricity|gas|water|internet|bijli) )?$B|(?:(bijli|light|gas|pani|water|internet|electricity|[a-z]{3,12}) ?(?:ka |ki |ke )?)?$B (?:de diya|de diya hai|bhar diya|bhar diya hai|jama kar diya|jama ho gaya|jama karwa diya|pay kar diya|ada kar diya|jama kara diya|paid))$")

    fun parse(t: String): Cmd? {
        if (scan.matches(t)) return Cmd.Bill("scan")
        paid.find(t)?.let { return Cmd.Bill("paid", it.groupValues.drop(1).firstOrNull { g -> g.isNotEmpty() && g !in setOf("mera", "maine", "apna", "yeh") }.orEmpty()) }
        list.find(t)?.let { return Cmd.Bill("list", it.groupValues.drop(1).firstOrNull { g -> g.isNotEmpty() }.orEmpty()) }
        return null
    }
}
