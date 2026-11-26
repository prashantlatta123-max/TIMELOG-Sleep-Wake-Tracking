package com.sarotech.timelog.analytics

import com.sarotech.timelog.data.ActivityEvent
import java.util.Calendar

/**
 * Estimates the overnight phone-inactivity interval from observed unlock signals.
 * This is not a sleep detector and must never be presented as actual sleep duration.
 */
data class SleepWakeSummary(
    val lastNightUse: Long?,
    val firstMorningUse: Long?,
    val inactiveMillis: Long?,
    val nightUnlockCount: Int,
    val lastNightHasAppEvidence: Boolean,
    val morningHasAppEvidence: Boolean,
    val message: String
)

object SleepWakeAnalytics {
    private const val HOUR = 60L * 60L * 1000L
    private const val APP_EVIDENCE_WINDOW = 60_000L

    fun summarize(events: List<ActivityEvent>, now: Long = System.currentTimeMillis()): SleepWakeSummary {
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        val todayFourAm = (calendar.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 4); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todayNoon = (calendar.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val yesterdaySixPm = (calendar.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -1)
            set(Calendar.HOUR_OF_DAY, 18); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val unlocks = events.asSequence()
            .filter { it.eventType == "USER_PRESENT" || it.eventType == "KEYGUARD_HIDDEN" }
            .map { it.timestamp }
            .distinct()
            .sorted()
            .toList()

        val lastNight = unlocks.lastOrNull { it in yesterdaySixPm until todayFourAm }
        val firstMorning = if (now >= todayFourAm) {
            unlocks.firstOrNull { it in todayFourAm..minOf(now, todayNoon) }
        } else null

        fun hasAppEvidence(time: Long?): Boolean = time != null && events.any {
            it.eventType == "APP_FOREGROUND" && kotlin.math.abs(it.timestamp - time) <= APP_EVIDENCE_WINDOW
        }

        val nightAwakenings = unlocks.count { it >= todayFourAm - 4 * HOUR && it < todayFourAm }
        val inactive = if (lastNight != null && firstMorning != null && firstMorning >= lastNight) {
            firstMorning - lastNight
        } else null

        val message = when {
            lastNight == null -> "Not enough evening unlock history yet. Keep monitoring enabled overnight."
            firstMorning == null -> "Waiting for the first morning unlock to complete this estimate."
            inactive == null -> "The available events do not form a reliable overnight interval."
            else -> "Estimated phone inactivity, not actual sleep duration."
        }

        return SleepWakeSummary(
            lastNightUse = lastNight,
            firstMorningUse = firstMorning,
            inactiveMillis = inactive,
            nightUnlockCount = nightAwakenings,
            lastNightHasAppEvidence = hasAppEvidence(lastNight),
            morningHasAppEvidence = hasAppEvidence(firstMorning),
            message = message
        )
    }
}
