package com.skyla.assistant.actions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.skyla.assistant.brain.NameBook
import com.skyla.assistant.brain.SoundMatch
import com.skyla.assistant.core.Prefs

data class ContactHit(val name: String, val number: String, val score: Float)

object ContactFinder {
    private val family = mapOf(
        "mom" to listOf("mom", "mother", "mama", "mum", "mummy", "ammi", "ami", "amma", "ammy", "mommy", "maa", "ma"),
        "dad" to listOf("dad", "father", "papa", "abbu", "abu", "baba", "abba", "daddy", "abbo", "abbaji", "pappa"),
        "brother" to listOf("brother", "bro", "bhai", "bhaijan", "bhaiya"),
        "sister" to listOf("sister", "sis", "baji", "apa", "api", "aapi", "behan"),
        "wife" to listOf("wife", "wifey", "begum"),
        "husband" to listOf("husband", "hubby"),
        "grandma" to listOf("grandma", "nani", "dadi", "granny", "grandmother"),
        "grandpa" to listOf("grandpa", "nana", "dada", "grandfather"),
        "uncle" to listOf("uncle", "chacha", "mamu", "mamoo", "taya", "khalu", "phupha"),
        "aunt" to listOf("aunt", "aunty", "auntie", "khala", "phuppo", "chachi", "mumani", "tai")
    )

    fun hasPermission(context: Context) =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private data class Row(val name: String, val number: String, val type: Int, val primary: Boolean)

    @Volatile private var kept: List<Row> = emptyList()
    @Volatile private var keptAt = 0L

    private fun rows(context: Context): List<Row> {
        val now = android.os.SystemClock.elapsedRealtime()
        if (kept.isNotEmpty()) {
            if (now - keptAt >= 60_000L) freshen(context)
            return kept
        }
        return load(context).also {
            kept = it
            keptAt = now
        }
    }

    @Volatile private var loading = false

    fun freshen(context: Context) {
        if (loading || !hasPermission(context)) return
        loading = true
        Thread({
            try {
                val now = android.os.SystemClock.elapsedRealtime()
                kept = load(context)
                keptAt = now
            } catch (_: Throwable) {
            } finally {
                loading = false
            }
        }, "skyla-contacts").start()
    }

    private fun load(context: Context): List<Row> {
        val out = mutableListOf<Row>()
        val proj = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY
        )
        context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, proj, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val num = c.getString(1) ?: continue
                out.add(Row(name, num, c.getInt(2), c.getInt(3) == 1))
            }
        }
        return out
    }

    private fun scoreName(query: String, name: String): Float {
        val q = query.lowercase().trim().removePrefix("my ").trim()
        if (q.isEmpty()) return 0f
        val best = maxOf(SoundMatch.name(q, name), NameBook.score(q, name))
        val nTokens = name.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        val qTokens = q.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        val related = family.values.any { fam -> qTokens.any { it in fam } && nTokens.any { it in fam } }
        return if (related) maxOf(best, 0.97f) else best
    }

    fun names(context: Context): List<String> =
        if (hasPermission(context)) rows(context).map { it.name }.distinct().sortedBy { it.lowercase() } else emptyList()

    fun email(context: Context, name: String): String? {
        if (!hasPermission(context)) return null
        return context.contentResolver.query(
            ContactsContract.CommonDataKinds.Email.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Email.ADDRESS),
            "${ContactsContract.CommonDataKinds.Email.DISPLAY_NAME} = ?", arrayOf(name), null
        )?.use { if (it.moveToFirst()) it.getString(0) else null }
    }

    fun find(context: Context, query: String): List<ContactHit> {
        if (!hasPermission(context)) return emptyList()
        val q = query.trim()
        val digits = q.replace(Regex("[^0-9+]"), "")
        if (digits.length >= 5 && q.replace(Regex("[0-9+ ()-]"), "").isBlank()) return listOf(ContactHit(digits, digits, 1f))
        val rows = rows(context)
        val byName = rows.groupBy { it.name }
        val hits = byName.map { (name, list) ->
            val best = list.sortedWith(compareByDescending<Row> { it.primary }.thenBy { if (it.type == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE) 0 else 1 }).first()
            ContactHit(name, best.number, scoreName(q, name))
        }.filter { it.score >= SoundMatch.MAYBE }.sortedByDescending { it.score }
        return hits.take(3)
    }

    fun best(context: Context, query: String): ContactHit? {
        val hits = find(context, query)
        return hits.firstOrNull()
    }

    fun splitNameAndBody(context: Context, combined: String): Pair<ContactHit, String?>? {
        val words = combined.trim().split(Regex("\\s+"))
        var bestHit: ContactHit? = null
        var bestBody: String? = null
        for (n in minOf(3, words.size) downTo 1) {
            val name = words.take(n).joinToString(" ")
            val hit = best(context, name)?.takeIf { it.score >= 0.68f } ?: continue
            val adj = hit.score + n * 0.01f
            if (bestHit == null || adj > bestHit.score + 0.03f) {
                bestHit = hit.copy(score = adj)
                bestBody = words.drop(n).joinToString(" ").replace(Regex("^(saying|that|say|and say)\\s+"), "").ifBlank { null }
            }
        }
        return bestHit?.let { it to bestBody }
    }

    fun internationalize(context: Context, number: String): String {
        var n = number.replace(Regex("[^0-9+]"), "")
        if (n.startsWith("+")) return n.drop(1)
        if (n.startsWith("00")) return n.drop(2)
        val cc = Prefs.countryCode.ifBlank { countryCallingCode(context) }
        if (n.startsWith("0")) n = n.drop(1)
        return cc + n
    }

    private fun countryCallingCode(context: Context): String {
        val iso = try {
            (context.getSystemService(TelephonyManager::class.java)?.simCountryIso ?: "").lowercase()
        } catch (_: Throwable) {
            ""
        }
        return when (iso) {
            "pk" -> "92"; "in" -> "91"; "us", "ca" -> "1"; "gb", "uk" -> "44"; "ae" -> "971"; "sa" -> "966"
            "de" -> "49"; "fr" -> "33"; "bd" -> "880"; "tr" -> "90"; "qa" -> "974"; "om" -> "968"; "kw" -> "965"
            "au" -> "61"; "cn" -> "86"; "my" -> "60"; "id" -> "62"; "eg" -> "20"; "af" -> "93"; "ir" -> "98"
            else -> "92"
        }
    }
}
