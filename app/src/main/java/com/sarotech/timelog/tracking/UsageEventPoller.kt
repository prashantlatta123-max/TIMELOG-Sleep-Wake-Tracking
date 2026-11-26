package com.sarotech.timelog.tracking

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

class UsageEventPoller(private val context: Context) {
    private val prefs = context.getSharedPreferences("usage_cursor", Context.MODE_PRIVATE)

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        return appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    }

    suspend fun poll() {
        if (!hasUsageAccess()) return
        val now = System.currentTimeMillis()
        val last = prefs.getLong("last_query", now - 15 * 60_000L)
        val begin = last.coerceAtMost(now - 1_000L)
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val usageEvents = manager.queryEvents(begin, now)
        val event = UsageEvents.Event()

        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val type = when (event.eventType) {
                UsageEvents.Event.KEYGUARD_SHOWN -> "KEYGUARD_SHOWN"
                UsageEvents.Event.KEYGUARD_HIDDEN -> "KEYGUARD_HIDDEN"
                UsageEvents.Event.SCREEN_INTERACTIVE -> "SCREEN_INTERACTIVE"
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> "SCREEN_NON_INTERACTIVE"
                UsageEvents.Event.MOVE_TO_FOREGROUND,
                UsageEvents.Event.ACTIVITY_RESUMED -> "APP_FOREGROUND"
                UsageEvents.Event.MOVE_TO_BACKGROUND,
                UsageEvents.Event.ACTIVITY_PAUSED -> "APP_BACKGROUND"
                else -> null
            } ?: continue

            val packageName = event.packageName.orEmpty()
            EventRecorder.record(
                context = context,
                type = type,
                state = when (type) {
                    "KEYGUARD_SHOWN" -> "LOCKED"
                    "KEYGUARD_HIDDEN" -> "UNLOCKED"
                    "SCREEN_INTERACTIVE" -> "SCREEN_ON"
                    "SCREEN_NON_INTERACTIVE" -> "SCREEN_OFF"
                    else -> "APP_ACTIVITY"
                },
                source = "USAGE_STATS",
                confidence = if (type.startsWith("KEYGUARD")) 95 else 70,
                note = if (type.startsWith("APP_")) packageName else "",
                timestamp = event.timeStamp,
                elapsedRealtime = 0L
            )
        }
        prefs.edit().putLong("last_query", now).apply()
    }
}
