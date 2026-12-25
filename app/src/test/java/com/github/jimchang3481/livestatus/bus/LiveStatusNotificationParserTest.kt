package com.github.jimchang3481.livestatus.bus

import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusEvent
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusUpdate
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveStatusNotificationParserTest {

    @Test
    fun parseBus_approaching() {
        val update = LiveStatusNotificationParser.parseBus(
            "5040 (捷運大園站)",
            "約 0 分鐘 到站 🚌\n即將進站"
        )
        assertEquals(BusEvent.APPROACHING, update.event)
        assertEquals("5040", update.route)
        assertEquals("捷運大園站", update.station)
        assertEquals(0, update.remainingMinutes)
    }

    @Test
    fun parseBus_approaching_new_keyword() {
        val update = LiveStatusNotificationParser.parseBus(
            "5040 (捷運大園站)",
            "將到站 🚌"
        )
        assertEquals(BusEvent.APPROACHING, update.event)
        assertEquals("5040", update.route)
        assertEquals("捷運大園站", update.station)
        assertEquals(0, update.remainingMinutes)
    }

    @Test
    fun parseBus_approaching_zero_minutes() {
        val update = LiveStatusNotificationParser.parseBus(
            "5040 (捷運大園站)",
            "約 0 分鐘 🚌"
        )
        assertEquals(BusEvent.APPROACHING, update.event)
        assertEquals("5040", update.route)
        assertEquals("捷運大園站", update.station)
        assertEquals(0, update.remainingMinutes)
    }

    @Test
    fun parseBus_onTheWay() {
        val update = LiveStatusNotificationParser.parseBus(
            "5040 [捷運大園站] 🚌",
            "約 7 分鐘 到站 🚌"
        )
        assertEquals(BusEvent.ON_THE_WAY, update.event)
        assertEquals("5040", update.route)
        assertEquals("捷運大園站", update.station)
        assertEquals(7, update.remainingMinutes)
    }

    @Test
    fun parseBus_noBracket() {
        val update = LiveStatusNotificationParser.parseBus(
            "5040 捷運大園站 🚌",
            "7分"
        )
        assertEquals(BusEvent.ON_THE_WAY, update.event)
        assertEquals("5040", update.route)
        assertEquals("捷運大園站", update.station)
        assertEquals(7, update.remainingMinutes)
    }

    @Test
    fun parseBus_noStation() {
        val update = LiveStatusNotificationParser.parseBus(
            "5040",
            "約 3 分鐘 到站"
        )
        assertEquals(BusEvent.ON_THE_WAY, update.event)
        assertEquals("5040", update.route)
        assertEquals(null, update.station)
        assertEquals(3, update.remainingMinutes)
    }

    @Test
    fun parseBus_none() {
        val update = LiveStatusNotificationParser.parseBus(
            null,
            null
        )
        assertEquals(BusEvent.NONE, update.event)
    }

    @Test
    fun parseBus_irrelevant() {
        val update = LiveStatusNotificationParser.parseBus(
            "系統通知",
            "請更新您的 App 版本"
        )
        assertEquals(BusEvent.NONE, update.event)
        assertEquals(null, update.remainingMinutes)
    }

    @Test
    fun parseBus_fullWidthBrackets() {
        val update = LiveStatusNotificationParser.parseBus(
            "307（台北車站）",
            "約 5 分鐘到站"
        )
        assertEquals(BusEvent.ON_THE_WAY, update.event)
        assertEquals("307", update.route)
        assertEquals("台北車站", update.station)
        assertEquals(5, update.remainingMinutes)

        val chineseBrackets = LiveStatusNotificationParser.parseBus(
            "藍15【捷運昆陽站】",
            "約 2 分"
        )
        assertEquals(BusEvent.ON_THE_WAY, chineseBrackets.event)
        assertEquals("藍15", chineseBrackets.route)
        assertEquals("捷運昆陽站", chineseBrackets.station)
        assertEquals(2, chineseBrackets.remainingMinutes)
    }

    @Test
    fun parseBus_englishMinutes_and_withinOneMinute() {
        val english = LiveStatusNotificationParser.parseBus(
            "5040 (捷運大園站)",
            "5 min"
        )
        assertEquals(BusEvent.ON_THE_WAY, english.event)
        assertEquals(5, english.remainingMinutes)

        val withinOneMinute = LiveStatusNotificationParser.parseBus(
            "5040 (捷運大園站)",
            "1 分鐘內進站"
        )
        assertEquals(BusEvent.APPROACHING, withinOneMinute.event)
        assertEquals(0, withinOneMinute.remainingMinutes)
    }

    @Test
    fun parseBus_etaInTitleFallback() {
        val update = LiveStatusNotificationParser.parseBus(
            "5040 (捷運大園站) 約 4 分鐘",
            null
        )
        assertEquals(BusEvent.ON_THE_WAY, update.event)
        assertEquals("5040", update.route)
        assertEquals("捷運大園站", update.station)
        assertEquals(4, update.remainingMinutes)
    }

    @Test
    fun parseBus_terminalAndNonOperating_returnsNone() {
        val cases = listOf(
            "5040 (捷運大園站)" to "末班車已駛離",
            "5040 (捷運大園站)" to "尚未發車",
            "5040 (捷運大園站)" to "今日未營運",
            "5040 (捷運大園站)" to "已過站",
            "5040 (捷運大園站)" to "提醒已取消",
        )
        for ((title, text) in cases) {
            val update = LiveStatusNotificationParser.parseBus(title, text)
            assertEquals("Expected NONE for $text", BusEvent.NONE, update.event)
        }
    }

    @Test
    fun formatCapsuleText_styles() {
        assertEquals(
            "5040 · 7m",
            LiveStatusReminder.formatCapsuleText("5040", BusEvent.ON_THE_WAY, 7, "minimal")
        )
        assertEquals(
            "5040 · 7分",
            LiveStatusReminder.formatCapsuleText("5040", BusEvent.ON_THE_WAY, 7, "chinese")
        )
        assertEquals(
            "5040 7分到站",
            LiveStatusReminder.formatCapsuleText("5040", BusEvent.ON_THE_WAY, 7, "full")
        )
        assertEquals(
            "即將進站",
            LiveStatusReminder.formatCapsuleText("5040", BusEvent.APPROACHING, 0, "minimal")
        )
        assertEquals(
            "5040",
            LiveStatusReminder.formatCapsuleText("5040", BusEvent.ON_THE_WAY, null, "minimal")
        )
    }
}