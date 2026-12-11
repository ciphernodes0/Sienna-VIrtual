package com.sienna.virtual.core.stub

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.service.VBackgroundManager
import com.sienna.virtual.core.service.VIpcManager
import com.sienna.virtual.core.service.VirtualContentProvider

/**
 * Stub Broadcast Receiver
 * Handles system broadcasts for clone lifecycle management
 * AND virtual broadcasts between clones
 */
class StubBroadcastReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "StubBroadcastReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d(TAG, "Received broadcast: $action")

        when (action) {
            VirtualConstants.ACTION_CLONE_CREATED -> {
                val cloneId = intent.getStringExtra("clone_id")
                val packageName = intent.getStringExtra("package_name")
                Log.i(TAG, "Clone created: $cloneId ($packageName)")
            }
            VirtualConstants.ACTION_CLONE_DELETED -> {
                val cloneId = intent.getStringExtra("clone_id")
                Log.i(TAG, "Clone deleted: $cloneId")
            }
            VirtualConstants.ACTION_CLONE_STARTED -> {
                val cloneId = intent.getStringExtra("clone_id")
                Log.i(TAG, "Clone started: $cloneId")
            }
            VirtualConstants.ACTION_CLONE_STOPPED -> {
                val cloneId = intent.getStringExtra("clone_id")
                Log.i(TAG, "Clone stopped: $cloneId")
            }
            VirtualConstants.ACTION_ENGINE_READY -> {
                Log.i(TAG, "Virtual Engine ready")
            }
            VIpcManager.ACTION_VIRTUAL_IPC -> {
                // Handle cross-clone IPC
                VIpcManager.handleIpcIntent(context, intent)
            }
            VBackgroundManager.KEEP_ALIVE_ALARM_ACTION -> {
                // Handle keep-alive alarm
                VBackgroundManager.handleKeepAliveAlarm(context, intent)
            }
            Intent.ACTION_BOOT_COMPLETED -> {
                onBootCompleted(context)
            }
            Intent.ACTION_PACKAGE_ADDED,
            Intent.ACTION_PACKAGE_REMOVED,
            Intent.ACTION_PACKAGE_REPLACED -> {
                onPackageChanged(context, intent)
            }
            // Virtual broadcast handling
            else -> {
                // Check if this is a virtual broadcast from VirtualContentProvider
                if (isVirtualBroadcast(action)) {
                    handleVirtualBroadcast(context, intent)
                }
            }
        }
    }

    private fun isVirtualBroadcast(action: String): Boolean {
        return action.startsWith("com.sienna.virtual.action.") ||
               action.startsWith("com.sienna.virtual.core.")
    }

    private fun handleVirtualBroadcast(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val targetCloneId = intent.getStringExtra("TARGET_CLONE_ID")
        val sourceCloneId = intent.getStringExtra("SOURCE_CLONE_ID")

        Log.d(TAG, "Virtual broadcast: $action from $sourceCloneId to ${targetCloneId ?: "ALL"}")

        // Get current clone config from context
        val currentConfig = getCurrentCloneConfig(context)
        if (currentConfig == null) {
            Log.w(TAG, "No clone config found for virtual broadcast")
            return
        }

        // If target is specified, check if it's for us
        if (targetCloneId != null && targetCloneId != currentConfig.id) {
            // Not for this clone
            return
        }

        // Forward to the appropriate handler based on action
        when (action) {
            "com.sienna.virtual.core.VIRTUAL_BROADCAST" -> {
                val broadcastAction = intent.getStringExtra("broadcast_action")
                val extras = intent.getBundleExtra("extras") ?: Bundle()
                val broadcastIntent = android.content.Intent(broadcastAction).apply {
                    putExtras(extras)
                }
                // Send as regular broadcast within this clone's context
                context.sendBroadcast(broadcastIntent)
            }
            "com.sienna.virtual.core.CLONE_LIFECYCLE" -> {
                val lifecycleEvent = intent.getStringExtra("event")
                when (lifecycleEvent) {
                    "START" -> {
                        // Clone is starting - ensure resources are ready
                        onCloneStarting(currentConfig)
                    }
                    "STOP" -> {
                        // Clone is stopping - cleanup
                        onCloneStopping(currentConfig)
                    }
                    "CRASH" -> {
                        // Clone crashed - handle restart if needed
                        val crashInfo = intent.getBundleExtra("crash_info")
                        onCloneCrashed(currentConfig, crashInfo)
                    }
                }
            }
            "com.sienna.virtual.core.RESOURCE_REQUEST" -> {
                val resourceType = intent.getStringExtra("resource_type")
                val params = intent.getBundleExtra("params")
                handleResourceRequest(currentConfig, resourceType, params)
            }
        }
    }

    private fun getCurrentCloneConfig(context: Context): com.sienna.virtual.common.model.CloneConfig? {
        // Try to get from context if it's a VContextWrapper
        if (context is com.sienna.virtual.core.client.VContextWrapper) {
            return VirtualEngine.getInstance().getCloneByPackage(context.packageName)
        }
        // Try to get from intent extras
        return null
    }

    private fun onCloneStarting(config: com.sienna.virtual.common.model.CloneConfig) {
        Log.i(TAG, "Clone starting: ${config.displayName}")
        // Ensure virtual storage is mounted
        com.sienna.virtual.core.vfs.VFileSystem.configureForClone(config.packageName, config.userId)
        // Apply spoofed IDs
        com.sienna.virtual.core.service.VTelephonyManager.applySpoofedIds(config)
        if (config.fakeGpsEnabled) {
            val fakeLoc = config.fakeGpsLocation ?: com.sienna.virtual.common.model.GpsLocation(0.0, 0.0)
            com.sienna.virtual.native.hook.NativeHook.setFakeLocation(
                fakeLoc.latitude, fakeLoc.longitude, fakeLoc.altitude, fakeLoc.accuracy
            )
        }
    }

    private fun onCloneStopping(config: com.sienna.virtual.common.model.CloneConfig) {
        Log.i(TAG, "Clone stopping: ${config.displayName}")
        // Cleanup resources
        com.sienna.virtual.core.service.VBackgroundManager.releaseWakeLock()
    }

    private fun onCloneCrashed(
        config: com.sienna.virtual.common.model.CloneConfig,
        crashInfo: Bundle?
    ) {
        Log.e(TAG, "Clone crashed: ${config.displayName}, info: $crashInfo")
        // Could implement auto-restart logic here
        // For now, just log
        if (config.keepAlive) {
            // Schedule restart
            com.sienna.virtual.core.service.VBackgroundManager.scheduleKeepAliveAlarm(config)
        }
    }

    private fun handleResourceRequest(
        config: com.sienna.virtual.common.model.CloneConfig,
        resourceType: String?,
        params: Bundle?
    ) {
        when (resourceType) {
            "file_descriptor" -> {
                // Handle file descriptor passing
            }
            "shared_memory" -> {
                // Handle shared memory region
            }
            "binder_service" -> {
                // Handle cross-clone binder service
            }
        }
    }

    private fun onBootCompleted(context: Context) {
        // Re-initialize engine on boot
        VirtualEngine.initialize(context)
    }

    private fun onPackageChanged(context: Context, intent: Intent) {
        val packageName = intent.data?.schemeSpecificPart
        if (packageName != null) {
            // Update virtualized app if needed
            val engine = VirtualEngine.getInstance()
            if (engine.isVirtualized(packageName)) {
                Log.i(TAG, "Virtualized package changed: $packageName")
                // Could re-scan or update clone
            }
        }
    }
}