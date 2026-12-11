package com.sienna.virtual.core.server

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.content.pm.Signature
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.Process
import android.os.RemoteException
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.IVirtualPackageManager
import java.util.concurrent.ConcurrentHashMap

/**
 * Virtual Package Manager Service
 * Runs in the dedicated server process (:server)
 * Replaces the system PackageManager for virtualized apps
 */
class VPackageManagerService : IVirtualPackageManager.Stub() {

    private val TAG = "VPackageManagerService"
    private val mContext: Context
    private val mPm: PackageManager
    private val mVirtualEngine: VirtualEngine

    // Cache for virtual package info
    private val mPackageInfoCache = ConcurrentHashMap<String, PackageInfo>()
    private val mApplicationInfoCache = ConcurrentHashMap<String, ApplicationInfo>()

    init {
        mContext = VirtualEngine.getInstance().hostContext
        mPm = mContext.packageManager
        mVirtualEngine = VirtualEngine.getInstance()
        Log.i(TAG, "VPackageManagerService created in server process")
    }

    override fun getPackageInfo(packageName: String, flags: Int, userId: Int): PackageInfo {
        val callingUid = Binder.getCallingUid()
        Log.d(TAG, "getPackageInfo: $packageName, flags=$flags, userId=$userId, callingUid=$callingUid")

        // Check if this is a virtualized package
        val config = mVirtualEngine.getAllClones().firstOrNull { it.packageName == packageName && it.userId == userId }
        if (config != null) {
            return createVirtualPackageInfo(config, flags)
        }

        // Delegate to system PM
        return try {
            mPm.getPackageInfo(packageName, flags)
        } catch (e: Exception) {
            throw android.content.pm.PackageManager.NameNotFoundException(packageName)
        }
    }

    override fun getApplicationInfo(packageName: String, flags: Int, userId: Int): ApplicationInfo {
        val config = mVirtualEngine.getAllClones().firstOrNull { it.packageName == packageName && it.userId == userId }
        if (config != null) {
            return createVirtualApplicationInfo(config, flags)
        }

        return try {
            mPm.getApplicationInfo(packageName, flags)
        } catch (e: Exception) {
            throw android.content.pm.PackageManager.NameNotFoundException(packageName)
        }
    }

    override fun getPackageUid(packageName: String, flags: Int, userId: Int): Int {
        val config = mVirtualEngine.getAllClones().firstOrNull { it.packageName == packageName && it.userId == userId }
        if (config != null) {
            return VirtualConstants.VIRTUAL_UID_START + config.userId
        }

        return try {
            mPm.getPackageUid(packageName, flags)
        } catch (e: Exception) {
            -1
        }
    }

    override fun checkPermission(permName: String, pkgName: String, userId: Int): Int {
        val config = mVirtualEngine.getAllClones().firstOrNull { it.packageName == pkgName && it.userId == userId }
        if (config != null) {
            // Grant all requested permissions for virtualized apps
            val pkgInfo = try {
                mPm.getPackageInfo(pkgName, PackageManager.GET_PERMISSIONS)
            } catch (e: Exception) {
                return PackageManager.PERMISSION_DENIED
            }

            val requestedPermissions = pkgInfo.requestedPermissions ?: emptyArray()
            if (permName in requestedPermissions) {
                return PackageManager.PERMISSION_GRANTED
            }
        }

        return mPm.checkPermission(permName, pkgName)
    }

    override fun queryIntentActivities(intent: Intent, flags: Int, userId: Int): List<ResolveInfo> {
        val config = findCloneConfigForIntent(intent, userId)
        if (config != null) {
            return getVirtualActivities(config, intent, flags)
        }
        return mPm.queryIntentActivities(intent, flags)
    }

    override fun queryIntentServices(intent: Intent, flags: Int, userId: Int): List<ResolveInfo> {
        val config = findCloneConfigForIntent(intent, userId)
        if (config != null) {
            return getVirtualServices(config, intent, flags)
        }
        return mPm.queryIntentServices(intent, flags)
    }

    override fun queryIntentReceivers(intent: Intent, flags: Int, userId: Int): List<ResolveInfo> {
        val config = findCloneConfigForIntent(intent, userId)
        if (config != null) {
            return getVirtualReceivers(config, intent, flags)
        }
        return mPm.queryIntentReceivers(intent, flags)
    }

    override fun resolveActivity(intent: Intent, flags: Int, userId: Int): ResolveInfo? {
        val config = findCloneConfigForIntent(intent, userId)
        if (config != null) {
            return resolveVirtualActivity(config, intent, flags)
        }
        return mPm.resolveActivity(intent, flags)
    }

    override fun getInstalledPackages(flags: Int, userId: Int): List<PackageInfo> {
        val systemPackages = mPm.getInstalledPackages(flags)
        val virtualPackages = mVirtualEngine.getAllClones()
            .filter { it.userId == userId }
            .map { config ->
                createVirtualPackageInfo(config, flags)
            }.filterNotNull()

        return systemPackages + virtualPackages
    }

    override fun getInstalledApplications(flags: Int, userId: Int): List<ApplicationInfo> {
        val systemApps = mPm.getInstalledApplications(flags)
        val virtualApps = mVirtualEngine.getAllClones()
            .filter { it.userId == userId }
            .map { config ->
                createVirtualApplicationInfo(config, flags)
            }.filterNotNull()

        return systemApps + virtualApps
    }

    override fun installPackage(packageName: String, apkPath: String, userId: Int): Boolean {
        // Install APK into virtual storage
        val config = mVirtualEngine.getAllClones().firstOrNull { it.packageName == packageName && it.userId == userId }
        return config != null && mVirtualEngine.installApk(config.id, apkPath)
    }

    override fun uninstallPackage(packageName: String, userId: Int): Boolean {
        val config = mVirtualEngine.getAllClones().firstOrNull { it.packageName == packageName && it.userId == userId }
        return config != null && mVirtualEngine.uninstallApk(config.id)
    }

    // Private helper methods

    private fun createVirtualPackageInfo(config: CloneConfig, flags: Int): PackageInfo {
        val cacheKey = "${config.packageName}:${config.userId}:$flags"
        return mPackageInfoCache.getOrPut(cacheKey) {
            try {
                val originalInfo = mPm.getPackageInfo(config.packageName, flags)
                val virtualInfo = PackageInfo()

                virtualInfo.packageName = config.packageName
                virtualInfo.versionName = originalInfo.versionName
                virtualInfo.versionCode = originalInfo.versionCode
                virtualInfo.longVersionCode = originalInfo.longVersionCode
                virtualInfo.sharedUserId = config.packageName
                virtualInfo.sharedUserLabel = originalInfo.sharedUserLabel

                virtualInfo.applicationInfo = createVirtualApplicationInfo(config, flags)!!
                virtualInfo.firstInstallTime = originalInfo.firstInstallTime
                virtualInfo.lastUpdateTime = originalInfo.lastUpdateTime

                // Signature spoofing - return HOST app signatures
                if (config.spoofSignature && (flags and PackageManager.GET_SIGNATURES) != 0) {
                    val hostPkgName = mContext.packageName
                    val hostInfo = mPm.getPackageInfo(hostPkgName, PackageManager.GET_SIGNATURES)
                    virtualInfo.signatures = hostInfo.signatures
                    virtualInfo.signingInfo = hostInfo.signingInfo
                } else {
                    virtualInfo.signatures = originalInfo.signatures
                    virtualInfo.signingInfo = originalInfo.signingInfo
                }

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
                null!!
            }
        }
    }

    private fun createVirtualApplicationInfo(config: CloneConfig, flags: Int): ApplicationInfo {
        val cacheKey = "${config.packageName}:${config.userId}:$flags"
        return mApplicationInfoCache.getOrPut(cacheKey) {
            try {
                val originalInfo = mPm.getApplicationInfo(config.packageName, flags)
                val virtualInfo = ApplicationInfo(originalInfo)

                virtualInfo.dataDir = "/data/data/${mContext.packageName}/virtual/data/user/${config.userId}/${config.packageName}"
                virtualInfo.sourceDir = originalInfo.sourceDir
                virtualInfo.nativeLibraryDir = virtualInfo.dataDir + "/lib"
                virtualInfo.splitSourceDirs = originalInfo.splitSourceDirs
                virtualInfo.primaryCpuAbi = originalInfo.primaryCpuAbi
                virtualInfo.secondaryCpuAbi = originalInfo.secondaryCpuAbi

                virtualInfo.uid = VirtualConstants.VIRTUAL_UID_START + config.userId
                virtualInfo.flags = originalInfo.flags

                virtualInfo
            } catch (e: Exception) {
                Log.w(TAG, "Failed to create virtual application info for ${config.packageName}", e)
                null!!
            }
        }
    }

    private fun findCloneConfigForIntent(intent: Intent, userId: Int): CloneConfig? {
        val packageName = intent.`package` ?: intent.component?.packageName
        if (packageName != null) {
            return mVirtualEngine.getAllClones().firstOrNull { it.packageName == packageName && it.userId == userId }
        }
        return null
    }

    private fun filterVirtualComponents<T>(original: Array<out T>?, config: CloneConfig): Array<T>? {
        if (original == null) return null
        // For now return all - in practice we'd filter to only components
        // that can run in the virtual process
        return original
    }

    private fun filterVirtualProviders(original: Array<android.content.pm.ProviderInfo>?, config: CloneConfig): Array<android.content.pm.ProviderInfo>? {
        if (original == null) return null
        return original.filter { provider ->
            provider.authority?.contains(VirtualConstants.HOST_PACKAGE_NAME) == true
        }.toTypedArray()
    }

    private fun getVirtualActivities(config: CloneConfig, intent: Intent, flags: Int): List<ResolveInfo> {
        val original = mPm.queryIntentActivities(intent, flags)
        return original.map { info ->
            val virtualInfo = ResolveInfo(info)
            virtualInfo.activityInfo = createVirtualActivityInfo(info.activityInfo, config)
            virtualInfo
        }
    }

    private fun getVirtualServices(config: CloneConfig, intent: Intent, flags: Int): List<ResolveInfo> {
        val original = mPm.queryIntentServices(intent, flags)
        return original.map { info ->
            val virtualInfo = ResolveInfo(info)
            virtualInfo.serviceInfo = createVirtualServiceInfo(info.serviceInfo, config)
            virtualInfo
        }
    }

    private fun getVirtualReceivers(config: CloneConfig, intent: Intent, flags: Int): List<ResolveInfo> {
        val original = mPm.queryIntentReceivers(intent, flags)
        return original.map { info ->
            val virtualInfo = ResolveInfo(info)
            virtualInfo.activityInfo = createVirtualActivityInfo(info.activityInfo, config)
            virtualInfo
        }
    }

    private fun resolveVirtualActivity(config: CloneConfig, intent: Intent, flags: Int): ResolveInfo? {
        val original = mPm.resolveActivity(intent, flags)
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