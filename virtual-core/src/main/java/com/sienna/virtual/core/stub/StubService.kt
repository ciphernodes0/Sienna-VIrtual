package com.sienna.virtual.core.stub

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.client.VContextWrapper
import com.sienna.virtual.core.service.VActivityManager

/**
 * Stub Service
 * Placeholder service declared in manifest for each virtual process
 * Replaced at runtime with target app's actual service
 */
abstract class StubService : Service() {

    companion object {
        private const val TAG = "StubService"
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "StubService created: ${javaClass.simpleName}")

        val intent = intent
        val cloneConfig = intent?.getParcelableExtra<com.sienna.virtual.common.model.CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)
        val userId = intent?.getIntExtra(VirtualConstants.EXTRA_USER_ID, -1) ?: -1

        if (cloneConfig != null && userId >= 0) {
            wrapContext(cloneConfig, userId)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val targetIntent = intent?.getParcelableExtra<android.content.Intent>(VirtualConstants.EXTRA_TARGET_INTENT)
        val cloneConfig = intent?.getParcelableExtra<com.sienna.virtual.common.model.CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)

        if (targetIntent != null && cloneConfig != null) {
            Log.d(TAG, "Starting target service: ${targetIntent.component}")
            VActivityManager.startServiceInProcess(this, targetIntent, cloneConfig)
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        val targetIntent = intent?.getParcelableExtra<android.content.Intent>(VirtualConstants.EXTRA_TARGET_INTENT)
        val cloneConfig = intent?.getParcelableExtra<com.sienna.virtual.common.model.CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)

        if (targetIntent != null && cloneConfig != null) {
            Log.d(TAG, "Binding target service: ${targetIntent.component}")
            return VActivityManager.bindServiceInProcess(this, targetIntent, cloneConfig)
        }

        return null
    }

    private fun wrapContext(cloneConfig: com.sienna.virtual.common.model.CloneConfig, userId: Int) {
        try {
            val wrapper = VContextWrapper.get(baseContext, cloneConfig.packageName, userId, cloneConfig.id)
            val field = Service::class.java.getDeclaredField("mBase")
            field.isAccessible = true
            field.set(this, wrapper)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to wrap context", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "StubService destroyed")
    }

    // Concrete stub classes for each process (C0-C19)
    // These are referenced in AndroidManifest.xml as StubService$C0, etc.
    class C0 : StubService()
    class C1 : StubService()
    class C2 : StubService()
    class C3 : StubService()
    class C4 : StubService()
    class C5 : StubService()
    class C6 : StubService()
    class C7 : StubService()
    class C8 : StubService()
    class C9 : StubService()
    class C10 : StubService()
    class C11 : StubService()
    class C12 : StubService()
    class C13 : StubService()
    class C14 : StubService()
    class C15 : StubService()
    class C16 : StubService()
    class C17 : StubService()
    class C18 : StubService()
    class C19 : StubService()
}