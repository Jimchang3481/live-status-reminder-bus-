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
    private const val CHANNEL_ID_SILENT = "live_status_bus_silent"
    private const val CHANNEL_ID_ALERT = "live_status_bus_alert"
    private const val LEGACY_CHANNEL_ID = "live_status_bus"
    private const val NOTIFICATION_ID = 2001
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    internal const val PREFS_NAME = "app_reminder_preferences"
    internal const val KEY_CAPSULE_STYLE = "capsule_style"
    internal const val KEY_SOUND_VIBRATION = "notification_sound_vibration"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val silentChannel = NotificationChannel(
            CHANNEL_ID_SILENT,
            "公車動態（靜音）",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "於狀態列即時動態常駐顯示公車到站倒數（無音效震動）"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        val alertChannel = NotificationChannel(
            CHANNEL_ID_ALERT,
            "公車動態（音效與震動）",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "於狀態列即時動態顯示公車到站倒數（啟用音效震動）"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(silentChannel)
        manager.createNotificationChannel(alertChannel)
        manager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
    }

    fun canPostPromotedNotifications(context: Context): Boolean =
        runCatching {
            context.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
        }.getOrDefault(false)

    fun showBusUpdate(context: Context, update: BusUpdate) {
        if (update.event == BusEvent.NONE) {
            clearBusUpdate(context)
            return
        }

        createChannels(context)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val style = prefs.getString(KEY_CAPSULE_STYLE, "minimal") ?: "minimal"
        val isSoundVibrationEnabled = prefs.getBoolean(KEY_SOUND_VIBRATION, false)
        val channelId = if (isSoundVibrationEnabled) CHANNEL_ID_ALERT else CHANNEL_ID_SILENT

        val busIntent = context.packageManager
            .getLaunchIntentForPackage(LiveStatusNotificationListenerService.BUSPLUS_PACKAGE)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        val pendingIntent = busIntent?.let {
            PendingIntent.getActivity(
                context,
                101,
                it,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }

        val routeText = update.route?.takeIf(String::isNotBlank) ?: "公車"
        val minutes = update.remainingMinutes
        val capsuleText = formatCapsuleText(routeText, update.event, minutes, style)

        val expandedText = when {
            update.event == BusEvent.APPROACHING && update.station != null ->
                "即將抵達 ${update.station}"
            update.event == BusEvent.APPROACHING ->
                "即將抵達"
            minutes != null && update.station != null ->
                "約 $minutes 分鐘抵達 ${update.station}"
            minutes != null ->
                "約 $minutes 分鐘抵達"
            update.station != null ->
                "往 ${update.station} 行駛中"
            else ->
                "公車行駛中"
        }

        val builder = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_bus_silhouette)
            .setContentTitle(routeText)
            .setContentText(expandedText)
            .setStyle(Notification.BigTextStyle().bigText(expandedText))
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setShortCriticalText(capsuleText)
            .addExtras(Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })

        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent)
            val openBusAction = Notification.Action.Builder(
                android.graphics.drawable.Icon.createWithResource(context, R.drawable.ic_bus_silhouette),
                "返回 Bus+",
                pendingIntent,
            ).build()
            builder.addAction(openBusAction)
        }

        val payload = LiveStatusPayload(
            id = NOTIFICATION_ID,
            appName = "公車到站提醒",
            smallIconRes = R.drawable.ic_bus_silhouette,
            leftIconRes = R.drawable.ic_bus_silhouette,
            criticalText = capsuleText,
            title = routeText,
            contentText = expandedText,
            contentIntent = pendingIntent,
        )

        XiaomiHyperIslandRenderer.apply(context, builder, payload)

        context.getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, builder.build())
    }

    internal fun formatCapsuleText(
        routeText: String,
        event: BusEvent,
        remainingMinutes: Int?,
        style: String,
    ): String {
        if (event == BusEvent.APPROACHING) {
            return "即將進站"
        }
        val minutes = remainingMinutes ?: return routeText.take(6)
        return when (style) {
            "chinese" -> "$routeText · ${minutes}分"
            "full" -> "$routeText ${minutes}分到站"
            else -> "$routeText · ${minutes}m"
        }
    }

    fun clearBusUpdate(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(NOTIFICATION_ID)
    }
}
