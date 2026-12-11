package com.sienna.virtual.core.server

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.Process
import android.os.RemoteException
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.IVirtualPackageManager
import com.sienna.virtual.core.IVirtualActivityManager
import com.sienna.virtual.core.hook.HookManager
import com.sienna.virtual.native.hook.NativeHook
import com.sienna.virtual.native.vfs.NativeVfs

/**
 * Virtual Server Entry Point
 * Runs in the dedicated server process (:server)
 * Initializes and registers all virtual services with ServiceManager
 */
class VirtualServer : Service() {

    companion object {
        private const val TAG = "VirtualServer"
        private var sInstance: VirtualServer? = null

        fun getInstance(): VirtualServer? = sInstance

        /**
         * Start the server service
         */
        fun startServer(context: Context) {
            val intent = Intent(context, VirtualServer::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    private var mPackageManagerService: VPackageManagerService? = null
    private var mActivityManagerService: VActivityManagerService? = null
    private var mIsInitialized = false

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "VirtualServer created in process: ${Process.myPid()}")

        sInstance = this

        // Initialize the virtual engine in this process
        VirtualEngine.initialize(this)

        // Initialize native hooks
        NativeHook.init(this)
        NativeHook.installFileHooks()
        NativeHook.installBinderHooks()

        // Initialize VFS
        NativeVfs.setRoots(
            virtualDataBase = "${filesDir.parent}/virtual/data",
            virtualExternalBase = "/sdcard/Android/data/${packageName}/virtual/sdcard",
            hostPackageName = packageName,
            targetPackageName = "",
            userId = 0
        )

        // Install framework hooks
        HookManager.installHooks()

        // Create and register virtual services
        registerServices()

        mIsInitialized = true
        Log.i(TAG, "VirtualServer initialized successfully")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand")
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        // Return the appropriate service based on action
        val action = intent?.action
        return when (action) {
            "com.sienna.virtual.core.IVirtualPackageManager" -> mPackageManagerService?.asBinder()
            "com.sienna.virtual.core.IVirtualActivityManager" -> mActivityManagerService?.asBinder()
            else -> null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.i(TAG, "VirtualServer destroyed")

        // Uninstall hooks
        HookManager.uninstallHooks()
        NativeHook.uninstallFileHooks()

        mIsInitialized = false
        sInstance = null
    }

    /**
     * Create and register virtual services with ServiceManager
     */
    private fun registerServices() {
        mPackageManagerService = VPackageManagerService()
        mActivityManagerService = VActivityManagerService()

        // Register with ServiceManager using addService
        // This replaces the system services for virtualized processes
        registerServiceWithManager("package", mPackageManagerService!!)
        registerServiceWithManager("activity", mActivityManagerService!!)

        Log.i(TAG, "Virtual services registered with ServiceManager")
    }

    /**
     * Register a service with ServiceManager
     * Uses reflection to call addService since it's hidden
     */
    private fun registerServiceWithManager(name: String, service: Any) {
        try {
            val serviceManagerClass = Class.forName("android.os.ServiceManager")
            val addServiceMethod = serviceManagerClass.getDeclaredMethod(
                "addService",
                String::class.java,
                android.os.IBinder::class.java,
                Boolean::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            )
            addServiceMethod.isAccessible = true

            val binder = (service as? android.os.IInterface)?.asBinder()
            if (binder != null) {
                addServiceMethod.invoke(null, name, binder, false, 0)
                Log.d(TAG, "Registered service with ServiceManager: $name")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to register service $name with ServiceManager (may not be hidden on this Android version)", e)

            // Fallback: directly replace in cache
            replaceServiceInCache(name, service)
        }
    }

    /**
     * Replace service in ServiceManager cache directly
     */
    private fun replaceServiceInCache(name: String, service: Any) {
        try {
            val serviceManagerClass = Class.forName("android.os.ServiceManager")
            val cacheField = serviceManagerClass.getDeclaredField("sCache")
            cacheField.isAccessible = true
            val cache = cacheField.get(null) as? java.util.Map<*, *>
            val binder = (service as? android.os.IInterface)?.asBinder()
            cache?.put(name, binder)
            Log.d(TAG, "Replaced service in ServiceManager cache: $name")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to replace service in cache: $name", e)
        }
    }

    /**
     * Check if server is initialized
     */
    fun isInitialized(): Boolean = mIsInitialized
}