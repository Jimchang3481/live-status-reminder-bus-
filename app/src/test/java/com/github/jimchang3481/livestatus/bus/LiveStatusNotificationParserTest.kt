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
        assertEquals(BusEvent.ON_THE_WAY, update.event) // It defaults to ON_THE_WAY if text is not empty and not approaching
        assertEquals(null, update.remainingMinutes)
        assertEquals("系統通知", update.route)
    }
}