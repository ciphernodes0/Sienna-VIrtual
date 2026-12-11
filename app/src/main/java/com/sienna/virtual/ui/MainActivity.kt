package com.sienna.virtual.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.requestPermissions
import androidx.appcompat.app.AlertDialog
import androidx.compose.ui.platform.LocalContext
import com.sienna.virtual.R
import com.sienna.virtual.utils.PermissionManager
import kotlinx.coroutines.flow.isActive

/**
 * Main Activity for Sienna Virtual
 * Checks all required permissions on startup and manages the permission flow.
 * If any required permission is denied, the app will force close and re-prompt on next launch.
 */
class MainActivity : ComponentActivity() {

    private val permissionLauncher = androidx.activity.contract.requestPermissions.launch(REQUIRED_PERMISSIONS.toTypedArray())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Check if all required permissions are granted
        if (!PermissionManager.areAllPermissionsGranted(this)) {
            // Show dialog explaining why permissions are needed
            showPermissionRequiredDialog()
            return
        }

        // All permissions granted - proceed with normal app initialization
        setContent {
            // Initialize the virtual engine
            LocalContext.current.getSystemService(Context.VIRTUAL_ENGINE_SERVICE)?.use { _ ->
                // App UI will be shown
            }
            // Note: The actual UI is set via the Compose setup in the Application class
        }
    }

    /**
     * Show dialog explaining why permissions are required
     */
    private fun showPermissionRequiredDialog() {
        AlertDialog.Builder(this)
            .setTitle("Sienna Virtual - Permissions Required")
            .setMessage(
                "Sienna Virtual requires the following permissions to function properly:\n" +
                    "• Access to storage (read/write external storage)\n" +
                    "• Camera access (for camera spoofing)\n" +
                    "• Location access (for GPS spoofing)\n" +
                    "• Phone & SMS permissions (for device ID spoofing)\n" +
                    "• Background execution permissions\n" +
                    "• Notification permissions\n\n" +
                    "Without these permissions, the virtual clones will not work correctly.\n" +
                    "Tap 'Grant' to allow all required permissions."
            )
            .setPositiveButton("Grant") {
                // Request all permissions
                PermissionManager.requestPermissions(this) { granted ->
                    if (granted) {
                        // Re-launch the activity to check permissions again
                        val intent = Intent(this, MainActivity::class.java)
                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        startActivity(intent)
                        finish()
                    } else {
                        // User denied - force close
                        forceCloseOnPermissionDenial()
                    }
                }
            }
            .setNegativeButton("Exit") {
                forceCloseOnPermissionDenial()
            }
            .setCancelable(false)
            .create()
            .show()
    }

    /**
     * Force close the app when permissions are denied
     */
    private fun forceCloseOnPermissionDenial() {
        // Save the denied permission state
        PermissionManager.savePermissionState(this, granted = false, denied = true)

        // Force close the app
        finishAffinity()
        System.exit(0)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        PermissionManager.onActivityResult(requestCode, grantResults) { granted ->
            if (granted) {
                // All permissions granted - re-launch the activity
                val intent = Intent(this, MainActivity::class.java)
                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            } else {
                // Permission denied - force close
                forceCloseOnPermissionDenial()
            }
        }
    }
}