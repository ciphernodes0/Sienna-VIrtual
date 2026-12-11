package com.sienna.virtual.native.hook

import android.content.Context
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants

/**
 * JNI Wrapper for Native PLT Hooking
 * Provides Kotlin interface to native hook functions
 */
object NativeHook {

    private const val TAG = "NativeHook"

    // Native library name
    private const val LIB_NAME = VirtualConstants.NATIVE_LIB_HOOK

    init {
        try {
            System.loadLibrary(LIB_NAME)
            Log.d(TAG, "Loaded native library: $LIB_NAME")
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "Failed to load native library: $LIB_NAME", e)
        }
    }

    // Native method declarations
    @Suppress("UNUSED_PARAMETER")
    private external fun nativeInit(classLoader: ClassLoader): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeHookSymbol(
        libraryName: String,
        symbolName: String,
        replacementAddr: Long,
        originalOut: LongArray
    ): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeUnhookSymbol(libraryName: String, symbolName: String): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeInstallFileHooks(): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeUninstallFileHooks(): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeInstallBinderHooks(): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeHookService(serviceName: String, hookCallback: Long): Int

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeUnhookService(serviceName: String): Int

    // Spoofed values
    @Suppress("UNUSED_PARAMETER")
    private external fun nativeSetSpoofedImei(imei: String): Unit

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeSetSpoofedImsi(imsi: String): Unit

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeSetSpoofedDeviceId(deviceId: String): Unit

    @Suppress("UNUSED_PARAMETER")
    private external fun nativeSetFakeLocation(lat: Double, lon: Double, alt: Double, acc: Float): Unit

    // Public API

    /**
     * Initialize the native hooking system
     */
    fun init(context: Context): Boolean {
        return try {
            val result = nativeInit(context.classLoader)
            result == 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize native hooks", e)
            false
        }
    }

    /**
     * Install file operation hooks (open, openat, stat, etc.)
     */
    fun installFileHooks(): Boolean {
        return try {
            val result = nativeInstallFileHooks()
            result == 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to install file hooks", e)
            false
        }
    }

    /**
     * Uninstall file operation hooks
     */
    fun uninstallFileHooks(): Boolean {
        return try {
            val result = nativeUninstallFileHooks()
            result == 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to uninstall file hooks", e)
            false
        }
    }

    /**
     * Hook a specific symbol in a library
     */
    fun hookSymbol(
        libraryName: String,
        symbolName: String,
        replacement: Long,
        originalOut: LongArray
    ): Boolean {
        return try {
            val result = nativeHookSymbol(libraryName, symbolName, replacement, originalOut)
            result == 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to hook $libraryName::$symbolName", e)
            false
        }
    }

    /**
     * Unhook a previously hooked symbol
     */
    fun unhookSymbol(libraryName: String, symbolName: String): Boolean {
        return try {
            val result = nativeUnhookSymbol(libraryName, symbolName)
            result == 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unhook $libraryName::$symbolName", e)
            false
        }
    }

    /**
     * Install binder IPC hooks
     */
    fun installBinderHooks(): Boolean {
        return try {
            val result = nativeInstallBinderHooks()
            result == 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to install binder hooks", e)
            false
        }
    }

    /**
     * Hook a specific binder service
     */
    fun hookService(serviceName: String, hookCallback: Long): Boolean {
        return try {
            val result = nativeHookService(serviceName, hookCallback)
            result == 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to hook service $serviceName", e)
            false
        }
    }

    /**
     * Unhook a binder service
     */
    fun unhookService(serviceName: String): Boolean {
        return try {
            val result = nativeUnhookService(serviceName)
            result == 0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to unhook service $serviceName", e)
            false
        }
    }

    /**
     * Set spoofed IMEI for device ID spoofing
     */
    fun setSpoofedImei(imei: String) {
        nativeSetSpoofedImei(imei)
    }

    /**
     * Set spoofed IMSI for subscriber ID spoofing
     */
    fun setSpoofedImsi(imsi: String) {
        nativeSetSpoofedImsi(imsi)
    }

    /**
     * Set spoofed device ID (Android ID)
     */
    fun setSpoofedDeviceId(deviceId: String) {
        nativeSetSpoofedDeviceId(deviceId)
    }

    /**
     * Set fake GPS location
     */
    fun setFakeLocation(latitude: Double, longitude: Double, altitude: Double, accuracy: Float) {
        nativeSetFakeLocation(latitude, longitude, altitude, accuracy)
    }
}