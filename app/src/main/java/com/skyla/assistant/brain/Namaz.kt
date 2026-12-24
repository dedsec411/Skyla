package com.skyla.assistant.brain

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

object Namaz {
    data class Time(val name: String, val at: Long)

    val names = listOf("Fajr", "Sunrise", "Zuhr", "Asr", "Maghrib", "Isha")

    private val towns = mapOf(
        "karachi" to (24.8607 to 67.0011), "lahore" to (31.5204 to 74.3587), "islamabad" to (33.6844 to 73.0479), "rawalpindi" to (33.5651 to 73.0169), "peshawar" to (34.0151 to 71.5249),
        "multan" to (30.1575 to 71.5249), "quetta" to (30.1798 to 66.9750), "faisalabad" to (31.4504 to 73.1350), "gujranwala" to (32.1877 to 74.1945), "sialkot" to (32.4945 to 74.5229),
        "hyderabad" to (25.3960 to 68.3578), "sukkur" to (27.7052 to 68.8574), "bahawalpur" to (29.3956 to 71.6836), "sargodha" to (32.0836 to 72.6711), "abbottabad" to (34.1688 to 73.2215),
        "mardan" to (34.1986 to 72.0404), "swabi" to (34.1202 to 72.4698), "topi" to (34.0703 to 72.6244), "swat" to (34.7717 to 72.3602), "mingora" to (34.7717 to 72.3602), "kohat" to (33.5889 to 71.4429),
        "bannu" to (32.9861 to 70.6042), "nowshera" to (34.0153 to 71.9747), "charsadda" to (34.1482 to 71.7406), "dera ismail khan" to (31.8313 to 70.9017), "gilgit" to (35.9208 to 74.3144),
        "muzaffarabad" to (34.3700 to 73.4711), "mirpur" to (33.1484 to 73.7518), "larkana" to (27.5570 to 68.2028), "jhelum" to (32.9425 to 73.7257), "gujrat" to (32.5731 to 74.0789)
    )

    fun town(name: String): Pair<Double, Double>? = towns[name.trim().lowercase()] ?: towns.entries.map { it to SoundMatch.similarity(name.trim().lowercase(), it.key) }.maxByOrNull { it.second }?.takeIf { it.second >= 0.8f }?.first?.value

    private const val R = Math.PI / 180
    private fun wrap(x: Double, m: Double) = x - m * floor(x / m)

    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = wrap(357.529 + 0.98560028 * d, 360.0) * R
        val q = wrap(280.459 + 0.98564736 * d, 360.0)
        val l = wrap(q + 1.915 * sin(g) + 0.020 * sin(2 * g), 360.0) * R
        val e = (23.439 - 0.00000036 * d) * R
        val ra = wrap(atan2(cos(e) * sin(l), cos(l)) / R / 15, 24.0)
        return asin(sin(e) * sin(l)) to (q / 15 - ra).let { if (it > 12) it - 24 else if (it < -12) it + 24 else it }
    }

    private fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0
        var m = m0
        if (m <= 2) {
            y--
            m += 12
        }
        val a = floor(y / 100.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + (2 - a + floor(a / 4)) - 1524.5
    }

    fun day(lat: Double, lng: Double, date: Calendar, hanafi: Boolean = true): List<Time>? {
        val y = date.get(Calendar.YEAR)
        val m = date.get(Calendar.MONTH) + 1
        val d = date.get(Calendar.DAY_OF_MONTH)
        val jd = julian(y, m, d) - lng / 360.0
        fun noon(t: Double) = 12 - sun(jd + t / 24).second
        fun turn(angle: Double, t: Double): Double? {
            val dec = sun(jd + t / 24).first
            val c = (-sin(angle * R) - sin(dec) * sin(lat * R)) / (cos(dec) * cos(lat * R))
            return if (abs(c) > 1) null else acos(c) / R / 15
        }
        val fajr = noon(5.0) - (turn(18.0, 5.0) ?: return null)
        val rise = noon(6.0) - (turn(0.833, 6.0) ?: return null)
        val zuhr = noon(12.0)
        val shadow = if (hanafi) 2 else 1
        val asrAngle = -atan(1 / (shadow + tan(abs(lat * R - sun(jd + 13.0 / 24).first)))) / R
        val asr = noon(13.0) + (turn(asrAngle, 13.0) ?: return null)
        val set = noon(18.0) + (turn(0.833, 18.0) ?: return null)
        val isha = noon(18.0) + (turn(18.0, 18.0) ?: return null)
        val base = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(y, m - 1, d, 0, 0, 0)
        }.timeInMillis
        fun at(h: Double) = Math.round((base + (h - lng / 15) * 3_600_000.0) / 60_000.0) * 60_000L
        return listOf(fajr, rise, zuhr, asr, set, isha).mapIndexed { i, h -> Time(names[i], at(h) + if (i == 2) 60_000L else 0L) }
    }

    fun next(lat: Double, lng: Double, now: Calendar, hanafi: Boolean = true): Time? {
        for (plus in 0..1) {
            val c = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, plus) }
            day(lat, lng, c, hanafi)?.firstOrNull { it.name != "Sunrise" && it.at > now.timeInMillis }?.let { return it }
        }
        return null
    }
}
