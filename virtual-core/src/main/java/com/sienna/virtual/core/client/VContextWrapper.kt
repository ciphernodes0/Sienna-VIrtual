package com.sienna.virtual.core.client

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.content.res.Resources
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.util.Log
import com.sienna.virtual.common.util.VirtualConstants
import com.sienna.virtual.core.vfs.VFileSystem
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap

/**
 * Virtual Context Wrapper
 * Redirects all storage paths to virtualized locations per clone
 * This is the core of storage isolation - every file operation goes through this
 */
class VContextWrapper(
    base: Context,
    private val packageName: String,
    private val userId: Int,
    private val cloneId: String
) : ContextWrapper(base) {

    companion object {
        private const val TAG = "VContextWrapper"
        private val cache = ConcurrentHashMap<String, VContextWrapper>()
        private val baseDirCache = ConcurrentHashMap<Int, File>()

        fun get(base: Context, packageName: String, userId: Int, cloneId: String): VContextWrapper {
            val key = "$packageName:$userId:$cloneId"
            return cache.getOrPut(key) {
                VContextWrapper(base, packageName, userId, cloneId)
            }
        }

        fun clearCache() {
            cache.clear()
            baseDirCache.clear()
        }
    }

    // Pre-computed virtual directories
    private val virtualDataDir: File by lazy { createVirtualDir("data") }
    private val virtualFilesDir: File by lazy { createVirtualDir("files") }
    private val virtualCacheDir: File by lazy { createVirtualDir("cache") }
    private val virtualDbDir: File by lazy { createVirtualDir("databases") }
    private val virtualSpDir: File by lazy { createVirtualDir("shared_prefs") }
    private val virtualCodeCacheDir: File by lazy { createVirtualDir("code_cache") }
    private val virtualNoBackupDir: File by lazy { createVirtualDir("no_backup") }

    // Native VFS integration
    private val useNativeVfs = VFileSystem.isNativeAvailable()

    private fun createVirtualDir(subDir: String): File {
        val baseDir = getOrCreateBaseDir()
        val dir = File(baseDir, subDir)
        if (!dir.exists()) {
            dir.mkdirs()
            // Set permissions for virtual process access
            try {
                setFilePermissions(dir)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to set permissions on $dir", e)
            }
        }
        return dir
    }

    private fun getOrCreateBaseDir(): File {
        return baseDirCache.getOrPut(userId) {
            val hostPackageName = baseContext.packageName
            val base = File(baseContext.filesDir.parentFile, "virtual/data/user/$userId/$packageName")
            base.mkdirs()
            base
        }
    }

    private fun setFilePermissions(file: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                val os = Class.forName("android.system.Os")
                val chmod = os.getDeclaredMethod("chmod", String::class.java, Int::class.java)
                chmod.invoke(null, file.absolutePath, 0o771)
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    // ============================================================
    // Storage Path Overrides
    // ============================================================

    override fun getDataDir(): File = virtualDataDir

    override fun getFilesDir(): File = virtualFilesDir

    override fun getCacheDir(): File = virtualCacheDir

    override fun getDatabasePath(name: String): File {
        return File(virtualDbDir, name)
    }

    override fun getDir(name: String, mode: Int): File {
        val dir = File(virtualDataDir, name)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    override fun getSharedPreferencesPath(name: String): File {
        return File(virtualSpDir, "$name.xml")
    }

    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
        val path = getSharedPreferencesPath(name)
        // Use custom SharedPreferences implementation that uses virtual path
        return VirtualSharedPreferences(path, mode)
    }

    override fun getFileStreamPath(name: String): File {
        return File(virtualFilesDir, name)
    }

    override fun getExternalFilesDir(type: String?): File {
        return VFileSystem.getExternalFilesDir(baseContext, packageName, userId, type)
    }

    override fun getExternalCacheDir(): File {
        return VFileSystem.getExternalCacheDir(baseContext, packageName, userId)
    }

    override fun getExternalMediaDirs(): Array<File> {
        return VFileSystem.getExternalMediaDirs(baseContext, packageName, userId)
    }

    override fun getObbDir(): File {
        return VFileSystem.getObbDir(baseContext, packageName, userId)
    }

    override fun getCodeCacheDir(): File = virtualCodeCacheDir

    override fun getNoBackupFilesDir(): File = virtualNoBackupDir

    // ============================================================
    // File Operations with Native VFS Integration
    // ============================================================

    override fun openFileInput(name: String): FileInputStream {
        val file = getFileStreamPath(name)
        if (useNativeVfs) {
            val (_, redirected) = com.sienna.virtual.native.vfs.NativeVfs.redirectPath(file.absolutePath)
            return FileInputStream(File(redirected))
        }
        return FileInputStream(file)
    }

    override fun openFileOutput(name: String, mode: Int): FileOutputStream {
        val file = getFileStreamPath(name)
        if (useNativeVfs) {
            val (_, redirected) = com.sienna.virtual.native.vfs.NativeVfs.redirectPath(file.absolutePath)
            return FileOutputStream(File(redirected), mode == Context.MODE_APPEND)
        }
        return FileOutputStream(file, mode == Context.MODE_APPEND)
    }

    override fun deleteFile(name: String): Boolean {
        val file = getFileStreamPath(name)
        if (useNativeVfs) {
            val (_, redirected) = com.sienna.virtual.native.vfs.NativeVfs.redirectPath(file.absolutePath)
            return File(redirected).delete()
        }
        return file.delete()
    }

    override fun fileList(): Array<String> {
        return virtualFilesDir.list() ?: emptyArray()
    }

    override fun getDatabasePath(name: String): File {
        val file = File(virtualDbDir, name)
        if (useNativeVfs) {
            val (_, redirected) = com.sienna.virtual.native.vfs.NativeVfs.redirectPath(file.absolutePath)
            return File(redirected)
        }
        return file
    }

    override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?): SQLiteDatabase {
        val file = getDatabasePath(name)
        return SQLiteDatabase.openOrCreateDatabase(file, factory ?: SQLiteDatabase.DEFAULT_CURSOR_FACTORY)
    }

    override fun openOrCreateDatabase(
        name: String,
        mode: Int,
        factory: SQLiteDatabase.CursorFactory?,
        errorHandler: DatabaseErrorHandler?
    ): SQLiteDatabase {
        val file = getDatabasePath(name)
        return SQLiteDatabase.openOrCreateDatabase(file, factory ?: SQLiteDatabase.DEFAULT_CURSOR_FACTORY, errorHandler)
    }

    override fun deleteDatabase(name: String): Boolean {
        val file = getDatabasePath(name)
        if (useNativeVfs) {
            val (_, redirected) = com.sienna.virtual.native.vfs.NativeVfs.redirectPath(file.absolutePath)
            return File(redirected).delete()
        }
        return file.delete()
    }

    override fun databaseList(): Array<String> {
        return virtualDbDir.list() ?: emptyArray()
    }

    // ============================================================
    // Resource & Asset Management
    // ============================================================

    override fun getResources(): Resources {
        // Return host resources - target app resources loaded via LoadedApkHook
        return baseContext.resources
    }

    override fun getAssets(): AssetManager {
        return baseContext.assets
    }

    override fun getPackageManager(): PackageManager {
        // Return virtual package manager for virtualized apps
        // First try to connect to server process service (VirtualApp architecture)
        val engine = com.sienna.virtual.core.VirtualEngine.getInstance()
        if (engine.isVirtualized(packageName)) {
            // Try to get remote service first
            val remoteService = getRemotePackageManagerService()
            if (remoteService != null) {
                return remoteService
            }
            // Fallback to local proxy
            return com.sienna.virtual.core.service.VPackageManager.getService(baseContext)
        }
        return baseContext.packageManager
    }

    /**
     * Get remote PackageManager service from server process
     * This is the VirtualApp architecture - using server process services
     */
    private fun getRemotePackageManagerService(): android.content.pm.IPackageManager? {
        try {
            val serviceManagerClass = Class.forName("android.os.ServiceManager")
            val getServiceMethod = serviceManagerClass.getDeclaredMethod("getService", String::class.java)
            getServiceMethod.isAccessible = true
            val binder = getServiceMethod.invoke(null, "package") as? android.os.IBinder
            if (binder != null) {
                val interfaceClass = Class.forName("android.content.pm.IPackageManager")
                // Use our custom invocation handler
                val handler = com.sienna.virtual.core.hook.BinderInvocationHandler(binder, "package", java.util.concurrent.ConcurrentHashMap())
                val proxy = java.lang.reflect.Proxy.newProxyInstance(
                    interfaceClass.classLoader,
                    arrayOf(interfaceClass),
                    handler
                )
                return proxy as android.content.pm.IPackageManager
            }
        } catch (e: Exception) {
            // Server service not available, use local
        }
        return null
    }

    override fun getContentResolver() = baseContext.contentResolver

    override fun getMainLooper() = baseContext.mainLooper

    override fun getApplicationInfo(): ApplicationInfo {
        // Return modified ApplicationInfo with virtual paths
        val info = baseContext.applicationInfo
        val virtualInfo = ApplicationInfo(info)
        virtualInfo.dataDir = virtualDataDir.absolutePath
        virtualInfo.sourceDir = info.sourceDir // Keep original APK path
        virtualInfo.nativeLibraryDir = virtualDataDir.absolutePath + "/lib"
        return virtualInfo
    }

    override fun getPackageName(): String = packageName

    override fun getPackageResourcePath(): String = baseContext.packageResourcePath

    override fun getPackageCodePath(): String = baseContext.packageCodePath

    // ============================================================
    // Component Management (startActivity, startService, etc.)
    // ============================================================

    override fun startActivity(intent: android.content.Intent) {
        // Route through virtual activity manager
        com.sienna.virtual.core.service.VActivityManager.startActivity(this, intent, null)
    }

    override fun startActivity(intent: android.content.Intent, options: Bundle?) {
        com.sienna.virtual.core.service.VActivityManager.startActivity(this, intent, options)
    }

    override fun startService(service: android.content.Intent): android.content.ComponentName? {
        return com.sienna.virtual.core.service.VActivityManager.startService(this, service)
    }

    override fun stopService(service: android.content.Intent): Boolean {
        return com.sienna.virtual.core.service.VActivityManager.stopService(this, service)
    }

    override fun bindService(
        service: android.content.Intent,
        conn: android.content.ServiceConnection,
        flags: Int
    ): Boolean {
        return com.sienna.virtual.core.service.VActivityManager.bindService(this, service, conn, flags)
    }

    override fun unbindService(conn: android.content.ServiceConnection) {
        com.sienna.virtual.core.service.VActivityManager.unbindService(this, conn)
    }

    override fun sendBroadcast(intent: android.content.Intent) {
        com.sienna.virtual.core.service.VActivityManager.sendBroadcast(this, intent)
    }

    override fun sendBroadcast(intent: android.content.Intent, receiverPermission: String?) {
        com.sienna.virtual.core.service.VActivityManager.sendBroadcast(this, intent, receiverPermission)
    }

    override fun sendOrderedBroadcast(
        intent: android.content.Intent,
        receiverPermission: String?,
        resultReceiver: android.content.BroadcastReceiver?,
        scheduler: Handler?,
        initialCode: Int,
        initialData: String?,
        initialExtras: Bundle?
    ) {
        // Fall back to system sendOrderedBroadcast since VActivityManager
        // doesn't implement the full overload
        baseContext.sendOrderedBroadcast(
            intent, receiverPermission, resultReceiver, scheduler,
            initialCode, initialData, initialExtras
        )
    }

    override fun registerReceiver(
        receiver: android.content.BroadcastReceiver,
        filter: android.content.IntentFilter
    ): android.content.Intent? {
        return com.sienna.virtual.core.service.VActivityManager.registerReceiver(this, receiver, filter)
    }

    override fun registerReceiver(
        receiver: android.content.BroadcastReceiver,
        filter: android.content.IntentFilter,
        flags: Int
    ): android.content.Intent? {
        return com.sienna.virtual.core.service.VActivityManager.registerReceiver(this, receiver, filter, flags)
    }

    override fun registerReceiver(
        receiver: android.content.BroadcastReceiver,
        filter: android.content.IntentFilter,
        broadcastPermission: String?,
        scheduler: Handler?
    ): android.content.Intent? {
        return com.sienna.virtual.core.service.VActivityManager.registerReceiver(
            this, receiver, filter, broadcastPermission, scheduler
        )
    }

    override fun unregisterReceiver(receiver: android.content.BroadcastReceiver) {
        com.sienna.virtual.core.service.VActivityManager.unregisterReceiver(this, receiver)
    }

    // ============================================================
    // User & Permissions
    // ============================================================

    override fun getUser(): UserHandle {
        return UserHandle.of(userId)
    }

    override fun getUserId(): Int = userId

    override fun checkPermission(permission: String, pid: Int, uid: Int): Int {
        // Virtual permission checking
        return com.sienna.virtual.core.service.VPackageManager.checkPermission(permission, packageName, userId)
    }

    override fun checkCallingPermission(permission: String): Int {
        return checkPermission(permission, Process.myPid(), Process.myUid())
    }

    override fun checkCallingOrSelfPermission(permission: String): Int {
        return checkPermission(permission, Process.myPid(), Process.myUid())
    }

    override fun enforcePermission(permission: String, pid: Int, uid: Int, message: String?) {
        if (checkPermission(permission, pid, uid) != PackageManager.PERMISSION_GRANTED) {
            throw SecurityException(message ?: "Permission denied: $permission")
        }
    }

    // ============================================================
    // System Services
    // ============================================================

    override fun getSystemService(name: String): Any? {
        // Intercept system services for virtualization
        return when (name) {
            Context.ACTIVITY_SERVICE -> com.sienna.virtual.core.service.VActivityManager.getService()
            Context.PACKAGE_SERVICE -> com.sienna.virtual.core.service.VPackageManager.getService(baseContext)
            Context.WINDOW_SERVICE -> com.sienna.virtual.core.service.VWindowManager.getService(baseContext)
            Context.CLIPBOARD_SERVICE -> com.sienna.virtual.core.service.VClipboardManager.getService(baseContext)
            Context.TELEPHONY_SERVICE -> com.sienna.virtual.core.service.VTelephonyManager.getService(this)
            Context.LOCATION_SERVICE -> com.sienna.virtual.core.service.VLocationManager.getService(this)
            Context.NOTIFICATION_SERVICE -> com.sienna.virtual.core.service.VNotificationManager.getService(baseContext)
            Context.ACCOUNT_SERVICE -> com.sienna.virtual.core.service.VAccountsManager.getService(baseContext)
            else -> baseContext.getSystemService(name)
        }
    }

    override fun getSystemService(service: Class<*>): Any {
        return getSystemService(service.name) ?: baseContext.getSystemService(service)
    }

    // ============================================================
    // Theme & Configuration
    // ============================================================

    override fun getTheme(): Resources.Theme {
        return baseContext.theme
    }

    override fun setTheme(resId: Int) {
        baseContext.setTheme(resId)
    }

    override fun getThemeResId(): Int = baseContext.themeResId

    // ============================================================
    // Miscellaneous
    // ============================================================

    override fun isRestricted(): Boolean = baseContext.isRestricted()

    override fun createConfigurationContext(overrideConfiguration: android.content.res.Configuration): Context {
        return VContextWrapper(baseContext.createConfigurationContext(overrideConfiguration), packageName, userId, cloneId)
    }

    override fun createDisplayContext(display: android.view.Display): Context {
        return VContextWrapper(baseContext.createDisplayContext(display), packageName, userId, cloneId)
    }

    override fun createPackageContext(packageName: String, flags: Int): Context {
        // If requesting our own virtual package, return this wrapper
        if (packageName == this.packageName || packageName == baseContext.packageName) {
            return this
        }
        // For other packages, delegate to base but wrap if they're virtualized
        val ctx = baseContext.createPackageContext(packageName, flags)
        val engine = com.sienna.virtual.core.VirtualEngine.getInstance()
        if (engine.isVirtualized(packageName)) {
            val virtualUserId = engine.getVirtualUserId(packageName) ?: 0
            return VContextWrapper(ctx, packageName, virtualUserId, cloneId)
        }
        return ctx
    }

    override fun startInstrumentation(
        className: android.content.ComponentName,
        profileFile: String?,
        arguments: Bundle?
    ): Boolean {
        return baseContext.startInstrumentation(className, profileFile, arguments)
    }

    // ============================================================
    // Inner Classes
    // ============================================================

    /**
     * SharedPreferences implementation using virtual paths
     */
    private class VirtualSharedPreferences(
        private val file: File,
        private val mode: Int
    ) : SharedPreferences {

        private val prefs = ConcurrentHashMap<String, Any>()
        private var loaded = false

        init {
            loadFromDisk()
        }

        private fun loadFromDisk() {
            if (!file.exists()) return
            try {
                val xml = android.util.Xml.newPullParser()
                FileInputStream(file).use { input ->
                    xml.setInput(input, "UTF-8")
                    var eventType = xml.eventType
                    while (eventType != android.content.res.Xml.END_DOCUMENT) {
                        if (eventType == android.content.res.Xml.START_TAG && xml.name == "string") {
                            val name = xml.getAttributeValue(null, "name") ?: ""
                            val value = xml.nextText()
                            prefs[name] = value
                        } else if (eventType == android.content.res.Xml.START_TAG && xml.name == "int") {
                            val name = xml.getAttributeValue(null, "name") ?: ""
                            val value = xml.getAttributeValue(null, "value")?.toIntOrNull() ?: 0
                            prefs[name] = value
                        } else if (eventType == android.content.res.Xml.START_TAG && xml.name == "long") {
                            val name = xml.getAttributeValue(null, "name") ?: ""
                            val value = xml.getAttributeValue(null, "value")?.toLongOrNull() ?: 0L
                            prefs[name] = value
                        } else if (eventType == android.content.res.Xml.START_TAG && xml.name == "float") {
                            val name = xml.getAttributeValue(null, "name") ?: ""
                            val value = xml.getAttributeValue(null, "value")?.toFloatOrNull() ?: 0f
                            prefs[name] = value
                        } else if (eventType == android.content.res.Xml.START_TAG && xml.name == "boolean") {
                            val name = xml.getAttributeValue(null, "name") ?: ""
                            val value = xml.getAttributeValue(null, "value")?.toBoolean() ?: false
                            prefs[name] = value
                        } else if (eventType == android.content.res.Xml.START_TAG && xml.name == "set") {
                            val name = xml.getAttributeValue(null, "name") ?: ""
                            val set = mutableSetOf<String>()
                            var innerEvent = xml.next()
                            while (!(innerEvent == android.content.res.Xml.END_TAG && xml.name == "set")) {
                                if (innerEvent == android.content.res.Xml.START_TAG && xml.name == "string") {
                                    set.add(xml.nextText())
                                }
                                innerEvent = xml.next()
                            }
                            prefs[name] = set
                        }
                        eventType = xml.next()
                    }
                }
                loaded = true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load SharedPreferences from ${file.absolutePath}", e)
            }
        }

        private fun saveToDisk() {
            try {
                file.parentFile?.mkdirs()
                val serializer = android.util.Xml.newSerializer()
                FileOutputStream(file).use { output ->
                    serializer.setOutput(output, "UTF-8")
                    serializer.startDocument("UTF-8", true)
                    serializer.startTag(null, "map")
                    prefs.forEach { (key, value) ->
                        when (value) {
                            is String -> {
                                serializer.startTag(null, "string")
                                serializer.attribute(null, "name", key)
                                serializer.text(value)
                                serializer.endTag(null, "string")
                            }
                            is Int -> {
                                serializer.startTag(null, "int")
                                serializer.attribute(null, "name", key)
                                serializer.attribute(null, "value", value.toString())
                                serializer.endTag(null, "int")
                            }
                            is Long -> {
                                serializer.startTag(null, "long")
                                serializer.attribute(null, "name", key)
                                serializer.attribute(null, "value", value.toString())
                                serializer.endTag(null, "long")
                            }
                            is Float -> {
                                serializer.startTag(null, "float")
                                serializer.attribute(null, "name", key)
                                serializer.attribute(null, "value", value.toString())
                                serializer.endTag(null, "float")
                            }
                            is Boolean -> {
                                serializer.startTag(null, "boolean")
                                serializer.attribute(null, "name", key)
                                serializer.attribute(null, "value", value.toString())
                                serializer.endTag(null, "boolean")
                            }
                            is Set<*> -> {
                                serializer.startTag(null, "set")
                                serializer.attribute(null, "name", key)
                                (value as Set<*>).forEach { item ->
                                    serializer.startTag(null, "string")
                                    serializer.text(item.toString())
                                    serializer.endTag(null, "string")
                                }
                                serializer.endTag(null, "set")
                            }
                        }
                    }
                    serializer.endTag(null, "map")
                    serializer.endDocument()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save SharedPreferences to ${file.absolutePath}", e)
            }
        }

        override fun contains(key: String): Boolean = prefs.containsKey(key)

        override fun getString(key: String, defValue: String?): String? = prefs[key] as? String ?: defValue

        override fun getInt(key: String, defValue: Int): Int = prefs[key] as? Int ?: defValue

        override fun getLong(key: String, defValue: Long): Long = prefs[key] as? Long ?: defValue

        override fun getFloat(key: String, defValue: Float): Float = prefs[key] as? Float ?: defValue

        override fun getBoolean(key: String, defValue: Boolean): Boolean = prefs[key] as? Boolean ?: defValue

        override fun getAll(): Map<String, Any> = prefs.toMap()

        override fun getStringSet(key: String, defValue: Set<String>?): Set<String>? = prefs[key] as? Set<String> ?: defValue

        override fun edit(): Editor = VirtualEditor()
    }

    private inner class VirtualEditor : SharedPreferences.Editor {
        private val changes = ConcurrentHashMap<String, Any?>()

        override fun putString(key: String, value: String?): Editor {
            changes[key] = value
            return this
        }

        override fun putInt(key: String, value: Int): Editor {
            changes[key] = value
            return this
        }

        override fun putLong(key: String, value: Long): Editor {
            changes[key] = value
            return this
        }

        override fun putFloat(key: String, value: Float): Editor {
            changes[key] = value
            return this
        }

        override fun putBoolean(key: String, value: Boolean): Editor {
            changes[key] = value
            return this
        }

        override fun putStringSet(key: String, value: Set<String>?): Editor {
            changes[key] = value
            return this
        }

        override fun remove(key: String): Editor {
            changes[key] = null
            return this
        }

        override fun clear(): Editor {
            changes.clear()
            changes["__CLEAR__"] = Unit
            return this
        }

        override fun apply() {
            commit()
        }

        override fun commit(): Boolean {
            if (changes.contains("__CLEAR__")) {
                prefs.clear()
            } else {
                changes.forEach { (key, value) ->
                    if (value == null) {
                        prefs.remove(key)
                    } else {
                        prefs[key] = value
                    }
                }
            }
            saveToDisk()
            return true
        }
    }
}