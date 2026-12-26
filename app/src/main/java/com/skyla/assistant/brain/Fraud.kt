package com.skyla.assistant.brain

object Fraud {
    enum class Kind(val why: String, val roman: String) {
        CODE("It wants your secret code. Never tell anyone a code.", "Ye aap ka khufia code maang raha hai. Code kisi ko bhi na batayein."),
        PRIZE("It promises a prize. Real prizes never ask you to pay or call a mobile number.", "Ye inaam ka lalach hai. Asli inaam ke liye paise ya call nahi maangi jati."),
        BISP("It talks about government money, but the real one only comes from 8171.", "Ye sarkari imdad ka naam le raha hai. Asli message sirf 8171 se aata hai."),
        BLOCKED("It says something will be blocked to scare you. Call the number on your card instead.", "Ye block hone se dara raha hai. Card par likhe asli number par call karein."),
        TROUBLE("It asks for money for an emergency from a number you don't know. Call that person yourself first.", "Ye anjaan number emergency ke naam par paise maang raha hai. Pehle us shakhs ko khud call karein."),
        MISTAKE("It says money came to you by mistake. Check your real balance before sending anything.", "Ye keh raha hai paise ghalti se aaye. Bhejne se pehle apna asli balance dekhein."),
        PARCEL("It wants a fee for a parcel. Check with the courier's own website.", "Ye parcel ki fees maang raha hai. Courier ki apni website par check karein."),
        EARN("It promises easy money. That is how these scams start.", "Ye asaan paison ka lalach hai. Aise hi fraud shuru hota hai."),
        REMOTE("It wants you to install an app that lets a stranger control your phone.", "Ye aisi app lagwana chahta hai jis se ajnabi aap ka phone chala sake."),
        POLICE("It pretends to be the police or a government office.", "Ye police ya sarkari daftar ban kar dara raha hai."),
        SIGNS("It has several signs of a scam. Don't send money, open links or share a code.", "Is mein fraud ki kai nishaniyan hain. Paise na bhejein, link na kholein, code na dein.")
    }

    data class Verdict(val score: Int, val kind: Kind?) {
        val bad get() = score >= 3 && kind != null
    }

    private fun r(s: String) = Regex(s)

    private val link = r("https?://|www\\.|\\b[a-z0-9-]{2,}\\.(?:xyz|top|click|online|site|live|shop|info|link|vip|club|buzz|icu|cc|tk|ml|ga|win)\\b|\\bbit\\.ly|tinyurl|cutt\\.ly|is\\.gd|t\\.ly|wa\\.me|t\\.me|rb\\.gy|shorturl")
    private val oddLink = r("\\b[a-z0-9-]{2,}\\.(?:xyz|top|click|online|site|live|shop|info|link|vip|club|buzz|icu|cc|tk|ml|ga|win)\\b|bit\\.ly|tinyurl|cutt\\.ly|is\\.gd|\\bt\\.ly|rb\\.gy|shorturl|wa\\.me")
    private val known = r("(?:https?://)?(?:[a-z0-9-]+\\.)*(?:zoom\\.us|google\\.com|goo\\.gl|youtube\\.com|youtu\\.be|github\\.com|gov\\.pk|edu\\.pk|microsoft\\.com|instagram\\.com|facebook\\.com|olx\\.com\\.pk|daraz\\.pk)(?:/\\S*)?")
    private val mobile = r("(?:\\+?92|0)[ -]?3\\d{2}[ -]?\\d{7}|\\b03\\d{2}[ -]?\\d{3}[ -]?\\d{4}\\b")
    private val reach = r("\\b(call|contact|whatsapp|rabta|raabta|raabita|msg|message|dial|click|visit|open)\\b|رابطہ|کال|کلک")

    private val warnsYou = r("(?:do ?n'?t|do not|never|not|na|nahi|mat|kabhi)(?: \\w+){0,4} (?:share|disclose|tell|give|batayein|bataen|batain|bataye|batana|batao|dein|den|karein|karen|kijiye|kren)|(?:share|sharing|shar) (?:na|nahi|mat|not)|kisi (?:ko|se|ke sath|ke saath)(?: bhi)?(?: \\w+){0,3} (?:na|mat|nahi)|kisi ko na|will never ask|never asks?|شیئر نہ|نہ بتائیں|کسی کو نہ|کسی کے ساتھ")
    private val code = r("\\botp\\b|\\bo t p\\b|one time (?:password|code|pin)|(?:verification|confirmation|security|whatsapp|secret|\\d|six|chay|char|chaar|four)[ -]?(?:digits?|hindson|hindsay)?(?: ka| ki| wala)? (?:code|pin)\\b|\\b(?:atm|card|account|easypaisa|jazzcash|mpin|m-pin)(?: ka| ki)? (?:pin|password|code|number|mpin)\\b|\\bcvv\\b|\\bmpin\\b|code (?:aaya|aya|ayega|aayega|aaye|aye|gaya|bheja|send kiya|came)|(?:mobile|phone|number|sms) (?:par|pe|pr|mein|me)(?: \\w+){0,2} code|او ٹی پی|کوڈ|پن کوڈ")
    private val giveMe = r("\\b(bhej|bhejo|bhejen|bhejein|bhejdo|bhej do|bhej dein|send|batao|bata|bataen|batayein|batain|bataye|share|forward|tell|reply|provide|de do|dein|den|de dein|dedo|enter|submit|darj|confirm|likh|batana|bata dena|bhejna|bhej dena|likhein|dijiye|dijiyega|puchna|bol do|reply with)\\b|بھیج|بتا|شیئر")

    private val prize = r("\\b(inaam|inam|inaami|prize|lottery|lotry|lucky draw|luckydraw|qurandazi|qurra andazi|winner|win|won|jeeta|jeet|jeeti|jeet liya|jeeto pakistan|game show|congratulations|congratulation|congrats|mubarak ho|mubarak|reward|gift|free iphone|jackpot|gari nikli|gaari nikli)\\b|انعام|لاٹری|مبارک ہو|قرعہ")
    private val claim = r("\\b(nikla|nikli|nikal|nikle|claim|hasil|vasool|wasool|wasul|selected|chuna|muntakhib|lucky|receive|collect|registration|register|fees?|tax|jeeta|jeeti|jeet|won|winner)\\b|حاصل|نکل|جیت|وصول")
    private val money = r("\\b(?:rs|pkr|rupees|rupay|rupaye|rupe|rupees)\\.?\\b|\\b\\d[\\d,]{3,}\\b|\\b(?:lakh|lac|crore|hazar|hazaar|k|dollar|dollars|usd)\\b|\\$|روپے|لاکھ|ہزار|کروڑ")
    private val pay = r("\\b(paise|paisay|paisy|paisa|raqam|raqm|amount|money|cash|easypaisa|easy paisa|jazzcash|jazz cash|load|balance|udhaar|rupay|rupees|rs|fees?)\\b|پیسے|رقم|ایزی پیسہ|جاز کیش")

    private val bisp = r("\\b(bisp|benazir|ehsaas|ehsas|8171|kafalat|kafaalat|imdadi raqam|imdadi|ramzan package|ration card|himmat card|kisan card|laptop scheme|qist)\\b|بینظیر|احساس|امدادی|قسط")
    private val locked = r("\\b(?:account|sim|number|whatsapp|card|atm|service|connection|khata|easypaisa|jazzcash)\\b.{0,40}\\b(?:block|blocked|band|suspend|suspended|expire|expired|expiring|deactivat\\w*|disable|disabled|freeze|frozen|closed|cut|restricted|limited)\\b|\\b(?:block|band|suspend)\\b.{0,30}\\b(?:account|sim|card|number|khata)\\b|(?:اکاؤنٹ|سم|کارڈ|نمبر).{0,30}(?:بلاک|بند)|(?:بلاک|بند).{0,30}(?:اکاؤنٹ|سم|کارڈ)")
    private val act = r("\\b(verify|verification|update|confirm|tasdeeq|tasdiq|restore|activate|reactivate|unblock|kyc|biometric)\\b|تصدیق")
    private val trouble = r("\\b(accident|hospital|haspatal|haspital|emergency|police|thana|thaane|thanay|giraftar|arrest|arrested|operation|musibat|mushkil mein|majboori|jail|zakhmi|icu|khoon)\\b|حادثہ|ہسپتال|ایکسیڈنٹ|پولیس|تھانے|ایمرجنسی")
    private val kin = r("\\b(beta|bete|bhai|abbu|ammi|chacha|chachu|mamu|mamoo|cousin|dost|uncle|main bol raha|main bol rahi|pehchana|pehchaana|naya number|new number|mera number|phone gum|phone toot)\\b|بیٹا|بھائی|امی|ابو|نیا نمبر")
    private val sendMoney = r("\\b(bhej|bhejo|bhejen|bhejein|bhejdo|bhej do|send|transfer|karwa|karwao|karwa do|kar do|kardo|kar dein|kar den|kardein|karein|chahiye|chahye|zaroorat|wapas|return|jama|deposit|pay)\\b|بھیج|ٹرانسفر|واپس")
    private val mistake = r("\\b(?:ghalti|galti|ghalati|ghaltee|mistake|mistakenly|galat|ghalat|wrong)\\b")
    private val parcel = r("\\b(parcel|parcell|courier|delivery|package|shipment|tcs|leopards|m&p|pakistan post|customs|pakpost|post office)\\b|پارسل|کورئیر")
    private val address = r("\\b(address|fee|fees|charges|customs|undelivered|deliver nahi|failed|pending|update|unpaid|return)\\b|ایڈریس|فیس")
    private val earn = r("\\b(ghar baithe|ghar bethe|work from home|online kaam|online job|online earning|part time|part-time|daily earn\\w*|earn|earning|kamayein|kamain|kamayen|kamao|roz ke|rozana|investment|invest|double|profit|munafa|trading|forex|crypto|bitcoin|like karne|subscribe karne|task complete|tasks?|commission|binance)\\b|گھر بیٹھے|کمائیں|منافع")
    private val work = r("\\b(job|jobs|naukri|visa|salary|tankhwa|vacancy|bharti|dubai|loan|qarza)\\b|نوکری|قرضہ")
    private val upfront = r("\\b(registration|register|processing|advance|security|token|tax|visa) ?(?:karne ke liye |ke liye |ki |ka )?(?:\\w+ ){0,2}(?:fee|fees|charges|amount|raqam)|(?:fee|fees|charges) (?:jama|ada|bhej|pay|easypaisa|jazzcash|send)")
    private val figure = r("(?<!\\d)\\d{4,6}(?!\\d)")
    private val remote = r("\\b(anydesk|any desk|teamviewer|team viewer|quicksupport|quick support|rustdesk|airdroid|ultraviewer|screen share|alpemix|supremo)\\b")
    private val install = r("\\b(install|download|laga|lagao|lagayein|lagaein|open|kholein|kholo|kholain|code|id|play store|chahiye|karein|karen)\\b")
    private val office = r("\\b(fia|fbr|nadra|cyber ?crime|state bank|sbp|police|pta|anti corruption|nab|court|adalat|warrant|inspector|sub inspector|sho|head office|helpline|bank manager|bank officer|bank se)\\b|ایف آئی اے|نادرا|پولیس|سٹیٹ بینک|عدالت")
    private val threat = r("\\b(case|fir|warrant|giraftar|arrest|fine|jurmana|karwai|karwaai|legal action|qanooni|blacklist|jail|illegal)\\b|کارروائی|گرفتار|جرمانہ")
    private val hurry = r("\\b(foran|fauran|foren|fori|urgent|urgently|immediately|jaldi|aaj hi|last chance|akhri mauqa|akhri moqa|warna|within 24|24 hours|24 ghante|24 ghanton|abhi|limited time|expire)\\b|فوری|فوراً|ورنہ|آخری موقع")

    private val secret = r("\\botp\\b|\\bcvv\\b|\\bm-?pin\\b|\\bpin\\b|\\bcnic\\b|shanakhti card|id card number|bank details?|account details?|card details?|(?:card|bank|account|atm)(?: \\w+){0,4} (?:number|digit|digits|pin|password|details?)|\\b(?:teen|3|four|chaar|4|six|chay|6|sola|16)[ -]?digits?\\b|password|شناختی کارڈ|پن|او ٹی پی")
    private val arrived = r("(?:code|otp|digits?)(?: \\w+){0,4} (?:aaya|aya|aayega|ayega|aaye|aye|gaya|bheja|bhej diya|send kiya|kiya hai|came|sent|received)|(?:digit|verification|whatsapp|confirmation)(?: ka| ki)? (?:code|otp)")
    private val bait2 = r("(?:video|photo|pic|picture|tasveer)(?: \\w+){0,3} (?:of you|tumhari|aap ki|teri)|(?:tumhari|aap ki|teri|your) (?:video|photo|pic|tasveer)|is this you|ye tum ho")
    private val posing = r("(?:baat kar raha|baat kar rahi|bol raha|bol rahi|baat karraha|calling from|speaking from|on behalf of) ?(?:hoon|hun|hain|hai)?|\\b(?:helpline|help line|customer care|head office|manager|officer|inspector|support team|security team|agent|numainda|representative|department|official)\\b|(?:bank|pta|fia|nadra|jazz|easypaisa|olx|daraz|police|bisp|company|office) (?:se|ki taraf se)\\b|\\bdear (?:winner|customer|user|sir|madam|account holder)\\b|بات کر رہا")
    private val loss = r("\\b(?:block|blocked|band(?! hot| tha| thi)|bund|suspend|suspended|banned|ban|expire|expired|disconnect|disconnected|deactivat\\w*|terminate|terminated|delete|deleted|cancel|cancelled|kat|cut|zabt|case|fir|arrest|giraftar|warrant|jurmana|fine|penalty|legal action|reported|restricted|locked|on hold|phans gaya|phas gaya)\\b|بلاک|بند|جرمانہ|گرفتار")
    private val lure = r("\\b(?:inaam|inam|prize|lottery|lucky draw|winner|won|jeeta|jeeti|jeete|grant|reward|cashback|bonus|gift|free|muft|scheme|package|imdad|qist|loan|qarza|profit|munafa|kamao|kamayein|kamain|earn|earning|double|investment|invest|selected|chuna gaya|offer|visa|scholarship|refund|subsidy|laptop scheme|bisp|ehsaas|benazir|jeet gaye|nikla hai)\\b|انعام|مفت|قرض|سکیم")
    private val demand = r("\\b(?:bhej(?! rah| diy)|bhejo|bhejein|bhejen|bhej do|bhej dein|send|transfer|pay|jama|deposit|karwa|karwao|karwayein|easypaisa kar\\w*|jazzcash kar\\w*|ada|fees?|charges|advance|khareed\\w*)\\b|بھیج|ادا کر|جمع")
    private val tap = r("\\b(?:click|visit|open|khol\\w*|tap|link|install|download|scan|join|register|login|log in|verify|update|vote)\\b|کلک|لنک")

    private fun signs(t: String, stranger: Boolean, real: Boolean, phone: Boolean, web: Boolean, odd: Boolean, safe: Boolean): Pair<Double, Kind?> {
        val cash = money.containsMatchIn(t) || figure.containsMatchIn(t)
        val bank = (stranger || real || phone || odd || arrived.containsMatchIn(t)) && secret.containsMatchIn(t) && giveMe.containsMatchIn(t) && !safe && !wifi.containsMatchIn(t)
        val scare = loss.containsMatchIn(t)
        val bait = lure.containsMatchIn(t)
        val pose = posing.containsMatchIn(t)
        val wants = demand.containsMatchIn(t) && (cash || pay.containsMatchIn(t))
        var s = 0.0
        if (stranger) s += 1.0
        if (bank) s += if (real) 1.0 else 2.5
        if (scare) s += 1.2
        if (bait) s += if (cash) 1.8 else 1.0
        if (pose) s += 1.0
        if (wants && (stranger || phone || odd)) s += 1.3
        if (odd) s += 2.3 else if (web && stranger) s += 1.2
        if (phone) s += 1.5
        if (odd && tap.containsMatchIn(t)) s += 0.7
        if (hurry.containsMatchIn(t)) s += 0.6
        if (odd && bait2.containsMatchIn(t)) s += 1.7
        if (stranger && bait && web) s += 0.6
        if (stranger && mistake.containsMatchIn(t) && cash) s += 1.5
        if (stranger && upfront.containsMatchIn(t) && cash) s += 1.0
        if (trouble.containsMatchIn(t) && wants) s += 1.0
        if (parcel.containsMatchIn(t) && wants && stranger) s += 1.0
        if (real && !phone && !odd) s -= 1.5
        val kind = when {
            bank -> Kind.CODE
            parcel.containsMatchIn(t) && (wants || odd) -> Kind.PARCEL
            trouble.containsMatchIn(t) && wants -> Kind.TROUBLE
            bisp.containsMatchIn(t) -> Kind.BISP
            prize.containsMatchIn(t) || bait && !earn.containsMatchIn(t) && !work.containsMatchIn(t) -> if (prize.containsMatchIn(t)) Kind.PRIZE else Kind.SIGNS
            earn.containsMatchIn(t) || work.containsMatchIn(t) -> Kind.EARN
            office.containsMatchIn(t) && scare -> Kind.POLICE
            scare -> Kind.BLOCKED
            else -> Kind.SIGNS
        }
        return s to kind
    }

    private val wifi = r("\\b(wifi|wi-fi|netflix|assignment|homework|project|github|python|java|c\\+\\+|kotlin|promo|discount|coupon|voucher|qr|course|class|google classroom|zoom|meeting|teams|barcode|dress|zip|postal|area|lab)\\b")

    private val digits = r("\\d")

    fun strange(sender: String) = sender.count { it.isDigit() } >= 9
    fun official(sender: String): Boolean {
        val s = sender.trim()
        return s.isNotEmpty() && (s.count { it.isDigit() } in 3..6 && s.none { it.isLetter() } || s.none { it.isDigit() || it == ' ' } && s.length in 2..11 && s.any { it.isUpperCase() } && s.count { it.isUpperCase() } * 2 >= s.length)
    }

    private val brands = setOf("hbl", "ubl", "mcb", "abl", "nbp", "meezan", "meezan bank", "easypaisa", "jazzcash", "nayapay", "sadapay", "faysalbank", "alfalah", "bank alfalah", "jazz", "zong", "telenor", "ufone", "ptcl", "nadra", "fbr", "daraz", "foodpanda", "careem", "indrive", "yango", "tcs", "leopards", "askari", "js bank", "silkbank", "bop", "hmb", "scb", "google", "whatsapp", "k-electric", "sngpl", "lesco", "iesco", "pesco")

    fun check(sender: String, text: String): Verdict {
        val t = " " + text.lowercase().replace('’', '\'').replace(Regex("[\\u200b-\\u200f\\u202a-\\u202e]"), "").replace(Regex("\\s+"), " ") + " "
        if (t.length < 12) return Verdict(0, null)
        val scores = HashMap<Kind, Int>()
        fun add(k: Kind, n: Int) {
            scores[k] = (scores[k] ?: 0) + n
        }
        val stranger = strange(sender)
        val real = official(sender) || sender.trim().lowercase() in brands
        val phone = mobile.containsMatchIn(t)
        val web = link.containsMatchIn(t.replace(known, " "))
        val odd = oddLink.containsMatchIn(t)
        val told = reach.containsMatchIn(t)
        val safe = warnsYou.containsMatchIn(t)

        val friend = !stranger && !real && !phone && !odd
        val came = !friend || arrived.containsMatchIn(t)
        if (came && code.containsMatchIn(t) && giveMe.containsMatchIn(t) && !wifi.containsMatchIn(t) && !(safe && !phone && !odd)) add(Kind.CODE, if (real && !phone && !odd) 1 else 4)
        if (prize.containsMatchIn(t) && claim.containsMatchIn(t) && (money.containsMatchIn(t) || r("iphone|bike|gari|gaari|car|umrah|tola|motorcycle|انعام").containsMatchIn(t))) add(Kind.PRIZE, 1 + (if (odd) 3 else if (phone || web) 2 else 0) + (if (told) 1 else 0) + (if (stranger) 1 else 0) + if (stranger && upfront.containsMatchIn(t)) 2 else 0)
        if (bisp.containsMatchIn(t) && sender.trim() != "8171") add(Kind.BISP, (if (money.containsMatchIn(t) || pay.containsMatchIn(t)) 1 else 0) + (if (phone || odd) 3 else if (web) 1 else 0) + (if (stranger) 2 else 0) + if (told) 0 else -1)
        if (locked.containsMatchIn(t)) add(Kind.BLOCKED, 1 + (if (phone) 3 else 0) + (if (odd) 3 else if (web && !real) 2 else 0) + (if (act.containsMatchIn(t)) 1 else 0) + if (stranger) 1 else 0)
        if (trouble.containsMatchIn(t) && (pay.containsMatchIn(t) || figure.containsMatchIn(t)) && sendMoney.containsMatchIn(t)) add(Kind.TROUBLE, (if (stranger) 4 else 1) + if (kin.containsMatchIn(t) && stranger) 1 else 0)
        if (stranger && kin.containsMatchIn(t) && (pay.containsMatchIn(t) || figure.containsMatchIn(t)) && sendMoney.containsMatchIn(t) && r("naya number|new number|phone gum|phone toot|pehchana|pehchaana|main bol|نیا نمبر").containsMatchIn(t)) add(Kind.TROUBLE, 4)
        if (mistake.containsMatchIn(t) && pay.containsMatchIn(t) && r("\\b(wapas|return|bhej|send|transfer|refund)\\b").containsMatchIn(t) && r("account|easypaisa|easy paisa|jazzcash|jazz cash|load|balance|transfer|number").containsMatchIn(t)) add(Kind.MISTAKE, if (stranger) 4 else if (phone) 3 else 1)
        if (parcel.containsMatchIn(t) && address.containsMatchIn(t) && (odd || web && !real)) add(Kind.PARCEL, 3 + (if (odd) 1 else 0) + if (pay.containsMatchIn(t) || hurry.containsMatchIn(t)) 1 else 0)
        if (earn.containsMatchIn(t) && money.containsMatchIn(t) && r("ghar baithe|ghar bethe|work from home|online|part[ -]time|daily|roz|rozana|double|guarantee\\w*|profit|munafa|like karne|tasks?|گھر بیٹھے|منافع").containsMatchIn(t)) add(Kind.EARN, 1 + (if (phone || odd || web) 2 else 0) + (if (stranger) 1 else 0) + if (told) 1 else 0)
        if (work.containsMatchIn(t) && upfront.containsMatchIn(t) && money.containsMatchIn(t) && (stranger || phone)) add(Kind.EARN, 4)
        if (remote.containsMatchIn(t) && install.containsMatchIn(t)) add(Kind.REMOTE, if (stranger || real || sender.isBlank()) 4 else 3)
        if (office.containsMatchIn(t) && (threat.containsMatchIn(t) || act.containsMatchIn(t)) && (phone || odd || stranger)) add(Kind.POLICE, 3 + if (pay.containsMatchIn(t) || phone || odd) 1 else 0)

        val warned = r("\\b(beware|fraud se bach|fraudulent|scam|jaali|hoshiyar|khabardar|report fraud)\\b").containsMatchIn(t) && !odd
        val (total, kind) = signs(t, stranger, real, phone, web, odd, safe)
        val whole = if (warned) Verdict(0, null) else Verdict((total + 0.1).toInt(), kind)
        val top = scores.maxByOrNull { it.value } ?: return whole
        var s = top.value
        if (hurry.containsMatchIn(t)) s++
        if (scores.size > 1) s++
        if (real && !phone && !odd) s -= 2
        if (!stranger && !real && top.key != Kind.CODE && !phone && !web) s--
        if (warned) s -= 3
        return if (s >= 4 || s >= whole.score) Verdict(s.coerceAtLeast(0), top.key) else whole
    }

    private val hasCode = r("\\b(?:otp|code|pin|password|verification)\\b|کوڈ")
    fun isCode(text: String): Boolean {
        val t = text.lowercase()
        return hasCode.containsMatchIn(t) && r("(?<!\\d)\\d{3}[- ]?\\d{3}(?!\\d)|(?<!\\d)\\d{4,8}(?!\\d)").containsMatchIn(t)
    }

    val remoteApps = setOf("com.anydesk.anydeskandroid", "com.teamviewer.quicksupport.market", "com.teamviewer.quicksupport.addon.samsung", "com.teamviewer.host.market", "com.carriez.flutter_hbb", "com.sand.airdroid", "com.sand.airmirror", "com.rsupport.mobizen.live", "com.ultraviewer", "com.zoho.assist.agent")

    private val ask = Regex("^(?:(?:is |kya )?(?:this|that|ye|yeh|wo|woh)(?: wala)?(?: message| sms| msg)? (?:a )?(?:fraud|scam|fake|asli|naqli|jhoot|dhoka)(?: hai| he| to nahi| to nahi hai| message)?|(?:check|dekho|check karo) (?:this|the last|last|ye|akhri|mera akhri)? ?(?:message|sms|msg)(?: for (?:fraud|scams?))?(?: check karo| dekho)?|(?:fraud|scam) (?:check|check karo|to nahi)|(?:akhri|last|ye|yeh) (?:message|sms|msg) (?:check karo|fraud hai|asli hai|sahi hai))$")
    private val guard = Regex("^(?:(?:fraud|scam) (?:guard|alert|alerts|protection|se bachao|se bachana)|(?:turn (on|off) )?(?:the )?(?:fraud|scam) (?:guard|alerts?|protection))(?: (on|off|on karo|off karo|band karo|chalao|shuru karo))?$")

    fun parse(t: String): Cmd? {
        if (ask.matches(t)) return Cmd.Scam("check")
        guard.find(t)?.let { return Cmd.Scam(if (Regex("\\b(off|band)\\b").containsMatchIn(t)) "off" else "on") }
        return null
    }
}
