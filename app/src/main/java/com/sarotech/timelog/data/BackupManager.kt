package com.sarotech.timelog.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object BackupManager {
    suspend fun export(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        val events = TimeLogDatabase.get(context).eventDao().getSince(0L)
        val array = JSONArray()
        events.forEach { event ->
            array.put(JSONObject().apply {
                put("timestamp", event.timestamp)
                put("elapsedRealtime", event.elapsedRealtime)
                put("eventType", event.eventType)
                put("state", event.state)
                put("source", event.source)
                put("confidence", event.confidence)
                put("note", event.note)
            })
        }
        val root = JSONObject().put("format", "TIMELOG_BACKUP_V1").put("events", array)
        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
            it.write(root.toString(2))
        } ?: error("Unable to open backup destination")
    }

    suspend fun restore(context: Context, uri: Uri): Int = withContext(Dispatchers.IO) {
        val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
            it.readText()
        } ?: error("Unable to open backup file")
        val root = JSONObject(json)
        require(root.optString("format") == "TIMELOG_BACKUP_V1") {
            "Unsupported TIMELOG backup format"
        }
        val array = root.getJSONArray("events")
        val events = ArrayList<ActivityEvent>(array.length())
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            events += ActivityEvent(
                timestamp = item.getLong("timestamp"),
                elapsedRealtime = item.optLong("elapsedRealtime", 0L),
                eventType = item.getString("eventType"),
                state = item.optString("state"),
                source = item.optString("source"),
                confidence = item.optInt("confidence", 0).coerceIn(0, 100),
                note = item.optString("note")
            )
        }
        TimeLogDatabase.get(context).eventDao().insertAll(events)
        events.size
    }
}
