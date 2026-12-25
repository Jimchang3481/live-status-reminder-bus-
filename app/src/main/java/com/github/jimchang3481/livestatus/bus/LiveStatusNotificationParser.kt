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

    private val emojiAndWhitespaceRegex = Regex(
        """[\x{1F300}-\x{1F5FF}\x{1F900}-\x{1F9FF}\x{1F600}-\x{1F64F}\x{1F680}-\x{1F6FF}\x{2600}-\x{26FF}\x{2700}-\x{27BF}\s]+$""",
    )
    private val bracketRegex = Regex("""^(.+?)\s*[\[(（【](.+?)[\])）】]""")
    private val whitespaceRegex = Regex("""\s+""")
    private val timeRegex = Regex("""(?:約\s*)?(\d+)\s*(?:分鐘?|mins?|minutes?|m\b)""", RegexOption.IGNORE_CASE)

    private val endedKeywords = listOf(
        "末班車已駛離",
        "末班已過",
        "末班車已過",
        "尚未發車",
        "未發車",
        "今日未營運",
        "今日停駛",
        "交管不停靠",
        "已過站",
        "已離站",
        "提醒已取消",
        "已結束",
    )

    private val approachingKeywords = listOf(
        "進站中",
        "即將進站",
        "即將到站",
        "將到站",
        "已進站",
        "到站中",
        "進站",
        "1 分鐘內",
        "1分鐘內",
        "不到 1 分",
        "不到1分",
        "arriving",
        "approaching",
    )

    @JvmStatic
    fun parseBus(notificationTitle: String?, notificationText: String?): BusUpdate {
        if (notificationTitle.isNullOrBlank() && notificationText.isNullOrBlank()) {
            return BusUpdate(BusEvent.NONE)
        }

        val cleanTitle = notificationTitle?.replace(emojiAndWhitespaceRegex, "")?.trim().orEmpty()
        val cleanText = notificationText?.replace(emojiAndWhitespaceRegex, "")?.trim().orEmpty()
        val combined = listOf(cleanText, cleanTitle)
            .filter(String::isNotBlank)
            .joinToString("\n")
        val combinedLower = combined.lowercase(Locale.ROOT)

        if (endedKeywords.any { combinedLower.contains(it) }) {
            return BusUpdate(BusEvent.NONE)
        }

        var route: String? = null
        var station: String? = null

        val bracketMatch = bracketRegex.find(cleanTitle)
        if (bracketMatch != null) {
            route = bracketMatch.groupValues[1].trim().takeIf(String::isNotBlank)
            station = bracketMatch.groupValues[2].trim().takeIf(String::isNotBlank)
        } else if (cleanTitle.isNotBlank()) {
            val parts = cleanTitle.split(whitespaceRegex, limit = 2)
            if (parts.size == 2) {
                route = parts[0].trim().takeIf(String::isNotBlank)
                station = parts[1].trim().takeIf(String::isNotBlank)
            } else {
                route = cleanTitle
            }
        }

        val textLower = cleanText.lowercase(Locale.ROOT)
        val titleLower = cleanTitle.lowercase(Locale.ROOT)

        var event = BusEvent.NONE
        var remainingMinutes: Int? = null

        if (
            approachingKeywords.any { textLower.contains(it) } ||
            approachingKeywords.any { titleLower.contains(it) }
        ) {
            event = BusEvent.APPROACHING
            remainingMinutes = 0
        } else {
            val timeMatch = timeRegex.find(cleanText) ?: timeRegex.find(cleanTitle)
            if (timeMatch != null) {
                val mins = timeMatch.groupValues[1].toIntOrNull()
                if (mins != null) {
                    if (mins <= 0) {
                        event = BusEvent.APPROACHING
                        remainingMinutes = 0
                    } else {
                        event = BusEvent.ON_THE_WAY
                        remainingMinutes = mins
                    }
                }
            }
        }

        if (event == BusEvent.NONE) {
            return BusUpdate(BusEvent.NONE)
        }

        return BusUpdate(
            event = event,
            route = route,
            station = station,
            remainingMinutes = remainingMinutes,
        )
    }
}
