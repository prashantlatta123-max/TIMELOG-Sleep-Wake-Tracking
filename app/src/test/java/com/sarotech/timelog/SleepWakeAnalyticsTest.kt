package com.sarotech.timelog

import com.sarotech.timelog.analytics.SleepWakeAnalytics
import com.sarotech.timelog.data.ActivityEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.Calendar

class SleepWakeAnalyticsTest {
    private fun at(dayOffset: Int, hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(Calendar.YEAR, 2026)
        set(Calendar.MONTH, Calendar.NOVEMBER)
        set(Calendar.DAY_OF_MONTH, 27 + dayOffset)
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun unlock(time: Long) = ActivityEvent(
        timestamp = time, elapsedRealtime = 0L,
        eventType = "USER_PRESENT", state = "UNLOCKED", source = "TEST"
    )

    @Test
    fun findsLastEveningUnlockAndFirstMorningUnlock() {
        val lastNight = at(-1, 23, 15)
        val firstMorning = at(0, 7, 5)
        val result = SleepWakeAnalytics.summarize(
            listOf(unlock(lastNight), unlock(firstMorning)),
            now = at(0, 9, 0)
        )
        assertEquals(lastNight, result.lastNightUse)
        assertEquals(firstMorning, result.firstMorningUse)
        assertEquals(7L * 60L * 60L * 1000L + 50L * 60L * 1000L, result.inactiveMillis)
    }

    @Test
    fun waitsForMorningUnlockIfOnlyEveningDataExists() {
        val result = SleepWakeAnalytics.summarize(
            listOf(unlock(at(-1, 22, 30))),
            now = at(0, 6, 0)
        )
        assertNotNull(result.lastNightUse)
        assertEquals(null, result.firstMorningUse)
        assertEquals(null, result.inactiveMillis)
    }
}
