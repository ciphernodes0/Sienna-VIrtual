package com.sienna.virtual.core.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine

/**
 * Virtual Engine Service
 * Runs in separate process (:core) to manage virtualization lifecycle
 */
class VirtualEngineService : Service() {

    companion object {
        private const val TAG = "VirtualEngineService"
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "VirtualEngineService created")

        // Initialize virtual engine in this process
        VirtualEngine.initialize(this)

        // Start foreground service for persistence
        startForegroundService()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "VirtualEngineService onStartCommand")

        // Handle foreground clone intent
        intent?.let {
            if (it.getBooleanExtra("FOREGROUND_CLONE", false)) {
                val cloneId = it.getStringExtra("CLONE_ID")
                if (cloneId != null) {
                    handleForegroundClone(cloneId)
                }
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "VirtualEngineService destroyed")
        VirtualEngine.getInstance().shutdown()
    }

    private fun handleForegroundClone(cloneId: String) {
        val engine = VirtualEngine.getInstance()
        val config = engine.getClone(cloneId)
        if (config != null) {
            // Acquire wake lock and start keep-alive
            VBackgroundManager.acquireWakeLock(config)
            VBackgroundManager.startForegroundServiceForClone(config)
            Log.i(TAG, "Foreground clone started: ${config.displayName}")
        }
    }

    private fun startForegroundService() {
        // Create notification channel if needed (API 26+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                "virtual_engine",
                "Virtual Engine",
                android.app.NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Sienna Virtual Engine background service"
                setSound(null, null)
            }
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            notificationManager.createNotificationChannel(channel)
        }

        val notification = android.app.Notification.Builder(this, "virtual_engine")
            .setContentTitle("Sienna Virtual Engine")
            .setContentText("Running virtual environment")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .build()

        startForeground(1, notification)
    }
}