package com.sarotech.timelog.tracking

import android.content.Context
import android.content.pm.PackageManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

@Suppress("DEPRECATION")
class CallStateMonitor(
    private val context: Context,
    private val onCallState: (String) -> Unit
) {
    private var manager: TelephonyManager? = null
    private val listener = object : PhoneStateListener() {
        override fun onCallStateChanged(state: Int, phoneNumber: String?) {
            // phoneNumber is intentionally ignored and never stored.
            val label = when (state) {
                TelephonyManager.CALL_STATE_RINGING -> "CALL_RINGING"
                TelephonyManager.CALL_STATE_OFFHOOK -> "CALL_ACTIVE"
                else -> "CALL_IDLE"
            }
            onCallState(label)
        }
    }

    fun start() {
        if (ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.READ_PHONE_STATE
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        manager = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        manager?.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
    }

    fun stop() {
        manager?.listen(listener, PhoneStateListener.LISTEN_NONE)
        manager = null
    }
}
