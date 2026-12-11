package com.sienna.virtual.core.service

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.client.VContextWrapper
import com.sienna.virtual.core.service.VirtualContentProvider
import java.util.concurrent.ConcurrentHashMap

/**
 * Virtual IPC Manager
 * Handles cross-clone Intent routing and Binder IPC virtualization
 */
object VIpcManager {

    private const val TAG = "VIpcManager"

    // Intent action for virtual IPC
    const val ACTION_VIRTUAL_IPC = VirtualConstants.ACTION_VIRTUAL_IPC
    const val EXTRA_TARGET_CLONE_ID = "target_clone_id"
    const val EXTRA_ORIGINAL_INTENT = "original_intent"
    const val EXTRA_IPC_TYPE = "ipc_type"

    private val sPendingIntents = ConcurrentHashMap<String, Intent>()

    fun init() {
        Log.i(TAG, "VIpcManager initialized")
    }

    /**
     * Route an Intent to a target clone
     */
    fun routeIntentToClone(sourceConfig: CloneConfig, targetCloneId: String, intent: Intent): Boolean {
        val engine = VirtualEngine.getInstance()
        val targetConfig = engine.getClone(targetCloneId)
        if (targetConfig == null) {
            Log.w(TAG, "Target clone not found: $targetCloneId")
            return false
        }

        try {
            // Create virtual IPC intent
            val ipcIntent = Intent(ACTION_VIRTUAL_IPC).apply {
                putExtra(EXTRA_TARGET_CLONE_ID, targetCloneId)
                putExtra(EXTRA_ORIGINAL_INTENT, intent)
                putExtra(EXTRA_IPC_TYPE, "intent")
                setPackage(engine.hostPackageName)
            }

            // Store the original intent for retrieval
            val ipcId = java.util.UUID.randomUUID().toString()
            sPendingIntents[ipcId] = intent
            ipcIntent.putExtra("ipc_id", ipcId)

            // Send broadcast to target clone's process
            engine.hostContext.sendBroadcast(ipcIntent)
            Log.d(TAG, "Routed intent from ${sourceConfig.displayName} to ${targetConfig.displayName}")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to route intent", e)
            return false
        }
    }

    /**
     * Handle incoming virtual IPC
     */
    fun handleIpcIntent(context: Context, intent: Intent) {
        val ipcId = intent.getStringExtra("ipc_id")
        val targetCloneId = intent.getStringExtra(EXTRA_TARGET_CLONE_ID)
        val originalIntent = intent.getParcelableExtra<Intent>(EXTRA_ORIGINAL_INTENT)
        val ipcType = intent.getStringExtra(EXTRA_IPC_TYPE)

        if (ipcId == null || targetCloneId == null || originalIntent == null) return

        // Verify target clone exists
        val engine = VirtualEngine.getInstance()
        val targetConfig = engine.getClone(targetCloneId)
        if (targetConfig == null) return

        // Check if we're in the target clone's context
        val currentConfig = findCloneConfig(context)
        if (currentConfig == null || currentConfig.id != targetCloneId) {
            // Not in target clone - launch the intent in target clone
            launchIntentInClone(targetConfig, originalIntent)
        } else {
            // Already in target clone - deliver the intent
            deliverIntentInContext(context, originalIntent)
        }

        // Clean up
        sPendingIntents.remove(ipcId)
    }

    private fun findCloneConfig(context: Context): CloneConfig? {
        if (context is VContextWrapper) {
            return VirtualEngine.getInstance().getCloneByPackage(context.packageName)
        }
        return null
    }

    private fun launchIntentInClone(config: CloneConfig, intent: Intent) {
        val engine = VirtualEngine.getInstance()
        engine.scope.launch {
            try {
                // Configure native VFS for target clone
                com.sienna.virtual.native.vfs.NativeVfs.setRoots(
                    virtualDataBase = "${engine.hostContext!!.filesDir.parent}/virtual/data",
                    virtualExternalBase = "/sdcard/Android/data/${engine.hostPackageName}/virtual/sdcard",
                    hostPackageName = engine.hostPackageName,
                    targetPackageName = config.packageName,
                    userId = config.userId
                )

                // Start the activity in virtual process
                VActivityManager.startActivityInVirtualProcess(config, intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to launch intent in clone ${config.displayName}", e)
            }
        }
    }

    private fun deliverIntentInContext(context: Context, intent: Intent) {
        try {
            if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE) {
                // Handle share intents
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to deliver intent in context", e)
        }
    }

    /**
     * Register a cross-clone Binder service
     */
    fun registerCrossCloneService(serviceName: String, binder: android.os.IBinder, cloneId: String) {
        val key = "$cloneId:$serviceName"
        // Store in ContentProvider for cross-process access
        Log.d(TAG, "Registered cross-clone service: $key")
    }

    /**
     * Get a cross-clone Binder service
     */
    fun getCrossCloneService(serviceName: String, targetCloneId: String): android.os.IBinder? {
        val key = "$targetCloneId:$serviceName"
        // Retrieve from ContentProvider
        Log.d(TAG, "Getting cross-clone service: $key")
        return null
    }

    /**
     * Send a cross-clone broadcast
     */
    fun sendCrossCloneBroadcast(sourceConfig: CloneConfig, targetCloneId: String, intent: Intent) {
        val engine = VirtualEngine.getInstance()
        val targetConfig = engine.getClone(targetCloneId)
        if (targetConfig == null) return

        val broadcastIntent = Intent(intent).apply {
            putExtra("SOURCE_CLONE_ID", sourceConfig.id)
            putExtra("TARGET_CLONE_ID", targetCloneId)
            setPackage(engine.hostPackageName)
        }

        engine.hostContext.sendBroadcast(broadcastIntent)
    }
}