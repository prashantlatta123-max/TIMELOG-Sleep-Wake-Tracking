package com.sarotech.timelog.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import android.os.Handler
import android.os.Looper
import android.app.KeyguardManager
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TrackingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var registered = false
    private lateinit var sensorMonitor: SensorSignalMonitor
    private lateinit var callMonitor: CallStateMonitor
    private val usagePoller by lazy { UsageEventPoller(this) }
    private val pollHandler = Handler(Looper.getMainLooper())
    private val pollRunnable = object : Runnable {
        override fun run() {
            scope.launch { usagePoller.poll() }
            pollHandler.postDelayed(this, 60_000L)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> record("SCREEN_OFF", "LOCKED_OR_SCREEN_OFF", "SYSTEM")
                Intent.ACTION_SCREEN_ON -> {
                    record("SCREEN_ON", "SCREEN_ON_PENDING", "SYSTEM")
                    sensorMonitor.startShortWindow()
                }
                Intent.ACTION_USER_PRESENT -> record("USER_PRESENT", "UNLOCKED", "KEYGUARD", 90)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        TrackingPrefs.setEnabled(this, true)
        createChannel()
        startForeground(41, buildNotification())
        sensorMonitor = SensorSignalMonitor(this) { magnitude ->
            record("MOTION_EVIDENCE", "POSSIBLE_DEVICE_MOTION", "ACCELEROMETER", 35)
        }
        callMonitor = CallStateMonitor(this) { state ->
            record(state, "SYSTEM_CALL_STATE", "TELEPHONY", 100)
        }
        callMonitor.start()
        registerScreenReceiver()
        pollHandler.post(pollRunnable)
        val keyguard = getSystemService(KEYGUARD_SERVICE) as KeyguardManager
        if (keyguard.isKeyguardLocked) {
            record("KEYGUARD_SHOWN", "LOCKED", "INITIAL_KEYGUARD_STATE", 90)
        } else {
            record("KEYGUARD_HIDDEN", "UNLOCKED", "INITIAL_KEYGUARD_STATE", 70)
        }
        record("TRACKING_STARTED", "MONITORING", "SERVICE")
    }

    private fun registerScreenReceiver() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(screenReceiver, filter)
        }
        registered = true
    }

    private fun record(type: String, state: String, source: String, confidence: Int = 0) {
        scope.launch {
            EventRecorder.record(
                this@TrackingService, type, state, source, confidence,
                "No message or call content is collected"
            )
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                "timelog_tracking",
                "TIMELOG monitoring",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, "timelog_tracking")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("TIMELOG is monitoring")
            .setContentText("Recording screen and lock-state events locally")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            TrackingPrefs.setEnabled(this, false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        pollHandler.removeCallbacks(pollRunnable)
        if (registered) unregisterReceiver(screenReceiver)
        if (::sensorMonitor.isInitialized) sensorMonitor.stop()
        if (::callMonitor.isInitialized) callMonitor.stop()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.sarotech.timelog.action.STOP_TRACKING"
    }
}
