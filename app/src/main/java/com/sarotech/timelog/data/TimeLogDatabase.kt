package com.sarotech.timelog.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ActivityEvent::class], version = 1, exportSchema = false)
abstract class TimeLogDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao

    companion object {
        @Volatile private var INSTANCE: TimeLogDatabase? = null

        fun get(context: Context): TimeLogDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    TimeLogDatabase::class.java,
                    "timelog.db"
                ).build().also { INSTANCE = it }
            }
    }
}
