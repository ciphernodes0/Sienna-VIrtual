package com.sienna.virtual.core.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.client.VContextWrapper
import com.sienna.virtual.core.service.VirtualEngineService

/**
 * Background Execution Manager
 * Handles Android 12+ background execution restrictions for virtual processes
 * Uses foreground services, wake locks, and alarms to keep virtual processes alive
 */
object VBackgroundManager {

    private const val TAG = "VBackgroundManager"
    private const val WAKE_LOCK_TAG = "SiennaVirtual::WakeLock"
    private const val FOREGROUND_SERVICE_CHANNEL = "virtual_background"
    const val KEEP_ALIVE_ALARM_ACTION = VirtualConstants.ACTION_KEEP_ALIVE

    private var sWakeLock: android.os.PowerManager.WakeLock? = null
    private var sKeepAliveAlarmManager: AlarmManager? = null
    private var sKeepAlivePendingIntent: PendingIntent? = null

    fun init() {
        Log.i(TAG, "VBackgroundManager initialized")
    }

    /**
     * Acquire wake lock for a clone to prevent CPU sleep
     */
    fun acquireWakeLock(cloneConfig: CloneConfig) {
        if (sWakeLock == null) {
            val powerManager = VirtualEngine.getInstance().hostContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            sWakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
        }
        if (sWakeLock != null && !sWakeLock!!.isHeld) {
            sWakeLock!!.acquire()
            Log.d(TAG, "Wake lock acquired for ${cloneConfig.displayName}")
        }
    }

    /**
     * Release wake lock
     */
    fun releaseWakeLock() {
        if (sWakeLock != null && sWakeLock!!.isHeld) {
            sWakeLock!!.release()
            Log.d(TAG, "Wake lock released")
        }
    }

    /**
     * Start foreground service for a clone to prevent background kill
     * Android 12+ requires foreground service for long-running work
     */
    fun startForegroundServiceForClone(cloneConfig: CloneConfig): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            // Pre-Android 12, just use wake lock
            acquireWakeLock(cloneConfig)
            return true
        }

        try {
            val engine = VirtualEngine.getInstance()
            val context = engine.hostContext

            // Create notification channel
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    FOREGROUND_SERVICE_CHANNEL,
                    "Virtual Background",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps virtual processes running in background"
                    setShowBadge(false)
                }
                notificationManager.createNotificationChannel(channel)
            }

            // Create notification
            val notification = android.app.Notification.Builder(context, FOREGROUND_SERVICE_CHANNEL)
                .setContentTitle("Sienna Virtual: ${cloneConfig.displayName}")
                .setContentText("Running in background")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build()

            // Start foreground service
            val serviceIntent = Intent(context, VirtualEngineService::class.java).apply {
                putExtra("CLONE_ID", cloneConfig.id)
                putExtra("FOREGROUND_CLONE", true)
            }
            context.startForegroundService(serviceIntent)

            // Schedule keep-alive alarm
            scheduleKeepAliveAlarm(cloneConfig)

            Log.i(TAG, "Started foreground service for ${cloneConfig.displayName}")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground service", e)
            return false
        }
    }

    /**
     * Stop foreground service for a clone
     */
    fun stopForegroundServiceForClone(cloneConfig: CloneConfig) {
        releaseWakeLock()
        cancelKeepAliveAlarm()

        val engine = VirtualEngine.getInstance()
        val context = engine.hostContext
        val serviceIntent = Intent(context, VirtualEngineService::class.java)
        context.stopService(serviceIntent)

        Log.d(TAG, "Stopped foreground service for ${cloneConfig.displayName}")
    }

    /**
     * Schedule periodic keep-alive alarm to prevent doze/app standby
     */
    private fun scheduleKeepAliveAlarm(cloneConfig: CloneConfig) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        try {
            val engine = VirtualEngine.getInstance()
            val context = engine.hostContext

            sKeepAliveAlarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

            val alarmIntent = Intent(KEEP_ALIVE_ALARM_ACTION).apply {
                putExtra("CLONE_ID", cloneConfig.id)
                setPackage(engine.hostPackageName)
            }

            sKeepAlivePendingIntent = PendingIntent.getBroadcast(
                context,
                0,
                alarmIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Set exact alarm every 15 minutes
            val interval = 15 * 60 * 1000L // 15 minutes
            val triggerTime = System.currentTimeMillis() + interval

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                sKeepAliveAlarmManager!!.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    sKeepAlivePendingIntent!!
                )
            } else {
                sKeepAliveAlarmManager!!.setExact(
                    AlarmManager.RTC_WAKEUP,
                    triggerTime,
                    sKeepAlivePendingIntent!!
                )
            }

            Log.d(TAG, "Scheduled keep-alive alarm for ${cloneConfig.displayName}")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to schedule keep-alive alarm", e)
        }
    }

    /**
     * Cancel keep-alive alarm
     */
    private fun cancelKeepAliveAlarm() {
        try {
            sKeepAliveAlarmManager?.cancel(sKeepAlivePendingIntent)
            sKeepAlivePendingIntent = null
        } catch (e: Exception) {
            Log.w(TAG, "Failed to cancel keep-alive alarm", e)
        }
    }

    /**
     * Handle keep-alive alarm broadcast
     */
    fun handleKeepAliveAlarm(context: Context, intent: Intent) {
        val cloneId = intent.getStringExtra("CLONE_ID")
        if (cloneId == null) return

        val engine = VirtualEngine.getInstance()
        val config = engine.getClone(cloneId)
        if (config == null) return

        // Re-acquire wake lock
        acquireWakeLock(config)

        // Reschedule next alarm
        scheduleKeepAliveAlarm(config)

        Log.d(TAG, "Keep-alive triggered for ${config.displayName}")
    }

    /**
     * Check if we can start foreground service (Android 12+ restrictions)
     */
    fun canStartForegroundService(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true

        // Check if we have the FOREGROUND_SERVICE permission
        val pm = VirtualEngine.getInstance().hostContext.packageManager
        return pm.checkPermission(
            "android.permission.FOREGROUND_SERVICE",
            VirtualEngine.getInstance().hostPackageName
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }

    /**
     * Request battery optimization exemption for virtual processes
     */
    fun requestBatteryOptimizationExemption(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true

        try {
            val pm = VirtualEngine.getInstance().hostContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            val packageName = VirtualEngine.getInstance().hostPackageName
            return pm.isIgnoringBatteryOptimizations(packageName)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to check battery optimization", e)
            return false
        }
    }

    /**
     * Open battery optimization settings for user to grant exemption
     */
    fun openBatteryOptimizationSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return

        try {
            val intent = Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            intent.data = android.net.Uri.parse("package:${VirtualEngine.getInstance().hostPackageName}")
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            VirtualEngine.getInstance().hostContext.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to open battery optimization settings", e)
        }
    }
}