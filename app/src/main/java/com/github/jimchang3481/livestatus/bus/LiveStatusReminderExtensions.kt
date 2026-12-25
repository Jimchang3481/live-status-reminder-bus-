package com.github.jimchang3481.livestatus.bus

import android.content.Context
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusEvent
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusUpdate

fun LiveStatusReminder.sendMockBusUpdate(context: Context, minutes: Int, isApproaching: Boolean = false) {
    val event = if (isApproaching) BusEvent.APPROACHING else BusEvent.ON_THE_WAY
    val remainingMinutes = if (isApproaching) 0 else minutes
    val update = BusUpdate(
        event = event,
        route = "5040A",
        station = context.getString(R.string.mock_station_name),
        remainingMinutes = remainingMinutes,
    )
    if (BusPreferences.isDiagnosticLogEnabled(context)) {
        BusDiagnosticLog.record(
            title = "${update.route} (${update.station})",
            text = if (isApproaching) "Mock Approaching" else "Mock ${minutes}m",
            outcome = "mock_shown",
        )
    }
    showBusUpdate(
        context = context,
        update = update,
        baselineMinutes = 15,
    )
}

fun LiveStatusReminder.testStandbyFilter(context: Context): String {
    val sampleTitle = "5040A (捷運大園站站)"
    val sampleText = "將於 5:07 PM ~ 5:37 PM 期間及公車到站 30 內發送通知"
    val parsed = LiveStatusNotificationParser.parseBusWithReason(sampleTitle, sampleText)
    if (BusPreferences.isDiagnosticLogEnabled(context)) {
        BusDiagnosticLog.record(sampleTitle, sampleText, "filtered:${parsed.reason}")
    }
    return parsed.reason
}

fun LiveStatusReminder.clearMockBusUpdate(context: Context) {
    clearBusUpdate(context)
}
