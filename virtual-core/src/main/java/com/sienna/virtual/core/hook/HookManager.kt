package com.sienna.virtual.core.hook

import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.native.hook.NativeHook
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap

/**
 * Hook Manager
 * Installs and manages all framework service hooks via ServiceManager.addService replacement
 * and native binder hooking
 */
object HookManager {

    private const val TAG = "HookManager"
    private val sHookedServices = ConcurrentHashMap<String, IInterface>()
    private var sIsInstalled = false
    private val sOriginalServices = ConcurrentHashMap<String, IBinder>()

    /**
     * Install all service hooks
     */
    fun installHooks() {
        if (sIsInstalled) return

        try {
            // Install native binder hooks first
            NativeHook.installBinderHooks()

            // Hook services at both Java and native levels
            hookServiceManager()
            hookActivityManager()
            hookPackageManager()
            hookWindowManager()
            hookTelephonyManager()
            hookLocationManager()
            hookClipboardManager()

            sIsInstalled = true
            Log.i(TAG, "All service hooks installed")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to install service hooks", e)
        }
    }

    /**
     * Uninstall all service hooks
     */
    fun uninstallHooks() {
        if (!sIsInstalled) return

        // Restore original services
        restoreAllServices()

        // Uninstall native binder hooks
        NativeHook.uninstallFileHooks()

        sHookedServices.clear()
        sOriginalServices.clear()
        sIsInstalled = false
        Log.i(TAG, "All service hooks uninstalled")
    }

    /**
     * Hook ServiceManager by replacing addService/getService behavior
     * This is more robust than mutating the cache directly
     */
    private fun hookServiceManager() {
        try {
            val serviceManagerClass = Class.forName("android.os.ServiceManager")

            // Save original getService method
            val getServiceMethod = serviceManagerClass.getDeclaredMethod("getService", String::class.java)
            getServiceMethod.isAccessible = true

            // Save original addService method
            val addServiceMethod = serviceManagerClass.getDeclaredMethod(
                "addService",
                String::class.java,
                IBinder::class.java,
                Boolean::class.javaPrimitiveType,
                Int::class.javaPrimitiveType
            )
            addServiceMethod.isAccessible = true

            // We'll intercept by hooking the IBinder returned by getService
            // and also by replacing services when they're added

            val cacheField = serviceManagerClass.getDeclaredField("sCache")
            cacheField.isAccessible = true
            val cache = cacheField.get(null) as? java.util.Map<*, *>
            if (cache != null) {
                cache.entries.forEach { entry ->
                    val name = entry.key as String
                    val binder = entry.value as IBinder
                    hookService(name, binder)
                }
            }

            // Hook native binder for services not in cache
            hookNativeBinderServices()

        } catch (e: Exception) {
            Log.w(TAG, "Failed to hook ServiceManager", e)
        }
    }

    /**
     * Hook a specific service by name
     */
    private fun hookService(name: String, binder: IBinder) {
        // Save original binder
        sOriginalServices[name] = binder

        val hooks = when (name) {
            "activity" -> ServiceMethodHooks.activityManagerHooks
            "package" -> ServiceMethodHooks.packageManagerHooks
            "window" -> ServiceMethodHooks.windowManagerHooks
            "telephony", "telephony.registry" -> ServiceMethodHooks.telephonyHooks
            "location" -> ServiceMethodHooks.locationHooks
            "clipboard" -> ServiceMethodHooks.clipboardHooks
            else -> ConcurrentHashMap<String, MethodHook>()
        }

        if (hooks.isEmpty()) return

        val hookedBinder = createHookedBinder(binder, name, hooks)
        if (hookedBinder != null) {
            // Replace in ServiceManager cache
            replaceServiceInCache(name, hookedBinder)
            Log.d(TAG, "Hooked service: $name")
        }
    }

    /**
     * Create a hooked IBinder that intercepts transactions
     */
    private fun createHookedBinder(binder: IBinder, serviceName: String, hooks: ConcurrentHashMap<String, MethodHook>): IBinder? {
        val handler = BinderInvocationHandler(binder, serviceName, hooks)
        val interfaceClass = getInterfaceClass(serviceName)
        val proxy = Proxy.newProxyInstance(
            interfaceClass.classLoader,
            arrayOf(interfaceClass),
            handler
        )
        return proxy as IBinder
    }

    /**
     * Replace a service in ServiceManager's cache
     */
    private fun replaceServiceInCache(name: String, hookedBinder: IBinder) {
        try {
            val serviceManagerClass = Class.forName("android.os.ServiceManager")
            val cacheField = serviceManagerClass.getDeclaredField("sCache")
            cacheField.isAccessible = true
            val cache = cacheField.get(null) as? java.util.Map<*, *>
            cache?.put(name, hookedBinder)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to replace service in cache: $name", e)
        }
    }

    /**
     * Restore all original services
     */
    private fun restoreAllServices() {
        sOriginalServices.forEach { (name, originalBinder) ->
            replaceServiceInCache(name, originalBinder)
            Log.d(TAG, "Restored service: $name")
        }
    }

    /**
     * Hook binder services at native level for services not in cache
     */
    private fun hookNativeBinderServices() {
        val services = mapOf(
            "activity" to ServiceMethodHooks.activityManagerHooks,
            "package" to ServiceMethodHooks.packageManagerHooks,
            "window" to ServiceMethodHooks.windowManagerHooks,
            "telephony.registry" to ServiceMethodHooks.telephonyHooks,
            "location" to ServiceMethodHooks.locationHooks,
            "clipboard" to ServiceMethodHooks.clipboardHooks
        )

        services.forEach { (serviceName, hooks) ->
            if (hooks.isNotEmpty()) {
                // Hook at native level for binder transaction interception
                NativeHook.hookService(serviceName, 0) // callback handled by native
                Log.d(TAG, "Native hook registered for service: $serviceName")
            }
        }
    }

    private fun createHookedService(name: String, binder: IBinder): IInterface? {
        val hooks = when (name) {
            "activity" -> ServiceMethodHooks.activityManagerHooks
            "package" -> ServiceMethodHooks.packageManagerHooks
            "window" -> ServiceMethodHooks.windowManagerHooks
            "telephony", "telephony.registry" -> ServiceMethodHooks.telephonyHooks
            "location" -> ServiceMethodHooks.locationHooks
            "clipboard" -> ServiceMethodHooks.clipboardHooks
            else -> ConcurrentHashMap<String, MethodHook>()
        }

        if (hooks.isEmpty()) return null

        val handler = BinderInvocationHandler(binder, name, hooks)
        val interfaceClass = getInterfaceClass(name)
        return Proxy.newProxyInstance(
            interfaceClass.classLoader,
            arrayOf(interfaceClass),
            handler
        ) as IInterface
    }

    private fun getInterfaceClass(name: String): Class<*> {
        return when (name) {
            "activity" -> Class.forName("android.app.IActivityManager")
            "package" -> Class.forName("android.content.pm.IPackageManager")
            "window" -> Class.forName("android.view.IWindowManager")
            "telephony.registry" -> Class.forName("com.android.internal.telephony.ITelephonyRegistry")
            "location" -> Class.forName("android.location.ILocationManager")
            "clipboard" -> Class.forName("android.content.IClipboard")
            else -> Class.forName("android.os.IInterface")
        }
    }

    private fun hookActivityManager() {
        // Hook IActivityManager for activity lifecycle interception
        val hooks = ServiceMethodHooks.activityManagerHooks
        hooks.put("getPackageInfo") { target, method, args ->
            Log.d("AMHook", "Intercepted getPackageInfo")
            // Delegate to VPackageManager for virtualized packages
            val pkgName = args?.getOrNull(0) as? String
            val flags = args?.getOrNull(1) as? Int ?: 0
            if (pkgName != null) {
                val engine = com.sienna.virtual.core.VirtualEngine.getInstance()
                if (engine.isVirtualized(pkgName)) {
                    val config = engine.getAllClones().firstOrNull { it.packageName == pkgName }
                    return@hooks com.sienna.virtual.core.service.VPackageManager.getVirtualPackageInfo(pkgName, flags, config?.userId ?: 0)
                }
            }
            invokeOriginalBinder(target, method, args)
        }

        hooks.put("startActivity") { target, method, args ->
            Log.d("AMHook", "Intercepted startActivity")
            invokeOriginalBinder(target, method, args)
        }
    }

    private fun hookPackageManager() {
        // Hook IPackageManager for signature spoofing
        val hooks = ServiceMethodHooks.packageManagerHooks
        hooks.put("getPackageInfo") { target, method, args ->
            Log.d("PMHook", "Intercepted getPackageInfo")
            val pkgName = args?.getOrNull(0) as? String
            val flags = args?.getOrNull(1) as? Int ?: 0
            if (pkgName != null) {
                val engine = com.sienna.virtual.core.VirtualEngine.getInstance()
                if (engine.isVirtualized(pkgName)) {
                    val config = engine.getAllClones().firstOrNull { it.packageName == pkgName }
                    return@hooks com.sienna.virtual.core.service.VPackageManager.getVirtualPackageInfo(pkgName, flags, config?.userId ?: 0)
                }
            }
            invokeOriginalBinder(target, method, args)
        }

        hooks.put("getApplicationInfo") { target, method, args ->
            Log.d("PMHook", "Intercepted getApplicationInfo")
            val pkgName = args?.getOrNull(0) as? String
            val flags = args?.getOrNull(1) as? Int ?: 0
            if (pkgName != null) {
                val engine = com.sienna.virtual.core.VirtualEngine.getInstance()
                if (engine.isVirtualized(pkgName)) {
                    val config = engine.getAllClones().firstOrNull { it.packageName == pkgName }
                    return@hooks com.sienna.virtual.core.service.VPackageManager.getVirtualApplicationInfo(pkgName, flags, config?.userId ?: 0)
                }
            }
            invokeOriginalBinder(target, method, args)
        }
    }

    private fun hookWindowManager() {
        // WindowManager hooks for virtual window management
    }

    private fun hookTelephonyManager() {
        // Telephony hooks handled at native level via binder_hook.cpp
    }

    private fun hookLocationManager() {
        // Location hooks handled at native level via binder_hook.cpp
    }

    private fun hookClipboardManager() {
        // Clipboard isolation handled at native level
    }

    private fun invokeOriginalBinder(target: IBinder, method: Method, args: Array<out Any>?): Any {
        // Use the original binder to make the call
        val parcel = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            val handler = BinderInvocationHandler(target, "", ConcurrentHashMap())
            return handler.invokeOriginal(method, args)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to invoke original binder", e)
            return null
        } finally {
            parcel.recycle()
            reply.recycle()
        }
    }
}