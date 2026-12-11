package com.sienna.virtual.common.util

/**
 * Constants used across Sienna Virtual modules
 */
object VirtualConstants {

    // Host package name
    const val HOST_PACKAGE_NAME = "com.sienna.virtual"

    // Tag for logging
    const val TAG = "SiennaVirtual"

    // Virtual environment paths
    const val VIRTUAL_DATA_BASE = "/data/data/$HOST_PACKAGE_NAME/virtual/data"
    const val VIRTUAL_EXTERNAL_BASE = "/sdcard/Android/data/$HOST_PACKAGE_NAME/virtual/sdcard"

    // Process names (20 processes max)
    const val MAX_CLONES = 20
    const val PROCESS_PREFIX = ":p"

    // Stub component prefixes
    const val STUB_ACTIVITY_PREFIX = "StubActivity\$C"
    const val STUB_SERVICE_PREFIX = "StubService\$C"
    const val STUB_PROVIDER_PREFIX = "StubContentProvider\$C"
    const val STUB_RECEIVER_NAME = "StubBroadcastReceiver"

    // Intent extras for virtualization
    const val EXTRA_TARGET_INTENT = "sienna.extra.TARGET_INTENT"
    const val EXTRA_TARGET_COMPONENT = "sienna.extra.TARGET_COMPONENT"
    const val EXTRA_CLONE_CONFIG = "sienna.extra.CLONE_CONFIG"
    const val EXTRA_USER_ID = "sienna.extra.USER_ID"
    const val EXTRA_PROCESS_NAME = "sienna.extra.PROCESS_NAME"
    const val EXTRA_IS_STUB = "sienna.extra.IS_STUB"

    // SharedPreferences keys
    const val PREFS_CLONES = "sienna_clones"
    const val PREFS_NEXT_USER_ID = "sienna_next_user_id"
    const val PREFS_ENGINE_INITIALIZED = "sienna_engine_initialized"
    const val PREFS_DEVICE_ID_SEED = "sienna_device_id_seed"

    // Hook identifiers
    const val HOOK_ACTIVITY_MANAGER = "activity_manager"
    const val HOOK_PACKAGE_MANAGER = "package_manager"
    const val HOOK_WINDOW_MANAGER = "window_manager"
    const val HOOK_TELEPHONY = "telephony"
    const val HOOK_LOCATION = "location"
    const val HOOK_CLIPBOARD = "clipboard"

    // Native library names
    const val NATIVE_LIB_HOOK = "sienna_hook"
    const val NATIVE_LIB_VFS = "sienna_vfs"

    // File redirection markers
    const val REDIRECT_MARKER = "sienna_virtual_redirect"
    const val REDIRECT_PREFIX = "/sienna/virtual/"

    // Content provider authorities
    const val STUB_PROVIDER_AUTHORITY_BASE = "$HOST_PACKAGE_NAME.stub.provider"

    // Virtual UID range (for identification)
    const val VIRTUAL_UID_START = 10000
    const val VIRTUAL_UID_END = 19999

    // Broadcast actions
    const val ACTION_CLONE_CREATED = "$HOST_PACKAGE_NAME.action.CLONE_CREATED"
    const val ACTION_CLONE_DELETED = "$HOST_PACKAGE_NAME.action.CLONE_DELETED"
    const val ACTION_CLONE_STARTED = "$HOST_PACKAGE_NAME.action.CLONE_STARTED"
    const val ACTION_CLONE_STOPPED = "$HOST_PACKAGE_NAME.action.CLONE_STOPPED"
    const val ACTION_ENGINE_READY = "$HOST_PACKAGE_NAME.action.ENGINE_READY"
    const val ACTION_VIRTUAL_IPC = "$HOST_PACKAGE_NAME.action.VIRTUAL_IPC"
    const val ACTION_KEEP_ALIVE = "$HOST_PACKAGE_NAME.action.KEEP_ALIVE"

    // Permissions
    const val PERMISSION_VIRTUAL_MANAGER = "$HOST_PACKAGE_NAME.permission.VIRTUAL_MANAGER"
    const val PERMISSION_CLONE_ACCESS = "$HOST_PACKAGE_NAME.permission.CLONE_ACCESS"

    // Default resource limits
    const val DEFAULT_MAX_MEMORY_MB = 512
    const val DEFAULT_MAX_CPU_PERCENT = 100
    const val DEFAULT_MAX_FDS = 1024
    const val DEFAULT_MAX_THREADS = 100

    // Timeouts
    const val PROCESS_START_TIMEOUT_MS = 30000
    const val COMPONENT_LAUNCH_TIMEOUT_MS = 10000
    const val HOOK_INSTALL_TIMEOUT_MS = 5000

    // Version
    const val VIRTUAL_CORE_VERSION = 1
    const val STORAGE_SCHEMA_VERSION = 1
}