package com.github.jimchang3481.livestatus.bus

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

class LiveStatusNotificationListenerService : NotificationListenerService() {
    
    companion object {
        const val BUSPLUS_PACKAGE = "hearsilent.busplus"
    }

    override fun onNotificationPosted(statusBarNotification: StatusBarNotification) {
        if (statusBarNotification.packageName == packageName) return
        
        val notification = statusBarNotification.notification
        val notificationText = readNotificationText(statusBarNotification.packageName, notification)
        val notificationTitle = readNotificationTitle(notification)

        when (statusBarNotification.packageName) {
            BUSPLUS_PACKAGE -> {
                val update = LiveStatusNotificationParser.parseBus(notificationTitle, notificationText)
                if (update.event != LiveStatusNotificationParser.BusEvent.NONE) {
                    LiveStatusReminder.showBusUpdate(this, update)
                }
            }
        }
    }

    override fun onNotificationRemoved(statusBarNotification: StatusBarNotification) {
        if (statusBarNotification.packageName == BUSPLUS_PACKAGE) {
            LiveStatusReminder.clearBusUpdate(this)
        }
    }

    private fun readNotificationText(packageName: String, notification: Notification): String? {
        val extras = notification.extras
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        return bigText ?: text
    }

    private fun readNotificationTitle(notification: Notification): String? {
        return notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    }
}
