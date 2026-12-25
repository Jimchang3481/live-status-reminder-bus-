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
import java.lang.ref.WeakReference

class LiveStatusNotificationListenerService : NotificationListenerService() {

    companion object {
        const val BUSPLUS_PACKAGE = "hearsilent.busplus"
        private const val MIN_AUTO_DISMISS_DELAY_MS = 15 * 60 * 1000L
        private const val MAX_AUTO_DISMISS_DELAY_MS = 60 * 60 * 1000L
        private const val EXTRA_GRACE_MINUTES = 5

        @Volatile
        internal var isListenerConnected: Boolean = false
            private set

        @Volatile
        private var activeInstance: WeakReference<LiveStatusNotificationListenerService>? = null

        fun syncNow(): Boolean {
            val service = activeInstance?.get() ?: return false
            if (!isListenerConnected) return false
            service.timeoutHandler.post {
                service.restoreActiveBusNotification()
            }
            return true
        }
    }

    private val timeoutHandler = Handler(Looper.getMainLooper())
    private var activeSourceKey: String? = null
    private var lastBusUpdate: LiveStatusNotificationParser.BusUpdate? = null
    private var lastBaselineMinutes: Int = 30
    private val maxMinutesByKey = mutableMapOf<String, Int>()
    private var lastAlertedApproachingKey: String? = null

    private val timeoutRunnable = Runnable {
        activeSourceKey = null
        lastBusUpdate = null
        lastAlertedApproachingKey = null
        maxMinutesByKey.clear()
        LiveStatusReminder.clearBusUpdate(this)
    }

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (BusPreferences.isLiveRefreshKey(key)) {
                lastBusUpdate?.let { current ->
                    if (current.event != LiveStatusNotificationParser.BusEvent.NONE) {
                        LiveStatusReminder.showBusUpdate(
                            context = this,
                            update = current,
                            baselineMinutes = lastBaselineMinutes,
                            forceAlert = false,
                        )
                    }
                }
            }
        }

    override fun onCreate() {
        super.onCreate()
        activeInstance = WeakReference(this)
        getSharedPreferences(BusPreferences.PREFS_NAME, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(preferenceListener)
        ListenerHealthManager.scheduleKeepAliveJob(this)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = WeakReference(this)
        isListenerConnected = true
        ListenerHealthManager.scheduleKeepAliveJob(this)
        restoreActiveBusNotification()
    }

    override fun onNotificationPosted(statusBarNotification: StatusBarNotification) {
        if (statusBarNotification.packageName == packageName) return
        if (statusBarNotification.packageName != BUSPLUS_PACKAGE) return
        if (isGroupSummary(statusBarNotification.notification)) return

        val (title, text) = extractNotificationContent(statusBarNotification)
        val result = LiveStatusNotificationParser.parseBusWithReason(title, text)
        BusDiagnosticLog.record(title, text, result.reason)

        if (result.update.event != LiveStatusNotificationParser.BusEvent.NONE) {
            showAndTrack(statusBarNotification.key, result.update)
        } else if (statusBarNotification.key == activeSourceKey) {
            maxMinutesByKey.remove(statusBarNotification.key)
            restoreActiveBusNotification(excludingKey = statusBarNotification.key)
        }
    }

    override fun onNotificationRemoved(statusBarNotification: StatusBarNotification) {
        if (statusBarNotification.packageName != BUSPLUS_PACKAGE) return
        if (isGroupSummary(statusBarNotification.notification)) return

        maxMinutesByKey.remove(statusBarNotification.key)
        if (statusBarNotification.key == lastAlertedApproachingKey) {
            lastAlertedApproachingKey = null
        }

        if (activeSourceKey == null || statusBarNotification.key == activeSourceKey) {
            restoreActiveBusNotification(excludingKey = statusBarNotification.key)
        }
    }

    override fun onListenerDisconnected() {
        isListenerConnected = false
        timeoutHandler.removeCallbacks(timeoutRunnable)
        super.onListenerDisconnected()
        ListenerHealthManager.scheduleKeepAliveJob(this)
        runCatching {
            requestRebind(ComponentName(this, LiveStatusNotificationListenerService::class.java))
        }
    }

    override fun onDestroy() {
        isListenerConnected = false
        if (activeInstance?.get() === this) {
            activeInstance = null
        }
        getSharedPreferences(BusPreferences.PREFS_NAME, Context.MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(preferenceListener)
        timeoutHandler.removeCallbacks(timeoutRunnable)
        activeSourceKey = null
        lastBusUpdate = null
        lastAlertedApproachingKey = null
        maxMinutesByKey.clear()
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
                val (title, text) = extractNotificationContent(sbn)
                val parsed = LiveStatusNotificationParser.parseBus(title, text)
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
            timeoutHandler.removeCallbacks(timeoutRunnable)
            activeSourceKey = null
            lastBusUpdate = null
            lastAlertedApproachingKey = null
            LiveStatusReminder.clearBusUpdate(this)
        }
    }

    private fun showAndTrack(key: String, update: LiveStatusNotificationParser.BusUpdate) {
        val minutes = update.remainingMinutes
        val baseline = if (minutes != null && minutes > 0) {
            val previousMax = maxMinutesByKey[key] ?: 15
            val updatedMax = maxOf(previousMax, minutes)
            maxMinutesByKey[key] = updatedMax
            updatedMax
        } else {
            maxMinutesByKey[key] ?: 15
        }

        val isApproaching = update.event == LiveStatusNotificationParser.BusEvent.APPROACHING
        val shouldForceAlert = if (isApproaching && lastAlertedApproachingKey != key) {
            lastAlertedApproachingKey = key
            true
        } else {
            if (!isApproaching && lastAlertedApproachingKey == key) {
                lastAlertedApproachingKey = null
            }
            false
        }

        activeSourceKey = key
        lastBusUpdate = update
        lastBaselineMinutes = baseline

        LiveStatusReminder.showBusUpdate(
            context = this,
            update = update,
            baselineMinutes = baseline,
            forceAlert = shouldForceAlert,
        )
        resetTimeout(update)
    }

    private fun resetTimeout(update: LiveStatusNotificationParser.BusUpdate) {
        timeoutHandler.removeCallbacks(timeoutRunnable)
        val estimatedMs = update.remainingMinutes?.let { mins ->
            (mins + EXTRA_GRACE_MINUTES).toLong() * 60_000L
        } ?: MIN_AUTO_DISMISS_DELAY_MS
        val delayMs = estimatedMs.coerceIn(MIN_AUTO_DISMISS_DELAY_MS, MAX_AUTO_DISMISS_DELAY_MS)
        timeoutHandler.postDelayed(timeoutRunnable, delayMs)
    }

    private fun isGroupSummary(notification: Notification): Boolean =
        (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0

    private fun extractNotificationContent(
        statusBarNotification: StatusBarNotification,
    ): Pair<String?, String?> {
        val notification = statusBarNotification.notification
        var title = readNotificationTitle(notification)
        var text = readNotificationText(notification)

        if (title.isNullOrBlank() || text.isNullOrBlank()) {
            val remoteTexts = extractRemoteViewsTexts(notification)
            if (remoteTexts.isNotEmpty()) {
                if (title.isNullOrBlank()) {
                    title = remoteTexts.firstOrNull()
                }
                if (text.isNullOrBlank()) {
                    text = remoteTexts.drop(1).joinToString("\n").takeIf(String::isNotBlank)
                        ?: remoteTexts.firstOrNull()
                }
            }
        }
        return title to text
    }

    private fun readNotificationTitle(notification: Notification): String? {
        val extras = notification.extras ?: return null
        val candidates = listOf(
            extras.getCharSequence(Notification.EXTRA_TITLE_BIG),
            extras.getCharSequence(Notification.EXTRA_TITLE),
        )
        return candidates
            .mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
            .firstOrNull()
    }

    private fun readNotificationText(notification: Notification): String? {
        val extras = notification.extras
        val parts = linkedSetOf<String>()

        if (extras != null) {
            listOf(
                Notification.EXTRA_BIG_TEXT,
                Notification.EXTRA_TEXT,
                Notification.EXTRA_SUB_TEXT,
                Notification.EXTRA_INFO_TEXT,
                Notification.EXTRA_SUMMARY_TEXT,
            ).forEach { key ->
                extras.getCharSequence(key)
                    ?.toString()
                    ?.trim()
                    ?.takeIf(String::isNotBlank)
                    ?.let(parts::add)
            }

            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
                ?.forEach(parts::add)
        }

        notification.tickerText
            ?.toString()
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?.let(parts::add)

        return parts.joinToString("\n").takeIf(String::isNotBlank)
    }

    @Suppress("DEPRECATION")
    private fun extractRemoteViewsTexts(notification: Notification): List<String> {
        val remoteViews = listOfNotNull(
            notification.bigContentView,
            notification.contentView,
            notification.headsUpContentView,
        )
        for (rv in remoteViews) {
            val texts = inflateRemoteViewsTexts(rv)
            if (texts.isNotEmpty()) return texts
        }
        return emptyList()
    }

    private fun inflateRemoteViewsTexts(remoteViews: RemoteViews): List<String> =
        runCatching {
            val view = remoteViews.apply(this, null)
            val collected = linkedSetOf<String>()
            collectTextViews(view, collected)
            collected.toList()
        }.getOrDefault(emptyList())

    private fun collectTextViews(view: View, output: MutableSet<String>) {
        if (view is TextView) {
            view.text?.toString()?.trim()?.takeIf(String::isNotBlank)?.let(output::add)
        } else if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                collectTextViews(view.getChildAt(index), output)
            }
        }
    }
}
