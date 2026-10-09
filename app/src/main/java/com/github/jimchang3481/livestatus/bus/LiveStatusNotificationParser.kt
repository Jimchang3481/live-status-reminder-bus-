package com.github.jimchang3481.livestatus.bus

import java.util.Locale

object LiveStatusNotificationParser {

    enum class BusEvent {
        NONE,
        APPROACHING,
        ON_THE_WAY,
    }

    data class BusUpdate(
        val event: BusEvent,
        val route: String? = null,
        val station: String? = null,
        val remainingMinutes: Int? = null,
    )

    private val emojiAndWhitespaceRegex = Regex("""[\x{1F300}-\x{1F5FF}\x{1F900}-\x{1F9FF}\x{1F600}-\x{1F64F}\x{1F680}-\x{1F6FF}\x{2600}-\x{26FF}\x{2700}-\x{27BF}\s]+$""")
    private val timeRegex = Regex("""(?:約\s*)?(\d+)\s*分鐘?""")

    @JvmStatic
    fun parseBus(notificationTitle: String?, notificationText: String?): BusUpdate {
        if (notificationTitle.isNullOrBlank() && notificationText.isNullOrBlank()) {
            return BusUpdate(BusEvent.NONE)
        }

        val cleanTitle = notificationTitle?.replace(emojiAndWhitespaceRegex, "")?.trim() ?: ""
        var route: String? = null
        var station: String? = null
        
        // Parse "Route (Station)" or "Route [Station]"
        val bracketMatch = Regex("""^(.+?)\s*[\[(](.+?)[\])]\s*$""").find(cleanTitle)
        if (bracketMatch != null) {
            route = bracketMatch.groupValues[1].trim()
            station = bracketMatch.groupValues[2].trim()
        } else {
            val parts = cleanTitle.split(Regex("""\s+"""), limit = 2)
            if (parts.size == 2) {
                route = parts[0].trim()
                station = parts[1].trim()
            } else {
                route = cleanTitle.takeIf { it.isNotBlank() }
            }
        }

        val cleanText = notificationText?.replace(emojiAndWhitespaceRegex, "")?.trim() ?: ""
        var event = BusEvent.NONE
        var remainingMinutes: Int? = null

        val approachingKeywords = listOf("將到站", "即將到站", "即將進站", "進站中", "進站")
        if (approachingKeywords.any { cleanText.contains(it) }) {
            event = BusEvent.APPROACHING
            remainingMinutes = 0
        } else {
            val timeMatch = timeRegex.find(cleanText)
            if (timeMatch != null) {
                val mins = timeMatch.groupValues[1].toIntOrNull()
                if (mins == 0) {
                    event = BusEvent.APPROACHING
                    remainingMinutes = 0
                } else {
                    event = BusEvent.ON_THE_WAY
                    remainingMinutes = mins
                }
            } else if (cleanText.isNotEmpty()) {
                event = BusEvent.ON_THE_WAY
            }
        }

        return BusUpdate(
            event = event,
            route = route,
            station = station,
            remainingMinutes = remainingMinutes
        )
    }
}
