package com.sarotech.timelog.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Index

@Entity(tableName = "activity_events", indices = [Index("timestamp"), Index("eventType"), Index(value = ["timestamp", "eventType", "source", "note"], unique = true)])
data class ActivityEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val elapsedRealtime: Long,
    val eventType: String,
    val state: String,
    val source: String,
    val confidence: Int = 0,
    val note: String = ""
)
