package com.sienna.virtual.core.service

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.core.VirtualEngine
import java.lang.reflect.Proxy

/**
 * Virtual Clipboard Manager
 * Isolates clipboard per clone for privacy
 */
object VClipboardManager {

    private const val TAG = "VClipboardManager"

    private val sClipboardCache = java.util.concurrent.ConcurrentHashMap<String, ClipData>()

    fun getService(context: Context): ClipboardManager {
        val config = findCloneConfig(context)
        if (config != null) {
            return createVirtualClipboardManager(config)
        }
        return context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }

    private fun findCloneConfig(context: Context): CloneConfig? {
        if (context is com.sienna.virtual.core.client.VContextWrapper) {
            return VirtualEngine.getInstance().getCloneByPackage(context.packageName)
        }
        return null
    }

    private fun createVirtualClipboardManager(config: CloneConfig): ClipboardManager {
        val baseManager = VirtualEngine.getInstance().hostContext.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

        return Proxy.newProxyInstance(
            ClipboardManager::class.java.classLoader,
            arrayOf(ClipboardManager::class.java),
            ClipboardInvocationHandler(baseManager, config)
        ) as ClipboardManager
    }

    private class ClipboardInvocationHandler(
        private val base: ClipboardManager,
        private val config: CloneConfig
    ) : java.lang.reflect.InvocationHandler {

        override fun invoke(proxy: Any, method: java.lang.reflect.Method, args: Array<out Any>?): Any {
            return when (method.name) {
                "getPrimaryClip" -> {
                    sClipboardCache[config.id] ?: base.primaryClip
                }
                "setPrimaryClip" -> {
                    val clip = args?.getOrNull(0) as? ClipData
                    if (clip != null) {
                        sClipboardCache[config.id] = clip
                    }
                    base.primaryClip = clip
                }
                "hasPrimaryClip" -> {
                    sClipboardCache.containsKey(config.id) || base.hasPrimaryClip()
                }
                "addPrimaryClipChangedListener" -> {
                    base.addPrimaryClipChangedListener(args?.getOrNull(0) as android.content.ClipboardManager.OnPrimaryClipChangedListener)
                }
                "removePrimaryClipChangedListener" -> {
                    base.removePrimaryClipChangedListener(args?.getOrNull(0) as android.content.ClipboardManager.OnPrimaryClipChangedListener)
                }
                else -> method.invoke(base, *args?.toTypedArray() ?: emptyArray())
            }
        }
    }

    init {
        Log.i(TAG, "VClipboardManager initialized")
    }
}