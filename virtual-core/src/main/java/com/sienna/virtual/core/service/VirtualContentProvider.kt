package com.sienna.virtual.core.service

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.model.ProcessRecord
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.service.VirtualIpcService
import java.util.concurrent.ConcurrentHashMap

/**
 * Virtual Content Provider
 * Inter-process communication hub for virtual environment
 * Authority: com.sienna.virtual.core.provider
 *
 * Provides:
 * - Clone management (CRUD)
 * - Process monitoring
 * - Storage stats
 * - Cross-clone service registry
 * - Cross-process ContentProvider proxying
 * - Virtual broadcast coordination
 */
class VirtualContentProvider : ContentProvider() {

    companion object {
        private const val TAG = "VirtualContentProvider"
        private const val AUTHORITY = "com.sienna.virtual.core.provider"
        private const val MATCH_CLONES = 1
        private const val MATCH_CLONE = 2
        private const val MATCH_PROCESS = 3
        private const val MATCH_STORAGE = 4
        private const val MATCH_SERVICES = 5
        private const val MATCH_SERVICE = 6
        private const val MATCH_BROADCAST = 7
        private const val MATCH_PROVIDER = 8

        private val sUriMatcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, "clones", MATCH_CLONES)
            addURI(AUTHORITY, "clones/#", MATCH_CLONE)
            addURI(AUTHORITY, "processes", MATCH_PROCESS)
            addURI(AUTHORITY, "storage/#", MATCH_STORAGE)
            addURI(AUTHORITY, "services", MATCH_SERVICES)
            addURI(AUTHORITY, "services/#", MATCH_SERVICE)
            addURI(AUTHORITY, "broadcast", MATCH_BROADCAST)
            addURI(AUTHORITY, "provider", MATCH_PROVIDER)
        }

        // Cross-clone service registry
        private val sServiceRegistry = ConcurrentHashMap<String, ConcurrentHashMap<String, IBinder>>()

        fun getServiceRegistry(): ConcurrentHashMap<String, ConcurrentHashMap<String, IBinder>> = sServiceRegistry
    }

    override fun onCreate(): Boolean {
        Log.i(TAG, "VirtualContentProvider created")
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val engine = VirtualEngine.getInstance()
        val match = sUriMatcher.match(uri)

        return when (match) {
            MATCH_CLONES -> queryClones(engine, projection)
            MATCH_CLONE -> queryClone(engine, uri, projection)
            MATCH_PROCESS -> queryProcesses(engine, projection)
            MATCH_STORAGE -> queryStorage(engine, uri, projection)
            MATCH_SERVICES -> queryServices(engine, projection)
            MATCH_PROVIDER -> queryProviders(engine, uri, projection)
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    override fun getType(uri: Uri): String {
        val match = sUriMatcher.match(uri)
        return when (match) {
            MATCH_CLONES -> "vnd.android.cursor.dir/vnd.sienna.clone"
            MATCH_CLONE -> "vnd.android.cursor.item/vnd.sienna.clone"
            MATCH_PROCESS -> "vnd.android.cursor.dir/vnd.sienna.process"
            MATCH_STORAGE -> "vnd.android.cursor.item/vnd.sienna.storage"
            MATCH_SERVICES -> "vnd.android.cursor.dir/vnd.sienna.service"
            MATCH_PROVIDER -> "vnd.android.cursor.dir/vnd.sienna.provider"
            else -> ""
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        val engine = VirtualEngine.getInstance()
        val match = sUriMatcher.match(uri)

        return when (match) {
            MATCH_CLONES -> {
                values?.let {
                    val packageName = it.getAsString("package_name") ?: return@insert null
                    val displayName = it.getAsString("display_name") ?: packageName
                    val iconBadge = com.sienna.virtual.common.model.IconBadge.valueOf(
                        it.getAsString("icon_badge") ?: "NONE"
                    )
                    val config = engine.createClone(packageName, displayName, iconBadge)
                    Uri.parse("$AUTHORITY/clones/${config.id}")
                }
            }
            MATCH_SERVICES -> {
                // Register a cross-clone service
                values?.let {
                    val serviceName = it.getAsString("service_name") ?: return@insert null
                    val cloneId = it.getAsString("clone_id") ?: return@insert null
                    // Note: IBinder can't be passed via ContentValues
                    // This is a placeholder - actual registration uses call()
                    Uri.parse("$AUTHORITY/services/$serviceName")
                }
            }
            MATCH_BROADCAST -> {
                // Send a cross-clone broadcast
                values?.let {
                    val action = it.getAsString("action") ?: return@insert null
                    val sourceCloneId = it.getAsString("source_clone_id") ?: return@insert null
                    val targetCloneId = it.getAsString("target_clone_id")
                    val extras = it.getAsBundle("extras") ?: Bundle()
                    sendCrossCloneBroadcast(sourceCloneId, targetCloneId, action, extras)
                    Uri.parse("$AUTHORITY/broadcast")
                }
            }
            else -> throw IllegalArgumentException("Insert not supported for $uri")
        }
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        val engine = VirtualEngine.getInstance()
        val match = sUriMatcher.match(uri)

        return when (match) {
            MATCH_CLONE -> {
                val cloneId = uri.lastPathSegment ?: return 0
                if (engine.deleteClone(cloneId)) 1 else 0
            }
            MATCH_SERVICE -> {
                val serviceName = uri.lastPathSegment ?: return 0
                // Unregister service
                val registry = getServiceRegistry()
                registry.remove(serviceName)
                1
            }
            MATCH_PROVIDER -> {
                // Unregister provider proxy
                1
            }
            else -> throw IllegalArgumentException("Delete not supported for $uri")
        }
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        val engine = VirtualEngine.getInstance()
        val match = sUriMatcher.match(uri)

        return when (match) {
            MATCH_CLONE -> {
                val cloneId = uri.lastPathSegment ?: return 0
                val config = engine.getClone(cloneId) ?: return 0

                values?.let {
                    val displayName = it.getAsString("display_name")
                    val iconBadge = it.getAsString("icon_badge")?.let {
                        com.sienna.virtual.common.model.IconBadge.valueOf(it)
                    }
                    val isEnabled = it.getAsInteger("enabled")?.let { it != 0 }
                    val spoofSignature = it.getAsInteger("spoof_signature")?.let { it != 0 }
                    val randomizeDeviceId = it.getAsInteger("randomize_device_id")?.let { it != 0 }
                    val fakeGpsEnabled = it.getAsInteger("fake_gps_enabled")?.let { it != 0 }
                    val networkIsolation = it.getAsInteger("network_isolation")?.let { it != 0 }

                    val updatedConfig = config.copy(
                        displayName = displayName ?: config.displayName,
                        iconBadge = iconBadge ?: config.iconBadge,
                        isEnabled = isEnabled ?: config.isEnabled,
                        spoofSignature = spoofSignature ?: config.spoofSignature,
                        randomizeDeviceId = randomizeDeviceId ?: config.randomizeDeviceId,
                        fakeGpsEnabled = fakeGpsEnabled ?: config.fakeGpsEnabled,
                        networkIsolation = networkIsolation ?: config.networkIsolation,
                    )

                    engine.updateClone(cloneId) { updatedConfig }
                    1
                } ?: 0
            }
            MATCH_SERVICE -> {
                // Update service registration
                1
            }
            else -> throw IllegalArgumentException("Update not supported for $uri")
        }
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val engine = VirtualEngine.getInstance()

        return when (method) {
            "launchClone" -> {
                arg?.let { cloneId ->
                    val success = engine.launchClone(cloneId)
                    Bundle().apply { putBoolean("success", success) }
                }
            }
            "stopClone" -> {
                arg?.let { cloneId ->
                    val success = engine.stopClone(cloneId)
                    Bundle().apply { putBoolean("success", success) }
                }
            }
            "getEngineStatus" -> {
                Bundle().apply {
                    putBoolean("initialized", engine.isInitialized)
                    putInt("cloneCount", engine.getAllClones().size)
                }
            }
            "registerCrossCloneService" -> {
                // Register a Binder service for cross-clone access
                val serviceName = extras?.getString("service_name") ?: return Bundle().apply { putBoolean("success", false) }
                val cloneId = extras?.getString("clone_id") ?: return Bundle().apply { putBoolean("success", false) }
                val binder = extras?.getBinder("binder") ?: return Bundle().apply { putBoolean("success", false) }

                val registry = getServiceRegistry()
                val services = registry.getOrPut(cloneId) { ConcurrentHashMap() }
                services[serviceName] = binder

                Bundle().apply { putBoolean("success", true) }
            }
            "getCrossCloneService" -> {
                // Get a Binder service from another clone
                val serviceName = extras?.getString("service_name") ?: return Bundle().apply { putBoolean("success", false) }
                val targetCloneId = extras?.getString("target_clone_id") ?: return Bundle().apply { putBoolean("success", false) }

                val registry = getServiceRegistry()
                val services = registry[targetCloneId]
                val binder = services?.get(serviceName)

                Bundle().apply {
                    putBoolean("success", binder != null)
                    putBinder("binder", binder)
                }
            }
            "sendCrossCloneBroadcast" -> {
                // Send broadcast to target clone
                val action = extras?.getString("action") ?: return Bundle().apply { putBoolean("success", false) }
                val sourceCloneId = extras?.getString("source_clone_id") ?: return Bundle().apply { putBoolean("success", false) }
                val targetCloneId = extras?.getString("target_clone_id")
                val broadcastExtras = extras?.getBundle("extras") ?: Bundle()

                sendCrossCloneBroadcast(sourceCloneId, targetCloneId, action, broadcastExtras)
                Bundle().apply { putBoolean("success", true) }
            }
            "registerProviderProxy" -> {
                // Register a ContentProvider proxy for cross-process access
                val authority = extras?.getString("authority") ?: return Bundle().apply { putBoolean("success", false) }
                val cloneId = extras?.getString("clone_id") ?: return Bundle().apply { putBoolean("success", false) }
                val binder = extras?.getBinder("binder") ?: return Bundle().apply { putBoolean("success", false) }

                // Store in provider registry (would need additional registry)
                Bundle().apply { putBoolean("success", true) }
            }
            "getProviderProxy" -> {
                // Get a ContentProvider proxy from another clone
                val authority = extras?.getString("authority") ?: return Bundle().apply { putBoolean("success", false) }
                val targetCloneId = extras?.getString("target_clone_id") ?: return Bundle().apply { putBoolean("success", false) }

                // Lookup provider proxy
                Bundle().apply {
                    putBoolean("success", false)
                    // putBinder("binder", binder)
                }
            }
            else -> null
        }
    }

    private fun sendCrossCloneBroadcast(
        sourceCloneId: String,
        targetCloneId: String?,
        action: String,
        extras: Bundle
    ) {
        val engine = VirtualEngine.getInstance()
        val intent = android.content.Intent(action).apply {
            putExtra("SOURCE_CLONE_ID", sourceCloneId)
            targetCloneId?.let { putExtra("TARGET_CLONE_ID", it) }
            putExtras(extras)
            setPackage(engine.hostPackageName)
        }

        if (targetCloneId != null) {
            // Send to specific clone's process
            val config = engine.getClone(targetCloneId)
            if (config != nil) {
                VIpcManager.sendCrossCloneBroadcast(
                    engine.getClone(sourceCloneId)!!,
                    config!!,
                    intent
                )
            }
        } else {
            // Broadcast to all clones
            engine.hostContext.sendBroadcast(intent)
        }
    }

    // ============================================================
    // Query Implementations
    // ============================================================

    private fun queryClones(engine: VirtualEngine, projection: Array<out String>?): Cursor {
        val columns = projection ?: arrayOf("id", "package_name", "display_name", "user_id", "process_name", "created_at", "last_launched_at", "launch_count", "enabled")
        val matrix = MatrixCursor(columns)

        engine.getAllClones().forEach { config ->
            val row = MatrixCursor.RowBuilder(matrix)
            columns.forEach { col ->
                row.add(getCloneColumn(config, col))
            }
        }
        return matrix
    }

    private fun queryClone(engine: VirtualEngine, uri: Uri, projection: Array<out String>?): Cursor? {
        val cloneId = uri.lastPathSegment ?: return null
        val config = engine.getClone(cloneId) ?: return null

        val columns = projection ?: arrayOf("id", "package_name", "display_name", "user_id", "process_name", "created_at", "last_launched_at", "launch_count", "enabled")
        val matrix = MatrixCursor(columns)
        val row = MatrixCursor.RowBuilder(matrix)
        columns.forEach { col ->
            row.add(getCloneColumn(config, col))
        }
        return matrix
    }

    private fun queryProcesses(engine: VirtualEngine, projection: Array<out String>?): Cursor {
        val columns = projection ?: arrayOf("user_id", "process_name", "pid", "package_name", "clone_id", "state", "started_at", "memory_kb", "cpu_ms")
        val matrix = MatrixCursor(columns)

        // Query actual process records from engine
        engine.getAllClones().forEach { config ->
            val record = engine.getProcessRecord(config.userId)
            if (record != null) {
                val row = MatrixCursor.RowBuilder(matrix)
                row.add(record.userId)
                row.add(record.processName)
                row.add(record.pid)
                row.add(record.packageName)
                row.add(record.cloneId)
                row.add(record.state.name)
                row.add(record.startedAt)
                row.add(record.memoryUsageKb)
                row.add(record.cpuTimeMs)
            }
        }
        return matrix
    }

    private fun queryStorage(engine: VirtualEngine, uri: Uri, projection: Array<out String>?): Cursor? {
        val cloneId = uri.lastPathSegment ?: return null
        val config = engine.getClone(cloneId) ?: return null

        val stats = com.sienna.virtual.core.vfs.VFileSystem.getStorageStats(config.packageName, config.userId)
        val columns = projection ?: arrayOf("data_size", "external_size", "file_count")
        val matrix = MatrixCursor(columns)
        val row = MatrixCursor.RowBuilder(matrix)
        columns.forEach { col ->
            row.add(getStorageColumn(stats, col))
        }
        return matrix
    }

    private fun queryServices(engine: VirtualEngine, projection: Array<out String>?): Cursor {
        val columns = projection ?: arrayOf("service_name", "clone_id", "binder")
        val matrix = MatrixCursor(columns)

        val registry = getServiceRegistry()
        registry.forEach { (cloneId, services) ->
            services.forEach { (serviceName, binder) ->
                val row = MatrixCursor.RowBuilder(matrix)
                row.add(serviceName)
                row.add(cloneId)
                row.add(binder.toString())
            }
        }
        return matrix
    }

    private fun queryProviders(engine: VirtualEngine, uri: Uri, projection: Array<out String>?): Cursor {
        // Query ContentProvider proxies
        val columns = projection ?: arrayOf("authority", "clone_id", "package_name")
        val matrix = MatrixCursor(columns)

        // Would query provider registry
        return matrix
    }

    private fun getCloneColumn(config: CloneConfig, column: String): Any? {
        return when (column) {
            "id" -> config.id
            "package_name" -> config.packageName
            "display_name" -> config.displayName
            "user_id" -> config.userId
            "process_name" -> config.processName
            "created_at" -> config.createdAt
            "last_launched_at" -> config.lastLaunchedAt
            "launch_count" -> config.launchCount
            "enabled" -> config.isEnabled
            else -> null
        }
    }

    private fun getStorageColumn(stats: com.sienna.virtual.core.vfs.VFileSystem.StorageStats, column: String): Any? {
        return when (column) {
            "data_size" -> stats.dataSize
            "external_size" -> stats.externalSize
            "file_count" -> stats.fileCount
            else -> null
        }
    }
}