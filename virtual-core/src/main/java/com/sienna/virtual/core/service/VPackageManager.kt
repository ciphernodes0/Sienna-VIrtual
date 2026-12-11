package com.sienna.virtual.core.service

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.pm.Signature
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Log
import com.sienna.virtual.common.model.AppInfo
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.client.VContextWrapper
import java.lang.reflect.Array
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap

/**
 * Virtual Package Manager
 * Intercepts PackageManager calls to return virtualized package information
 * Handles signature spoofing, package info spoofing for cloned apps
 */
object VPackageManager {

    private const val TAG = "VPackageManager"

    private val sService: IPackageManager? by lazy { getService() }
    private val sPackageInfoCache = ConcurrentHashMap<String, PackageInfo>()
    private val sApplicationInfoCache = ConcurrentHashMap<String, ApplicationInfo>()
    private val sSignatureCache = ConcurrentHashMap<String, Array<Signature>>()

    interface IPackageManager {
        fun getPackageInfo(packageName: String, flags: Int): PackageInfo
        fun getApplicationInfo(packageName: String, flags: Int): ApplicationInfo
        fun getPackageUid(packageName: String, flags: Int): Int
        fun checkPermission(permName: String, pkgName: String): Int
        fun queryIntentActivities(intent: Intent, flags: Int): List<ResolveInfo>
        fun queryIntentServices(intent: Intent, flags: Int): List<ResolveInfo>
        fun queryIntentReceivers(intent: Intent, flags: Int): List<ResolveInfo>
        fun resolveActivity(intent: Intent, flags: Int): ResolveInfo?
        fun getInstalledPackages(flags: Int): List<PackageInfo>
        fun getInstalledApplications(flags: Int): List<ApplicationInfo>
    }

    fun getService(): IPackageManager {
        return object : IPackageManager {
            override fun getPackageInfo(packageName: String, flags: Int): PackageInfo {
                return getPackageInfoInternal(packageName, flags)
            }

            override fun getApplicationInfo(packageName: String, flags: Int): ApplicationInfo {
                return getApplicationInfoInternal(packageName, flags)
            }

            override fun getPackageUid(packageName: String, flags: Int): Int {
                return getPackageUidInternal(packageName, flags)
            }

            override fun checkPermission(permName: String, pkgName: String): Int {
                return checkPermissionInternal(permName, pkgName)
            }

            override fun queryIntentActivities(intent: Intent, flags: Int): List<ResolveInfo> {
                return queryIntentActivitiesInternal(intent, flags)
            }

            override fun queryIntentServices(intent: Intent, flags: Int): List<ResolveInfo> {
                return queryIntentServicesInternal(intent, flags)
            }

            override fun queryIntentReceivers(intent: Intent, flags: Int): List<ResolveInfo> {
                return queryIntentReceiversInternal(intent, flags)
            }

            override fun resolveActivity(intent: Intent, flags: Int): ResolveInfo? {
                return resolveActivityInternal(intent, flags)
            }

            override fun getInstalledPackages(flags: Int): List<PackageInfo> {
                return getInstalledPackagesInternal(flags)
            }

            override fun getInstalledApplications(flags: Int): List<ApplicationInfo> {
                return getInstalledApplicationsInternal(flags)
            }
        }
    }

    fun init() {
        Log.i(TAG, "VPackageManager initialized")
    }

    /**
     * Invalidate package info cache for a package (call after APK install/uninstall)
     */
    fun invalidateCache(packageName: String) {
        sPackageInfoCache.keys.filter { it.startsWith("$packageName:") }.forEach { sPackageInfoCache.remove(it) }
        sApplicationInfoCache.keys.filter { it.startsWith("$packageName:") }.forEach { sApplicationInfoCache.remove(it) }
        Log.d(TAG, "Invalidated cache for $packageName")
    }

    /**
     * Get virtual package manager wrapper for virtualized apps
     */
    fun getService(context: Context): PackageManager {
        // Return the internal implementation directly to avoid infinite recursion
        return InternalPackageManagerWrapper(context)
    }

    /**
     * Internal wrapper that doesn't recurse
     */
    private class InternalPackageManagerWrapper(
        private val baseContext: Context
    ) : PackageManager by baseContext.packageManager {

        private val engine = VirtualEngine.getInstance()

        override fun getPackageInfo(packageName: String, flags: Int): PackageInfo {
            if (engine.isVirtualized(packageName)) {
                val config = engine.getAllClones().firstOrNull { it.packageName == packageName }
                return config?.let { getPackageInfoInternal(packageName, flags) }
                    ?: super.getPackageInfo(packageName, flags)
            }
            return super.getPackageInfo(packageName, flags)
        }

        override fun getApplicationInfo(packageName: String, flags: Int): ApplicationInfo {
            if (engine.isVirtualized(packageName)) {
                val config = engine.getAllClones().firstOrNull { it.packageName == packageName }
                return config?.let { getApplicationInfoInternal(packageName, flags) }
                    ?: super.getApplicationInfo(packageName, flags)
            }
            return super.getApplicationInfo(packageName, flags)
        }

        override fun getPackageUid(packageName: String, flags: Int): Int {
            if (engine.isVirtualized(packageName)) {
                val config = engine.getAllClones().firstOrNull { it.packageName == packageName }
                return config?.let { getPackageUidInternal(packageName, flags) }
                    ?: super.getPackageUid(packageName, flags)
            }
            return super.getPackageUid(packageName, flags)
        }

        override fun checkPermission(permName: String, pkgName: String): Int {
            if (engine.isVirtualized(pkgName)) {
                return checkPermissionInternal(permName, pkgName)
            }
            return super.checkPermission(permName, pkgName)
        }

        override fun queryIntentActivities(intent: Intent, flags: Int): List<ResolveInfo> {
            val packageName = intent.`package` ?: intent.component?.packageName
            if (packageName != null && engine.isVirtualized(packageName)) {
                return queryIntentActivitiesInternal(intent, flags)
            }
            return super.queryIntentActivities(intent, flags)
        }

        override fun queryIntentServices(intent: Intent, flags: Int): List<ResolveInfo> {
            val packageName = intent.`package` ?: intent.component?.packageName
            if (packageName != null && engine.isVirtualized(packageName)) {
                return queryIntentServicesInternal(intent, flags)
            }
            return super.queryIntentServices(intent, flags)
        }

        override fun queryIntentReceivers(intent: Intent, flags: Int): List<ResolveInfo> {
            val packageName = intent.`package` ?: intent.component?.packageName
            if (packageName != null && engine.isVirtualized(packageName)) {
                return queryIntentReceiversInternal(intent, flags)
            }
            return super.queryIntentReceivers(intent, flags)
        }

        override fun resolveActivity(intent: Intent, flags: Int): ResolveInfo? {
            val packageName = intent.`package` ?: intent.component?.packageName
            if (packageName != null && engine.isVirtualized(packageName)) {
                return resolveActivityInternal(intent, flags)
            }
            return super.resolveActivity(intent, flags)
        }

        override fun getInstalledPackages(flags: Int): List<PackageInfo> {
            return getInstalledPackagesInternal(flags)
        }

        override fun getInstalledApplications(flags: Int): List<ApplicationInfo> {
            return getInstalledApplicationsInternal(flags)
        }
    }

    // ============================================================
    // Public API
    // ============================================================

    fun checkPermission(permission: String, packageName: String, userId: Int): Int {
        val config = VirtualEngine.getInstance().getAllClones()
            .firstOrNull { it.packageName == packageName && it.userId == userId }

        if (config != null) {
            // For virtualized apps, grant all requested permissions
            val pm = VirtualEngine.getInstance().hostContext.packageManager
            val pkgInfo = try {
                pm.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
            } catch (e: Exception) {
                return PackageManager.PERMISSION_DENIED
            }

            val requestedPermissions = pkgInfo.requestedPermissions ?: emptyArray()
            if (permission in requestedPermissions) {
                return PackageManager.PERMISSION_GRANTED
            }
        }

        // Delegate to system
        return VirtualEngine.getInstance().hostContext.packageManager.checkPermission(permission, packageName)
    }

    fun getVirtualPackageInfo(packageName: String, flags: Int, userId: Int): PackageInfo? {
        val config = VirtualEngine.getInstance().getAllClones()
            .firstOrNull { it.packageName == packageName && it.userId == userId }

        if (config != null) {
            return createVirtualPackageInfo(config, flags)
        }
        return null
    }

    fun getVirtualApplicationInfo(packageName: String, flags: Int, userId: Int): ApplicationInfo? {
        val config = VirtualEngine.getInstance().getAllClones()
            .firstOrNull { it.packageName == packageName && it.userId == userId }

        if (config != null) {
            return createVirtualApplicationInfo(config, flags)
        }
        return null
    }

    // ============================================================
    // Internal Implementation
    // ============================================================

    private val engine by lazy { VirtualEngine.getInstance() }
    private val pm by lazy { engine.hostContext.packageManager }

    private fun getPackageInfoInternal(packageName: String, flags: Int): PackageInfo {
        // Check if GMS package - spoof it
        if (VGmsCompat.isGmsPackage(packageName)) {
            val gmsInfo = VGmsCompat.getSpoofedGmsPackageInfo(flags)
            if (gmsInfo != null) return gmsInfo
        }

        // Check if virtualized - find clone config for this package
        val config = engine.getAllClones().firstOrNull { it.packageName == packageName }
        val virtualInfo = config?.let { getVirtualPackageInfo(packageName, flags, it.userId) }
        if (virtualInfo != null) return virtualInfo

        // Delegate to system
        return try {
            pm.getPackageInfo(packageName, flags)
        } catch (e: Exception) {
            throw PackageManager.NameNotFoundException(packageName)
        }
    }

    private fun getApplicationInfoInternal(packageName: String, flags: Int): ApplicationInfo {
        val config = engine.getAllClones().firstOrNull { it.packageName == packageName }
        val virtualInfo = config?.let { getVirtualApplicationInfo(packageName, flags, it.userId) }
        if (virtualInfo != null) return virtualInfo

        return try {
            pm.getApplicationInfo(packageName, flags)
        } catch (e: Exception) {
            throw PackageManager.NameNotFoundException(packageName)
        }
    }

    private fun getPackageUidInternal(packageName: String, flags: Int): Int {
        // Return virtual UID for cloned apps
        val config = engine.getAllClones().firstOrNull { it.packageName == packageName }
        if (config != null) {
            return VirtualConstants.VIRTUAL_UID_START + config.userId
        }
        return try {
            pm.getPackageUid(packageName, flags)
        } catch (e: Exception) {
            -1
        }
    }

    private fun checkPermissionInternal(permName: String, pkgName: String): Int {
        return checkPermission(permName, pkgName, 0)
    }

    private fun queryIntentActivitiesInternal(intent: Intent, flags: Int): List<ResolveInfo> {
        val config = findCloneConfigForIntent(intent)
        if (config != null) {
            // Return virtualized activities
            return getVirtualActivities(config, intent, flags)
        }
        return pm.queryIntentActivities(intent, flags)
    }

    private fun queryIntentServicesInternal(intent: Intent, flags: Int): List<ResolveInfo> {
        val config = findCloneConfigForIntent(intent)
        if (config != null) {
            return getVirtualServices(config, intent, flags)
        }
        return pm.queryIntentServices(intent, flags)
    }

    private fun queryIntentReceiversInternal(intent: Intent, flags: Int): List<ResolveInfo> {
        val config = findCloneConfigForIntent(intent)
        if (config != null) {
            return getVirtualReceivers(config, intent, flags)
        }
        return pm.queryIntentReceivers(intent, flags)
    }

    private fun resolveActivityInternal(intent: Intent, flags: Int): ResolveInfo? {
        val config = findCloneConfigForIntent(intent)
        if (config != null) {
            return resolveVirtualActivity(config, intent, flags)
        }
        return pm.resolveActivity(intent, flags)
    }

    private fun getInstalledPackagesInternal(flags: Int): List<PackageInfo> {
        val systemPackages = pm.getInstalledPackages(flags)
        val virtualPackages = engine.getAllClones().map { config ->
            createVirtualPackageInfo(config, flags)
        }.filterNotNull()
        return systemPackages + virtualPackages
    }

    private fun getInstalledApplicationsInternal(flags: Int): List<ApplicationInfo> {
        val systemApps = pm.getInstalledApplications(flags)
        val virtualApps = engine.getAllClones().map { config ->
            createVirtualApplicationInfo(config, flags)
        }.filterNotNull()
        return systemApps + virtualApps
    }

    private fun findCloneConfigForIntent(intent: Intent): CloneConfig? {
        val packageName = intent.`package` ?: intent.component?.packageName
        if (packageName != null) {
            return engine.getAllClones().firstOrNull { it.packageName == packageName }
        }
        return null
    }

    private fun createVirtualPackageInfo(config: CloneConfig, flags: Int): PackageInfo? {
        val cacheKey = "${config.packageName}:${config.userId}:$flags"
        return sPackageInfoCache.getOrPut(cacheKey) {
            try {
                val originalInfo = pm.getPackageInfo(config.packageName, flags)
                val virtualInfo = PackageInfo()

                // Copy fields
                virtualInfo.packageName = config.packageName
                virtualInfo.versionName = originalInfo.versionName
                virtualInfo.versionCode = originalInfo.versionCode
                virtualInfo.longVersionCode = originalInfo.longVersionCode
                virtualInfo.sharedUserId = config.packageName // Virtual shared user ID
                virtualInfo.sharedUserLabel = originalInfo.sharedUserLabel

                // Virtual paths
                virtualInfo.applicationInfo = createVirtualApplicationInfo(config, flags)!!
                virtualInfo.firstInstallTime = originalInfo.firstInstallTime
                virtualInfo.lastUpdateTime = originalInfo.lastUpdateTime

                // Signature spoofing
                if (config.spoofSignature && (flags and PackageManager.GET_SIGNATURES) != 0) {
                    virtualInfo.signatures = getSpoofedSignatures(config.packageName)
                    virtualInfo.signingInfo = originalInfo.signingInfo
                } else {
                    virtualInfo.signatures = originalInfo.signatures
                    virtualInfo.signingInfo = originalInfo.signingInfo
                }

                // Components - filter to only those in virtual process
                virtualInfo.activities = filterVirtualComponents(originalInfo.activities, config)
                virtualInfo.services = filterVirtualComponents(originalInfo.services, config)
                virtualInfo.receivers = filterVirtualComponents(originalInfo.receivers, config)
                virtualInfo.providers = filterVirtualProviders(originalInfo.providers, config)

                virtualInfo.requestedPermissions = originalInfo.requestedPermissions
                virtualInfo.requestedPermissionsFlags = originalInfo.requestedPermissionsFlags
                virtualInfo.permissions = originalInfo.permissions
                virtualInfo.configPreferences = originalInfo.configPreferences
                virtualInfo.reqFeatures = originalInfo.reqFeatures
                virtualInfo.featureGroups = originalInfo.featureGroups

                virtualInfo
            } catch (e: Exception) {
                Log.w(TAG, "Failed to create virtual package info for ${config.packageName}", e)
                null
            }
        }
    }

    private fun createVirtualApplicationInfo(config: CloneConfig, flags: Int): ApplicationInfo? {
        val cacheKey = "${config.packageName}:${config.userId}:$flags"
        return sApplicationInfoCache.getOrPut(cacheKey) {
            try {
                val originalInfo = pm.getApplicationInfo(config.packageName, flags)
                val virtualInfo = ApplicationInfo(originalInfo)

                // Virtual paths
                virtualInfo.dataDir = "/data/data/${engine.hostPackageName}/virtual/data/user/${config.userId}/${config.packageName}"
                virtualInfo.sourceDir = originalInfo.sourceDir
                virtualInfo.nativeLibraryDir = virtualInfo.dataDir + "/lib"
                virtualInfo.splitSourceDirs = originalInfo.splitSourceDirs
                virtualInfo.primaryCpuAbi = originalInfo.primaryCpuAbi
                virtualInfo.secondaryCpuAbi = originalInfo.secondaryCpuAbi

                // Virtual UID
                virtualInfo.uid = VirtualConstants.VIRTUAL_UID_START + config.userId

                // Flags
                virtualInfo.flags = originalInfo.flags

                virtualInfo
            } catch (e: Exception) {
                Log.w(TAG, "Failed to create virtual application info for ${config.packageName}", e)
                null
            }
        }
    }

    private fun getSpoofedSignatures(packageName: String): Array<Signature> {
        return sSignatureCache.getOrPut(packageName) {
            try {
                // Return HOST app's signatures for signature spoofing
                // This makes the cloned app appear to have the same signature as the host
                val hostPackageName = VirtualEngine.getInstance().hostPackageName
                val hostInfo = pm.getPackageInfo(hostPackageName, PackageManager.GET_SIGNATURES)
                hostInfo.signatures ?: Array(0) { Signature(arrayOf()) }
            } catch (e: Exception) {
                Array(0) { Signature(arrayOf()) }
            }
        }
    }

    private fun filterVirtualComponents<T>(original: Array<out T>?, config: CloneConfig): Array<T>? {
        if (original == null) return null
        // For now return all - in practice we'd filter to only components
        // that can run in the virtual process
        return original
    }

    private fun filterVirtualProviders(original: Array<android.content.pm.ProviderInfo>?, config: CloneConfig): Array<android.content.pm.ProviderInfo>? {
        if (original == null) return null
        // Filter providers to only virtual ones
        return original.filter { provider ->
            // Check if provider authority is virtualized
            provider.authority?.contains(VirtualConstants.HOST_PACKAGE_NAME) == true
        }.toTypedArray()
    }

    private fun getVirtualActivities(config: CloneConfig, intent: Intent, flags: Int): List<ResolveInfo> {
        val original = pm.queryIntentActivities(intent, flags)
        return original.map { info ->
            val virtualInfo = ResolveInfo(info)
            virtualInfo.activityInfo = createVirtualActivityInfo(info.activityInfo, config)
            virtualInfo
        }
    }

    private fun getVirtualServices(config: CloneConfig, intent: Intent, flags: Int): List<ResolveInfo> {
        val original = pm.queryIntentServices(intent, flags)
        return original.map { info ->
            val virtualInfo = ResolveInfo(info)
            virtualInfo.serviceInfo = createVirtualServiceInfo(info.serviceInfo, config)
            virtualInfo
        }
    }

    private fun getVirtualReceivers(config: CloneConfig, intent: Intent, flags: Int): List<ResolveInfo> {
        val original = pm.queryIntentReceivers(intent, flags)
        return original.map { info ->
            val virtualInfo = ResolveInfo(info)
            virtualInfo.activityInfo = createVirtualActivityInfo(info.activityInfo, config)
            virtualInfo
        }
    }

    private fun resolveVirtualActivity(config: CloneConfig, intent: Intent, flags: Int): ResolveInfo? {
        val original = pm.resolveActivity(intent, flags)
        return original?.let { info ->
            val virtualInfo = ResolveInfo(info)
            virtualInfo.activityInfo = createVirtualActivityInfo(info.activityInfo, config)
            virtualInfo
        }
    }

    private fun createVirtualActivityInfo(original: android.content.pm.ActivityInfo, config: CloneConfig): android.content.pm.ActivityInfo {
        val virtualInfo = android.content.pm.ActivityInfo(original)
        virtualInfo.packageName = config.packageName
        virtualInfo.processName = config.processName
        virtualInfo.applicationInfo = createVirtualApplicationInfo(config, 0)!!
        return virtualInfo
    }

    private fun createVirtualServiceInfo(original: android.content.pm.ServiceInfo, config: CloneConfig): android.content.pm.ServiceInfo {
        val virtualInfo = android.content.pm.ServiceInfo(original)
        virtualInfo.packageName = config.packageName
        virtualInfo.processName = config.processName
        virtualInfo.applicationInfo = createVirtualApplicationInfo(config, 0)!!
        return virtualInfo
    }
}