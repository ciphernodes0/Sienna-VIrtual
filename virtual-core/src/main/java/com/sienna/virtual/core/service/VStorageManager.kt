package com.sienna.virtual.core.service

import android.content.Context
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.vfs.VFileSystem
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Virtual Storage Manager
 * Manages virtual storage for clones - creation, cleanup, stats, backup, restore
 */
object VStorageManager {

    private const val TAG = "VStorageManager"
    private const val BACKUP_ZIP_PREFIX = "sienna_backup_"

    fun init() {
        Log.i(TAG, "VStorageManager initialized")
    }

    /**
     * Prepare storage for a new clone
     */
    fun prepareClone(config: CloneConfig): Boolean {
        return try {
            // Create virtual data directories
            val dataDir = VFileSystem.getVirtualDataDir(config.packageName, config.userId)
            val subDirs = arrayOf("files", "cache", "databases", "shared_prefs", "code_cache", "no_backup", "lib")
            subDirs.forEach { subDir ->
                File(dataDir, subDir).mkdirs()
            }

            // Create virtual external directories
            val externalBase = "/sdcard/Android/data/${VirtualEngine.getInstance().hostPackageName}/virtual/sdcard"
            val externalDir = File(externalBase, "user/${config.userId}/${config.packageName}")
            val externalSubDirs = arrayOf("files", "cache", "media", "obb")
            externalSubDirs.forEach { subDir ->
                File(externalDir, subDir).mkdirs()
            }

            // Configure native VFS for this clone
            VFileSystem.configureForClone(config.packageName, config.userId)

            Log.i(TAG, "Prepared storage for clone: ${config.displayName}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to prepare storage for ${config.displayName}", e)
            false
        }
    }

    /**
     * Clean up storage for a deleted clone
     */
    fun cleanupClone(config: CloneConfig) {
        VFileSystem.cleanupClone(config.packageName, config.userId)
        Log.i(TAG, "Cleaned up storage for clone: ${config.displayName}")
    }

    /**
     * Get storage statistics for a clone
     */
    fun getStorageStats(config: CloneConfig): VFileSystem.StorageStats {
        return VFileSystem.getStorageStats(config.packageName, config.userId)
    }

    /**
     * Get all virtual user directories
     */
    fun getAllVirtualUsers(): List<File> {
        return VFileSystem.getAllVirtualUsers()
    }

    /**
     * Migrate clone storage (e.g., after app update)
     */
    fun migrateClone(config: CloneConfig, newVersionCode: Long): Boolean {
        // In a full implementation, this would handle data migration
        // between app versions for the clone
        Log.i(TAG, "Migration requested for ${config.displayName} to version $newVersionCode")
        return true
    }

    /**
     * Backup clone data to a ZIP file
     * Creates an archive of the clone's virtual data and external storage
     */
    fun backupClone(config: CloneConfig, destination: File): Boolean {
        return try {
            // Ensure destination directory exists
            destination.parentFile?.mkdirs()

            // Create ZIP output stream
            val zipOutputStream = java.util.zip.ZipOutputStream(destination.outputStream)

            try {
                // Backup virtual data directory
                val dataDir = VFileSystem.getVirtualDataDir(config.packageName, config.userId)
                backupDirectory(zipOutputStream, dataDir, "${BACKUP_ZIP_PREFIX}data/${config.packageName}/${config.userId}/")

                // Backup virtual external directory
                val externalBase = "/sdcard/Android/data/${VirtualEngine.getInstance().hostPackageName}/virtual/sdcard"
                val externalDir = File(externalBase, "user/${config.userId}/${config.packageName}")
                if (externalDir.exists()) {
                    backupDirectory(zipOutputStream, externalDir, "${BACKUP_ZIP_PREFIX}external/${config.packageName}/${config.userId}/")
                }

                Log.i(TAG, "Backup created for clone: ${config.displayName} at ${destination.absolutePath}")
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to create backup for ${config.displayName}", e)
                false
            } finally {
                zipOutputStream.close()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start backup for ${config.displayName}", e)
            false
        }
    }

    private fun backupDirectory(zipOutputStream: java.util.zip.ZipOutputStream, sourceDir: File, zipPath: String) {
        if (!sourceDir.exists()) return

        // Add directory entry
        zipOutputStream.putNextEntry(java.util.zip.ZipEntry(zipPath))
        zipOutputStream.closeEntry()

        // Add all files in the directory
        sourceDir.listFiles()?.forEach { file ->
            val entryPath = "${zipPath}${file.name}"
            zipOutputStream.putNextEntry(java.util.zip.ZipEntry(entryPath))
            if (file.isDirectory) {
                zipOutputStream.closeEntry()
                backupDirectory(zipOutputStream, file, "${zipPath}${file.name}/")
            } else {
                file.inputStream().use { input ->
                    input.copyTo(zipOutputStream)
                }
                zipOutputStream.closeEntry()
            }
        }
    }

    /**
     * Restore clone data from a ZIP backup
     * Extracts the archive to the clone's virtual storage locations
     */
    fun restoreClone(config: CloneConfig, source: File): Boolean {
        return try {
            // Create temporary extraction directory
            val context = android.app.ApplicationProvider.getApplicationContext()
            val tempDir = File(context.cacheDir, "restore_tmp_${config.id}")
            tempDir.deleteRecursively()
            tempDir.mkdirs()

            // Extract ZIP to temp directory
            java.util.zip.ZipFile(source).forEach { entry ->
                val entryPath = entry.name
                val outputFile = File(tempDir, entryPath)
                outputFile.parentFile?.mkdirs()

                if (entry.isDirectory) {
                    outputFile.mkdirs()
                } else {
                    outputFile.parentFile?.mkdirs()
                    outputFile.outputStream().use { outputStream ->
                        val inputStream = entry.openInputStream()
                        inputStream.copyTo(outputStream)
                    }
                }
            }

            // Restore data directory
            val dataDir = VFileSystem.getVirtualDataDir(config.packageName, config.userId)
            tempDir.listFiles()?.filter { it.name.startsWith("data") }?.forEach { dataBackup ->
                val relativePath = dataBackup.name.substringAfter("data/")
                val target = File(dataDir, relativePath)
                target.parentFile?.mkdirs()
                dataBackup.renameTo(target)
            }

            // Restore external directory
            val externalBase = "/sdcard/Android/data/${VirtualEngine.getInstance().hostPackageName}/virtual/sdcard"
            val externalDir = File(externalBase, "user/${config.userId}/${config.packageName}")
            tempDir.listFiles()?.filter { it.name.startsWith("external") }?.forEach { externalBackup ->
                val relativePath = externalBackup.name.substringAfter("external/")
                val target = File(externalDir, relativePath)
                target.parentFile?.mkdirs()
                externalBackup.renameTo(target)
            }

            // Clean up temp directory
            tempDir.deleteRecursively()

            Log.i(TAG, "Restore completed for clone: ${config.displayName}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to restore clone: ${config.displayName}", e)
            // Clean up temp directory on failure
            val tempDir = File(android.app.ApplicationProvider.getApplicationContext().cacheDir, "restore_tmp_${config.id}")
            tempDir.deleteRecursively()
            false
        }
    }

    /**
     * Generate backup filename
     */
    fun generateBackupFileName(config: CloneConfig): String {
        val date = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.getDefault()).format(java.util.Date())
        return "${BACKUP_ZIP_PREFIX}${config.packageName}_u${config.userId}_${date}.zip"
    }
}