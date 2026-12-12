package com.skyla.assistant.actions

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telecom.TelecomManager
import com.skyla.assistant.core.Prefs
import org.json.JSONObject

object OrbitLayers {

    data class Layer(val name: String, val apps: List<AppEntry>)

    private const val MAX_PER_LAYER = 10

    private val bankWords = listOf(
        "bank", "pay", "wallet", "money", "finance", "cash", "easypaisa", "jazzcash", "jazz cash", "hbl", "meezan", "mcb",
        "ubl", "alfalah", "askari", "faysal", "bankislami", "sadapay", "nayapay", "upaisa", "zindigi", "nbp", "bop", "habib",
        "soneri", "allied", "payoneer", "paypal", "wise", "binance", "crypto", "raast", "konnect", "js bank", "standard chartered",
        "keenu", "simpaisa", "finja", "western union", "remit"
    )
    private val gameWords = listOf(
        "game", "pubg", "free fire", "freefire", "clash", "minecraft", "roblox", "ludo", "candy", "subway", "temple run",
        "asphalt", "call of duty", "fortnite", "genshin", "chess", "8 ball", "pool", "fifa", "efootball", "pes", "cricket league",
        "real cricket", "carrom", "bgmi", "among us", "brawl", "puzzle", "racing", "gta", "mobile legends"
    )
    private val socialWords = listOf("whatsapp", "telegram", "signal", "messenger", "discord", "threads", "x", "twitter", "tiktok", "linkedin", "pinterest", "reddit", "imo", "snapchat", "facebook", "instagram", "viber", "skype", "teams", "zoom", "meet", "gmail", "outlook", "mail", "email")
    private val mediaWords = listOf("youtube", "spotify", "music", "netflix", "prime video", "video", "player", "gallery", "photos", "camera", "capcut", "inshot", "vlc", "mx player", "podcast", "radio", "tv", "movie", "editor", "lightroom", "snapseed", "picsart", "canva", "news")

    fun dialerPkg(context: Context): String? = try {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
    } catch (_: Throwable) {
        null
    } ?: context.packageManager.resolveActivity(Intent(Intent.ACTION_DIAL), 0)?.activityInfo?.packageName

    fun smsPkg(context: Context): String? = try {
        Telephony.Sms.getDefaultSmsPackage(context)
    } catch (_: Throwable) {
        null
    }

    private fun essentialsOrder(context: Context): List<String> {
        return listOfNotNull(
            "com.whatsapp", "com.whatsapp.w4b", "com.instagram.android", "com.android.chrome",
            dialerPkg(context), smsPkg(context), "com.snapchat.android", "com.facebook.katana", "com.facebook.lite"
        )
    }

    private fun overrides(): JSONObject = try {
        JSONObject(Prefs.layerOverrides.ifBlank { "{}" })
    } catch (_: Throwable) {
        JSONObject()
    }

    fun moveTo(app: AppEntry, layerName: String) {
        val o = overrides()
        o.put(app.pkg, layerName)
        Prefs.layerOverrides = o.toString()
    }

    fun resetMoves() {
        Prefs.layerOverrides = "{}"
    }

    private fun isGame(context: Context, app: AppEntry): Boolean {
        val ai = try {
            context.packageManager.getApplicationInfo(app.pkg, 0)
        } catch (_: Throwable) {
            null
        }
        if (ai != null) {
            if (Build.VERSION.SDK_INT >= 26 && ai.category == ApplicationInfo.CATEGORY_GAME) return true
            @Suppress("DEPRECATION")
            if (ai.flags and ApplicationInfo.FLAG_IS_GAME != 0) return true
        }
        val l = app.label.lowercase()
        return gameWords.any { w -> Regex("\\b${Regex.escape(w)}\\b").containsMatchIn(l) } || app.pkg.contains(".game")
    }

    fun isBankingApp(app: AppEntry): Boolean = isBank(app)

    private fun isBank(app: AppEntry): Boolean {
        val l = app.label.lowercase()
        val p = app.pkg.lowercase()
        return bankWords.any { w -> Regex("\\b${Regex.escape(w)}").containsMatchIn(l) } ||
            listOf("bank", "easypaisa", "jazzcash", "meezan", "hbl", "sadapay", "nayapay", "wallet", "payoneer", "paypal", "binance").any { p.contains(it) }
    }

    private fun category(context: Context, app: AppEntry): Int {
        if (Build.VERSION.SDK_INT < 26) return -1
        return try {
            context.packageManager.getApplicationInfo(app.pkg, 0).category
        } catch (_: Throwable) {
            -1
        }
    }

    fun build(context: Context): List<Layer> {
        val all = AppIndex.visible(context).filter { it.pkg != context.packageName }
        val byPkg = all.groupBy { it.pkg }
        val used = mutableSetOf<String>()
        val ov = overrides()
        val forced = mutableMapOf<String, MutableList<AppEntry>>()
        for (app in all) {
            val name = ov.optString(app.pkg, "")
            if (name.isNotBlank()) {
                forced.getOrPut(name) { mutableListOf() }.add(app)
                used.add(app.key)
            }
        }
        val essentials = mutableListOf<AppEntry>()
        for (pkg in essentialsOrder(context)) {
            val e = byPkg[pkg]?.firstOrNull() ?: continue
            if (e.key in used) continue
            essentials.add(e)
            used.add(e.key)
        }
        val gamesBank = mutableListOf<AppEntry>()
        val social = mutableListOf<AppEntry>()
        val media = mutableListOf<AppEntry>()
        val tools = mutableListOf<AppEntry>()
        for (app in all.sortedBy { it.label.lowercase() }) {
            if (app.key in used) continue
            val l = app.label.lowercase()
            val cat = category(context, app)
            when {
                isGame(context, app) || isBank(app) -> gamesBank.add(app)
                cat == ApplicationInfo.CATEGORY_SOCIAL || socialWords.any { w -> Regex("\\b${Regex.escape(w)}\\b").containsMatchIn(l) } -> social.add(app)
                cat == ApplicationInfo.CATEGORY_VIDEO || cat == ApplicationInfo.CATEGORY_AUDIO || cat == ApplicationInfo.CATEGORY_IMAGE ||
                    cat == ApplicationInfo.CATEGORY_NEWS || mediaWords.any { w -> l.contains(w) } -> media.add(app)
                else -> tools.add(app)
            }
            used.add(app.key)
        }
        val named = linkedMapOf(
            "ESSENTIALS" to essentials,
            "GAMES & BANKING" to gamesBank,
            "SOCIAL" to social,
            "MEDIA" to media,
            "TOOLS" to tools
        )
        for ((name, apps) in forced) {
            named.getOrPut(name) { mutableListOf() }.addAll(0, apps)
        }
        val out = mutableListOf<Layer>()
        for ((name, apps) in named) {
            if (apps.isEmpty()) continue
            if (name == "ESSENTIALS" || apps.size <= MAX_PER_LAYER + 2) {
                out.add(Layer(name, apps.toList()))
            } else {
                val chunks = apps.chunked(MAX_PER_LAYER)
                chunks.forEachIndexed { i, c -> out.add(Layer(if (i == 0) name else "$name ${i + 1}", c)) }
            }
        }
        return out
    }

    fun layerNames(context: Context): List<String> {
        val names = build(context).map { it.name.replace(Regex(" \\d+$"), "") }.distinct()
        return (listOf("ESSENTIALS", "GAMES & BANKING", "SOCIAL", "MEDIA", "TOOLS") + names).distinct()
    }
}
