package com.sienna.virtual.core.server

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.core.VirtualEngine
import java.io.File

/**
 * Install Strategy - VirtualApp-style installation modes
 *
 * PACKAGE_PROTOCOL (Mirror):
 *   - App is not copied, APK path points to original
 *   - Faster, saves space
 *   - Changes to original app reflected immediately
 *   - Like "double space" mode
 *
 * FILE_PROTOCOL (Copy):
 *   - APK is copied into virtual storage
 *   - Completely independent
 *   - Original app changes don't affect clone
 *   - Like "internal installation"
 */
enum class InstallStrategy {
    PACKAGE_PROTOCOL,  // Mirror original APK
    FILE_PROTOCOL      // Copy APK to virtual storage
}

/**
 * Install Strategy Manager
 * Handles APK installation with different strategies
 */
class InstallStrategyManager private constructor() {

    companion object {
        private const val TAG = "InstallStrategyManager"
        @Volatile private var INSTANCE: InstallStrategyManager? = null

        fun getInstance(): InstallStrategyManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: InstallStrategyManager().also { INSTANCE = it }
            }
        }
    }

    /**
     * Install APK for a clone using specified strategy
     */
    fun installApk(
        config: CloneConfig,
        apkPath: String,
        strategy: InstallStrategy = InstallStrategy.FILE_PROTOCOL
    ): Boolean {
        return when (strategy) {
            InstallStrategy.PACKAGE_PROTOCOL -> installPackageProtocol(config, apkPath)
            InstallStrategy.FILE_PROTOCOL -> installFileProtocol(config, apkPath)
        }
    }

    /**
     * PACKAGE_PROTOCOL: Mirror the original APK
     * Just register the virtual path pointing to original APK
     */
    private fun installPackageProtocol(config: CloneConfig, apkPath: String): Boolean {
        Log.i(TAG, "Installing ${config.packageName} using PACKAGE_PROTOCOL (mirror)")

        return try {
            // Verify original APK exists
            val originalApk = File(apkPath)
            if (!originalApk.exists()) {
                Log.e(TAG, "Original APK not found: $apkPath")
                return false
            }

            // Create virtual APK directory
            val virtualApkDir = File(config.storagePath, "apk")
            virtualApkDir.mkdirs()

            // Create symlink or just record the original path
            // For Android, we'll store the original path in a metadata file
            val metadataFile = File(virtualApkDir, "source_path.txt")
            metadataFile.writeText(apkPath)

            // Update config with virtual APK path (pointing to original)
            val virtualEngine = VirtualEngine.getInstance()
            val updatedConfig = config.copy(
                customEnvVars = config.customEnvVars + mapOf(
                    "VIRTUAL_APK_PATH" to apkPath,
                    "INSTALL_STRATEGY" to "PACKAGE_PROTOCOL"
                )
            )
            virtualEngine.updateClone(config.id) { updatedConfig }

            // Invalidate package manager cache
            com.sienna.virtual.core.service.VPackageManager.invalidateCache(config.packageName)

            Log.i(TAG, "Package protocol install successful for ${config.displayName}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Package protocol install failed", e)
            false
        }
    }

    /**
     * FILE_PROTOCOL: Copy APK to virtual storage
     * Complete isolation - APK copied to virtual storage
     */
    private fun installFileProtocol(config: CloneConfig, apkPath: String): Boolean {
        Log.i(TAG, "Installing ${config.packageName} using FILE_PROTOCOL (copy)")

        return try {
            // Create virtual APK directory
            val virtualApkDir = File(config.storagePath, "apk")
            virtualApkDir.mkdirs()

            // Copy APK to virtual storage
            val apkFile = File(apkPath)
            val virtualApkFile = File(virtualApkDir, "${config.packageName}.apk")

            apkFile.copyTo(virtualApkFile)

            // Extract native libraries if any
            extractNativeLibs(virtualApkFile, config)

            // Update config with virtual APK path
            val virtualEngine = VirtualEngine.getInstance()
            val updatedConfig = config.copy(
                customEnvVars = config.customEnvVars + mapOf(
                    "VIRTUAL_APK_PATH" to virtualApkFile.absolutePath,
                    "INSTALL_STRATEGY" to "FILE_PROTOCOL"
                )
            )
            virtualEngine.updateClone(config.id) { updatedConfig }

            // Invalidate package manager cache
            com.sienna.virtual.core.service.VPackageManager.invalidateCache(config.packageName)

            Log.i(TAG, "File protocol install successful for ${config.displayName}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "File protocol install failed", e)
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
            Log.w(TAG, "Failed to extract native libs", e)
        }
    }

    /**
     * Uninstall APK for a clone
     */
    fun uninstallApk(config: CloneConfig): Boolean {
        Log.i(TAG, "Uninstalling APK for ${config.displayName}")

        return try {
            val virtualApkDir = File(config.storagePath, "apk")
            val libDir = File(config.storagePath, "lib")

            deleteRecursive(virtualApkDir)
            deleteRecursive(libDir)

            // Invalidate package manager cache
            com.sienna.virtual.core.service.VPackageManager.invalidateCache(config.packageName)

            Log.i(TAG, "APK uninstalled for ${config.displayName}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to uninstall APK", e)
            false
        }
    }

    private fun deleteRecursive(file: File) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { deleteRecursive(it) }
        }
        file.delete()
    }
}