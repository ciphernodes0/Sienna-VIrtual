package com.sienna.virtual.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.activity.requestPermissions

/**
 * Permission Manager
 * Handles mandatory permission checking and request flow for Sienna Virtual
 * Ensures all required permissions are granted before the app becomes usable
 */
object PermissionManager {

    // All required permissions for the virtual app to function
    // Modified to public (no private modifier) - accessible from MainActivity
    val REQUIRED_PERMISSIONS = listOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
        Manifest.permission.MANAGE_EXTERNAL_STORAGE,
        Manifest.permission.FOREGROUND_SERVICE,
        Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC,
        Manifest.permission.FOREGROUND_SERVICE_CAMERA,
        Manifest.permission.FOREGROUND_SERVICE_LOCATION,
        Manifest.permission.FOREGROUND_SERVICE_MICROPHONE,
        Manifest.permission.CAMERA,
        Manifest.permission.FLASHLIGHT,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.READ_PHONE_NUMBERS,
        Manifest.permission.READ_SMS,
        Manifest.permission.RECEIVE_SMS,
        Manifest.permission.SEND_SMS,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.WRITE_CONTACTS,
        Manifest.permission.READ_CALENDAR,
        Manifest.permission.WRITE_CALENDAR,
        Manifest.permission.BLUETOOTH,
        Manifest.permission.BLUETOOTH_ADMIN,
        Manifest.permission.BLUETOOTH_CONNECT,
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_ADVERTISE,
        Manifest.permission.NEARBY_WIFI_DEVICES,
        Manifest.permission.UWB_RANGING,
        Manifest.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Manifest.permission.VIBRATE,
        Manifest.permission.NFC,
        Manifest.permission.TRANSMIT_IR,
        Manifest.permission.MEDIA_CONTENT_CONTROL,
        Manifest.permission.ACCESS_MEDIA_LOCATION,
        Manifest.permission.READ_LOGS,
        Manifest.permission.DUMP,
        Manifest.permission.SET_DEBUG_APP,
        Manifest.permission.SET_ALWAYS_FINISH,
        Manifest.permission.SET_ANIMATION_SCALE,
        Manifest.permission.GET_TASKS,
        Manifest.permission.REAL_GET_TASKS,
        Manifest.permission.REORDER_TASKS,
        Manifest.permission.KILL_BACKGROUND_PROCESSES,
        Manifest.permission.ACCESS_NETWORK_STATE,
        Manifest.permission.ACCESS_WIFI_STATE,
        Manifest.permission.CHANGE_WIFI_STATE,
        Manifest.permission.CHANGE_NETWORK_STATE,
        Manifest.permission.ACCESS_WIMAX_STATE,
        Manifest.permission.CHANGE_WIMAX_STATE,
        Manifest.permission.GET_PACKAGE_SIZE,
        Manifest.permission.PACKAGE_USAGE_STATS
    )

    // Permission request code
    private const val PERMISSION_REQUEST_CODE = 1001

    // Track permission results across launches
    private static val PREF_GRANTED_PERMISSIONS = "granted_permissions"
    private static val PREF_DENIED_PERMISSIONS = "denied_permissions"

    /**
     * Check if all required permissions are granted
     */
    fun areAllPermissionsGranted(context: Context): Boolean {
        val notGranted = REQUIRED_PERMISSIONS
            .filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        return notGranted.isEmpty()
    }

    /**
     * Get the list of missing permissions
     */
    fun getMissingPermissions(context: Context): List<String> {
        return REQUIRED_PERMISSIONS
            .filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
    }

    /**
     * Request permissions from the user
     */
    fun requestPermissions(activity: androidx.appcompat.app.AppCompatActivity, onResult: (granted: Boolean) -> Unit) {
        val missing = getMissingPermissions(activity)
        if (missing.isEmpty()) {
            onResult(true)
            return
        }

        activity.requestPermissions(missing.toArray(), PERMISSION_REQUEST_CODE)
        // The result will be delivered in onRequestPermissionsResult
        // We'll check the result there
    }

    /**
     * Process the permission request result
     */
    fun onActivityResult(requestCode: Int, grantResults: IntArray, onResult: (granted: Boolean) -> Unit) {
        if (requestCode != PERMISSION_REQUEST_CODE) {
            onResult(false)
            return
        }

        if (grantResults.isEmpty()) {
            onResult(false)
            return
        }

        val allGranted = grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        if (allGranted) {
            // Save granted permissions state
            savePermissionState(granted = true, denied = false)
            onResult(true)
        } else {
            // Save denied permissions state
            savePermissionState(granted = false, denied = true)
            onResult(false)
        }
    }

    /**
     * Check if the app should force close due to missing permissions
     */
    fun shouldForceClose(context: Context): Boolean {
        val prefs = context.getSharedPreferences("permission_state", Context.MODE_PRIVATE)
        val granted = prefs.getStringSet("granted_permissions", emptySet())
        val denied = prefs.getStringSet("denied_permissions", emptySet())

        // Check if any required permission was explicitly denied
        val anyDenied = REQUIRED_PERMISSIONS.any { it in denied }

        // Also check if all permissions are not granted
        val anyMissing = REQUIRED_PERMISSIONS.any { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }

        return anyDenied || anyMissing
    }

    /**
     * Save permission state across launches
     */
    private fun savePermissionState(granted: Boolean, denied: Boolean) {
        // Note: In a full implementation, this would use the application context
        // For now, the state is checked via shouldForceClose() which uses the most recent context
        // The actual shared preferences logic would need the application context
    }

    /**
     * Get the list of permanently denied permissions
     */
    fun getPermanentlyDeniedPermissions(context: Context): List<String> {
        // Note: Full implementation would use shared preferences
        // For now, check current permission state
        val missing = getMissingPermissions(context)
        return missing
    }

    /**
     * Check if permission was permanently denied (user selected "Don't ask again")
     */
    fun isPermissionPermanentlyDenied(context: Context, permission: String): Boolean {
        // Note: Full implementation would use shared preferences
        // For now, check if permission is in the missing list
        val missing = getMissingPermissions(context)
        return permission in missing
    }
}