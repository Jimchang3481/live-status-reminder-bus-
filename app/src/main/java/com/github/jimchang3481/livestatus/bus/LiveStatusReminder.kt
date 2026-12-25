package com.github.jimchang3481.livestatus.bus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Bundle
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusEvent
import com.github.jimchang3481.livestatus.bus.LiveStatusNotificationParser.BusUpdate

object LiveStatusReminder {
    private const val CHANNEL_ID_SILENT = "live_status_bus_silent"
    private const val CHANNEL_ID_ALERT = "live_status_bus_alert"
    private const val LEGACY_CHANNEL_ID = "live_status_bus"
    private const val NOTIFICATION_ID = 2001
    private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"
    private const val COLOR_ON_THE_WAY = 0xFF06C167.toInt()
    private const val COLOR_APPROACHING = 0xFFFF5722.toInt()

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val silentChannel = NotificationChannel(
            CHANNEL_ID_SILENT,
            context.getString(R.string.channel_silent_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.channel_silent_desc)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        val alertChannel = NotificationChannel(
            CHANNEL_ID_ALERT,
            context.getString(R.string.channel_alert_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_alert_desc)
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

    fun showBusUpdate(
        context: Context,
        update: BusUpdate,
        baselineMinutes: Int = 30,
        forceAlert: Boolean = false,
    ) {
        if (update.event == BusEvent.NONE) {
            clearBusUpdate(context)
            return
        }

        createChannels(context)

        val style = BusPreferences.getCapsuleStyle(context)
        val renderEngine = BusPreferences.getRenderEngine(context)
        val alertMode = BusPreferences.getAlertMode(context)
        val showProgressBar = BusPreferences.isShowProgressBar(context)
        val hyperIslandFirstFloat = BusPreferences.isHyperIslandFirstFloat(context)
        val includeRouteWhenApproaching = BusPreferences.isIncludeRouteWhenApproaching(context)

        val isApproaching = update.event == BusEvent.APPROACHING
        val shouldUseAlertChannel = when (alertMode) {
            AlertMode.SILENT -> false
            AlertMode.APPROACHING_ONLY -> isApproaching && forceAlert
            AlertMode.ALWAYS -> true
        }
        val channelId = if (shouldUseAlertChannel) CHANNEL_ID_ALERT else CHANNEL_ID_SILENT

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

        val routeText = update.route?.takeIf(String::isNotBlank)
            ?: context.getString(R.string.notif_default_bus_label)
        val minutes = update.remainingMinutes
        val capsuleText = formatCapsuleText(
            context = context,
            routeText = routeText,
            station = update.station,
            event = update.event,
            remainingMinutes = minutes,
            style = style,
            includeRouteWhenApproaching = includeRouteWhenApproaching,
        )

        val expandedText = when {
            isApproaching && update.station != null ->
                context.getString(R.string.notif_approaching_station, update.station)
            isApproaching ->
                context.getString(R.string.notif_approaching)
            minutes != null && update.station != null ->
                context.getString(R.string.notif_eta_station, minutes, update.station)
            minutes != null ->
                context.getString(R.string.notif_eta, minutes)
            update.station != null ->
                context.getString(R.string.notif_en_route_station, update.station)
            else ->
                context.getString(R.string.notif_en_route)
        }

        val progress = if (showProgressBar) {
            calculateProgress(update.event, minutes, baselineMinutes)
        } else {
            null
        }

        val builder = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_bus_silhouette)
            .setContentTitle(routeText)
            .setContentText(expandedText)
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .setOngoing(true)
            .setOnlyAlertOnce(!forceAlert)
            .setVisibility(Notification.VISIBILITY_PUBLIC)

        if (progress != null) {
            val appliedProgressStyle = runCatching {
                val accent = if (isApproaching) COLOR_APPROACHING else COLOR_ON_THE_WAY
                val progressStyle = Notification.ProgressStyle()
                    .addProgressSegment(Notification.ProgressStyle.Segment(100).setColor(accent))
                    .setProgress(progress)
                    .setProgressTrackerIcon(Icon.createWithResource(context, R.drawable.ic_bus_silhouette))
                builder.setStyle(progressStyle)
                true
            }.getOrDefault(false)
            if (!appliedProgressStyle) {
                builder.setStyle(Notification.BigTextStyle().bigText(expandedText))
            }
        } else {
            builder.setStyle(Notification.BigTextStyle().bigText(expandedText))
        }

        if (renderEngine != RenderEngine.HYPER_ISLAND) {
            builder.setShortCriticalText(capsuleText)
            builder.addExtras(Bundle().apply { putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true) })
        }

        if (pendingIntent != null) {
            builder.setContentIntent(pendingIntent)
            val openBusAction = Notification.Action.Builder(
                Icon.createWithResource(context, R.drawable.ic_bus_silhouette),
                context.getString(R.string.notif_action_return_busplus),
                pendingIntent,
            ).build()
            builder.addAction(openBusAction)
        }

        val payload = LiveStatusPayload(
            id = NOTIFICATION_ID,
            appName = context.getString(R.string.app_name),
            smallIconRes = R.drawable.ic_bus_silhouette,
            leftIconRes = R.drawable.ic_bus_silhouette,
            criticalText = capsuleText,
            title = routeText,
            contentText = expandedText,
            progress = progress,
            isApproaching = isApproaching,
            contentIntent = pendingIntent,
        )

        XiaomiHyperIslandRenderer.apply(
            context = context,
            builder = builder,
            payload = payload,
            renderEngine = renderEngine,
            enableFirstFloat = hyperIslandFirstFloat,
        )

        context.getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, builder.build())
    }

    fun formatCapsuleText(
        context: Context,
        routeText: String,
        station: String?,
        event: BusEvent,
        remainingMinutes: Int?,
        style: CapsuleStyle,
        includeRouteWhenApproaching: Boolean = true,
    ): String = formatCapsuleText(
        routeText = routeText,
        station = station,
        event = event,
        remainingMinutes = remainingMinutes,
        style = style,
        includeRouteWhenApproaching = includeRouteWhenApproaching,
        approachingShortText = context.getString(R.string.capsule_approaching_short),
        approachingFullText = context.getString(R.string.capsule_approaching_full),
        minuteUnitLocal = context.getString(R.string.capsule_minute_unit_local),
        arrivingSuffix = context.getString(R.string.capsule_arriving_suffix),
        etaOnlyFormat = context.getString(R.string.capsule_eta_only_format),
    )

    internal fun formatCapsuleText(
        routeText: String,
        station: String?,
        event: BusEvent,
        remainingMinutes: Int?,
        style: CapsuleStyle,
        includeRouteWhenApproaching: Boolean = true,
        approachingShortText: String = "進站",
        approachingFullText: String = "即將進站",
        minuteUnitLocal: String = "分",
        arrivingSuffix: String = "分到站",
        etaOnlyFormat: String = "剩 %d 分",
    ): String {
        if (event == BusEvent.APPROACHING) {
            if (style == CapsuleStyle.ETA_ONLY || !includeRouteWhenApproaching) {
                return approachingFullText
            }
            return when (style) {
                CapsuleStyle.FULL -> "$routeText $approachingFullText"
                CapsuleStyle.COMPACT -> "$routeText $approachingShortText"
                CapsuleStyle.ROUTE_STATION -> {
                    val shortStation = station?.take(5)
                    if (shortStation != null) "$routeText $shortStation $approachingShortText"
                    else "$routeText · $approachingShortText"
                }
                else -> "$routeText · $approachingShortText"
            }
        }

        val minutes = remainingMinutes ?: return routeText.take(6)
        return when (style) {
            CapsuleStyle.MINIMAL -> "$routeText · ${minutes}m"
            CapsuleStyle.CHINESE -> "$routeText · ${minutes}$minuteUnitLocal"
            CapsuleStyle.FULL -> "$routeText ${minutes}$arrivingSuffix"
            CapsuleStyle.COMPACT -> "$routeText ${minutes}m"
            CapsuleStyle.ETA_ONLY -> String.format(java.util.Locale.ROOT, etaOnlyFormat, minutes)
            CapsuleStyle.ROUTE_STATION -> {
                val shortStation = station?.take(5)
                if (shortStation != null) "$routeText $shortStation · ${minutes}m"
                else "$routeText · ${minutes}m"
            }
        }
    }

    internal fun calculateProgress(
        event: BusEvent,
        remainingMinutes: Int?,
        baselineMinutes: Int = 30,
    ): Int? {
        if (event == BusEvent.APPROACHING) return 100
        val minutes = remainingMinutes ?: return null
        val safeBaseline = maxOf(baselineMinutes, minutes, 5)
        val ratio = (safeBaseline - minutes).toFloat() / safeBaseline.toFloat()
        return (ratio * 100f).toInt().coerceIn(5, 95)
    }

    fun clearBusUpdate(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(NOTIFICATION_ID)
    }
}
