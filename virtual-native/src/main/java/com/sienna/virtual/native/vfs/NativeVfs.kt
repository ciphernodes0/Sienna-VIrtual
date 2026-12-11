package com.sienna.virtual.native.vfs

import android.content.Context
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import java.nio.ByteBuffer

/**
 * JNI Wrapper for Native Virtual File System
 * Provides Kotlin interface to native path redirection
 */
object NativeVfs {

    private const val TAG = "NativeVfs"

    // Native library names
    private const val LIB_HOOK = VirtualConstants.NATIVE_LIB_HOOK
    private const val LIB_VFS = VirtualConstants.NATIVE_LIB_VFS

    init {
        try {
            System.loadLibrary(LIB_HOOK)
            Log.d(TAG, "Loaded native library: $LIB_HOOK")
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "Failed to load native library: $LIB_HOOK", e)
        }
        try {
            System.loadLibrary(LIB_VFS)
            Log.d(TAG, "Loaded native library: $LIB_VFS")
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "Failed to load native library: $LIB_VFS", e)
        }
    }

    // Native method declarations
    @Suppress("UNUSED_PARAMETER")
    private external fun nativeInit(): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeSetRoots(
        virtualDataBase: String,
        virtualExternalBase: String,
        hostPackageName: String,
        targetPackageName: String,
        userId: Int
    )

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeRedirectPath(
        originalPath: String,
        buffer: ByteBuffer,
        bufferSize: Int
    ): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeIsInitialized(): Boolean

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeResolveDataPath(
        originalPath: String,
        buffer: ByteBuffer,
        bufferSize: Int
    ): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeResolveExternalPath(
        originalPath: String,
        buffer: ByteBuffer,
        bufferSize: Int
    ): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeGetVirtualDataDir(
        packageName: String,
        userId: Int,
        buffer: ByteBuffer,
        bufferSize: Int
    ): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeGetVirtualExternalDir(
        packageName: String,
        userId: Int,
        buffer: ByteBuffer,
        bufferSize: Int
    ): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeCleanup(
        packageName: String,
        userId: Int
    ): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeResolveNativeLibPath(
        originalPath: String,
        buffer: ByteBuffer,
        bufferSize: Int
    ): Int

    // Public API

    /**
     * Initialize VFS with virtualization root paths
     */
    fun setRoots(
        virtualDataBase: String,
        virtualExternalBase: String,
        hostPackageName: String,
        targetPackageName: String,
        userId: Int
    ) {
        nativeSetRoots(virtualDataBase, virtualExternalBase, hostPackageName, targetPackageName, userId)
    }

    /**
     * Redirect a path to its virtualized equivalent
     * @return Pair<Boolean, String> - (wasRedirected, redirectedPath)
     */
    fun redirectPath(originalPath: String): Pair<Boolean, String> {
        val buffer = ByteBuffer.allocateDirect(4096)
        val result = nativeRedirectPath(originalPath, buffer, buffer.capacity())

        if (result == 0) {
            // Redirected
            val redirectedPath = decodeBuffer(buffer)
            return Pair(true, redirectedPath)
        } else if (result == 1) {
            // Not redirected (passthrough)
            return Pair(false, originalPath)
        } else {
            // Error
            Log.w(TAG, "Path redirection failed for: $originalPath (code: $result)")
            return Pair(false, originalPath)
        }
    }

    /**
     * Check if VFS is initialized
     */
    fun isInitialized(): Boolean {
        return nativeIsInitialized()
    }

    /**
     * Initialize VFS (called once before setRoots)
     */
    fun init(): Boolean {
        return nativeInit() == 0
    }

    /**
     * Resolve a data path to its virtualized equivalent
     */
    fun resolveDataPath(originalPath: String): Pair<Boolean, String> {
        val buffer = ByteBuffer.allocateDirect(4096)
        val result = nativeResolveDataPath(originalPath, buffer, buffer.capacity())

        if (result == 0) {
            val redirectedPath = decodeBuffer(buffer)
            return Pair(true, redirectedPath)
        } else if (result == 1) {
            return Pair(false, originalPath)
        } else {
            Log.w(TAG, "Data path resolution failed for: $originalPath (code: $result)")
            return Pair(false, originalPath)
        }
    }

    /**
     * Resolve an external storage path to its virtualized equivalent
     */
    fun resolveExternalPath(originalPath: String): Pair<Boolean, String> {
        val buffer = ByteBuffer.allocateDirect(4096)
        val result = nativeResolveExternalPath(originalPath, buffer, buffer.capacity())

        if (result == 0) {
            val redirectedPath = decodeBuffer(buffer)
            return Pair(true, redirectedPath)
        } else if (result == 1) {
            return Pair(false, originalPath)
        } else {
            Log.w(TAG, "External path resolution failed for: $originalPath (code: $result)")
            return Pair(false, originalPath)
        }
    }

    /**
     * Get virtual data directory for a package
     */
    fun getVirtualDataDir(packageName: String, userId: Int): String? {
        val buffer = ByteBuffer.allocateDirect(4096)
        val result = nativeGetVirtualDataDir(packageName, userId, buffer, buffer.capacity())

        if (result == 0) {
            return decodeBuffer(buffer)
        }
        return null
    }

    /**
     * Get virtual external directory for a package
     */
    fun getVirtualExternalDir(packageName: String, userId: Int): String? {
        val buffer = ByteBuffer.allocateDirect(4096)
        val result = nativeGetVirtualExternalDir(packageName, userId, buffer, buffer.capacity())

        if (result == 0) {
            return decodeBuffer(buffer)
        }
        return null
    }

    /**
     * Cleanup virtual storage for a package
     */
    fun cleanup(packageName: String, userId: Int): Boolean {
        return nativeCleanup(packageName, userId) == 0
    }

    /**
     * Resolve a native library path to its virtualized equivalent
     */
    fun resolveNativeLibPath(originalPath: String): Pair<Boolean, String> {
        val buffer = ByteBuffer.allocateDirect(4096)
        val result = nativeResolveNativeLibPath(originalPath, buffer, buffer.capacity())

        if (result == 0) {
            val redirectedPath = decodeBuffer(buffer)
            return Pair(true, redirectedPath)
        } else if (result == 1) {
            return Pair(false, originalPath)
        } else {
            Log.w(TAG, "Native lib path resolution failed for: $originalPath (code: $result)")
            return Pair(false, originalPath)
        }
    }

    private fun decodeBuffer(buffer: ByteBuffer): String {
        buffer.flip()
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        // Find null terminator
        val nullIndex = bytes.indexOfFirst { it == 0 }
        return if (nullIndex >= 0) String(bytes, 0, nullIndex) else String(bytes)
    }
}

/**
 * Callback interface for native VFS events
 */
class VfsCallback {

    companion object {
        @JvmStatic
        fun onPathRedirected(original: String, redirected: String) {
            Log.d("VfsCallback", "Path redirected: $original -> $redirected")
            // Can be used for debugging or monitoring
        }
    }
}