/**
 * Path Resolution Utilities
 * Additional path resolution logic for complex cases
 */

#include "sienna_hook.h"
#include <string.h>
#include <android/log.h>

#define LOG_TAG "SiennaPathResolver"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

// ============================================================
// Database Path Resolution
// ============================================================

extern "C" int sienna_vfs_resolve_db_path(const char* original_path,
                                           const char* db_name,
                                           char* buffer,
                                           size_t buffer_size) {
    // Handle database paths: /data/user/0/<pkg>/databases/<name>
    // or /data/data/<pkg>/databases/<name>

    if (!original_path || !db_name || !buffer) return -1;

    // This is a specialized resolver for SQLite database files
    // The main redirector handles directory structure, this ensures
    // the database file name is preserved correctly

    char temp[PATH_MAX];
    int result = sienna_vfs_redirect_path(original_path, temp, sizeof(temp));
    if (result == 0) {
        strncpy(buffer, temp, buffer_size - 1);
        buffer[buffer_size - 1] = '\0';
        return 0;
    }

    return -1;
}

// ============================================================
// SharedPreferences Path Resolution
// ============================================================

extern "C" int sienna_vfs_resolve_sp_path(const char* original_path,
                                           const char* sp_name,
                                           char* buffer,
                                           size_t buffer_size) {
    // Handle SharedPreferences paths: /data/user/0/<pkg>/shared_prefs/<name>.xml

    if (!original_path || !sp_name || !buffer) return -1;

    char temp[PATH_MAX];
    int result = sienna_vfs_redirect_path(original_path, temp, sizeof(temp));
    if (result == 0) {
        strncpy(buffer, temp, buffer_size - 1);
        buffer[buffer_size - 1] = '\0';
        return 0;
    }

    return -1;
}

// ============================================================
// Cache Path Resolution
// ============================================================

extern "C" int sienna_vfs_resolve_cache_path(const char* original_path,
                                              char* buffer,
                                              size_t buffer_size) {
    // Handle cache paths: /data/user/0/<pkg>/cache/...

    if (!original_path || !buffer) return -1;

    return sienna_vfs_redirect_path(original_path, buffer, buffer_size);
}

// ============================================================
// Code Cache / Oat / Dex Path Resolution
// ============================================================

extern "C" int sienna_vfs_resolve_code_cache_path(const char* original_path,
                                                   char* buffer,
                                                   size_t buffer_size) {
    // Handle code cache: /data/user/0/<pkg>/code_cache/...
    // and oat/dex files

    if (!original_path || !buffer) return -1;

    // Code cache should be redirected to avoid conflicts
    return sienna_vfs_redirect_path(original_path, buffer, buffer_size);
}

// ============================================================
// Native Library Path Resolution
// ============================================================

extern "C" int sienna_vfs_resolve_native_lib_path(const char* original_path,
                                                   char* buffer,
                                                   size_t buffer_size) {
    // Handle native libs: /data/user/0/<pkg>/lib/...
    // or /data/app/<pkg>-*/lib/...

    if (!original_path || !buffer) return -1;

    // Native libraries are typically loaded from the APK directly
    // but extracted libs in data dir should be redirected
    return sienna_vfs_redirect_path(original_path, buffer, buffer_size);
}

// ============================================================
// No-Operation Resolver (for excluded paths)
// ============================================================

extern "C" int sienna_vfs_passthrough_path(const char* original_path,
                                            char* buffer,
                                            size_t buffer_size) {
    // For system paths that should not be redirected
    if (!original_path || !buffer) return -1;

    strncpy(buffer, original_path, buffer_size - 1);
    buffer[buffer_size - 1] = '\0';
    return 1; // Passthrough
}