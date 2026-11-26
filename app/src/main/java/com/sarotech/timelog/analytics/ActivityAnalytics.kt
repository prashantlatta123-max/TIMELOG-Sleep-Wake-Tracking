package com.sarotech.timelog.analytics

import com.sarotech.timelog.data.ActivityEvent

data class ActivitySummary(
    val confirmedLockedMillis: Long,
    val confirmedUnlockedMillis: Long,
    val uncertainMillis: Long,
    val keyguardIntervals: Int,
    val lastKnownState: String
)

object ActivityAnalytics {
    /**
     * Counts only intervals bounded by observed KEYGUARD_SHOWN/HIDDEN events.
     * Time before the first keyguard event is deliberately not guessed.
     */
    fun summarize(
        events: List<ActivityEvent>,
        now: Long = System.currentTimeMillis(),
        windowStart: Long = now - 24 * 60 * 60 * 1000L
    ): ActivitySummary {
        val sorted = events.sortedBy { it.timestamp }
        var lockedSince: Long? = null
        var unlockedSince: Long? = null
        var locked = 0L
        var unlocked = 0L
        var intervals = 0
        var lastState = "UNKNOWN"

        sorted.forEach { event ->
            when (event.eventType) {
                "KEYGUARD_SHOWN" -> {
                    if (unlockedSince != null) {
                        unlocked += (event.timestamp - maxOf(unlockedSince!!, windowStart)).coerceAtLeast(0)
                        unlockedSince = null
                    }
                    if (lockedSince == null) {
                        lockedSince = event.timestamp
                        intervals++
                    }
                    lastState = "LOCKED"
                }
                "KEYGUARD_HIDDEN", "USER_PRESENT" -> {
                    if (lockedSince != null) {
                        locked += (event.timestamp - maxOf(lockedSince!!, windowStart)).coerceAtLeast(0)
                        lockedSince = null
                    }
                    if (unlockedSince == null) unlockedSince = event.timestamp
                    lastState = "UNLOCKED"
                }
            }
        }

        if (lockedSince != null) locked += (now - maxOf(lockedSince!!, windowStart)).coerceAtLeast(0)
        if (unlockedSince != null) unlocked += (now - maxOf(unlockedSince!!, windowStart)).coerceAtLeast(0)

        return ActivitySummary(
            confirmedLockedMillis = locked,
            confirmedUnlockedMillis = unlocked,
            uncertainMillis = 0L,
            keyguardIntervals = intervals,
            lastKnownState = lastState
        )
    }

    fun formatDuration(millis: Long): String {
        val totalMinutes = (millis.coerceAtLeast(0) / 60_000)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return "${hours}h ${minutes}m"
    }
}
