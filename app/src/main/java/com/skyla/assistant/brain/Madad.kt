package com.skyla.assistant.brain

object Madad {
    data class Person(val name: String, val number: String)

    @Volatile var people: List<Person> = emptyList()
        private set
    @Volatile private var save: (String) -> Unit = {}

    fun load(text: String, onSave: (String) -> Unit) {
        save = onSave
        people = text.lines().map { it.split("\t") }.filter { it.size == 2 && it[1].isNotBlank() }.map { Person(it[0], it[1]) }
    }

    private fun put(l: List<Person>) {
        people = l.distinctBy { digits(it.number) }.take(6)
        save(people.joinToString("\n") { "${it.name.replace(Regex("[\\t\\n]"), " ")}\t${it.number}" })
    }

    private fun digits(n: String) = n.filter { it.isDigit() }.takeLast(9)
    fun add(p: Person) = put(people + p)
    fun remove(p: Person) = put(people - p)

    private val call = Regex("^(?:skyla )?(?:madad|madad madad|madad karo|meri madad karo|mujhe madad chahiye|mujhe madad chahye|bachao|bachao bachao|emergency|help help|help me help me|it'?s an emergency|this is an emergency|i need help now|send help|call for help)$")
    fun wanted(t: String) = call.matches(t)

    fun message(name: String, place: Pair<Double, Double>?, minutesOld: Int?): String {
        val who = name.ifBlank { "Main" }
        val where = place?.let { " Location" + (if (minutesOld != null && minutesOld > 5) " ($minutesOld min purani)" else "") + ": https://maps.google.com/?q=%.5f,%.5f".format(java.util.Locale.US, it.first, it.second) } ?: " Location nahi mili."
        return (if (name.isBlank()) "MADAD chahiye! Mujhe foran call karo." else "MADAD! $who ko foran call karo, madad chahiye.") + where
    }
}
