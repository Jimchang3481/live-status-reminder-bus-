package com.github.jimchang3481.livestatus.bus

import android.content.Context
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusEvent
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusUpdate

fun LiveStatusReminder.sendMockBusUpdate(context: Context, minutes: Int, isApproaching: Boolean = false) {
    val event = if (isApproaching) BusEvent.APPROACHING else BusEvent.ON_THE_WAY
    val remainingMinutes = if (isApproaching) 0 else minutes
    val update = BusUpdate(
        event = event,
        route = "5040",
        station = "捷運大園站",
        remainingMinutes = remainingMinutes
    )
    showBusUpdate(context, update)
}

fun LiveStatusReminder.clearMockBusUpdate(context: Context) {
    clearBusUpdate(context)
}
