package com.github.jimchang3481.livestatus.bus

import android.app.job.JobParameters
import android.app.job.JobService
import android.service.notification.NotificationListenerService

/**
 * Lightweight periodic health-check job that re-requests NotificationListenerService binding
 * if the OS/OEM killed or unbound the listener after days of inactivity.
 */
class ListenerKeepAliveJobService : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        if (
            ListenerHealthManager.isNotificationListenerGranted(this) &&
            !LiveStatusNotificationListenerService.isListenerConnected
        ) {
            runCatching {
                NotificationListenerService.requestRebind(
                    ListenerHealthManager.listenerComponent(this),
                )
            }
            if (BusPreferences.isDiagnosticLogEnabled(this)) {
                BusDiagnosticLog.record("KeepAlive", "Listener disconnected", "rebind_requested")
            }
        }
        jobFinished(params, false)
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = false
}
