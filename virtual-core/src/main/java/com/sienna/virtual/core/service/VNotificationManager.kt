package com.sienna.virtual.core.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.UserHandle
import android.service.notification.StatusBarNotification
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.client.VContextWrapper
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap

/**
 * Virtual Notification Manager
 * Isolates notifications per clone and handles notification channels
 */
object VNotificationManager {

    private const val TAG = "VNotificationManager"

    private val sChannelCache = ConcurrentHashMap<String, NotificationChannel>()
    private val sNotificationCache = ConcurrentHashMap<String, MutableList<Notification>>()

    fun getService(context: Context): NotificationManager {
        val config = findCloneConfig(context)
        if (config != null) {
            return createVirtualNotificationManager(config)
        }
        return context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    private fun findCloneConfig(context: Context): CloneConfig? {
        if (context is VContextWrapper) {
            return VirtualEngine.getInstance().getCloneByPackage(context.packageName)
        }
        return null
    }

    private fun createVirtualNotificationManager(config: CloneConfig): NotificationManager {
        val baseManager = VirtualEngine.getInstance().hostContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        return Proxy.newProxyInstance(
            NotificationManager::class.java.classLoader,
            arrayOf(NotificationManager::class.java),
            NotificationInvocationHandler(baseManager, config)
        ) as NotificationManager
    }

    /**
     * Get notifications for a specific clone
     */
    fun getNotificationsForClone(cloneId: String): List<Notification> {
        return sNotificationCache[cloneId] ?: emptyList()
    }

    /**
     * Add a notification to clone's virtual notification list
     */
    fun addNotificationForClone(cloneId: String, notification: Notification) {
        val list = sNotificationCache.getOrPut(cloneId) { mutableListOf() }
        list.add(0, notification)
        // Keep only last 50 notifications
        if (list.size > 50) list.removeLast()
    }

    /**
     * Clear notifications for a clone
     */
    fun clearNotificationsForClone(cloneId: String) {
        sNotificationCache.remove(cloneId)
    }

    private class NotificationInvocationHandler(
        private val base: NotificationManager,
        private val config: CloneConfig
    ) : java.lang.reflect.InvocationHandler {

        override fun invoke(proxy: Any, method: java.lang.reflect.Method, args: Array<out Any>?): Any {
            return when (method.name) {
                "notify" -> {
                    // Store notification in virtual cache
                    val tag = args?.getOrNull(0) as? String
                    val id = args?.getOrNull(1) as? Int ?: 0
                    val notification = args?.getOrNull(2) as? Notification
                    if (notification != null) {
                        addNotificationForClone(config.id, notification)
                    }
                    // Also call base to show notification
                    method.invoke(base, *args?.toTypedArray() ?: emptyArray())
                }
                "cancel" -> {
                    val tag = args?.getOrNull(0) as? String
                    val id = args?.getOrNull(1) as? Int ?: 0
                    method.invoke(base, *args?.toTypedArray() ?: emptyArray())
                }
                "cancelAll" -> {
                    clearNotificationsForClone(config.id)
                    method.invoke(base, *args?.toTypedArray() ?: emptyArray())
                }
                "createNotificationChannel" -> {
                    val channel = args?.getOrNull(0) as? NotificationChannel
                    if (channel != null) {
                        val virtualChannel = NotificationChannel(channel.id, channel.name, channel.importance).apply {
                            description = channel.description
                            enableLights(channel.shouldShowLights())
                            lightColor = channel.lightColor
                            enableVibration(channel.shouldVibrate())
                            vibrationPattern = channel.vibrationPattern
                        }
                        sChannelCache[channel.id] = virtualChannel
                        method.invoke(base, virtualChannel)
                    }
                }
                "getNotificationChannel" -> {
                    val id = args?.getOrNull(0) as? String
                    val virtualChannel = sChannelCache[id]
                    if (virtualChannel != null) virtualChannel else method.invoke(base, *args?.toTypedArray() ?: emptyArray())
                }
                "getNotificationChannels" -> {
                    val baseChannels = method.invoke(base, *args?.toTypedArray() ?: emptyArray()) as? List<NotificationChannel> ?: emptyList()
                    (baseChannels + sChannelCache.values).distinctBy { it.id }
                }
                "areNotificationsEnabled" -> {
                    // Always return true for virtualized apps
                    true
                }
                "getImportance" -> {
                    // Return default importance
                    NotificationManager.IMPORTANCE_DEFAULT
                }
                else -> method.invoke(base, *args?.toTypedArray() ?: emptyArray())
            }
        }
    }

    fun init() {
        Log.i(TAG, "VNotificationManager initialized")
    }
}