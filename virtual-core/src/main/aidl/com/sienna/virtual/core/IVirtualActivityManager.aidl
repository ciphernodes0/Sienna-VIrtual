// IVirtualActivityManager.aidl
// Interface for the virtual activity manager service running in server process

package com.sienna.virtual.core;

import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.content.ComponentName;
import com.sienna.virtual.common.model.CloneConfig;
import com.sienna.virtual.common.model.ProcessRecord;

/**
 * Interface for the Virtual Activity Manager Service
 * Runs in the server process and manages virtualized component lifecycle
 */
interface IVirtualActivityManager {

    /**
     * Start an activity in a virtual process
     */
    ComponentName startActivity(Context caller, Intent intent, Bundle options);

    /**
     * Start a service in a virtual process
     */
    ComponentName startService(Context caller, Intent intent);

    /**
     * Stop a service in a virtual process
     */
    boolean stopService(Context caller, Intent intent);

    /**
     * Bind to a service in a virtual process
     */
    boolean bindService(Context caller, Intent intent, ServiceConnection conn, int flags);

    /**
     * Unbind from a service
     */
    void unbindService(Context caller, ServiceConnection conn);

    /**
     * Send broadcast in virtual environment
     */
    void sendBroadcast(Context caller, Intent intent, String permission);

    /**
     * Register broadcast receiver in virtual environment
     */
    Intent registerReceiver(Context caller, android.content.BroadcastReceiver receiver, Intent filter, String permission, Handler scheduler);

    /**
     * Unregister broadcast receiver
     */
    void unregisterReceiver(Context caller, android.content.BroadcastReceiver receiver);

    /**
     * Stop a virtual process
     */
    void stopProcess(String processName);

    /**
     * Start main activity for a clone
     */
    void startMainActivity(String configId);

    /**
     * Launch a specific activity for a clone
     */
    void launchActivity(String configId, Intent intent);

    /**
     * Get process record for a clone
     */
    ProcessRecord getProcessRecord(String configId);
}