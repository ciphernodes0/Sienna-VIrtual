package com.sienna.virtual.core

import android.app.Application
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.model.ProcessRecord
import com.sienna.virtual.common.storage.CloneStorage
import com.sienna.virtual.common.storage.CloneStorageFactory
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.client.VContextWrapper
import com.sienna.virtual.core.client.ActivityThreadHook
import com.sienna.virtual.core.client.LoadedApkHook
import com.sienna.virtual.core.hook.HookManager
import com.sienna.virtual.core.service.VActivityManager
import com.sienna.virtual.core.service.VAccountsManager
import com.sienna.virtual.core.service.VBackgroundManager
import com.sienna.virtual.core.service.VGmsCompat
import com.sienna.virtual.core.service.VIpcManager
import com.sienna.virtual.core.service.VNotificationManager
import com.sienna.virtual.core.service.VPackageManager
import com.sienna.virtual.core.service.VStorageManager
import com.sienna.virtual.core.vfs.VFileSystem
import com.sienna.virtual.native.hook.NativeHook
import com.sienna.virtual.native.vfs.NativeVfs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Sienna Virtual Engine - Singleton controller for the virtualization system
 * Initializes and coordinates all virtualization subsystems
 */
class VirtualEngine private constructor() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _isInitialized = AtomicBoolean(false)
    private var hostContext: Context? = null
    private var hostPackageName: String = ""

    // Persistent storage for clone configurations
    private var cloneStorage: CloneStorage? = null

    // Runtime state
    private val activeClones = ConcurrentHashMap<String, CloneConfig>()
    private val processRecords = ConcurrentHashMap<Int, ProcessRecord>()
    private val nextUserId = AtomicInteger(0)

    // State flow for clone list changes
    private val _clonesFlow = MutableStateFlow<List<CloneConfig>>(emptyList())
    val clonesFlow = _clonesFlow.asStateFlow()

    private fun updateClonesFlow() {
        _clonesFlow.value = activeClones.values.toList()
    }

    companion object {
        @Volatile private var INSTANCE: VirtualEngine? = null

        fun getInstance(): VirtualEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: VirtualEngine().also { INSTANCE = it }
            }
        }

        fun initialize(context: Context): VirtualEngine {
            return getInstance().apply { init(context) }
        }
    }

    val isInitialized: Boolean
        get() = _isInitialized.get()

    val hostContext: Context
        get() = hostContext ?: throw IllegalStateException("VirtualEngine not initialized")

    val hostPackageName: String
        get() = this.hostPackageName

    /**
     * Initialize the virtual engine with host context
     */
    fun init(context: Context) {
        if (_isInitialized.getAndSet(true)) {
            Log.w(VirtualConstants.TAG, "VirtualEngine already initialized")
            return
        }

        this.hostContext = context.applicationContext
        this.hostPackageName = context.packageName

        Log.i(VirtualConstants.TAG, "Initializing Sienna Virtual Engine v${VirtualConstants.VIRTUAL_CORE_VERSION}")

        scope.launch {
            try {
                // Phase 0: Load persisted clones and next user id
                cloneStorage = CloneStorageFactory.get(hostContext!!)
                val persisted = cloneStorage!!.loadAll()
                activeClones.putAll(persisted)
                if (persisted.isNotEmpty()) {
                    val maxUserId = persisted.values.maxOfOrNull { it.userId } ?: -1
                    nextUserId.set(maxUserId + 1)
                    Log.i(VirtualConstants.TAG, "Loaded ${persisted.size} persisted clones (nextUserId=$nextUserId)")
                }
                updateClonesFlow()

                // Phase 1: Bypass hidden API restrictions
                ReflectionBypass.unseal()

                // Phase 2: Initialize Virtual File System
                VFileSystem.init(hostContext!!)

                // Phase 3: Initialize native hooks
                NativeHook.init(hostContext!!)
                NativeHook.installFileHooks()
                NativeHook.installBinderHooks()

                // Phase 4: Initialize native VFS
                NativeVfs.setRoots(
                    virtualDataBase = "${hostContext!!.filesDir.parent}/virtual/data",
                    virtualExternalBase = "/sdcard/Android/data/${hostPackageName}/virtual/sdcard",
                    hostPackageName = hostPackageName,
                    targetPackageName = "", // Will be set per-clone
                    userId = 0
                )

                // Phase 5: Install framework service hooks
                HookManager.installHooks()

                // Phase 6: Hook ActivityThread for component substitution
                ActivityThreadHook.install()

                // Phase 7: Hook LoadedApk for resource/context isolation
                LoadedApkHook.install()

                // Phase 8: Initialize virtual service managers
                VActivityManager.init()
                VPackageManager.init()
                VStorageManager.init()

                // Phase 9: Initialize GMS compatibility layer
                VGmsCompat.init()

                // Phase 10: Initialize Notification Manager
                VNotificationManager.init()

                // Phase 11: Initialize Accounts Manager
                VAccountsManager.init()

                // Phase 12: Initialize IPC Manager
                VIpcManager.init()

                // Phase 13: Initialize Background Manager
                VBackgroundManager.init()

                // Phase 14: Start Virtual Server (dedicated server process)
                VirtualServer.startServer(hostContext!!)

                Log.i(VirtualConstants.TAG, "Sienna Virtual Engine initialized successfully")

                // Broadcast engine ready
                broadcastEngineReady()

            } catch (e: Exception) {
                Log.e(VirtualConstants.TAG, "Failed to initialize VirtualEngine", e)
                _isInitialized.set(false)
                throw RuntimeException("VirtualEngine initialization failed", e)
            }
        }
    }

    /**
     * Create a new clone configuration
     */
    fun createClone(
        packageName: String,
        displayName: String,
        iconBadge: com.sienna.virtual.common.model.IconBadge = com.sienna.virtual.common.model.IconBadge.NONE,
        spoofSignature: Boolean = true,
        randomizeDeviceId: Boolean = true,
        fakeGpsEnabled: Boolean = false,
        fakeGpsLocation: com.sienna.virtual.common.model.GpsLocation? = null,
        networkIsolation: Boolean = false
    ): CloneConfig {
        if (activeClones.size >= VirtualConstants.MAX_CLONES) {
            throw IllegalStateException("Maximum clone limit reached (${VirtualConstants.MAX_CLONES})")
        }

        val userId = nextUserId.getAndIncrement()

        val config = CloneConfig.createNew(
            packageName = packageName,
            displayName = displayName,
            nextUserId = userId,
            hostPackageName = hostPackageName,
            spoofSignature = spoofSignature,
            randomizeDeviceId = randomizeDeviceId,
            fakeGpsEnabled = fakeGpsEnabled,
            fakeGpsLocation = fakeGpsLocation,
            networkIsolation = networkIsolation,
            iconBadge = iconBadge,
        )

        activeClones[config.id] = config
        persistClone(config)
        updateClonesFlow()

        // Prepare virtual storage for the new clone
        scope.launch {
            VStorageManager.prepareClone(config)
        }

        Log.i(VirtualConstants.TAG, "Created clone: ${config.displayName} (userId=$userId, id=${config.id})")
        broadcastCloneCreated(config)

        return config
    }

    /**
     * Get clone configuration by ID
     */
    fun getClone(cloneId: String): CloneConfig? = activeClones[cloneId]

    /**
     * Get clone configuration by package name
     */
    fun getCloneByPackage(packageName: String): CloneConfig? =
        activeClones.values.firstOrNull { it.packageName == packageName }

    /**
     * Get all active clones
     */
    fun getAllClones(): List<CloneConfig> = activeClones.values.toList()

    /**
     * Delete a clone
     */
    fun deleteClone(cloneId: String): Boolean {
        val config = activeClones.remove(cloneId)
        if (config != null) {
            // Clean up virtual storage
            VStorageManager.cleanupClone(config)
            deletePersistedClone(cloneId)
            updateClonesFlow()
            broadcastCloneDeleted(config)
            Log.i(VirtualConstants.TAG, "Deleted clone: ${config.displayName}")
            return true
        }
        return false
    }

    /**
     * Update an existing clone configuration
     */
    fun updateClone(cloneId: String, updateBlock: (CloneConfig) -> CloneConfig): CloneConfig? {
        val config = activeClones[cloneId] ?: return null
        val updatedConfig = updateBlock(config)
        activeClones[cloneId] = updatedConfig
        persistClone(updatedConfig)
        updateClonesFlow()
        return updatedConfig
    }

    /**
     * Launch a clone (start its main activity)
     */
    fun launchClone(cloneId: String): Boolean {
        val config = activeClones[cloneId] ?: return false

        scope.launch {
            try {
                // Configure native VFS for this clone
                NativeVfs.setRoots(
                    virtualDataBase = "${hostContext!!.filesDir.parent}/virtual/data",
                    virtualExternalBase = "/sdcard/Android/data/${hostPackageName}/virtual/sdcard",
                    hostPackageName = hostPackageName,
                    targetPackageName = config.packageName,
                    userId = config.userId
                )

                // Start the target app's main activity in the virtual process
                VActivityManager.startMainActivity(config)

                // Update clone stats
                val updatedConfig = config.copy(
                    lastLaunchedAt = System.currentTimeMillis(),
                    launchCount = config.launchCount + 1
                )
                activeClones[cloneId] = updatedConfig
                persistClone(updatedConfig)
                broadcastCloneStarted(updatedConfig)

            } catch (e: Exception) {
                Log.e(VirtualConstants.TAG, "Failed to launch clone: ${config.displayName}", e)
            }
        }
        return true
    }

    /**
     * Stop a running clone
     */
    fun stopClone(cloneId: String): Boolean {
        val config = activeClones[cloneId] ?: return false
        VActivityManager.stopProcess(config.processName)
        broadcastCloneStopped(config)
        return true
    }

    /**
     * Register a running process
     */
    fun registerProcess(record: ProcessRecord) {
        processRecords[record.userId] = record
    }

    /**
     * Unregister a process
     */
    fun unregisterProcess(userId: Int) {
        processRecords.remove(userId)
    }

    /**
     * Get process record
     */
    fun getProcessRecord(userId: Int): ProcessRecord? = processRecords[userId]

    /**
     * Check if package is virtualized
     */
    fun isVirtualized(packageName: String): Boolean {
        return activeClones.values.any { it.packageName == packageName }
    }

    /**
     * Get virtual user ID for a package
     */
    fun getVirtualUserId(packageName: String): Int? {
        return activeClones.values.firstOrNull { it.packageName == packageName }?.userId
    }

    // Private helper methods

    private fun persistClone(config: CloneConfig) {
        scope.launch {
            cloneStorage?.saveClone(config)
        }
    }

    private fun deletePersistedClone(cloneId: String) {
        scope.launch {
            cloneStorage?.deleteClone(cloneId)
        }
    }

    private fun broadcastEngineReady() {
        hostContext?.sendBroadcast(
            android.content.Intent(VirtualConstants.ACTION_ENGINE_READY)
                .setPackage(hostPackageName)
        )
    }

    private fun broadcastCloneCreated(config: CloneConfig) {
        hostContext?.sendBroadcast(
            android.content.Intent(VirtualConstants.ACTION_CLONE_CREATED)
                .setPackage(hostPackageName)
                .putExtra("clone_id", config.id)
                .putExtra("package_name", config.packageName)
        )
    }

    private fun broadcastCloneDeleted(config: CloneConfig) {
        hostContext?.sendBroadcast(
            android.content.Intent(VirtualConstants.ACTION_CLONE_DELETED)
                .setPackage(hostPackageName)
                .putExtra("clone_id", config.id)
        )
    }

    private fun broadcastCloneStarted(config: CloneConfig) {
        hostContext?.sendBroadcast(
            android.content.Intent(VirtualConstants.ACTION_CLONE_STARTED)
                .setPackage(hostPackageName)
                .putExtra("clone_id", config.id)
        )
    }

    private fun broadcastCloneStopped(config: CloneConfig) {
        hostContext?.sendBroadcast(
            android.content.Intent(VirtualConstants.ACTION_CLONE_STOPPED)
                .setPackage(hostPackageName)
                .putExtra("clone_id", config.id)
        )
    }

    /**
     * Install an APK into a virtual clone
     * Extracts APK to virtual storage and registers it with PackageManager
     */
    fun installApk(cloneId: String, apkPath: String): Boolean {
        val config = activeClones[cloneId] ?: return false

        return try {
            scope.launch {
                try {
                    // 1. Create virtual APK directory
                    val virtualApkDir = File(config.storagePath, "apk")
                    virtualApkDir.mkdirs()

                    // 2. Copy APK to virtual storage
                    val apkFile = File(apkPath)
                    val virtualApkFile = File(virtualApkDir, "${config.packageName}.apk")
                    copyFile(apkFile, virtualApkFile)

                    // 3. Extract native libraries if any
                    extractNativeLibs(virtualApkFile, config)

                    // 4. Update config with virtual APK path
                    val updatedConfig = config.copy(
                        customEnvVars = config.customEnvVars + mapOf("VIRTUAL_APK_PATH" to virtualApkFile.absolutePath)
                    )
                    activeClones[cloneId] = updatedConfig
                    persistClone(updatedConfig)

                    // 5. Notify PackageManager to re-scan
                    VPackageManager.invalidateCache(config.packageName)

                    Log.i(VirtualConstants.TAG, "APK installed for clone: ${config.displayName}")
                } catch (e: Exception) {
                    Log.e(VirtualConstants.TAG, "Failed to install APK for ${config.displayName}", e)
                }
            }
            true
        } catch (e: Exception) {
            Log.e(VirtualConstants.TAG, "Failed to start APK installation", e)
            false
        }
    }

    /**
     * Extract native libraries from APK to virtual lib directory
     */
    private fun extractNativeLibs(apkFile: File, config: CloneConfig) {
        try {
            val libDir = File(config.storagePath, "lib")
            libDir.mkdirs()

            val zipFile = java.util.zip.ZipFile(apkFile)
            val entries = zipFile.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.name.startsWith("lib/") && entry.name.endsWith(".so")) {
                    val targetFile = File(libDir, File(entry.name).name)
                    zipFile.getInputStream(entry).use { input ->
                        FileOutputStream(targetFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    // Set executable permissions
                    try {
                        val os = Class.forName("android.system.Os")
                        val chmod = os.getDeclaredMethod("chmod", String::class.java, Int::class.java)
                        chmod.invoke(null, targetFile.absolutePath, 0o755)
                    } catch (e: Exception) {
                        // Ignore
                    }
                }
            }
            zipFile.close()
        } catch (e: Exception) {
            Log.w(VirtualConstants.TAG, "Failed to extract native libs", e)
        }
    }

    private fun copyFile(source: File, dest: File) {
        FileInputStream(source).use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output)
            }
        }
    }

    /**
     * Uninstall APK from virtual clone
     */
    fun uninstallApk(cloneId: String): Boolean {
        val config = activeClones[cloneId] ?: return false

        try {
            val virtualApkDir = File(config.storagePath, "apk")
            val libDir = File(config.storagePath, "lib")
            deleteRecursive(virtualApkDir)
            deleteRecursive(libDir)

            VPackageManager.invalidateCache(config.packageName)
            Log.i(VirtualConstants.TAG, "APK uninstalled for clone: ${config.displayName}")
            true
        } catch (e: Exception) {
            Log.e(VirtualConstants.TAG, "Failed to uninstall APK", e)
            false
        }
    }

    private fun deleteRecursive(file: File) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { deleteRecursive(it) }
        }
        file.delete()
    }

    /**
     * Shutdown the virtual engine
     */
    fun shutdown() {
        scope.coroutineContext.cancelChildren()
        HookManager.uninstallHooks()
        NativeHook.uninstallFileHooks()
        _isInitialized.set(false)
        Log.i(VirtualConstants.TAG, "VirtualEngine shutdown complete")
    }
}

/**
 * Hidden API bypass for Android 9+ (API 28+)
 * Uses reflection to disable hidden API enforcement
 */
object ReflectionBypass {

    @Suppress("UNUSED_PARAMETER")
    fun unseal() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return

        try {
            // Method 1: Via VM Runtime
            val vmRuntimeClass = Class.forName("dalvik.system.VMRuntime")
            val getRuntimeMethod = vmRuntimeClass.getDeclaredMethod("getRuntime")
            getRuntimeMethod.isAccessible = true
            val vmRuntime = getRuntimeMethod.invoke(null)

            val setHiddenApiExemptionsMethod = vmRuntimeClass.getDeclaredMethod("setHiddenApiExemptions", Array<String>::class.java)
            setHiddenApiExemptionsMethod.isAccessible = true
            setHiddenApiExemptionsMethod.invoke(vmRuntime, arrayOf<String>("L"))

            // Method 2: Via HiddenApiEnforcementPolicy (Android 10+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val policyClass = Class.forName("android.content.pm.HiddenApiEnforcementPolicy")
                val field = policyClass.getDeclaredField("sPolicy")
                field.isAccessible = true
                val policy = field.get(null)

                val updatePolicyMethod = policyClass.getDeclaredMethod("updatePolicy", Int::class.java, Int::class.java)
                updatePolicyMethod.isAccessible = true
                updatePolicyMethod.invoke(policy, 1, 0) // POLICY_FLAG_ALL = 1
            }

            Log.i(VirtualConstants.TAG, "Hidden API restrictions bypassed")
        } catch (e: Exception) {
            Log.w(VirtualConstants.TAG, "Failed to bypass hidden API restrictions", e)
        }
    }
}