package com.sienna.virtual.core.service

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.RemoteException
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.model.ProcessRecord
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.client.VContextWrapper
import com.sienna.virtual.core.stub.StubActivity
import com.sienna.virtual.core.stub.StubService
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Virtual Activity Manager
 * Manages activity/service lifecycle in virtual processes
 * Handles component substitution (stub -> target)
 */
object VActivityManager {

    private const val TAG = "VActivityManager"

    private val sService: IActivityManager? by lazy { getService() }
    private val sServiceConnectionMap = ConcurrentHashMap<ServiceConnection, ServiceConnection>()
    private val sProcessCounter = AtomicInteger(0)

    // Stub component mappings
    private val sStubActivityClasses = arrayOf(
        com.sienna.virtual.core.stub.StubActivity.C0::class.java,
        com.sienna.virtual.core.stub.StubActivity.C1::class.java,
        com.sienna.virtual.core.stub.StubActivity.C2::class.java,
        com.sienna.virtual.core.stub.StubActivity.C3::class.java,
        com.sienna.virtual.core.stub.StubActivity.C4::class.java,
        com.sienna.virtual.core.stub.StubActivity.C5::class.java,
        com.sienna.virtual.core.stub.StubActivity.C6::class.java,
        com.sienna.virtual.core.stub.StubActivity.C7::class.java,
        com.sienna.virtual.core.stub.StubActivity.C8::class.java,
        com.sienna.virtual.core.stub.StubActivity.C9::class.java,
        com.sienna.virtual.core.stub.StubActivity.C10::class.java,
        com.sienna.virtual.core.stub.StubActivity.C11::class.java,
        com.sienna.virtual.core.stub.StubActivity.C12::class.java,
        com.sienna.virtual.core.stub.StubActivity.C13::class.java,
        com.sienna.virtual.core.stub.StubActivity.C14::class.java,
        com.sienna.virtual.core.stub.StubActivity.C15::class.java,
        com.sienna.virtual.core.stub.StubActivity.C16::class.java,
        com.sienna.virtual.core.stub.StubActivity.C17::class.java,
        com.sienna.virtual.core.stub.StubActivity.C18::class.java,
        com.sienna.virtual.core.stub.StubActivity.C19::class.java,
    )

    private val sStubServiceClasses = arrayOf(
        com.sienna.virtual.core.stub.StubService.C0::class.java,
        com.sienna.virtual.core.stub.StubService.C1::class.java,
        com.sienna.virtual.core.stub.StubService.C2::class.java,
        com.sienna.virtual.core.stub.StubService.C3::class.java,
        com.sienna.virtual.core.stub.StubService.C4::class.java,
        com.sienna.virtual.core.stub.StubService.C5::class.java,
        com.sienna.virtual.core.stub.StubService.C6::class.java,
        com.sienna.virtual.core.stub.StubService.C7::class.java,
        com.sienna.virtual.core.stub.StubService.C8::class.java,
        com.sienna.virtual.core.stub.StubService.C9::class.java,
        com.sienna.virtual.core.stub.StubService.C10::class.java,
        com.sienna.virtual.core.stub.StubService.C11::class.java,
        com.sienna.virtual.core.stub.StubService.C12::class.java,
        com.sienna.virtual.core.stub.StubService.C13::class.java,
        com.sienna.virtual.core.stub.StubService.C14::class.java,
        com.sienna.virtual.core.stub.StubService.C15::class.java,
        com.sienna.virtual.core.stub.StubService.C16::class.java,
        com.sienna.virtual.core.stub.StubService.C17::class.java,
        com.sienna.virtual.core.stub.StubService.C18::class.java,
        com.sienna.virtual.core.stub.StubService.C19::class.java,
    )

    interface IActivityManager {
        fun startActivity(caller: Context, intent: Intent, options: Bundle?): ComponentName?
        fun startService(caller: Context, intent: Intent): ComponentName?
        fun stopService(caller: Context, intent: Intent): Boolean
        fun bindService(caller: Context, intent: Intent, conn: ServiceConnection, flags: Int): Boolean
        fun unbindService(caller: Context, conn: ServiceConnection)
        fun sendBroadcast(caller: Context, intent: Intent, permission: String?)
        fun registerReceiver(caller: Context, receiver: android.content.BroadcastReceiver, filter: Intent, permission: String?, scheduler: Handler?): Intent?
        fun unregisterReceiver(caller: Context, receiver: android.content.BroadcastReceiver)
    }

    /**
     * Get the virtual activity manager service
     */
    fun getService(): IActivityManager {
        return object : IActivityManager {
            override fun startActivity(caller: Context, intent: Intent, options: Bundle?): ComponentName? {
                return startActivityInternal(caller, intent, options)
            }

            override fun startService(caller: Context, intent: Intent): ComponentName? {
                return startServiceInternal(caller, intent)
            }

            override fun stopService(caller: Context, intent: Intent): Boolean {
                return stopServiceInternal(caller, intent)
            }

            override fun bindService(caller: Context, intent: Intent, conn: ServiceConnection, flags: Int): Boolean {
                return bindServiceInternal(caller, intent, conn, flags)
            }

            override fun unbindService(caller: Context, conn: ServiceConnection) {
                unbindServiceInternal(caller, conn)
            }

            override fun sendBroadcast(caller: Context, intent: Intent, permission: String?) {
                sendBroadcastInternal(caller, intent, permission)
            }

            override fun registerReceiver(caller: Context, receiver: android.content.BroadcastReceiver, filter: Intent, permission: String?, scheduler: Handler?): Intent? {
                return registerReceiverInternal(caller, receiver, filter, permission, scheduler)
            }

            override fun unregisterReceiver(caller: Context, receiver: android.content.BroadcastReceiver) {
                unregisterReceiverInternal(caller, receiver)
            }
        }
    }

    /**
     * Initialize VActivityManager
     */
    fun init() {
        Log.i(TAG, "VActivityManager initialized")
    }

    /**
     * Get remote ActivityManager service from server process
     * This is the VirtualApp architecture - using server process services
     */
    fun getRemoteActivityManagerService(): android.app.IActivityManager? {
        try {
            val serviceManagerClass = Class.forName("android.os.ServiceManager")
            val getServiceMethod = serviceManagerClass.getDeclaredMethod("getService", String::class.java)
            getServiceMethod.isAccessible = true
            val binder = getServiceMethod.invoke(null, "activity") as? android.os.IBinder
            if (binder != null) {
                val interfaceClass = Class.forName("android.app.IActivityManager")
                val handler = com.sienna.virtual.core.hook.BinderInvocationHandler(binder, "activity", java.util.concurrent.ConcurrentHashMap())
                val proxy = java.lang.reflect.Proxy.newProxyInstance(
                    interfaceClass.classLoader,
                    arrayOf(interfaceClass),
                    handler
                )
                return proxy as android.app.IActivityManager
            }
        } catch (e: Exception) {
            // Server service not available, use local
        }
        return null
    }

    /**
     * Start main activity for a clone
     */
    fun startMainActivity(config: CloneConfig) {
        val engine = VirtualEngine.getInstance()
        val pm = engine.hostContext.packageManager

        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(config.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val resolveInfo = pm.resolveActivity(mainIntent, PackageManager.MATCH_DEFAULT_ONLY)
        if (resolveInfo?.activityInfo != null) {
            val targetIntent = Intent(mainIntent).setClassName(
                config.packageName,
                resolveInfo.activityInfo.name
            )
            startActivityInVirtualProcess(config, targetIntent)
        }
    }

    /**
     * Start an activity in a virtual process
     */
    fun startActivityInVirtualProcess(config: CloneConfig, targetIntent: Intent) {
        // Configure native VFS for this clone BEFORE starting the process
        val engine = VirtualEngine.getInstance()
        com.sienna.virtual.native.vfs.NativeVfs.setRoots(
            virtualDataBase = "${engine.hostContext!!.filesDir.parent}/virtual/data",
            virtualExternalBase = "/sdcard/Android/data/${engine.hostPackageName}/virtual/sdcard",
            hostPackageName = engine.hostPackageName,
            targetPackageName = config.packageName,
            userId = config.userId
        )

        val stubClass = getStubActivityClass(config.userId)
        val stubIntent = Intent(engine.hostContext, stubClass).apply {
            putExtra(VirtualConstants.EXTRA_TARGET_INTENT, targetIntent)
            putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, config)
            putExtra(VirtualConstants.EXTRA_USER_ID, config.userId)
            putExtra(VirtualConstants.EXTRA_PROCESS_NAME, config.processName)
            putExtra(VirtualConstants.EXTRA_IS_STUB, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            engine.hostContext.startActivity(stubIntent)
            Log.i(TAG, "Started virtual activity for ${config.displayName} in process ${config.processName}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start virtual activity", e)
        }
    }

    /**
     * Start activity in specific process (called from StubActivity)
     */
    fun startActivityInProcess(caller: Context, targetIntent: Intent, config: CloneConfig) {
        // In the virtual process, we can directly start the target activity
        // since we're already in the correct process
        try {
            val wrapper = VContextWrapper.get(caller, config.packageName, config.userId, config.id)
            val resolvedIntent = Intent(targetIntent).apply {
                setPackage(config.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            wrapper.startActivity(resolvedIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start target activity in process", e)
        }
    }

    /**
     * Start service in virtual process
     */
    fun startServiceInVirtualProcess(config: CloneConfig, targetIntent: Intent): ComponentName? {
        // Configure native VFS for this clone BEFORE starting the process
        val engine = VirtualEngine.getInstance()
        com.sienna.virtual.native.vfs.NativeVfs.setRoots(
            virtualDataBase = "${engine.hostContext!!.filesDir.parent}/virtual/data",
            virtualExternalBase = "/sdcard/Android/data/${engine.hostPackageName}/virtual/sdcard",
            hostPackageName = engine.hostPackageName,
            targetPackageName = config.packageName,
            userId = config.userId
        )

        val stubClass = getStubServiceClass(config.userId)
        val stubIntent = Intent(engine.hostContext, stubClass).apply {
            putExtra(VirtualConstants.EXTRA_TARGET_INTENT, targetIntent)
            putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, config)
            putExtra(VirtualConstants.EXTRA_USER_ID, config.userId)
            putExtra(VirtualConstants.EXTRA_PROCESS_NAME, config.processName)
            putExtra(VirtualConstants.EXTRA_IS_STUB, true)
        }

        return try {
            engine.hostContext.startService(stubIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start virtual service", e)
            null
        }
    }

    /**
     * Start service in process (called from StubService)
     */
    fun startServiceInProcess(caller: Context, targetIntent: Intent, config: CloneConfig): ComponentName? {
        try {
            val wrapper = VContextWrapper.get(caller, config.packageName, config.userId, config.id)
            val resolvedIntent = Intent(targetIntent).setPackage(config.packageName)
            return wrapper.startService(resolvedIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start target service in process", e)
            return null
        }
    }

    /**
     * Bind service in virtual process
     */
    fun bindServiceInVirtualProcess(
        config: CloneConfig,
        targetIntent: Intent,
        conn: ServiceConnection,
        flags: Int
    ): Boolean {
        val stubClass = getStubServiceClass(config.userId)
        val stubIntent = Intent(engine.hostContext, stubClass).apply {
            putExtra(VirtualConstants.EXTRA_TARGET_INTENT, targetIntent)
            putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, config)
            putExtra(VirtualConstants.EXTRA_USER_ID, config.userId)
            putExtra(VirtualConstants.EXTRA_PROCESS_NAME, config.processName)
            putExtra(VirtualConstants.EXTRA_IS_STUB, true)
        }

        // Wrap connection to handle virtual context
        val virtualConn = VirtualServiceConnection(conn, config)

        return try {
            engine.hostContext.bindService(stubIntent, virtualConn, flags)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to bind virtual service", e)
            false
        }
    }

    /**
     * Bind service in process (called from StubService)
     */
    fun bindServiceInProcess(
        caller: Context,
        targetIntent: Intent,
        config: CloneConfig
    ): android.os.IBinder? {
        try {
            val wrapper = VContextWrapper.get(caller, config.packageName, config.userId, config.id)
            val resolvedIntent = Intent(targetIntent).setPackage(config.packageName)

            // This is synchronous bind - not typically used
            // Real implementation would use async bind with ServiceConnection
            return null
        } catch (e: Exception) {
            Log.e(TAG, "Failed to bind target service in process", e)
            return null
        }
    }

    // ============================================================
    // Public API (delegated from VContextWrapper)
    // ============================================================

    fun startActivity(caller: Context, intent: Intent, options: Bundle?) {
        val engine = VirtualEngine.getInstance()
        val config = findCloneConfig(caller)
        if (config != null) {
            startActivityInVirtualProcess(config, intent)
        } else {
            caller.startActivity(intent, options)
        }
    }

    fun startService(caller: Context, intent: Intent): ComponentName? {
        val config = findCloneConfig(caller)
        if (config != null) {
            return startServiceInVirtualProcess(config, intent)
        }
        return caller.startService(intent)
    }

    fun stopService(caller: Context, intent: Intent): Boolean {
        val config = findCloneConfig(caller)
        if (config != null) {
            val stubIntent = Intent(engine.hostContext, getStubServiceClass(config.userId)).apply {
                putExtra(VirtualConstants.EXTRA_TARGET_INTENT, intent)
                putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, config)
            }
            return engine.hostContext.stopService(stubIntent)
        }
        return caller.stopService(intent)
    }

    fun bindService(caller: Context, intent: Intent, conn: ServiceConnection, flags: Int): Boolean {
        val config = findCloneConfig(caller)
        if (config != null) {
            return bindServiceInVirtualProcess(config, intent, conn, flags)
        }
        return caller.bindService(intent, conn, flags)
    }

    fun unbindService(caller: Context, conn: ServiceConnection) {
        val virtualConn = sServiceConnectionMap.remove(conn)
        if (virtualConn != null) {
            engine.hostContext.unbindService(virtualConn)
        } else {
            caller.unbindService(conn)
        }
    }

    fun sendBroadcast(caller: Context, intent: Intent, permission: String? = null) {
        val config = findCloneConfig(caller)
        if (config != null) {
            // Broadcast within virtual process
            val virtualIntent = Intent(intent).apply {
                putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, config)
            }
            caller.sendBroadcast(virtualIntent, permission)
        } else {
            caller.sendBroadcast(intent, permission)
        }
    }

    fun registerReceiver(
        caller: Context,
        receiver: android.content.BroadcastReceiver,
        filter: android.content.IntentFilter,
        permission: String? = null,
        scheduler: Handler? = null
    ): Intent? {
        val config = findCloneConfig(caller)
        if (config != null) {
            val virtualReceiver = VirtualBroadcastReceiver(receiver, config)
            val wrapper = VContextWrapper.get(caller, config.packageName, config.userId, config.id)
            return wrapper.registerReceiver(virtualReceiver, filter, permission, scheduler)
        }
        return caller.registerReceiver(receiver, filter, permission, scheduler)
    }

    fun unregisterReceiver(caller: Context, receiver: android.content.BroadcastReceiver) {
        val config = findCloneConfig(caller)
        if (config != null) {
            val wrapper = VContextWrapper.get(caller, config.packageName, config.userId, config.id)
            wrapper.unregisterReceiver(receiver)
        } else {
            caller.unregisterReceiver(receiver)
        }
    }

    fun stopProcess(processName: String) {
        // Kill the virtual process
        try {
            val am = engine.hostContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            am.killBackgroundProcesses(processName)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to stop process $processName", e)
        }
    }

    // ============================================================
    // Internal Helpers
    // ============================================================

    private val engine by lazy { VirtualEngine.getInstance() }

    private fun findCloneConfig(context: Context): CloneConfig? {
        if (context is VContextWrapper) {
            return engine.getCloneByPackage(context.packageName)
        }
        return null
    }

    private fun getStubActivityClass(userId: Int): Class<out Activity> {
        return sStubActivityClasses[userId.coerceIn(0, sStubActivityClasses.lastIndex)]
    }

    private fun getStubServiceClass(userId: Int): Class<out android.app.Service> {
        return sStubServiceClasses[userId.coerceIn(0, sStubServiceClasses.lastIndex)]
    }

    private fun startActivityInternal(caller: Context, intent: Intent, options: Bundle?): ComponentName? {
        val config = findCloneConfig(caller)
        return if (config != null) {
            startActivityInVirtualProcess(config, intent)
            ComponentName(config.packageName, "virtual")
        } else {
            caller.startActivity(intent, options)
            intent.component
        }
    }

    private fun startServiceInternal(caller: Context, intent: Intent): ComponentName? {
        return startService(caller, intent)
    }

    private fun stopServiceInternal(caller: Context, intent: Intent): Boolean {
        return stopService(caller, intent)
    }

    private fun bindServiceInternal(caller: Context, intent: Intent, conn: ServiceConnection, flags: Int): Boolean {
        return bindService(caller, intent, conn, flags)
    }

    private fun unbindServiceInternal(caller: Context, conn: ServiceConnection) {
        unbindService(caller, conn)
    }

    private fun sendBroadcastInternal(caller: Context, intent: Intent, permission: String?) {
        sendBroadcast(caller, intent, permission)
    }

    private fun registerReceiverInternal(
        caller: Context,
        receiver: android.content.BroadcastReceiver,
        filter: Intent,
        permission: String?,
        scheduler: Handler?
    ): Intent? {
        return registerReceiver(caller, receiver, filter, permission, scheduler)
    }

    private fun unregisterReceiverInternal(caller: Context, receiver: android.content.BroadcastReceiver) {
        unregisterReceiver(caller, receiver)
    }
}

/**
 * Virtual Service Connection wrapper
 */
private class VirtualServiceConnection(
    private val original: ServiceConnection,
    private val config: CloneConfig
) : ServiceConnection {

    override fun onServiceConnected(name: ComponentName, service: android.os.IBinder) {
        original.onServiceConnected(name, service)
    }

    override fun onServiceDisconnected(name: ComponentName) {
        original.onServiceDisconnected(name)
    }

    override fun onBindingDied(name: ComponentName) {
        original.onBindingDied(name)
    }

    override fun onNullBinding(name: ComponentName) {
        original.onNullBinding(name)
    }
}

/**
 * Virtual Broadcast Receiver wrapper
 */
private class VirtualBroadcastReceiver(
    private val original: android.content.BroadcastReceiver,
    private val config: CloneConfig
) : android.content.BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val wrapper = VContextWrapper.get(context, config.packageName, config.userId, config.id)
        original.onReceive(wrapper, intent)
    }
}