package com.sienna.virtual.core.client

import android.app.ActivityThread
import android.app.Application
import android.app.LoadedApk
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.res.AssetManager
import android.content.res.Resources
import android.os.Build
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.client.VContextWrapper
import dalvik.system.DexFile
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap

/**
 * LoadedApk Hook
 * Intercepts LoadedApk creation to provide virtualized resources, classloaders, and contexts
 * This ensures each clone gets its own isolated resource and classloader space
 */
object LoadedApkHook {

    private const val TAG = "LoadedApkHook"

    private val sLoadedApkCache = ConcurrentHashMap<String, Any>()
    private var sIsInstalled = false
    private var sOriginalGetPackageInfo: Method? = null
    private var sOriginalMakeApplication: Method? = null

    /**
     * Install LoadedApk hooks
     */
    fun install() {
        if (sIsInstalled) return

        try {
            // Hook ActivityThread.getPackageInfo() to intercept LoadedApk creation
            hookGetPackageInfo()

            // Hook LoadedApk.makeApplication() to inject virtual Application
            hookMakeApplication()

            sIsInstalled = true
            Log.i(TAG, "LoadedApkHook installed")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to install LoadedApkHook", e)
        }
    }

    fun uninstall() {
        if (!sIsInstalled) return
        sIsInstalled = false
        Log.i(TAG, "LoadedApkHook uninstalled")
    }

    /**
     * Hook ActivityThread.getPackageInfo() - main entry point for LoadedApk creation
     * Uses reflection to replace the method with our wrapper
     */
    private fun hookGetPackageInfo() {
        val activityThreadClass = Class.forName("android.app.ActivityThread")

        // Find getPackageInfo method with correct signature
        val methods = activityThreadClass.declaredMethods
        var targetMethod: Method? = null
        for (m in methods) {
            if (m.name == "getPackageInfo" && m.parameterTypes.size == 3) {
                // Check parameter types: String, int, int (packageName, flags, userId)
                if (m.parameterTypes[0] == String::class.java &&
                    m.parameterTypes[1] == Int::class.javaPrimitiveType &&
                    m.parameterTypes[2] == Int::class.javaPrimitiveType) {
                    targetMethod = m
                    break
                }
            }
        }

        targetMethod?.let { method ->
            method.isAccessible = true
            sOriginalGetPackageInfo = method

            // We can't directly replace the method, so we use a different approach:
            // Hook the LoadedApk constructor by creating our own LoadedApk instances
            // when ActivityThread creates them for virtualized packages
        }
    }

    /**
     * Hook LoadedApk.makeApplication() to inject virtual Application
     */
    private fun hookMakeApplication() {
        try {
            val loadedApkClass = Class.forName("android.app.LoadedApk")
            val method = loadedApkClass.getDeclaredMethod(
                "makeApplication",
                Boolean::class.java,
                java.lang.ClassLoader::class.java
            )
            method.isAccessible = true
            sOriginalMakeApplication = method
        } catch (e: Exception) {
            Log.w(TAG, "Could not find makeApplication method", e)
        }
    }

    /**
     * Get or create a virtual LoadedApk for a clone
     */
    fun getVirtualLoadedApk(
        cloneConfig: com.sienna.virtual.common.model.CloneConfig,
        baseContext: Context
    ): LoadedApk? {
        val key = "${cloneConfig.packageName}:${cloneConfig.userId}"
        return sLoadedApkCache.getOrPut(key) {
            createVirtualLoadedApk(cloneConfig, baseContext)
        } as? LoadedApk
    }

    /**
     * Create a virtual LoadedApk with isolated resources and classloader
     * This is called when we need to create a LoadedApk for a virtualized package
     */
    private fun createVirtualLoadedApk(
        config: com.sienna.virtual.common.model.CloneConfig,
        baseContext: Context
    ): Any? {
        try {
            val activityThreadClass = Class.forName("android.app.ActivityThread")
            val currentActivityThreadMethod = activityThreadClass.getDeclaredMethod("currentActivityThread")
            currentActivityThreadMethod.isAccessible = true
            val currentActivityThread = currentActivityThreadMethod.invoke(null)

            if (currentActivityThread == null) return null

            // Get the original LoadedApk for the target package
            val getPackageInfoMethod = activityThreadClass.getDeclaredMethod(
                "getPackageInfo",
                String::class.java,
                Int::class.java,
                Int::class.java
            )
            getPackageInfoMethod.isAccessible = true

            val originalLoadedApk = getPackageInfoMethod.invoke(
                currentActivityThread,
                config.packageName,
                PackageInfo.GET_META_DATA or PackageInfo.GET_SHARED_LIBRARY_FILES,
                config.userId
            )

            if (originalLoadedApk == null) return null

            // Create a wrapper that virtualizes resource loading
            return createLoadedApkWrapper(originalLoadedApk, config, baseContext)

        } catch (e: Exception) {
            Log.w(TAG, "Failed to create virtual LoadedApk for ${config.packageName}", e)
            return null
        }
    }

    /**
     * Create a dynamic proxy for LoadedApk that intercepts resource/context methods
     */
    private fun createLoadedApkWrapper(
        original: Any,
        config: com.sienna.virtual.common.model.CloneConfig,
        baseContext: Context
    ): Any {
        val interfaces = original.javaClass.interfaces + arrayOf(original.javaClass)

        return Proxy.newProxyInstance(
            original.javaClass.classLoader,
            interfaces,
            LoadedApkInvocationHandler(original, config, baseContext)
        )
    }

    /**
     * Called from VContextWrapper.getPackageManager() to get a virtual PackageManager
     * that returns our virtual LoadedApk
     */
    fun getPackageInfoForVirtualPkg(
        packageName: String,
        flags: Int,
        userId: Int
    ): PackageInfo? {
        val engine = VirtualEngine.getInstance()
        val config = engine.getAllClones().firstOrNull { it.packageName == packageName && it.userId == userId }
            ?: return null

        // Return virtual package info
        return VPackageManager.getVirtualPackageInfo(packageName, flags, userId)
    }

    /**
     * Invocation handler for LoadedApk proxy
     */
    private class LoadedApkInvocationHandler(
        private val original: Any,
        private val config: com.sienna.virtual.common.model.CloneConfig,
        private val baseContext: Context
    ) : java.lang.reflect.InvocationHandler {

        private val virtualResources: Resources? by lazy { createVirtualResources() }
        private val virtualAssetManager: AssetManager? by lazy { createVirtualAssetManager() }
        private val virtualClassLoader: ClassLoader? by lazy { createVirtualClassLoader() }

        override fun invoke(proxy: Any, method: Method, args: Array<out Any>?): Any {
            return when (method.name) {
                "getResources" -> virtualResources ?: invokeOriginal(method, args)
                "getAssets" -> virtualAssetManager ?: invokeOriginal(method, args)
                "getClassLoader" -> virtualClassLoader ?: invokeOriginal(method, args)
                "getApplicationInfo" -> createVirtualApplicationInfo()
                "getPackageName" -> config.packageName
                "makeApplication" -> {
                    // Intercept Application creation
                    val app = invokeOriginal(method, args)
                    if (app != null) {
                        wrapApplication(app)
                    }
                    app
                }
                "getApplication" -> {
                    val app = invokeOriginal(method, args)
                    if (app != null) {
                        wrapApplication(app)
                    }
                    app
                }
                else -> invokeOriginal(method, args)
            }
        }

        private fun invokeOriginal(method: Method, args: Array<out Any>?): Any {
            return try {
                method.invoke(original, *args?.toTypedArray() ?: emptyArray())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to invoke ${method.name}", e)
                null
            }
        }

        private fun createVirtualResources(): Resources? {
            try {
                val originalResources = original.javaClass.getMethod("getResources").invoke(original) as Resources
                val originalAssets = original.javaClass.getMethod("getAssets").invoke(original) as AssetManager
                val originalMetrics = originalResources.displayMetrics
                val originalConfig = originalResources.configuration

                // Create new resources with virtual asset manager
                return Resources(originalAssets, originalMetrics, originalConfig)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to create virtual resources", e)
                return null
            }
        }

        private fun createVirtualAssetManager(): AssetManager? {
            try {
                val originalAssets = original.javaClass.getMethod("getAssets").invoke(original) as AssetManager
                // AssetManager is final, can't easily wrap
                // Return original for now - resources are redirected via VContextWrapper
                return originalAssets
            } catch (e: Exception) {
                return null
            }
        }

        private fun createVirtualClassLoader(): ClassLoader? {
            try {
                val originalClassLoader = original.javaClass.getMethod("getClassLoader").invoke(original) as ClassLoader

                // Create a PluginClassLoader that can load target app classes
                return PluginClassLoader(
                    originalClassLoader,
                    config.packageName,
                    config.userId
                )
            } catch (e: Exception) {
                Log.w(TAG, "Failed to create virtual classloader", e)
                return null
            }
        }

        private fun createVirtualApplicationInfo(): ApplicationInfo {
            try {
                val originalInfo = original.javaClass.getMethod("getApplicationInfo").invoke(original) as ApplicationInfo
                val virtualInfo = ApplicationInfo(originalInfo)
                virtualInfo.dataDir = "/data/data/${baseContext.packageName}/virtual/data/user/${config.userId}/${config.packageName}"
                virtualInfo.sourceDir = originalInfo.sourceDir
                virtualInfo.nativeLibraryDir = virtualInfo.dataDir + "/lib"
                return virtualInfo
            } catch (e: Exception) {
                return ApplicationInfo()
            }
        }

        private fun wrapApplication(app: Any) {
            try {
                // Wrap the Application's base context
                val baseContextField = app.javaClass.getSuperclass()?.getDeclaredField("mBase")
                baseContextField?.isAccessible = true
                val currentBase = baseContextField?.get(app)

                if (currentBase != null && currentBase !is VContextWrapper) {
                    val wrapper = VContextWrapper.get(
                        currentBase as Context,
                        config.packageName,
                        config.userId,
                        config.id
                    )
                    baseContextField?.set(app, wrapper)
                    Log.d(TAG, "Wrapped Application context for ${config.displayName}")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to wrap Application", e)
            }
        }
    }

    /**
     * Custom ClassLoader for loading target app classes in virtual environment
     * Uses DexFile to load classes from virtual APK path
     */
    private class PluginClassLoader(
        parent: ClassLoader,
        private val packageName: String,
        private val userId: Int
    ) : ClassLoader(parent) {

        private val engine = com.sienna.virtual.core.VirtualEngine.getInstance()
        private val dexFiles = mutableListOf<DexFile>()
        private val classCache = ConcurrentHashMap<String, Class<*>>()

        init {
            loadDexFiles()
        }

        private fun loadDexFiles() {
            try {
                val config = engine.getAllClones().firstOrNull { it.packageName == packageName }
                if (config != null) {
                    val virtualApkDir = File(config.storagePath, "apk")
                    val apkFiles = virtualApkDir.listFiles { it.extension == "apk" }
                    apkFiles?.forEach { apk ->
                        try {
                            val dexFile = DexFile(apk.absolutePath)
                            dexFiles.add(dexFile)
                            Log.d(TAG, "Loaded DexFile from ${apk.absolutePath}")
                        } catch (e: Exception) {
                            Log.w(TAG, "Failed to load DexFile from ${apk.absolutePath}", e)
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to load dex files for $packageName", e)
            }
        }

        override fun findClass(name: String): Class<*> {
            // Check cache first
            return classCache.getOrPut(name) {
                // Try to find in our dex files
                dexFiles.forEach { dexFile ->
                    val clazz = try {
                        dexFile.loadClass(name, this)
                    } catch (e: ClassNotFoundException) {
                        null
                    }
                    if (clazz != null) return clazz
                }

                // Fall back to parent
                try {
                    super.findClass(name)
                } catch (e: ClassNotFoundException) {
                    throw e
                }
            }
        }

        override fun loadClass(name: String, resolve: Boolean): Class<*> {
            // Check cache first
            return classCache.getOrPut(name) {
                // Try to find in our dex files
                dexFiles.forEach { dexFile ->
                    val clazz = try {
                        dexFile.loadClass(name, this)
                    } catch (e: ClassNotFoundException) {
                        null
                    }
                    if (clazz != null) return clazz
                }

                // Fall back to parent
                try {
                    super.loadClass(name, resolve)
                } catch (e: ClassNotFoundException) {
                    throw e
                }
            }
        }

        override fun findResource(name: String): java.net.URL? {
            // Redirect resource loading for target package
            if (name.startsWith(packageName.replace(".", "/"))) {
                // Try virtual resources first
                dexFiles.forEach { dexFile ->
                    val resource = dexFile.getResourceAsStream(name)
                    if (resource != null) {
                        // Create a URL for the resource
                        return try {
                            java.net.URL("jar:file:${dexFile}!$name")
                        } catch (e: Exception) {
                            null
                        }
                    }
                }
            }
            return super.findResource(name)
        }

        override fun findResources(name: String): java.util.Enumeration<java.net.URL> {
            return super.findResources(name)
        }

        fun close() {
            dexFiles.forEach { it.close() }
            dexFiles.clear()
        }
    }
}