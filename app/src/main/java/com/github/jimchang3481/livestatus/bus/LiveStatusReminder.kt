package com.github.jimchang3481.livestatus.bus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusEvent
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusUpdate

object LiveStatusReminder {
    private const val CHANNEL_ID = "live_status_bus"
    private const val NOTIFICATION_ID = 2001
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "公車動態",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "公車到站提醒"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }

    fun showBusUpdate(context: Context, update: BusUpdate) {
        if (update.event == BusEvent.NONE) {
            clearBusUpdate(context)
            return
        }

        createChannel(context)

        val intent = context.packageManager.getLaunchIntentForPackage(LiveStatusNotificationListenerService.BUSPLUS_PACKAGE)
        val pendingIntent = intent?.let {
            PendingIntent.getActivity(
                context,
                0,
                it,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
        
        val busIntent = context.packageManager.getLaunchIntentForPackage(LiveStatusNotificationListenerService.BUSPLUS_PACKAGE)?.apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val busPendingIntent = busIntent?.let {
            PendingIntent.getActivity(
                context,
                101,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val routeText = update.route ?: "公車"
        
        val prefs = context.getSharedPreferences("app_reminder_preferences", Context.MODE_PRIVATE)
        val style = prefs.getString("capsule_style", "minimal") ?: "minimal"

        val capsuleText = if (update.event == BusEvent.APPROACHING) {
            "即將進站"
        } else {
            when (style) {
                "minimal" -> "$routeText · ${update.remainingMinutes ?: 0}m"
                "chinese" -> "$routeText · ${update.remainingMinutes ?: 0}分"
                "full" -> "$routeText ${update.remainingMinutes ?: 0}分到站"
                else -> "$routeText · ${update.remainingMinutes ?: 0}m"
            }
        }

        val expandedText = if (update.station != null) {
            if (update.event == BusEvent.APPROACHING) {
                "即將抵達 ${update.station}"
            } else {
                "約 ${update.remainingMinutes ?: 0} 分鐘抵達 ${update.station}"
            }
        } else {
            if (update.event == BusEvent.APPROACHING) {
                "即將抵達"
            } else {
                "約 ${update.remainingMinutes ?: 0} 分鐘抵達"
            }
        }
        
        val isSoundVibrationEnabled = prefs.getBoolean("notification_sound_vibration", false)

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bus_silhouette)
            .setContentTitle(routeText)
            .setContentText(expandedText)
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setShortCriticalText(capsuleText)
            .addExtras(Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })
            
        pendingIntent?.let {
            builder.setContentIntent(it)
        }
        
        if (busPendingIntent != null) {
            val openBusAction = Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_bus_silhouette),
                "返回 Bus+",
                busPendingIntent
            ).build()
            builder.addAction(openBusAction)
        }
            
        if (!isSoundVibrationEnabled) {
            builder.setSound(null, null)
            builder.setVibrate(longArrayOf(0))
        }

        val payload = LiveStatusPayload(
            id = NOTIFICATION_ID,
            appName = "公車到站提醒",
            smallIconRes = R.drawable.ic_bus_silhouette,
            leftIconRes = R.drawable.ic_bus_silhouette,
            criticalText = capsuleText,
            title = routeText,
            contentText = expandedText,
            contentIntent = pendingIntent
        )
        
        XiaomiHyperIslandRenderer.apply(context, builder, payload)

        context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, builder.build())
    }

    fun clearBusUpdate(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(NOTIFICATION_ID)
    }
}
