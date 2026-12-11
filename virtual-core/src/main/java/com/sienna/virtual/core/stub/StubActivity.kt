package com.sienna.virtual.core.stub

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.client.VContextWrapper
import com.sienna.virtual.core.service.VActivityManager

/**
 * Stub Activity
 * Placeholder activity declared in manifest for each virtual process (:p0-:p19)
 * At runtime, this is replaced with the target app's actual activity via ActivityThreadHook
 *
 * Each process gets its own stub class (C0-C19) to support parallel execution
 */
abstract class StubActivity : Activity() {

    companion object {
        private const val TAG = "StubActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Log.d(TAG, "StubActivity created: ${javaClass.simpleName}, process: ${android.os.Process.myPid()}")

        // Extract target intent from extras
        val intent = intent
        val targetIntent = intent.getParcelableExtra<Intent>(VirtualConstants.EXTRA_TARGET_INTENT)
        val cloneConfig = intent.getParcelableExtra<com.sienna.virtual.common.model.CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)
        val userId = intent.getIntExtra(VirtualConstants.EXTRA_USER_ID, -1)

        if (targetIntent != null && cloneConfig != null && userId >= 0) {
            Log.d(TAG, "Launching target: ${targetIntent.component} for clone: ${cloneConfig.displayName}")

            // Wrap base context with virtual context
            wrapContext(cloneConfig, userId)

            // Forward to target activity
            startTargetActivity(targetIntent, cloneConfig)
        } else {
            Log.w(TAG, "No target intent found, finishing stub")
            finish()
        }
    }

    private fun wrapContext(cloneConfig: com.sienna.virtual.common.model.CloneConfig, userId: Int) {
        try {
            val wrapper = VContextWrapper.get(baseContext, cloneConfig.packageName, userId, cloneConfig.id)
            val field = Activity::class.java.getDeclaredField("mBase")
            field.isAccessible = true
            field.set(this, wrapper)
            Log.d(TAG, "Wrapped context for ${cloneConfig.displayName}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to wrap context", e)
        }
    }

    private fun startTargetActivity(targetIntent: Intent, config: com.sienna.virtual.common.model.CloneConfig) {
        try {
            // Start the real target activity in this process
            val resolvedIntent = Intent(targetIntent).apply {
                // Ensure it runs in this process
                setPackage(config.packageName)
            }

            // Use VActivityManager to properly launch
            VActivityManager.startActivityInProcess(this, resolvedIntent, config)

        } catch (e: Exception) {
            Log.e(TAG, "Failed to start target activity", e)
            finish()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Log.d(TAG, "onNewIntent: ${intent.component}")
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG, "onResume")
    }

    override fun onPause() {
        super.onPause()
        Log.d(TAG, "onPause")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "onDestroy")
    }

    // Concrete stub classes for each process (C0-C19)
    // These are referenced in AndroidManifest.xml as StubActivity$C0, etc.
    class C0 : StubActivity()
    class C1 : StubActivity()
    class C2 : StubActivity()
    class C3 : StubActivity()
    class C4 : StubActivity()
    class C5 : StubActivity()
    class C6 : StubActivity()
    class C7 : StubActivity()
    class C8 : StubActivity()
    class C9 : StubActivity()
    class C10 : StubActivity()
    class C11 : StubActivity()
    class C12 : StubActivity()
    class C13 : StubActivity()
    class C14 : StubActivity()
    class C15 : StubActivity()
    class C16 : StubActivity()
    class C17 : StubActivity()
    class C18 : StubActivity()
    class C19 : StubActivity()
}