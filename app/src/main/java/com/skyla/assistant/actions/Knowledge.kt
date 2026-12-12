package com.skyla.assistant.actions

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.skyla.assistant.core.Net
import com.skyla.assistant.core.Prefs
import org.json.JSONObject
import kotlin.math.roundToInt

object Knowledge {

    private val weatherCodes = mapOf(
        0 to "clear skies", 1 to "mostly clear", 2 to "partly cloudy", 3 to "cloudy",
        45 to "foggy", 48 to "foggy", 51 to "light drizzle", 53 to "drizzle", 55 to "heavy drizzle",
        61 to "light rain", 63 to "rain", 65 to "heavy rain", 66 to "freezing rain", 67 to "freezing rain",
        71 to "light snow", 73 to "snow", 75 to "heavy snow", 77 to "snow grains",
        80 to "rain showers", 81 to "rain showers", 82 to "heavy showers",
        85 to "snow showers", 86 to "heavy snow showers", 95 to "thunderstorms", 96 to "thunderstorms with hail", 99 to "thunderstorms with hail"
    )

    @SuppressLint("MissingPermission")
    private fun lastLocation(context: Context): Pair<Double, Double>? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val loc = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (_: Throwable) { null } }
            .maxByOrNull { it.time } ?: return null
        return loc.latitude to loc.longitude
    }

    private fun geocode(place: String): Triple<Double, Double, String>? {
        val body = Net.get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=en&name=${Net.enc(place)}")
        val r = JSONObject(body).optJSONArray("results") ?: return null
        if (r.length() == 0) return null
        val o = r.getJSONObject(0)
        return Triple(o.getDouble("latitude"), o.getDouble("longitude"), o.getString("name"))
    }

    fun weather(context: Context, place: String?): String {
        val target: Triple<Double, Double, String> = when {
            !place.isNullOrBlank() -> geocode(place) ?: return "Hmm, I couldn't find a place called $place."
            Prefs.homeCity.isNotBlank() -> geocode(Prefs.homeCity) ?: return "I couldn't find ${Prefs.homeCity}. Check your home city in my settings?"
            else -> lastLocation(context)?.let { Triple(it.first, it.second, "your area") }
                ?: return "Tell me your city first! Say something like, what's the weather in Peshawar, or set your home city in my settings."
        }
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${target.first}&longitude=${target.second}" +
            "&current=temperature_2m,apparent_temperature,weather_code,relative_humidity_2m,wind_speed_10m" +
            "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1"
        val j = JSONObject(Net.get(url))
        val cur = j.getJSONObject("current")
        val daily = j.getJSONObject("daily")
        val temp = cur.getDouble("temperature_2m").roundToInt()
        val feels = cur.getDouble("apparent_temperature").roundToInt()
        val code = cur.getInt("weather_code")
        val hi = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt()
        val lo = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt()
        val rain = daily.optJSONArray("precipitation_probability_max")?.optInt(0, 0) ?: 0
        val desc = weatherCodes[code] ?: "mixed weather"
        val where = if (target.third == "your area") "Right now" else "In ${target.third} right now"
        val feelsBit = if (kotlin.math.abs(feels - temp) >= 3) ", feels like $feels" else ""
        val rainBit = when {
            rain >= 60 -> " Grab an umbrella, there's a $rain percent chance of rain!"
            rain >= 30 -> " Maybe some rain later, about $rain percent."
            else -> ""
        }
        return "$where it's $temp degrees with $desc$feelsBit. Today goes from $lo up to $hi.$rainBit"
    }

    data class Now(val temp: Int, val code: Int, val desc: String, val place: String, val hi: Int, val lo: Int, val at: Long)

    @Volatile var lastNow: Now? = null
        private set

    fun now(context: Context, maxAgeMs: Long = 30 * 60_000L): Now? {
        lastNow?.let { if (System.currentTimeMillis() - it.at < maxAgeMs) return it }
        val target: Triple<Double, Double, String> = when {
            Prefs.homeCity.isNotBlank() -> geocode(Prefs.homeCity) ?: return lastNow
            else -> lastLocation(context)?.let { Triple(it.first, it.second, "") } ?: return lastNow
        }
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${target.first}&longitude=${target.second}" +
            "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
        val j = JSONObject(Net.get(url))
        val cur = j.getJSONObject("current")
        val daily = j.getJSONObject("daily")
        val code = cur.getInt("weather_code")
        val n = Now(
            cur.getDouble("temperature_2m").roundToInt(), code, weatherCodes[code] ?: "mixed", target.third,
            daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(),
            daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(),
            System.currentTimeMillis()
        )
        lastNow = n
        return n
    }

    fun quickAnswer(query: String): String? {
        val q = query.replace(Regex("^(tell me about|who is|who was|what is|what's|what are|define|explain|meaning of)\\s+"), "").trim().trimEnd('?')
        if (q.isBlank()) return null
        try {
            val ddg = JSONObject(Net.get("https://api.duckduckgo.com/?format=json&no_html=1&skip_disambig=1&q=${Net.enc(query)}"))
            val answer = ddg.optString("Answer")
            if (answer.isNotBlank()) return answer
            val abs = ddg.optString("AbstractText")
            if (abs.isNotBlank()) return firstSentences(abs, 2)
        } catch (_: Throwable) {
        }
        try {
            val search = JSONObject(Net.get("https://en.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=1&srsearch=${Net.enc(q)}"))
            val hits = search.getJSONObject("query").getJSONArray("search")
            if (hits.length() > 0) {
                val title = hits.getJSONObject(0).getString("title")
                val sum = JSONObject(Net.get("https://en.wikipedia.org/api/rest_v1/page/summary/${Net.enc(title.replace(' ', '_'))}"))
                val extract = sum.optString("extract")
                if (extract.isNotBlank()) return firstSentences(extract, 2)
            }
        } catch (_: Throwable) {
        }
        return null
    }

    private fun firstSentences(s: String, n: Int): String {
        val parts = s.split(Regex("(?<=[.!?])\\s+"))
        return parts.take(n).joinToString(" ")
    }
}
