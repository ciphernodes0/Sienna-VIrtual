package com.sienna.virtual.core.server

import android.app.Activity
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.RemoteException
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.model.ProcessRecord
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.IVirtualActivityManager
import com.sienna.virtual.core.client.VContextWrapper
import com.sienna.virtual.core.stub.StubActivity
import com.sienna.virtual.core.stub.StubService
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Virtual Activity Manager Service
 * Runs in the dedicated server process (:server)
 * Manages activity/service lifecycle in virtual processes
 * Handles component substitution (stub -> target)
 */
class VActivityManagerService : IVirtualActivityManager.Stub() {

    private val TAG = "VActivityManagerService"
    private val mContext: Context
    private val mVirtualEngine: VirtualEngine

    // Stub component mappings
    private val mStubActivityClasses = arrayOf(
        com.sienna.virtual.core.stub.StubActivity.C0::class.java,
        com.sienna.virtual.core.stub.StubActivity.C1::class.java,
        com.sienna.virtual.core.stub.StubActivity.C2::class.java,
        com.sienna.virtual.core.stub.StubActivity.C3::class.java,
        com.sienna.virtual.core.stub.StubActivity.C4::class.java,
        com.sienna.virtual.core.stub.StubActivity.C5::class.java,
        com.sienna.virtual.core.stub.StubActivity.C6::class.java,
        com.sienna.virtual.core.stub.StubActivity.C7::class.java,
        com.sienna.virtual.core.stub.StubActivity.C8::class.java,
        com.sienna.virtual.core.stub.StubActivity.C9::class.java,
        com.sienna.virtual.core.stub.StubActivity.C10::class.java,
        com.sienna.virtual.core.stub.StubActivity.C11::class.java,
        com.sienna.virtual.core.stub.StubActivity.C12::class.java,
        com.sienna.virtual.core.stub.StubActivity.C13::class.java,
        com.sienna.virtual.core.stub.StubActivity.C14::class.java,
        com.sienna.virtual.core.stub.StubActivity.C15::class.java,
        com.sienna.virtual.core.stub.StubActivity.C16::class.java,
        com.sienna.virtual.core.stub.StubActivity.C17::class.java,
        com.sienna.virtual.core.stub.StubActivity.C18::class.java,
        com.sienna.virtual.core.stub.StubActivity.C19::class.java,
    )

    private val mStubServiceClasses = arrayOf(
        com.sienna.virtual.core.stub.StubService.C0::class.java,
        com.sienna.virtual.core.stub.StubService.C1::class.java,
        com.sienna.virtual.core.stub.StubService.C2::class.java,
        com.sienna.virtual.core.stub.StubService.C3::class.java,
        com.sienna.virtual.core.stub.StubService.C4::class.java,
        com.sienna.virtual.core.stub.StubService.C5::class.java,
        com.sienna.virtual.core.stub.StubService.C6::class.java,
        com.sienna.virtual.core.stub.StubService.C7::class.java,
        com.sienna.virtual.core.stub.StubService.C8::class.java,
        com.sienna.virtual.core.stub.StubService.C9::class.java,
        com.sienna.virtual.core.stub.StubService.C10::class.java,
        com.sienna.virtual.core.stub.StubService.C11::class.java,
        com.sienna.virtual.core.stub.StubService.C12::class.java,
        com.sienna.virtual.core.stub.StubService.C13::class.java,
        com.sienna.virtual.core.stub.StubService.C14::class.java,
        com.sienna.virtual.core.stub.StubService.C15::class.java,
        com.sienna.virtual.core.stub.StubService.C16::class.java,
        com.sienna.virtual.core.stub.StubService.C17::class.java,
        com.sienna.virtual.core.stub.StubService.C18::class.java,
        com.sienna.virtual.core.stub.StubService.C19::class.java,
    )

    init {
        mContext = VirtualEngine.getInstance().hostContext
        mVirtualEngine = VirtualEngine.getInstance()
        Log.i(TAG, "VActivityManagerService created in server process")
    }

    override fun startActivity(caller: Context, intent: Intent, options: Bundle?): ComponentName? {
        val config = findCloneConfig(caller)
        return if (config != null) {
            startActivityInVirtualProcess(config, intent)
            ComponentName(config.packageName, "virtual")
        } else {
            caller.startActivity(intent, options)
            intent.component
        }
    }

    override fun startService(caller: Context, intent: Intent): ComponentName? {
        val config = findCloneConfig(caller)
        return if (config != null) {
            startServiceInVirtualProcess(config, intent)
        } else {
            caller.startService(intent)
        }
    }

    override fun stopService(caller: Context, intent: Intent): Boolean {
        val config = findCloneConfig(caller)
        return if (config != null) {
            val stubIntent = Intent(mVirtualEngine.hostContext, getStubServiceClass(config.userId)).apply {
                putExtra(VirtualConstants.EXTRA_TARGET_INTENT, intent)
                putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, config)
            }
            mVirtualEngine.hostContext.stopService(stubIntent)
        } else {
            caller.stopService(intent)
        }
    }

    override fun bindService(caller: Context, intent: Intent, conn: ServiceConnection, flags: Int): Boolean {
        val config = findCloneConfig(caller)
        return if (config != null) {
            bindServiceInVirtualProcess(config, intent, conn, flags)
        } else {
            caller.bindService(intent, conn, flags)
        }
    }

    override fun unbindService(caller: Context, conn: ServiceConnection) {
        val config = findCloneConfig(caller)
        if (config != null) {
            // Unbind from virtual service
            // Implementation would track virtual connections
        } else {
            caller.unbindService(conn)
        }
    }

    override fun sendBroadcast(caller: Context, intent: Intent, permission: String?) {
        val config = findCloneConfig(caller)
        if (config != null) {
            val virtualIntent = Intent(intent).apply {
                putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, config)
            }
            caller.sendBroadcast(virtualIntent, permission)
        } else {
            caller.sendBroadcast(intent, permission)
        }
    }

    override fun registerReceiver(caller: Context, receiver: android.content.BroadcastReceiver, filter: Intent, permission: String?, scheduler: Handler?): Intent? {
        val config = findCloneConfig(caller)
        if (config != null) {
            val virtualReceiver = VirtualBroadcastReceiver(receiver, config)
            val wrapper = VContextWrapper.get(caller, config.packageName, config.userId, config.id)
            return wrapper.registerReceiver(virtualReceiver, filter, permission, scheduler)
        }
        return caller.registerReceiver(receiver, filter, permission, scheduler)
    }

    override fun unregisterReceiver(caller: Context, receiver: android.content.BroadcastReceiver) {
        val config = findCloneConfig(caller)
        if (config != null) {
            val wrapper = VContextWrapper.get(caller, config.packageName, config.userId, config.id)
            wrapper.unregisterReceiver(receiver)
        } else {
            caller.unregisterReceiver(receiver)
        }
    }

    override fun stopProcess(processName: String) {
        try {
            val am = mContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            am.killBackgroundProcesses(processName)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to stop process $processName", e)
        }
    }

    override fun startMainActivity(configId: String) {
        val config = mVirtualEngine.getClone(configId)
        if (config != null) {
            startMainActivity(config)
        }
    }

    override fun launchActivity(configId: String, intent: Intent) {
        val config = mVirtualEngine.getClone(configId)
        if (config != null) {
            startActivityInVirtualProcess(config, intent)
        }
    }

    override fun getProcessRecord(configId: String): ProcessRecord? {
        val config = mVirtualEngine.getClone(configId)
        return config?.let { mVirtualEngine.getProcessRecord(it.userId) }
    }

    // Private helper methods

    private val mVirtualEngine = VirtualEngine.getInstance()

    private fun findCloneConfig(context: Context): CloneConfig? {
        if (context is VContextWrapper) {
            return mVirtualEngine.getCloneByPackage(context.packageName)
        }
        return null
    }

    private fun getStubActivityClass(userId: Int): Class<out Activity> {
        return mStubActivityClasses[userId.coerceIn(0, mStubActivityClasses.lastIndex)]
    }

    private fun getStubServiceClass(userId: Int): Class<out android.app.Service> {
        return mStubServiceClasses[userId.coerceIn(0, mStubServiceClasses.lastIndex)]
    }

    private fun startMainActivity(config: CloneConfig) {
        val pm = mVirtualEngine.hostContext.packageManager

        val mainIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(config.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val resolveInfo = pm.resolveActivity(mainIntent, PackageManager.MATCH_DEFAULT_ONLY)
        if (resolveInfo?.activityInfo != null) {
            val targetIntent = Intent(mainIntent).setClassName(
                config.packageName,
                resolveInfo.activityInfo.name
            )
            startActivityInVirtualProcess(config, targetIntent)
        }
    }

    private fun startActivityInVirtualProcess(config: CloneConfig, targetIntent: Intent) {
        val stubClass = getStubActivityClass(config.userId)
        val stubIntent = Intent(mVirtualEngine.hostContext, stubClass).apply {
            putExtra(VirtualConstants.EXTRA_TARGET_INTENT, targetIntent)
            putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, config)
            putExtra(VirtualConstants.EXTRA_USER_ID, config.userId)
            putExtra(VirtualConstants.EXTRA_PROCESS_NAME, config.processName)
            putExtra(VirtualConstants.EXTRA_IS_STUB, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            // Configure native VFS for this clone BEFORE starting
            com.sienna.virtual.native.vfs.NativeVfs.setRoots(
                virtualDataBase = "${mVirtualEngine.hostContext!!.filesDir.parent}/virtual/data",
                virtualExternalBase = "/sdcard/Android/data/${mVirtualEngine.hostPackageName}/virtual/sdcard",
                hostPackageName = mVirtualEngine.hostPackageName,
                targetPackageName = config.packageName,
                userId = config.userId
            )

            mVirtualEngine.hostContext.startActivity(stubIntent)
            Log.i(TAG, "Started virtual activity for ${config.displayName} in process ${config.processName}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start virtual activity", e)
        }
    }

    private fun startServiceInVirtualProcess(config: CloneConfig, targetIntent: Intent): ComponentName? {
        val stubClass = getStubServiceClass(config.userId)
        val stubIntent = Intent(mVirtualEngine.hostContext, stubClass).apply {
            putExtra(VirtualConstants.EXTRA_TARGET_INTENT, targetIntent)
            putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, config)
            putExtra(VirtualConstants.EXTRA_USER_ID, config.userId)
            putExtra(VirtualConstants.EXTRA_PROCESS_NAME, config.processName)
            putExtra(VirtualConstants.EXTRA_IS_STUB, true)
        }

        return try {
            // Configure native VFS for this clone
            com.sienna.virtual.native.vfs.NativeVfs.setRoots(
                virtualDataBase = "${mVirtualEngine.hostContext!!.filesDir.parent}/virtual/data",
                virtualExternalBase = "/sdcard/Android/data/${mVirtualEngine.hostPackageName}/virtual/sdcard",
                hostPackageName = mVirtualEngine.hostPackageName,
                targetPackageName = config.packageName,
                userId = config.userId
            )

            mVirtualEngine.hostContext.startService(stubIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start virtual service", e)
            null
        }
    }

    private fun bindServiceInVirtualProcess(
        config: CloneConfig,
        targetIntent: Intent,
        conn: ServiceConnection,
        flags: Int
    ): Boolean {
        val stubClass = getStubServiceClass(config.userId)
        val stubIntent = Intent(mVirtualEngine.hostContext, stubClass).apply {
            putExtra(VirtualConstants.EXTRA_TARGET_INTENT, targetIntent)
            putExtra(VirtualConstants.EXTRA_CLONE_CONFIG, config)
            putExtra(VirtualConstants.EXTRA_USER_ID, config.userId)
            putExtra(VirtualConstants.EXTRA_PROCESS_NAME, config.processName)
            putExtra(VirtualConstants.EXTRA_IS_STUB, true)
        }

        // Wrap connection to handle virtual context
        val virtualConn = VirtualServiceConnection(conn, config)

        // Configure native VFS
        com.sienna.virtual.native.vfs.NativeVfs.setRoots(
            virtualDataBase = "${mVirtualEngine.hostContext!!.filesDir.parent}/virtual/data",
            virtualExternalBase = "/sdcard/Android/data/${mVirtualEngine.hostPackageName}/virtual/sdcard",
            hostPackageName = mVirtualEngine.hostPackageName,
            targetPackageName = config.packageName,
            userId = config.userId
        )

        return try {
            mVirtualEngine.hostContext.bindService(stubIntent, virtualConn, flags)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to bind virtual service", e)
            false
        }
    }

    /**
     * Virtual Service Connection wrapper
     */
    private class VirtualServiceConnection(
        private val original: ServiceConnection,
        private val config: CloneConfig
    ) : ServiceConnection {

        override fun onServiceConnected(name: ComponentName, service: android.os.IBinder) {
            original.onServiceConnected(name, service)
        }

        override fun onServiceDisconnected(name: ComponentName) {
            original.onServiceDisconnected(name)
        }

        override fun onBindingDied(name: ComponentName) {
            original.onBindingDied(name)
        }

        override fun onNullBinding(name: ComponentName) {
            original.onNullBinding(name)
        }
    }

    /**
     * Virtual Broadcast Receiver wrapper
     */
    private class VirtualBroadcastReceiver(
        private val original: android.content.BroadcastReceiver,
        private val config: CloneConfig
    ) : android.content.BroadcastReceiver() {

        override fun onReceive(context: Context, intent: Intent) {
            val wrapper = VContextWrapper.get(context, config.packageName, config.userId, config.id)
            original.onReceive(wrapper, intent)
        }
    }
}