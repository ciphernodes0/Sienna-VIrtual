// IVirtualIpc.aidl
// Cross-clone IPC interface for Sienna Virtual
// Enables Binder-based communication between virtualized processes

package com.sienna.virtual.core;

import com.sienna.virtual.common.model.CloneConfig;
import com.sienna.virtual.common.model.ProcessRecord;
import android.os.Parcel;
import android.os.Parcelable;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;

/**
 * Interface for cross-clone IPC communication.
 * Allows virtualized processes to communicate with each other and the host.
 */
interface IVirtualIpc {

    /**
     * Send a broadcast to a target clone
     */
    void sendCrossCloneBroadcast(String sourceCloneId, String targetCloneId, Intent intent);

    /**
     * Route an Intent to a target clone for execution
     */
    boolean routeIntentToClone(String sourceCloneId, String targetCloneId, Intent intent);

    /**
     * Get the list of active clones
     */
    List<CloneConfig> getActiveClones();

    /**
     * Get process record for a specific clone
     */
    ProcessRecord getProcessRecord(String cloneId);

    /**
     * Register a Binder service for cross-clone access
     */
    void registerCrossCloneService(String serviceName, IBinder binder, String cloneId);

    /**
     * Get a registered Binder service from another clone
     */
    IBinder getCrossCloneService(String serviceName, String targetCloneId);

    /**
     * Send a synchronous Binder call to another clone
     */
    Bundle sendSyncCall(String sourceCloneId, String targetCloneId, String serviceName, int code, Bundle data);

    /**
     * Notify that a clone has started
     */
    void onCloneStarted(String cloneId);

    /**
     * Notify that a clone has stopped
     */
    void onCloneStopped(String cloneId);

    /**
     * Request a virtual environment resource (e.g., file descriptor, shared memory)
     */
    Bundle requestVirtualResource(String cloneId, String resourceType, Bundle params);

    /**
     * Ping to check if the IPC service is alive
     */
    boolean ping();

    /**
     * Get virtual environment info for debugging
     */
    Bundle getVirtualEnvironmentInfo(String cloneId);
}

/**
 * Parcelable wrapper for CloneConfig (defined in common module)
 */
parcelable CloneConfig;

/**
 * Parcelable wrapper for ProcessRecord
 */
parcelable ProcessRecord;