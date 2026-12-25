package com.github.jimchang3481.livestatus.bus

import android.app.NotificationManager
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import java.util.concurrent.TimeUnit

object ListenerHealthManager {
    private const val KEEP_ALIVE_JOB_ID = 2002
    private val KEEP_ALIVE_INTERVAL_MS = TimeUnit.HOURS.toMillis(6)
    private val KEEP_ALIVE_FLEX_MS = TimeUnit.HOURS.toMillis(1)

    fun listenerComponent(context: Context): ComponentName =
        ComponentName(context, LiveStatusNotificationListenerService::class.java)

    fun isNotificationListenerGranted(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return runCatching {
            manager.isNotificationListenerAccessGranted(listenerComponent(context))
        }.getOrElse {
            NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean =
        runCatching {
            context.getSystemService(PowerManager::class.java)
                .isIgnoringBatteryOptimizations(context.packageName)
        }.getOrDefault(false)

    fun scheduleKeepAliveJob(context: Context) {
        if (!isNotificationListenerGranted(context)) return
        runCatching {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(KEEP_ALIVE_JOB_ID) != null) return
            val jobInfo = JobInfo.Builder(
                KEEP_ALIVE_JOB_ID,
                ComponentName(context, ListenerKeepAliveJobService::class.java),
            )
                .setPeriodic(KEEP_ALIVE_INTERVAL_MS, KEEP_ALIVE_FLEX_MS)
                .setPersisted(true)
                .setRequiresBatteryNotLow(false)
                .build()
            scheduler.schedule(jobInfo)
        }
    }

    /**
     * Ensures the notification listener is bound; if already connected, immediately rescans
     * active Bus+ notifications so any pending countdown shows up right away.
     *
     * @return true if the listener was already connected and synced, false if a rebind was requested.
     */
    fun ensureListenerBoundOrSync(context: Context): Boolean {
        if (!isNotificationListenerGranted(context)) return false
        scheduleKeepAliveJob(context)
        return if (LiveStatusNotificationListenerService.isListenerConnected) {
            LiveStatusNotificationListenerService.syncNow()
            true
        } else {
            runCatching {
                NotificationListenerService.requestRebind(listenerComponent(context))
            }
            false
        }
    }
}
