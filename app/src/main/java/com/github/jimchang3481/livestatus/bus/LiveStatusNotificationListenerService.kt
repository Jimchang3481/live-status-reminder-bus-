package com.github.jimchang3481.livestatus.bus

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.RemoteViews
import android.widget.TextView

class LiveStatusNotificationListenerService : NotificationListenerService() {

    companion object {
        const val BUSPLUS_PACKAGE = "hearsilent.busplus"
        private const val MIN_AUTO_DISMISS_DELAY_MS = 15 * 60 * 1000L
        private const val MAX_AUTO_DISMISS_DELAY_MS = 60 * 60 * 1000L
        private const val EXTRA_GRACE_MINUTES = 5

        @Volatile
        internal var isListenerConnected: Boolean = false
            private set
    }

    private val timeoutHandler = Handler(Looper.getMainLooper())
    private var activeSourceKey: String? = null
    private var lastBusUpdate: LiveStatusNotificationParser.BusUpdate? = null

    private val timeoutRunnable = Runnable {
        activeSourceKey = null
        lastBusUpdate = null
        LiveStatusReminder.clearBusUpdate(this)
    }

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (
                key == LiveStatusReminder.KEY_CAPSULE_STYLE ||
                key == LiveStatusReminder.KEY_SOUND_VIBRATION
            ) {
                lastBusUpdate?.let { current ->
                    if (current.event != LiveStatusNotificationParser.BusEvent.NONE) {
                        LiveStatusReminder.showBusUpdate(this, current)
                    }
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        getSharedPreferences(LiveStatusReminder.PREFS_NAME, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isListenerConnected = true
        restoreActiveBusNotification()
    }

    override fun onNotificationPosted(statusBarNotification: StatusBarNotification) {
        if (statusBarNotification.packageName == packageName) return
        if (statusBarNotification.packageName != BUSPLUS_PACKAGE) return
        if (isGroupSummary(statusBarNotification.notification)) return

        val update = parseStatusBarNotification(statusBarNotification)
        if (update.event != LiveStatusNotificationParser.BusEvent.NONE) {
            showAndTrack(statusBarNotification.key, update)
        } else if (statusBarNotification.key == activeSourceKey) {
            restoreActiveBusNotification(excludingKey = statusBarNotification.key)
        }
    }

    override fun onNotificationRemoved(statusBarNotification: StatusBarNotification) {
        if (statusBarNotification.packageName != BUSPLUS_PACKAGE) return
        if (isGroupSummary(statusBarNotification.notification)) return

        if (activeSourceKey == null || statusBarNotification.key == activeSourceKey) {
            restoreActiveBusNotification(excludingKey = statusBarNotification.key)
        }
    }

    override fun onListenerDisconnected() {
        isListenerConnected = false
        timeoutHandler.removeCallbacks(timeoutRunnable)
        super.onListenerDisconnected()
        runCatching {
            requestRebind(ComponentName(this, LiveStatusNotificationListenerService::class.java))
        }
    }

    override fun onDestroy() {
        isListenerConnected = false
        getSharedPreferences(LiveStatusReminder.PREFS_NAME, Context.MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(preferenceListener)
        timeoutHandler.removeCallbacks(timeoutRunnable)
        activeSourceKey = null
        lastBusUpdate = null
        super.onDestroy()
    }

    private fun restoreActiveBusNotification(excludingKey: String? = null) {
        val active = runCatching { activeNotifications }.getOrNull().orEmpty()
        val latestValid = active
            .asSequence()
            .filter { it.packageName == BUSPLUS_PACKAGE }
            .filter { it.key != excludingKey }
            .filterNot { isGroupSummary(it.notification) }
            .sortedByDescending { it.postTime }
            .mapNotNull { sbn ->
                val parsed = parseStatusBarNotification(sbn)
                if (parsed.event != LiveStatusNotificationParser.BusEvent.NONE) {
                    sbn.key to parsed
                } else {
                    null
                }
            }
            .firstOrNull()

        if (latestValid != null) {
            showAndTrack(latestValid.first, latestValid.second)
        } else {
            clearActiveTracking()
        }
    }

    private fun showAndTrack(
        sourceKey: String,
        update: LiveStatusNotificationParser.BusUpdate,
    ) {
        activeSourceKey = sourceKey
        lastBusUpdate = update
        LiveStatusReminder.showBusUpdate(this, update)
        scheduleAutoDismiss(update)
    }

    private fun clearActiveTracking() {
        activeSourceKey = null
        lastBusUpdate = null
        timeoutHandler.removeCallbacks(timeoutRunnable)
        LiveStatusReminder.clearBusUpdate(this)
    }

    private fun scheduleAutoDismiss(update: LiveStatusNotificationParser.BusUpdate) {
        val delayMs = update.remainingMinutes?.let { minutes ->
            ((minutes + EXTRA_GRACE_MINUTES).toLong() * 60_000L)
                .coerceIn(MIN_AUTO_DISMISS_DELAY_MS, MAX_AUTO_DISMISS_DELAY_MS)
        } ?: MIN_AUTO_DISMISS_DELAY_MS
        timeoutHandler.removeCallbacks(timeoutRunnable)
        timeoutHandler.postDelayed(timeoutRunnable, delayMs)
    }

    private fun parseStatusBarNotification(
        statusBarNotification: StatusBarNotification,
    ): LiveStatusNotificationParser.BusUpdate {
        val notification = statusBarNotification.notification
        val title = readNotificationTitle(notification)
        val text = readNotificationText(statusBarNotification.packageName, notification)
        return LiveStatusNotificationParser.parseBus(title, text)
    }

    private fun isGroupSummary(notification: Notification): Boolean =
        notification.flags and Notification.FLAG_GROUP_SUMMARY != 0

    private fun readNotificationTitle(notification: Notification): String? =
        notification.extras.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()
            ?.trim()
            ?.takeIf(String::isNotEmpty)

    private fun readNotificationText(packageName: String, notification: Notification): String? {
        val extras = notification.extras
        val parts = linkedSetOf<String>()
        listOf(
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            extras.getCharSequence(Notification.EXTRA_TEXT),
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT),
            notification.tickerText,
        ).forEach { value ->
            value?.toString()?.trim()?.takeIf(String::isNotEmpty)?.let(parts::add)
        }
        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.forEach { line ->
                line?.toString()?.trim()?.takeIf(String::isNotEmpty)?.let(parts::add)
            }
        if (parts.isEmpty()) {
            readRemoteViewsText(packageName, notification).forEach(parts::add)
        }
        return parts.joinToString("\n").takeIf(String::isNotBlank)
    }

    @Suppress("DEPRECATION")
    private fun readRemoteViewsText(packageName: String, notification: Notification): List<String> {
        val remoteViewsList = listOfNotNull(
            notification.bigContentView,
            notification.contentView,
            notification.headsUpContentView,
        )
        if (remoteViewsList.isEmpty()) return emptyList()

        val remoteContext = runCatching { createPackageContext(packageName, 0) }
            .getOrDefault(this)
        return remoteViewsList.flatMap { remoteViews ->
            runCatching {
                remoteViews.apply(remoteContext, null).collectTextViews()
            }.getOrDefault(emptyList())
        }.distinct()
    }

    private fun View.collectTextViews(): List<String> = when (this) {
        is TextView -> listOfNotNull(text?.toString()?.trim()?.takeIf(String::isNotEmpty))
        is ViewGroup -> buildList {
            repeat(childCount) { index ->
                addAll(getChildAt(index).collectTextViews())
            }
        }
        else -> emptyList()
    }
}
