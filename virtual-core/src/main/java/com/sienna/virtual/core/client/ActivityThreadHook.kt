package com.sienna.virtual.core.client

import android.app.ActivityThread
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Message
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.service.VActivityManager
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * ActivityThread Hook
 * Intercepts activity launch transactions to substitute stub components with real target components
 * This is the core mechanism that enables running target app activities in virtual processes
 * Supports Android 10 (Q) through Android 14+
 */
object ActivityThreadHook {

    private const val TAG = "ActivityThreadHook"

    // Message codes from ActivityThread.H (varies by Android version)
    // These are the common values but we also try to read them dynamically
    private const val LAUNCH_ACTIVITY = 100
    private const val EXECUTE_TRANSACTION = 159
    private const val RESUME_ACTIVITY = 107
    private const val PAUSE_ACTIVITY = 101
    private const val STOP_ACTIVITY = 102
    private const val DESTROY_ACTIVITY = 104
    private const val CREATE_SERVICE = 114
    private const val BIND_SERVICE = 115
    private const val UNBIND_SERVICE = 116
    private const val SERVICE_ARGS = 117
    private const val CREATE_RECEIVER = 109
    private const val CREATE_PROVIDER = 110

    private var sOriginalCallback: Handler.Callback? = null
    private var sIsInstalled = false
    private var sMessageCodesInitialized = false
    private var sLaunchActivityCode = LAUNCH_ACTIVITY
    private var sExecuteTransactionCode = EXECUTE_TRANSACTION

    /**
     * Install the ActivityThread hook
     */
    @Suppress("UNUSED_PARAMETER")
    fun install() {
        if (sIsInstalled) {
            Log.w(TAG, "ActivityThreadHook already installed")
            return
        }

        try {
            // Initialize message codes dynamically for this Android version
            initMessageCodes()

            // Get current ActivityThread instance
            val activityThreadClass = Class.forName("android.app.ActivityThread")
            val currentActivityThreadMethod = activityThreadClass.getDeclaredMethod("currentActivityThread")
            currentActivityThreadMethod.isAccessible = true
            val currentActivityThread = currentActivityThreadMethod.invoke(null)

            if (currentActivityThread == null) {
                Log.e(TAG, "ActivityThread not available yet")
                return
            }

            // Get the mH handler
            val mHField = activityThreadClass.getDeclaredField("mH")
            mHField.isAccessible = true
            val mH = mHField.get(currentActivityThread) as Handler

            // Get and replace mCallback
            val mCallbackField = Handler::class.java.getDeclaredField("mCallback")
            mCallbackField.isAccessible = true
            sOriginalCallback = mCallbackField.get(mH) as? Handler.Callback

            // Install our callback
            mCallbackField.set(mH, Handler.Callback { msg ->
                handleMessage(msg, mH)
            })

            sIsInstalled = true
            Log.i(TAG, "ActivityThreadHook installed successfully (LAUNCH_ACTIVITY=$sLaunchActivityCode, EXECUTE_TRANSACTION=$sExecuteTransactionCode)")

        } catch (e: Exception) {
            Log.e(TAG, "Failed to install ActivityThreadHook", e)
        }
    }

    /**
     * Initialize message codes dynamically by reading from ActivityThread class
     */
    private fun initMessageCodes() {
        if (sMessageCodesInitialized) return

        try {
            val activityThreadClass = Class.forName("android.app.ActivityThread")

            // Try to read H class constants
            val hClass = activityThreadClass.getDeclaredClasses().firstOrNull { it.simpleName == "H" }
            if (hClass != null) {
                val launchField = hClass.getDeclaredField("LAUNCH_ACTIVITY")
                launchField.isAccessible = true
                sLaunchActivityCode = launchField.getInt(null)

                val execField = hClass.getDeclaredField("EXECUTE_TRANSACTION")
                execField.isAccessible = true
                sExecuteTransactionCode = execField.getInt(null)

                Log.d(TAG, "Dynamic message codes: LAUNCH_ACTIVITY=$sLaunchActivityCode, EXECUTE_TRANSACTION=$sExecuteTransactionCode")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read dynamic message codes, using defaults", e)
        }

        sMessageCodesInitialized = true
    }

    /**
     * Uninstall the hook
     */
    fun uninstall() {
        if (!sIsInstalled) return

        try {
            val activityThreadClass = Class.forName("android.app.ActivityThread")
            val currentActivityThreadMethod = activityThreadClass.getDeclaredMethod("currentActivityThread")
            currentActivityThreadMethod.isAccessible = true
            val currentActivityThread = currentActivityThreadMethod.invoke(null)

            if (currentActivityThread != null) {
                val mHField = activityThreadClass.getDeclaredField("mH")
                mHField.isAccessible = true
                val mH = mHField.get(currentActivityThread) as Handler

                val mCallbackField = Handler::class.java.getDeclaredField("mCallback")
                mCallbackField.isAccessible = true
                mCallbackField.set(mH, sOriginalCallback)
            }

            sIsInstalled = false
            Log.i(TAG, "ActivityThreadHook uninstalled")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to uninstall ActivityThreadHook", e)
        }
    }

    /**
     * Handle intercepted messages
     */
    private fun handleMessage(msg: Message, handler: Handler): Boolean {
        return when (msg.what) {
            sLaunchActivityCode -> {
                handleLaunchActivity(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            sExecuteTransactionCode -> {
                handleExecuteTransaction(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            RESUME_ACTIVITY -> {
                handleResumeActivity(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            PAUSE_ACTIVITY -> {
                handlePauseActivity(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            STOP_ACTIVITY -> {
                handleStopActivity(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            DESTROY_ACTIVITY -> {
                handleDestroyActivity(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            CREATE_SERVICE -> {
                handleCreateService(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            BIND_SERVICE -> {
                handleBindService(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            SERVICE_ARGS -> {
                handleServiceArgs(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            CREATE_RECEIVER -> {
                handleCreateReceiver(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            CREATE_PROVIDER -> {
                handleCreateProvider(msg)
                sOriginalCallback?.handleMessage(msg) ?: false
            }
            else -> sOriginalCallback?.handleMessage(msg) ?: false
        }
    }

    /**
     * Handle LAUNCH_ACTIVITY message
     * This is sent when the system wants to launch an activity
     * We intercept stub activity launches and redirect to target activity
     */
    private fun handleLaunchActivity(msg: Message) {
        try {
            // msg.obj contains ActivityClientRecord
            val record = msg.obj
            if (record == null) return

            // Extract intent from ActivityClientRecord
            val intentField = record.javaClass.getDeclaredField("intent")
            intentField.isAccessible = true
            val intent = intentField.get(record) as? Intent
                ?: return

            // Check if this is a stub launch
            val targetIntent = extractTargetIntent(intent)
            if (targetIntent != null) {
                Log.d(TAG, "Intercepted stub launch, redirecting to: ${targetIntent.component}")
                // Replace the intent in the record
                intentField.set(record, targetIntent)

                // Update component name in record
                val componentField = record.javaClass.getDeclaredField("activityInfo")
                componentField.isAccessible = true
                val activityInfo = componentField.get(record)
                if (activityInfo != null) {
                    val targetComponent = targetIntent.component
                    if (targetComponent != null) {
                        val classNameField = activityInfo.javaClass.getDeclaredField("name")
                        classNameField.isAccessible = true
                        classNameField.set(activityInfo, targetComponent.className)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling LAUNCH_ACTIVITY", e)
        }
    }

    /**
     * Handle EXECUTE_TRANSACTION message (Android 10+)
     * Contains ClientTransaction with activity callbacks
     */
    private fun handleExecuteTransaction(msg: Message) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return

        try {
            val transaction = msg.obj
            if (transaction == null) return

            // Get callbacks from ClientTransaction
            val callbacksField = transaction.javaClass.getDeclaredField("mActivityCallbacks")
            callbacksField.isAccessible = true
            val callbacks = callbacksField.get(transaction) as? java.util.List<*>
                ?: return

            for (callback in callbacks) {
                // Check if it's a LaunchActivityItem
                if (callback.javaClass.simpleName.contains("LaunchActivityItem")) {
                    val intentField = callback.javaClass.getDeclaredField("mIntent")
                    intentField.isAccessible = true
                    val intent = intentField.get(callback) as? Intent
                        ?: continue

                    val targetIntent = extractTargetIntent(intent)
                    if (targetIntent != null) {
                        Log.d(TAG, "Intercepted transaction launch, redirecting to: ${targetIntent.component}")
                        intentField.set(callback, targetIntent)

                        // Update activity info
                        val infoField = callback.javaClass.getDeclaredField("mActivityInfo")
                        infoField.isAccessible = true
                        val activityInfo = infoField.get(callback)
                        if (activityInfo != null) {
                            val targetComponent = targetIntent.component
                            if (targetComponent != null) {
                                val classNameField = activityInfo.javaClass.getDeclaredField("name")
                                classNameField.isAccessible = true
                                classNameField.set(activityInfo, targetComponent.className)
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling EXECUTE_TRANSACTION", e)
        }
    }

    /**
     * Handle RESUME_ACTIVITY
     */
    private fun handleResumeActivity(msg: Message) {
        // Ensure the activity has correct context
        try {
            val token = msg.obj
            if (token == null) return

            // Get the activity from ActivityThread
            val activityThreadClass = Class.forName("android.app.ActivityThread")
            val mActivitiesField = activityThreadClass.getDeclaredField("mActivities")
            mActivitiesField.isAccessible = true
            val currentActivityThread = activityThreadClass.getDeclaredMethod("currentActivityThread").invoke(null)
            val activities = mActivitiesField.get(currentActivityThread) as? java.util.Map<*, *>
                ?: return

            val record = activities[token]
            if (record == null) return

            val activityField = record.javaClass.getDeclaredField("activity")
            activityField.isAccessible = true
            val activity = activityField.get(record)
            if (activity != null) {
                // Ensure activity context is properly wrapped
                ensureVirtualContext(activity)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling RESUME_ACTIVITY", e)
        }
    }

    /**
     * Handle PAUSE_ACTIVITY
     */
    private fun handlePauseActivity(msg: Message) {
        // Nothing special needed for pause
    }

    /**
     * Handle STOP_ACTIVITY
     */
    private fun handleStopActivity(msg: Message) {
        // Nothing special needed for stop
    }

    /**
     * Handle DESTROY_ACTIVITY
     */
    private fun handleDestroyActivity(msg: Message) {
        // Clean up virtual context references
        try {
            val token = msg.obj
            if (token == null) return

            val activityThreadClass = Class.forName("android.app.ActivityThread")
            val mActivitiesField = activityThreadClass.getDeclaredField("mActivities")
            mActivitiesField.isAccessible = true
            val currentActivityThread = activityThreadClass.getDeclaredMethod("currentActivityThread").invoke(null)
            val activities = mActivitiesField.get(currentActivityThread) as? java.util.Map<*, *>
                ?: return

            val record = activities[token]
            if (record == null) return

            val activityField = record.javaClass.getDeclaredField("activity")
            activityField.isAccessible = true
            val activity = activityField.get(record)
            if (activity != null) {
                // Clear virtual context wrapper reference
                clearVirtualContext(activity)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling DESTROY_ACTIVITY", e)
        }
    }

    /**
     * Extract target intent from stub intent extras
     */
    private fun extractTargetIntent(stubIntent: Intent): Intent? {
        // Check for our special extras
        val targetIntent = stubIntent.getParcelableExtra<Intent>(VirtualConstants.EXTRA_TARGET_INTENT)
        if (targetIntent != null) {
            return targetIntent
        }

        // Alternative: check for target component extra
        val targetComponent = stubIntent.getParcelableExtra<android.content.ComponentName>(VirtualConstants.EXTRA_TARGET_COMPONENT)
        if (targetComponent != null) {
            val intent = Intent(stubIntent)
            intent.component = targetComponent
            return intent
        }

        // Check if intent is for a stub component
        val component = stubIntent.component
        if (component != null && isStubComponent(component.className)) {
            // Try to find the real target from clone config
            val cloneConfig = stubIntent.getParcelableExtra<CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)
            if (cloneConfig != null) {
                // Resolve target activity from clone config
                return resolveTargetActivity(cloneConfig, stubIntent)
            }
        }

        return null
    }

    /**
     * Check if a component name is a stub component
     */
    private fun isStubComponent(className: String): Boolean {
        return className.startsWith("com.sienna.virtual.core.stub.StubActivity")
    }

    /**
     * Resolve target activity from clone config
     */
    private fun resolveTargetActivity(config: CloneConfig, stubIntent: Intent): Intent? {
        // Get the target app's main activity
        val engine = VirtualEngine.getInstance()
        val targetPkg = config.packageName

        // For now, launch main activity - in practice we'd resolve from intent action/category
        val pm = engine.hostContext.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(targetPkg)
        }

        val resolveInfo = pm.resolveActivity(mainIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.let { info ->
            Intent(mainIntent).setClassName(targetPkg, info.name)
        }
    }

    /**
     * Ensure activity has virtual context wrapper
     */
    private fun ensureVirtualContext(activity: Any) {
        try {
            val contextField = activity.javaClass.getDeclaredField("mBase")
            contextField.isAccessible = true
            val baseContext = contextField.get(activity)

            // Check if already wrapped
            if (baseContext is VContextWrapper) return

            // Get clone config from intent
            val intent = activity.javaClass.getMethod("getIntent").invoke(activity) as? Intent
            val cloneConfig = intent?.getParcelableExtra<CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)
            val userId = intent?.getIntExtra(VirtualConstants.EXTRA_USER_ID, -1) ?: -1

            if (cloneConfig != null && userId >= 0) {
                val wrapper = VContextWrapper.get(baseContext as Context, cloneConfig.packageName, userId, cloneConfig.id)
                contextField.set(activity, wrapper)
                Log.d(TAG, "Wrapped activity context for ${cloneConfig.displayName}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to ensure virtual context", e)
        }
    }

    /**
     * Clear virtual context wrapper reference
     */
    private fun clearVirtualContext(activity: Any) {
        try {
            val contextField = activity.javaClass.getDeclaredField("mBase")
            contextField.isAccessible = true
            val baseContext = contextField.get(activity)

            if (baseContext is VContextWrapper) {
                // Restore original context if needed
                val originalField = VContextWrapper::class.java.getDeclaredField("mBase")
                originalField.isAccessible = true
                val original = originalField.get(baseContext)
                if (original != null) {
                    contextField.set(activity, original)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to clear virtual context", e)
        }
    }

    /**
     * Handle CREATE_SERVICE message
     * Intercept service creation and substitute stub service with target service
     */
    private fun handleCreateService(msg: Message) {
        try {
            val record = msg.obj
            if (record == null) return

            val serviceField = record.javaClass.getDeclaredField("service")
            serviceField.isAccessible = true
            val service = serviceField.get(record)
            if (service == null) return

            // Get clone config from intent
            val intent = service.javaClass.getMethod("getIntent").invoke(service) as? Intent
            val cloneConfig = intent?.getParcelableExtra<CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)
            val userId = intent?.getIntExtra(VirtualConstants.EXTRA_USER_ID, -1) ?: -1

            if (cloneConfig != null && userId >= 0) {
                // Wrap service context
                val wrapper = VContextWrapper.get(service as Context, cloneConfig.packageName, userId, cloneConfig.id)
                val baseField = service.javaClass.getSuperclass()?.getDeclaredField("mBase")
                baseField?.isAccessible = true
                baseField?.set(service, wrapper)
                Log.d(TAG, "Wrapped service context for ${cloneConfig.displayName}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling CREATE_SERVICE", e)
        }
    }

    /**
     * Handle BIND_SERVICE message
     */
    private fun handleBindService(msg: Message) {
        // Similar to CREATE_SERVICE - ensure context is wrapped
        try {
            val intent = msg.getData().getParcelable<Intent>("intent")
            val cloneConfig = intent?.getParcelableExtra<CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)
            val userId = intent?.getIntExtra(VirtualConstants.EXTRA_USER_ID, -1) ?: -1

            if (cloneConfig != null && userId >= 0) {
                // Context wrapping would be done when service receives the bind
                Log.d(TAG, "BIND_SERVICE for ${cloneConfig.displayName}")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling BIND_SERVICE", e)
        }
    }

    /**
     * Handle SERVICE_ARGS message
     */
    private fun handleServiceArgs(msg: Message) {
        try {
            val service = msg.obj
            if (service == null) return

            val intent = msg.getData().getParcelable<Intent>("intent")
            val cloneConfig = intent?.getParcelableExtra<CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)
            val userId = intent?.getIntExtra(VirtualConstants.EXTRA_USER_ID, -1) ?: -1

            if (cloneConfig != null && userId >= 0) {
                val wrapper = VContextWrapper.get(service as Context, cloneConfig.packageName, userId, cloneConfig.id)
                val baseField = service.javaClass.getSuperclass()?.getDeclaredField("mBase")
                baseField?.isAccessible = true
                baseField?.set(service, wrapper)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling SERVICE_ARGS", e)
        }
    }

    /**
     * Handle CREATE_RECEIVER message
     */
    private fun handleCreateReceiver(msg: Message) {
        try {
            val receiver = msg.obj
            if (receiver == null) return

            val intent = msg.getData().getParcelable<Intent>("intent")
            val cloneConfig = intent?.getParcelableExtra<CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)
            val userId = intent?.getIntExtra(VirtualConstants.EXTRA_USER_ID, -1) ?: -1

            if (cloneConfig != null && userId >= 0) {
                val wrapper = VContextWrapper.get(receiver.javaClass.getDeclaredField("mBase").get(receiver) as Context,
                    cloneConfig.packageName, userId, cloneConfig.id)
                val baseField = receiver.javaClass.getSuperclass()?.getDeclaredField("mBase")
                baseField?.isAccessible = true
                baseField?.set(receiver, wrapper)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling CREATE_RECEIVER", e)
        }
    }

    /**
     * Handle CREATE_PROVIDER message
     */
    private fun handleCreateProvider(msg: Message) {
        try {
            val provider = msg.obj
            if (provider == null) return

            val intent = msg.getData().getParcelable<Intent>("intent")
            val cloneConfig = intent?.getParcelableExtra<CloneConfig>(VirtualConstants.EXTRA_CLONE_CONFIG)
            val userId = intent?.getIntExtra(VirtualConstants.EXTRA_USER_ID, -1) ?: -1

            if (cloneConfig != null && userId >= 0) {
                val wrapper = VContextWrapper.get(provider as Context, cloneConfig.packageName, userId, cloneConfig.id)
                val baseField = provider.javaClass.getSuperclass()?.getDeclaredField("mBase")
                baseField?.isAccessible = true
                baseField?.set(provider, wrapper)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error handling CREATE_PROVIDER", e)
        }
    }
}