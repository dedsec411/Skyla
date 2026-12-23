package com.skyla.assistant.brain

object RoutineBook {
    @Volatile var all: Map<String, List<String>> = emptyMap()
        private set
    @Volatile private var save: (String) -> Unit = {}

    fun load(text: String, onSave: (String) -> Unit) {
        save = onSave
        all = text.lines().map { it.split("\t") }.filter { it.size >= 2 }.associate { it[0] to it.drop(1) }
    }

    fun steps(text: String): List<String> = text.split(Regex("\\n|,|;|\\bthen\\b", RegexOption.IGNORE_CASE)).map { it.trim().trimEnd('.') }.filter { it.isNotEmpty() }.take(8)

    fun unclear(steps: List<String>): String? = steps.firstOrNull {
        when (understand(it)) {
            null, is Cmd.WhoWhat, is Cmd.RunRoutine, is Cmd.Routine, is Cmd.Cancel -> true
            else -> false
        }
    }

    fun understand(step: String): Cmd? {
        val t = CommandParser.clean(step)
        val first = CommandParser.parse(t)
        return RomanUrdu.take(t, first, RomanUrdu.translate(t))?.let { CommandParser.parse(it.english) } ?: first
    }

    fun put(name: String, steps: List<String>) = store(all + (key(name) to steps.map { it.replace("\t", " ") }))
    fun remove(name: String) = store(all - name)
    private fun key(name: String) = CommandParser.clean(name).replace("\t", " ")

    private fun store(next: Map<String, List<String>>) {
        all = next
        save(next.entries.joinToString("\n") { (k, v) -> (listOf(k) + v).joinToString("\t") })
    }

    fun find(text: String): String? {
        val t = text.removePrefix("run ").removePrefix("start ").removePrefix("do ").removeSuffix(" routine").trim()
        val said = SoundMatch.sounds(t)
        return all.keys.firstOrNull { it == t } ?: all.keys.filter { it.length >= 5 }.map { it to SoundMatch.nearness(said, SoundMatch.sounds(it)) }.filter { it.second >= 0.88f }.maxByOrNull { it.second }?.first
    }
}
