package com.sarotech.timelog

import com.sarotech.timelog.analytics.ActivityAnalytics
import com.sarotech.timelog.data.ActivityEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityAnalyticsTest {
    @Test
    fun calculatesConfirmedKeyguardInterval() {
        val events = listOf(
            ActivityEvent(
                timestamp = 1_000L, elapsedRealtime = 1L,
                eventType = "KEYGUARD_SHOWN", state = "LOCKED",
                source = "TEST"
            ),
            ActivityEvent(
                timestamp = 61_000L, elapsedRealtime = 61L,
                eventType = "KEYGUARD_HIDDEN", state = "UNLOCKED",
                source = "TEST"
            )
        )
        val result = ActivityAnalytics.summarize(events, now = 100_000L)
        assertEquals(60_000L, result.confirmedLockedMillis)
        assertEquals("UNLOCKED", result.lastKnownState)
    }

    @Test
    fun doesNotTreatScreenOffAsConfirmedLock() {
        val events = listOf(
            ActivityEvent(
                timestamp = 1_000L, elapsedRealtime = 1L,
                eventType = "SCREEN_OFF", state = "SCREEN_OFF",
                source = "TEST"
            )
        )
        val result = ActivityAnalytics.summarize(events, now = 100_000L)
        assertEquals(0L, result.confirmedLockedMillis)
        assertEquals("UNKNOWN", result.lastKnownState)
    }
}
