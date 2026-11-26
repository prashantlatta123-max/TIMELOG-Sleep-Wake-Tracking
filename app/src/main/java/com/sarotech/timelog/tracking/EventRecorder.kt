package com.sarotech.timelog.tracking

import android.content.Context
import android.os.SystemClock
import com.sarotech.timelog.data.ActivityEvent
import com.sarotech.timelog.data.TimeLogDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object EventRecorder {
    suspend fun record(
        context: Context,
        type: String,
        state: String,
        source: String,
        confidence: Int = 0,
        note: String = "",
        timestamp: Long = System.currentTimeMillis(),
        elapsedRealtime: Long = SystemClock.elapsedRealtime()
    ) = withContext(Dispatchers.IO) {
        TimeLogDatabase.get(context).eventDao().insert(
            ActivityEvent(
                timestamp = timestamp,
                elapsedRealtime = elapsedRealtime,
                eventType = type,
                state = state,
                source = source,
                confidence = confidence.coerceIn(0, 100),
                note = note
            )
        )
    }
}
