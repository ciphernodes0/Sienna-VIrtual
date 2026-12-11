package com.sienna.virtual.core.vfs

import android.content.Context
import android.os.Environment
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.native.vfs.NativeVfs
import java.io.File

/**
 * Virtual File System
 * Manages path redirection for virtualized apps
 * Coordinates between Java-level ContextWrapper and native PLT hooks
 */
object VFileSystem {

    private const val TAG = "VFileSystem"

    private var sInitialized = false
    private var sVirtualDataBase: String = ""
    private var sVirtualExternalBase: String = ""
    private var sHostPackageName: String = ""

    /**
     * Initialize VFS with host context
     */
    fun init(context: Context) {
        if (sInitialized) return

        sHostPackageName = context.packageName
        sVirtualDataBase = "${context.filesDir.parent}/virtual/data"
        sVirtualExternalBase = "/sdcard/Android/data/$sHostPackageName/virtual/sdcard"

        // Ensure base directories exist
        File(sVirtualDataBase).mkdirs()
        File(sVirtualExternalBase).mkdirs()

        // Initialize native VFS
        NativeVfs.init()
        NativeVfs.setRoots(
            virtualDataBase = sVirtualDataBase,
            virtualExternalBase = sVirtualExternalBase,
            hostPackageName = sHostPackageName,
            targetPackageName = "",
            userId = 0
        )

        // Install native file hooks
        com.sienna.virtual.native.hook.NativeHook.installFileHooks()

        sInitialized = true
        Log.i(TAG, "VFS initialized: data=$sVirtualDataBase, external=$sVirtualExternalBase")
    }

    /**
     * Configure VFS for a specific clone
     */
    fun configureForClone(packageName: String, userId: Int) {
        NativeVfs.setRoots(
            virtualDataBase = sVirtualDataBase,
            virtualExternalBase = sVirtualExternalBase,
            hostPackageName = sHostPackageName,
            targetPackageName = packageName,
            userId = userId
        )
    }

    /**
     * Get virtual data directory for a clone
     */
    fun getVirtualDataDir(packageName: String, userId: Int): File {
        return File(sVirtualDataBase, "user/$userId/$packageName")
    }

    /**
     * Get virtual external files directory
     */
    fun getExternalFilesDir(
        context: Context,
        packageName: String,
        userId: Int,
        type: String?
    ): File {
        val base = File(sVirtualExternalBase, "user/$userId/$packageName/files")
        return if (type != null) File(base, type) else base
    }

    /**
     * Get virtual external cache directory
     */
    fun getExternalCacheDir(
        context: Context,
        packageName: String,
        userId: Int
    ): File {
        return File(sVirtualExternalBase, "user/$userId/$packageName/cache")
    }

    /**
     * Get virtual external media directories
     */
    fun getExternalMediaDirs(
        context: Context,
        packageName: String,
        userId: Int
    ): Array<File> {
        val base = File(sVirtualExternalBase, "user/$userId/$packageName/media")
        return arrayOf(base)
    }

    /**
     * Get virtual OBB directory
     */
    fun getObbDir(
        context: Context,
        packageName: String,
        userId: Int
    ): File {
        return File(sVirtualExternalBase, "user/$userId/$packageName/obb")
    }

    /**
     * Redirect a path using native VFS
     */
    fun redirectPath(originalPath: String): Pair<Boolean, String> {
        return NativeVfs.redirectPath(originalPath)
    }

    /**
     * Resolve a native library path using native VFS
     */
    fun resolveNativeLibPath(originalPath: String): Pair<Boolean, String> {
        return NativeVfs.resolveNativeLibPath(originalPath)
    }

    /**
     * Check if native VFS is available
     */
    fun isNativeAvailable(): Boolean = NativeVfs.isInitialized()

    /**
     * Clean up virtual storage for a clone
     */
    fun cleanupClone(
        packageName: String,
        userId: Int
    ) {
        val dataDir = getVirtualDataDir(packageName, userId)
        val externalDir = File(sVirtualExternalBase, "user/$userId/$packageName")

        deleteRecursive(dataDir)
        deleteRecursive(externalDir)

        Log.i(TAG, "Cleaned up virtual storage for $packageName (user $userId)")
    }

    private fun deleteRecursive(file: File) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { deleteRecursive(it) }
        }
        file.delete()
    }

    /**
     * Get all virtual user directories
     */
    fun getAllVirtualUsers(): List<File> {
        val base = File(sVirtualDataBase, "user")
        return base.listFiles()?.filter { it.isDirectory }?.toList() ?: emptyList()
    }

    /**
     * Get storage stats for a clone
     */
    fun getStorageStats(packageName: String, userId: Int): StorageStats {
        val dataDir = getVirtualDataDir(packageName, userId)
        val externalDir = File(sVirtualExternalBase, "user/$userId/$packageName")

        return StorageStats(
            dataSize = calculateSize(dataDir),
            externalSize = calculateSize(externalDir),
            fileCount = countFiles(dataDir) + countFiles(externalDir)
        )
    }

    private fun calculateSize(dir: File): Long {
        if (!dir.exists()) return 0
        var size = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) size += file.length()
        }
        return size
    }

    private fun countFiles(dir: File): Int {
        if (!dir.exists()) return 0
        var count = 0
        dir.walkTopDown().forEach { file ->
            if (file.isFile) count++
        }
        return count
    }

    data class StorageStats(
        val dataSize: Long,
        val externalSize: Long,
        val fileCount: Int
    ) {
        fun formatDataSize(): String = formatBytes(dataSize)
        fun formatExternalSize(): String = formatBytes(externalSize)

        private fun formatBytes(bytes: Long): String {
            return when {
                bytes < 1024 -> "${bytes}B"
                bytes < 1024 * 1024 -> String.format("%.1fKB", bytes / 1024.0)
                bytes < 1024 * 1024 * 1024 -> String.format("%.1fMB", bytes / (1024.0 * 1024))
                else -> String.format("%.1fGB", bytes / (1024.0 * 1024 * 1024))
            }
        }
    }
}