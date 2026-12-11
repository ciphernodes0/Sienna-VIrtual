package com.sienna.virtual.core.service

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine
import java.util.concurrent.ConcurrentHashMap

/**
 * GMS/Play Services Compatibility Layer
 * Provides stub implementations and spoofing for Google Play Services APIs
 * This allows cloned apps to function without actual GMS installation
 */
object VGmsCompat {

    private const val TAG = "VGmsCompat"

    // Known GMS package names
    private val GMS_PACKAGES = setOf(
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.android.vending"
    )

    // Spoofed GMS version
    private const val SPOOFED_GMS_VERSION = 230813000
    private const val SPOOFED_GMS_VERSION_NAME = "23.08.13"

    private val sApiAvailabilityCache = ConcurrentHashMap<String, Boolean>()

    /**
     * Check if a package is a GMS package
     */
    fun isGmsPackage(packageName: String): Boolean {
        return GMS_PACKAGES.contains(packageName)
    }

    /**
     * Get spoofed GMS package info
     */
    fun getSpoofedGmsPackageInfo(flags: Int): PackageInfo? {
        try {
            val engine = VirtualEngine.getInstance()
            val pm = engine.hostContext.packageManager

            // Try to get real GMS info first
            val originalInfo = pm.getPackageInfo("com.google.android.gms", flags)
            if (originalInfo != null) {
                val virtualInfo = PackageInfo()
                virtualInfo.packageName = "com.google.android.gms"
                virtualInfo.versionName = SPOOFED_GMS_VERSION_NAME
                virtualInfo.versionCode = SPOOFED_GMS_VERSION
                virtualInfo.longVersionCode = SPOOFED_GMS_VERSION.toLong()
                virtualInfo.firstInstallTime = originalInfo.firstInstallTime
                virtualInfo.lastUpdateTime = System.currentTimeMillis()
                virtualInfo.applicationInfo = createSpoofedGmsApplicationInfo(originalInfo.applicationInfo)
                virtualInfo.signatures = originalInfo.signatures
                virtualInfo.signingInfo = originalInfo.signingInfo
                virtualInfo.requestedPermissions = originalInfo.requestedPermissions
                virtualInfo.permissions = originalInfo.permissions
                return virtualInfo
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to get GMS package info, creating minimal stub", e)
        }

        // Return minimal stub if real GMS not found
        return createMinimalGmsPackageInfo()
    }

    private fun createSpoofedGmsApplicationInfo(originalInfo: android.content.pm.ApplicationInfo): android.content.pm.ApplicationInfo {
        val virtualInfo = android.content.pm.ApplicationInfo(originalInfo)
        virtualInfo.dataDir = "/data/data/${VirtualEngine.getInstance().hostPackageName}/virtual/data/user/0/com.google.android.gms"
        virtualInfo.sourceDir = originalInfo.sourceDir
        virtualInfo.nativeLibraryDir = virtualInfo.dataDir + "/lib"
        virtualInfo.uid = VirtualConstants.VIRTUAL_UID_START
        virtualInfo.flags = originalInfo.flags or android.content.pm.ApplicationInfo.FLAG_SYSTEM
        return virtualInfo
    }

    private fun createMinimalGmsPackageInfo(): PackageInfo {
        val virtualInfo = PackageInfo()
        virtualInfo.packageName = "com.google.android.gms"
        virtualInfo.versionName = SPOOFED_GMS_VERSION_NAME
        virtualInfo.versionCode = SPOOFED_GMS_VERSION
        virtualInfo.longVersionCode = SPOOFED_GMS_VERSION.toLong()
        virtualInfo.firstInstallTime = System.currentTimeMillis()
        virtualInfo.lastUpdateTime = System.currentTimeMillis()
        virtualInfo.applicationInfo = android.content.pm.ApplicationInfo().apply {
            packageName = "com.google.android.gms"
            dataDir = "/data/data/${VirtualEngine.getInstance().hostPackageName}/virtual/data/user/0/com.google.android.gms"
            sourceDir = ""
            nativeLibraryDir = ""
            uid = VirtualConstants.VIRTUAL_UID_START
            flags = android.content.pm.ApplicationInfo.FLAG_SYSTEM
        }
        virtualInfo.requestedPermissions = arrayOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
            "com.google.android.gms.permission.AD_ID"
        )
        return virtualInfo
    }

    /**
     * Check GMS API availability (spoofed to always return available)
     */
    fun isGooglePlayServicesAvailable(context: Context): Int {
        val cacheKey = context.packageName
        return sApiAvailabilityCache.getOrPut(cacheKey) {
            // Always return SUCCESS to avoid GMS update dialogs
            0 // ConnectionResult.SUCCESS
        }
    }

    /**
     * Get spoofed GMS signature for signature verification
     */
    fun getSpoofedGmsSignature(): Array<android.content.pm.Signature>? {
        try {
            val engine = VirtualEngine.getInstance()
            val pm = engine.hostContext.packageManager
            val originalInfo = pm.getPackageInfo("com.google.android.gms", PackageManager.GET_SIGNATURES)
            return originalInfo.signatures
        } catch (e: Exception) {
            // Return a dummy signature
            return arrayOf(android.content.pm.Signature("dummy"))
        }
    }

    /**
     * Handle GMS-related intent redirection
     */
    fun redirectGmsIntent(intent: android.content.Intent): android.content.Intent? {
        val packageName = intent.`package` ?: intent.component?.packageName
        if (packageName != null && isGmsPackage(packageName)) {
            // Redirect GMS intents to our virtual GMS handler
            val virtualIntent = android.content.Intent(intent)
            virtualIntent.setPackage(VirtualEngine.getInstance().hostPackageName)
            virtualIntent.putExtra("VIRTUAL_GMS_REDIRECT", true)
            return virtualIntent
        }
        return null
    }

    /**
     * Initialize GMS compatibility layer
     */
    fun init() {
        Log.i(TAG, "GMS Compatibility Layer initialized")
    }
}