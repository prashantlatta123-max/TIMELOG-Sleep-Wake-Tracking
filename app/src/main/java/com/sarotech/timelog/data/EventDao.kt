package com.sarotech.timelog.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: ActivityEvent)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(events: List<ActivityEvent>)

    @Query("SELECT * FROM activity_events WHERE timestamp >= :since UNION ALL SELECT * FROM activity_events WHERE id = (SELECT id FROM activity_events WHERE timestamp < :since ORDER BY timestamp DESC LIMIT 1) ORDER BY timestamp DESC")
    fun observeSinceWithAnchor(since: Long): Flow<List<ActivityEvent>>

    @Query("SELECT * FROM activity_events WHERE timestamp >= :since ORDER BY timestamp DESC")
    fun observeSince(since: Long): Flow<List<ActivityEvent>>

    @Query("SELECT * FROM activity_events WHERE timestamp >= :since ORDER BY timestamp ASC")
    suspend fun getSince(since: Long): List<ActivityEvent>

    @Query("SELECT MAX(timestamp) FROM activity_events")
    suspend fun latestTimestamp(): Long?

    @Query("DELETE FROM activity_events WHERE timestamp < :before")
    suspend fun deleteBefore(before: Long)
}
