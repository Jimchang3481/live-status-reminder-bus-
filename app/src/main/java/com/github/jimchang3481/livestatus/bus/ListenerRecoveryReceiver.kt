package com.github.jimchang3481.livestatus.bus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Automatically reschedules the keep-alive check and requests NotificationListenerService rebind
 * after device reboot or app update so background monitoring recovers without manual intervention.
 */
class ListenerRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            LiveStatusReminder.createChannels(context)
            ListenerHealthManager.ensureListenerBoundOrSync(context)
        }
    }
}
