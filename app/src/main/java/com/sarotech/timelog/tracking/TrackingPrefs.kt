package com.sarotech.timelog.tracking

import android.content.Context

object TrackingPrefs {
    private const val FILE = "tracking_preferences"
    private const val KEY_ENABLED = "tracking_enabled"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
    }
}
