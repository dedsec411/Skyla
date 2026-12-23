package com.skyla.assistant.brain

object WorldClock {
    private val extra = mapOf(
        "lahore" to "Asia/Karachi", "islamabad" to "Asia/Karachi", "peshawar" to "Asia/Karachi", "multan" to "Asia/Karachi", "quetta" to "Asia/Karachi", "faisalabad" to "Asia/Karachi", "rawalpindi" to "Asia/Karachi", "pakistan" to "Asia/Karachi",
        "makkah" to "Asia/Riyadh", "mecca" to "Asia/Riyadh", "madinah" to "Asia/Riyadh", "medina" to "Asia/Riyadh", "jeddah" to "Asia/Riyadh", "saudi arabia" to "Asia/Riyadh", "saudi" to "Asia/Riyadh", "abu dhabi" to "Asia/Dubai", "uae" to "Asia/Dubai", "sharjah" to "Asia/Dubai",
        "delhi" to "Asia/Kolkata", "new delhi" to "Asia/Kolkata", "mumbai" to "Asia/Kolkata", "india" to "Asia/Kolkata", "beijing" to "Asia/Shanghai", "china" to "Asia/Shanghai", "japan" to "Asia/Tokyo", "korea" to "Asia/Seoul",
        "uk" to "Europe/London", "england" to "Europe/London", "manchester" to "Europe/London", "birmingham" to "Europe/London", "germany" to "Europe/Berlin", "munich" to "Europe/Berlin", "frankfurt" to "Europe/Berlin", "france" to "Europe/Paris", "italy" to "Europe/Rome", "spain" to "Europe/Madrid", "turkey" to "Europe/Istanbul",
        "washington" to "America/New_York", "boston" to "America/New_York", "miami" to "America/New_York", "houston" to "America/Chicago", "dallas" to "America/Chicago", "san francisco" to "America/Los_Angeles", "seattle" to "America/Los_Angeles", "california" to "America/Los_Angeles"
    )
    private val cities by lazy {
        java.util.TimeZone.getAvailableIDs().filter { "/" in it && !it.startsWith("Etc") && !it.startsWith("SystemV") }.associateBy { it.substringAfterLast('/').replace('_', ' ').lowercase() }
    }

    fun zone(city: String): String? = city.lowercase().trim().let { extra[it] ?: cities[it] }
}
