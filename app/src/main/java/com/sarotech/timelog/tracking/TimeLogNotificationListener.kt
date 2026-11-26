package com.sarotech.timelog.tracking

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Optional metadata-only notification logging. Never reads title, text,
 * sender, message body, or notification extras.
 */
class TimeLogNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val packageName = sbn?.packageName ?: return
        scope.launch {
            EventRecorder.record(
                this@TimeLogNotificationListener,
                type = "NOTIFICATION_POSTED",
                state = "SYSTEM_EVENT",
                source = "NOTIFICATION_LISTENER",
                confidence = 100,
                note = packageName
            )
        }
    }
}
