package com.sienna.virtual.core.service;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.RemoteException;
import android.util.Log;

import com.sienna.virtual.common.model.CloneConfig;
import com.sienna.virtual.common.model.ProcessRecord;
import com.sienna.virtual.core.IVirtualIpc;
import com.sienna.virtual.core.VirtualEngine;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Virtual IPC Service
 * Implements the IVirtualIpc AIDL interface for cross-clone communication
 * Runs in the host process to manage IPC between virtualized clones
 */
public class VirtualIpcService extends Service {

    private static final String TAG = "VirtualIpcService";

    // Cross-clone service registry
    private final ConcurrentHashMap<String, ConcurrentHashMap<String, IBinder>> crossCloneServices = new ConcurrentHashMap<>();

    // Active clone listeners
    private final ConcurrentHashMap<String, IBinder> cloneCallbacks = new ConcurrentHashMap<>();

    private final IBinder binder = new VirtualIpcBinder();

    @Override
    public IBinder onBind(Intent intent) {
        Log.d(TAG, "onBind: " + intent);
        return binder;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Log.i(TAG, "VirtualIpcService created");
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.i(TAG, "VirtualIpcService destroyed");
        crossCloneServices.clear();
        cloneCallbacks.clear();
    }

    /**
     * Implementation of IVirtualIpc AIDL interface
     */
    private class VirtualIpcBinder extends IVirtualIpc.Stub {

        @Override
        public void sendCrossCloneBroadcast(String sourceCloneId, String targetCloneId, Intent intent) throws RemoteException {
            Log.d(TAG, "sendCrossCloneBroadcast: " + sourceCloneId + " -> " + targetCloneId);

            VirtualEngine engine = VirtualEngine.getInstance();
            if (engine == null) {
                Log.w(TAG, "VirtualEngine not initialized");
                return;
            }

            CloneConfig targetConfig = engine.getClone(targetCloneId);
            if (targetConfig == null) {
                Log.w(TAG, "Target clone not found: " + targetCloneId);
                return;
            }

            Intent broadcastIntent = new Intent(intent);
            broadcastIntent.putExtra("SOURCE_CLONE_ID", sourceCloneId);
            broadcastIntent.putExtra("TARGET_CLONE_ID", targetCloneId);
            broadcastIntent.setPackage(getPackageName());

            // Send broadcast to target clone's process
            sendBroadcast(broadcastIntent);
        }

        @Override
        public boolean routeIntentToClone(String sourceCloneId, String targetCloneId, Intent intent) throws RemoteException {
            Log.d(TAG, "routeIntentToClone: " + sourceCloneId + " -> " + targetCloneId);

            VirtualEngine engine = VirtualEngine.getInstance();
            if (engine == null) return false;

            CloneConfig targetConfig = engine.getClone(targetCloneId);
            if (targetConfig == null) {
                Log.w(TAG, "Target clone not found: " + targetCloneId);
                return false;
            }

            // Configure VFS for target clone
            com.sienna.virtual.native.vfs.NativeVfs.setRoots(
                getFilesDir().getParent() + "/virtual/data",
                "/sdcard/Android/data/" + getPackageName() + "/virtual/sdcard",
                getPackageName(),
                targetConfig.packageName,
                targetConfig.userId
            );

            // Start the activity in virtual process
            return com.sienna.virtual.core.service.VActivityManager.startActivityInVirtualProcess(targetConfig, intent) != null;
        }

        @Override
        public List<CloneConfig> getActiveClones() throws RemoteException {
            VirtualEngine engine = VirtualEngine.getInstance();
            if (engine == null) return new ArrayList<>();
            return new ArrayList<>(engine.getAllClones());
        }

        @Override
        public ProcessRecord getProcessRecord(String cloneId) throws RemoteException {
            VirtualEngine engine = VirtualEngine.getInstance();
            if (engine == null) return null;

            CloneConfig config = engine.getClone(cloneId);
            if (config == null) return null;

            return engine.getProcessRecord(config.userId);
        }

        @Override
        public void registerCrossCloneService(String serviceName, IBinder binder, String cloneId) throws RemoteException {
            Log.d(TAG, "registerCrossCloneService: " + serviceName + " for clone " + cloneId);

            ConcurrentHashMap<String, IBinder> services = crossCloneServices.computeIfAbsent(cloneId,
                k -> new ConcurrentHashMap<>());
            services.put(serviceName, binder);
        }

        @Override
        public IBinder getCrossCloneService(String serviceName, String targetCloneId) throws RemoteException {
            Log.d(TAG, "getCrossCloneService: " + serviceName + " from clone " + targetCloneId);

            ConcurrentHashMap<String, IBinder> services = crossCloneServices.get(targetCloneId);
            if (services != null) {
                return services.get(serviceName);
            }
            return null;
        }

        @Override
        public Bundle sendSyncCall(String sourceCloneId, String targetCloneId, String serviceName, int code, Bundle data) throws RemoteException {
            Log.d(TAG, "sendSyncCall: " + sourceCloneId + " -> " + targetCloneId + " service=" + serviceName);

            // In a full implementation, this would do a synchronous Binder transact
            // For now, return a result bundle
            Bundle result = new Bundle();
            result.putBoolean("success", false);
            result.putString("error", "Sync calls not fully implemented yet");
            return result;
        }

        @Override
        public void onCloneStarted(String cloneId) throws RemoteException {
            Log.i(TAG, "onCloneStarted: " + cloneId);

            // Notify any registered callbacks
            IBinder callback = cloneCallbacks.get(cloneId);
            if (callback != null) {
                try {
                    Bundle data = new Bundle();
                    data.putString("event", "CLONE_STARTED");
                    data.putString("clone_id", cloneId);
                    callback.transact(1, data, null, 0);
                } catch (RemoteException e) {
                    Log.w(TAG, "Failed to notify callback for clone: " + cloneId, e);
                }
            }
        }

        @Override
        public void onCloneStopped(String cloneId) throws RemoteException {
            Log.i(TAG, "onCloneStopped: " + cloneId);

            // Clean up cross-clone services
            crossCloneServices.remove(cloneId);
            cloneCallbacks.remove(cloneId);
        }

        @Override
        public Bundle requestVirtualResource(String cloneId, String resourceType, Bundle params) throws RemoteException {
            Log.d(TAG, "requestVirtualResource: " + resourceType + " for clone " + cloneId);

            Bundle result = new Bundle();
            result.putBoolean("success", true);
            // In a full implementation, this would handle file descriptors, shared memory, etc.
            return result;
        }

        @Override
        public boolean ping() throws RemoteException {
            return true;
        }

        @Override
        public Bundle getVirtualEnvironmentInfo(String cloneId) throws RemoteException {
            Bundle info = new Bundle();
            VirtualEngine engine = VirtualEngine.getInstance();
            if (engine != null) {
                CloneConfig config = engine.getClone(cloneId);
                if (config != null) {
                    info.putString("display_name", config.displayName);
                    info.putString("package_name", config.packageName);
                    info.putInt("user_id", config.userId);
                    info.putString("process_name", config.processName);
                    info.putBoolean("initialized", engine.isInitialized);
                }
            }
            return info;
        }
    }
}