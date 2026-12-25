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

    data class ParseResult(
        val update: BusUpdate,
        val reason: String,
    )

    private val emojiAndWhitespaceRegex = Regex(
        """[\x{1F300}-\x{1F5FF}\x{1F900}-\x{1F9FF}\x{1F600}-\x{1F64F}\x{1F680}-\x{1F6FF}\x{2600}-\x{26FF}\x{2700}-\x{27BF}\s]+$""",
    )
    private val bracketRegex = Regex("""^(.+?)\s*[\[(（【](.+?)[\])）】]""")
    private val whitespaceRegex = Regex("""\s+""")
    private val duplicateStationSuffixRegex = Regex("""站{2,}$""")
    private val timeRegex = Regex("""(?:約\s*)?(\d+)\s*(?:分鐘?|mins?|minutes?|m\b)""", RegexOption.IGNORE_CASE)

    /**
     * Bus+ scheduled / standby notifications (e.g. "將於 5:07 PM ~ 5:37 PM 期間及公車到站 30 內發送通知").
     * These indicate an armed reminder window, NOT an active bus arrival countdown.
     */
    private val standbyKeywords = listOf(
        "發送通知",
        "发送通知",
        "期間及公車",
        "期间及公车",
        "將於",
        "将于",
        "排程提醒",
        "提醒已設定",
        "提醒設定",
        "通知設定",
        "will notify",
        "will send",
        "scheduled reminder",
        "notification scheduled",
    )

    private val endedKeywords = listOf(
        "末班車已駛離",
        "末班车已驶离",
        "末班已過",
        "末班車已過",
        "尚未發車",
        "尚未发车",
        "未發車",
        "未发车",
        "今日未營運",
        "今日停駛",
        "交管不停靠",
        "已過站",
        "已过站",
        "已離站",
        "已离站",
        "提醒已取消",
        "已結束",
        "last bus",
        "not in service",
        "departed",
        "reminder cancel",
    )

    private val approachingKeywords = listOf(
        "進站中",
        "进站中",
        "即將進站",
        "即将进站",
        "即將到站",
        "即将到站",
        "將到站",
        "将到站",
        "已進站",
        "已进站",
        "到站中",
        "進站",
        "进站",
        "1 分鐘內",
        "1分鐘內",
        "1 分钟内",
        "1分钟内",
        "不到 1 分",
        "不到1分",
        "less than 1 min",
        "< 1 min",
        "arriving",
        "approaching",
    )

    @JvmStatic
    fun parseBus(notificationTitle: String?, notificationText: String?): BusUpdate =
        parseBusWithReason(notificationTitle, notificationText).update

    fun parseBusWithReason(notificationTitle: String?, notificationText: String?): ParseResult {
        if (notificationTitle.isNullOrBlank() && notificationText.isNullOrBlank()) {
            return ParseResult(BusUpdate(BusEvent.NONE), "empty")
        }

        val cleanTitle = notificationTitle?.replace(emojiAndWhitespaceRegex, "")?.trim().orEmpty()
        val cleanText = notificationText?.replace(emojiAndWhitespaceRegex, "")?.trim().orEmpty()
        val combined = listOf(cleanText, cleanTitle)
            .filter(String::isNotBlank)
            .joinToString("\n")
        val combinedLower = combined.lowercase(Locale.ROOT)

        if (standbyKeywords.any { combinedLower.contains(it) }) {
            return ParseResult(BusUpdate(BusEvent.NONE), "standby_reminder")
        }

        if (endedKeywords.any { combinedLower.contains(it) }) {
            return ParseResult(BusUpdate(BusEvent.NONE), "ended_or_inactive")
        }

        var route: String? = null
        var station: String? = null

        val bracketMatch = bracketRegex.find(cleanTitle)
        if (bracketMatch != null) {
            route = bracketMatch.groupValues[1].trim().takeIf(String::isNotBlank)
            station = normalizeStationName(bracketMatch.groupValues[2])
        } else if (cleanTitle.isNotBlank()) {
            val parts = cleanTitle.split(whitespaceRegex, limit = 2)
            if (parts.size == 2) {
                route = parts[0].trim().takeIf(String::isNotBlank)
                station = normalizeStationName(parts[1])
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
            return ParseResult(BusUpdate(BusEvent.NONE), "no_eta_matched")
        }

        val update = BusUpdate(
            event = event,
            route = route,
            station = station,
            remainingMinutes = remainingMinutes,
        )
        val reason = if (event == BusEvent.APPROACHING) {
            "approaching(${route ?: "?"})"
        } else {
            "on_the_way(${route ?: "?"}, ${remainingMinutes}m)"
        }
        return ParseResult(update, reason)
    }

    internal fun normalizeStationName(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf(String::isNotBlank) ?: return null
        return trimmed.replace(duplicateStationSuffixRegex, "站")
    }
}
