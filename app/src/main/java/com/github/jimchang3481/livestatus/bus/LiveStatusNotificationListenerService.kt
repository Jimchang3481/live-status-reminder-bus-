package com.github.jimchang3481.livestatus.bus

import android.app.Notification
import android.content.ComponentName
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class LiveStatusNotificationListenerService : NotificationListenerService() {
    
    companion object {
        const val BUSPLUS_PACKAGE = "hearsilent.busplus"
        // 幽靈膠囊自動清除時間：15 分鐘
        private const val AUTO_DISMISS_DELAY_MS = 15 * 60 * 1000L 
    }

    // 使用主執行緒 Handler 進行輕量級倒數，比 WorkManager 省電許多
    private val timeoutHandler = Handler(Looper.getMainLooper())
    private val timeoutRunnable = Runnable {
        LiveStatusReminder.clearBusUpdate(this)
    }

    override fun onNotificationPosted(statusBarNotification: StatusBarNotification) {
        if (statusBarNotification.packageName == packageName) return
        
        // 【重要省電與邏輯優化】
        // 只有當來源是 Bus+ 時，才去讀取與解析通知內容。
        // 原本的邏輯會讀取手機上「所有」通知的文字（如 Line 訊息、音樂），浪費大量 CPU 與記憶體。
        if (statusBarNotification.packageName == BUSPLUS_PACKAGE) {
            val notification = statusBarNotification.notification
            val notificationText = readNotificationText(notification)
            val notificationTitle = readNotificationTitle(notification)

            val update = LiveStatusNotificationParser.parseBus(notificationTitle, notificationText)
            
            // 有效的公車動態
            if (update.event != LiveStatusNotificationParser.BusEvent.NONE) {
                LiveStatusReminder.showBusUpdate(this, update)
                
                // 每次收到有效更新，就重置「15分鐘自動銷毀」的計時器
                timeoutHandler.removeCallbacks(timeoutRunnable)
                timeoutHandler.postDelayed(timeoutRunnable, AUTO_DISMISS_DELAY_MS)
            }
        }
    }

    override fun onNotificationRemoved(statusBarNotification: StatusBarNotification) {
        // 當 Bus+ 原本的通知被使用者滑掉，或被系統清除時
        if (statusBarNotification.packageName == BUSPLUS_PACKAGE) {
            LiveStatusReminder.clearBusUpdate(this)
            // 既然已經清除，也一併取消未來的倒數銷毀任務
            timeoutHandler.removeCallbacks(timeoutRunnable)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        // 系統在背景殺死監聽服務時，嘗試將自己重新綁定喚醒
        try {
            requestRebind(ComponentName(this, LiveStatusNotificationListenerService::class.java))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun readNotificationText(notification: Notification): String? {
        val extras = notification.extras
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        return bigText ?: text
    }

    private fun readNotificationTitle(notification: Notification): String? {
        return notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
    }
}
