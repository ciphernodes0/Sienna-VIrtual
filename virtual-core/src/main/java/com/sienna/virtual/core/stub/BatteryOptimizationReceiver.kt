package com.sienna.virtual.core.stub

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.sienna.virtual.core.VirtualEngine

/**
 * Battery Optimization Receiver
 * Handles battery optimization exemption requests and power state changes
 * Ensures virtual engine stays running in background
 */
class BatteryOptimizationReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BatteryOptimizationReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d(TAG, "Received broadcast: $action")

        when (action) {
            "android.os.action.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" -> {
                handleBatteryOptimizationRequest(context)
            }
            "android.intent.action.ACTION_POWER_CONNECTED" -> {
                handlePowerConnected(context)
            }
            "android.intent.action.ACTION_POWER_DISCONNECTED" -> {
                handlePowerDisconnected(context)
            }
        }
    }

    private fun handleBatteryOptimizationRequest(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val packageName = context.packageName

            if (!powerManager.isIgnoringBatteryOptimizations(packageName)) {
                Log.w(TAG, "Battery optimization not granted for $packageName")
                // The user will be prompted by the system dialog
            } else {
                Log.i(TAG, "Battery optimization already granted for $packageName")
            }
        }
    }

    private fun handlePowerConnected(context: Context) {
        Log.i(TAG, "Power connected - starting virtual engine if needed")
        // Ensure virtual engine is running when power is connected
        VirtualEngine.initialize(context)
    }

    private fun handlePowerDisconnected(context: Context) {
        Log.i(TAG, "Power disconnected - ensuring background execution")
        // Ensure background services continue running
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            val packageName = context.packageName

            if (powerManager.isIgnoringBatteryOptimizations(packageName)) {
                Log.d(TAG, "Battery optimization exemption active, engine will continue running")
            } else {
                Log.w(TAG, "Battery optimization NOT granted, engine may be restricted")
            }
        }
    }
}