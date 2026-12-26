package com.skyla.assistant.brain

object Modes {
    private val easy = Regex("^(?:(?:ammi|abbu|ami|abu|easy|simple|parents|bara button|baray button|big button|big buttons)(?: ?(?:abbu|ammi|aur abbu))? (?:mode|wala mode|wali screen|screen))(?: (.+))?$")
    private val bike = Regex("^(?:(?:bike|bike wala|motorcycle|motorbike|riding|ride|car|gari|gaari|driving|drive) mode)(?: (.+))?$|^(?:(?:main |mein )?(?:bike|gari|gaari) (?:chala raha hoon|chala rahi hoon|par hoon)|i'?m (?:riding|driving)|i am (?:riding|driving))$")
    private val off = Regex("\\b(off|band|stop|hatao|khatam|exit|close)\\b")
    private val clip = Regex("^(?:(?:make|create|record) (?:a |me a )?(?:voice )?clip|(?:voice |awaz )?clip banao|apni awaz mein (?:clip|kuch) banao)(?: (?:saying|that says|ke) (.+))?$")

    private val live = Regex("^(?:(?:go |start |open )?live(?: (?:talk|mode|chat|baat karo|baat karte hain|karo|chalao|on|on karo))?|(?:mujh se |mere sath |mere saath )?(?:baat karo|baatein karo|gup shup karo|gupshup karo|gap shap karo)|(?:chalo |aao )?(?:baat karte hain|baatein karte hain|gup shup karte hain)|let'?s (?:talk|chat|have a chat)|talk (?:to|with) me|chat with me)$")

    fun parse(t: String): Cmd? {
        if (live.matches(t)) return Cmd.Control("live")
        if (Madad.wanted(t)) return Cmd.Madad
        easy.find(t)?.let { return Cmd.Mode("easy", !off.containsMatchIn(it.groupValues[1])) }
        bike.find(t)?.let { return Cmd.Mode("bike", !off.containsMatchIn(it.groupValues[1])) }
        clip.find(t)?.let { return Cmd.Clip(it.groupValues[1]) }
        return Pehra.parse(t) ?: Hush.parse(t) ?: Fraud.parse(t) ?: CallTalk.parse(t) ?: Party.parse(t) ?: Ammi.parse(t) ?: Bills.parse(t) ?: Focus.parse(t) ?:
            Ramzan.parse(t) ?: Medicines.parse(t) ?: Quiz.parse(t) ?: Cricket.parse(t)
    }
}
