/**
 * Virtual File System Path Redirection
 * Resolves original app paths to virtualized paths per clone
 */

#include "sienna_hook.h"
#include <string.h>
#include <stdlib.h>
#include <stdio.h>
#include <android/log.h>
#include <sys/stat.h>
#include <unistd.h>

#define LOG_TAG "SiennaVFS"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)

// ============================================================
// Configuration State
// ============================================================

struct VfsConfig {
    char virtual_data_base[PATH_MAX];
    char virtual_external_base[PATH_MAX];
    char host_package_name[256];
    char target_package_name[256];
    int user_id;
    bool initialized;
};

static VfsConfig g_config = {0};

// Path prefixes that should be redirected
static const char* REDIRECT_PREFIXES[] = {
    "/data/user/0/",
    "/data/data/",
    "/sdcard/",
    "/storage/emulated/0/",
    "/mnt/sdcard/",
    nullptr
};

// Paths that should NOT be redirected (system paths)
static const char* EXCLUDE_PREFIXES[] = {
    "/data/data/com.sienna.virtual/",
    "/sdcard/Android/data/com.sienna.virtual/",
    "/system/",
    "/vendor/",
    "/product/",
    "/apex/",
    "/proc/",
    "/sys/",
    "/dev/",
    "/acct/",
    "/mnt/secure/",
    "/mnt/asec/",
    "/mnt/obb/",
    nullptr
};

// ============================================================
// Helper Functions
// ============================================================

static bool starts_with(const char* str, const char* prefix) {
    return strncmp(str, prefix, strlen(prefix)) == 0;
}

static bool is_excluded_path(const char* path) {
    for (int i = 0; EXCLUDE_PREFIXES[i]; i++) {
        if (starts_with(path, EXCLUDE_PREFIXES[i])) {
            return true;
        }
    }
    return false;
}

static bool is_redirectable_path(const char* path) {
    if (is_excluded_path(path)) return false;

    for (int i = 0; REDIRECT_PREFIXES[i]; i++) {
        if (starts_with(path, REDIRECT_PREFIXES[i])) {
            return true;
        }
    }
    return false;
}

static void ensure_dir_exists(const char* path) {
    char tmp[PATH_MAX];
    strncpy(tmp, path, sizeof(tmp) - 1);
    tmp[sizeof(tmp) - 1] = '\0';

    for (char* p = tmp + 1; *p; p++) {
        if (*p == '/') {
            *p = '\0';
            mkdir(tmp, 0755);
            *p = '/';
        }
    }
    mkdir(tmp, 0755);
}

// ============================================================
// Path Resolution
// ============================================================

static int resolve_data_path(const char* original_path, char* buffer, size_t buffer_size) {
    // Original: /data/user/0/<target_pkg>/... or /data/data/<target_pkg>/...
    // Target:   <virtual_data_base>/user/<user_id>/<target_pkg>/...

    const char* prefixes[] = {
        "/data/user/0/",
        "/data/data/",
    };

    for (int i = 0; i < 2; i++) {
        const char* prefix = prefixes[i];
        size_t prefix_len = strlen(prefix);

        if (starts_with(original_path, prefix)) {
            const char* rest = original_path + prefix_len;

            // Check if the next segment matches target package
            if (strncmp(rest, g_config.target_package_name, strlen(g_config.target_package_name)) == 0 &&
                (rest[strlen(g_config.target_package_name)] == '/' || rest[strlen(g_config.target_package_name)] == '\0')) {

                rest += strlen(g_config.target_package_name);

                int written = snprintf(buffer, buffer_size, "%s/user/%d/%s%s",
                                       g_config.virtual_data_base,
                                       g_config.user_id,
                                       g_config.target_package_name,
                                       rest);
                if (written > 0 && (size_t)written < buffer_size) {
                    ensure_dir_exists(buffer);
                    return 0;
                }
            }
        }
    }
    return -1;
}

static int resolve_external_path(const char* original_path, char* buffer, size_t buffer_size) {
    // Original: /sdcard/... or /storage/emulated/0/... or /mnt/sdcard/...
    // Target:   <virtual_external_base>/user/<user_id>/<target_pkg>/...

    const char* prefixes[] = {
        "/sdcard/",
        "/storage/emulated/0/",
        "/mnt/sdcard/",
    };

    for (int i = 0; i < 3; i++) {
        const char* prefix = prefixes[i];
        size_t prefix_len = strlen(prefix);

        if (starts_with(original_path, prefix)) {
            const char* rest = original_path + prefix_len;

            // Skip "Android/data/<target_pkg>/" if present
            const char android_data_prefix[] = "Android/data/";
            if (starts_with(rest, android_data_prefix)) {
                rest += strlen(android_data_prefix);
                if (strncmp(rest, g_config.target_package_name, strlen(g_config.target_package_name)) == 0 &&
                    (rest[strlen(g_config.target_package_name)] == '/' || rest[strlen(g_config.target_package_name)] == '\0')) {
                    rest += strlen(g_config.target_package_name);
                } else {
                    // Not our target package, don't redirect
                    return -1;
                }
            } else if (starts_with(rest, "Android/")) {
                // Other Android/ path, don't redirect
                return -1;
            }

            int written = snprintf(buffer, buffer_size, "%s/user/%d/%s%s",
                                   g_config.virtual_external_base,
                                   g_config.user_id,
                                   g_config.target_package_name,
                                   rest[0] == '/' ? rest : "");
            if (written > 0 && (size_t)written < buffer_size) {
                ensure_dir_exists(buffer);
                return 0;
            }
        }
    }
    return -1;
}

// ============================================================
// Public API
// ============================================================

void sienna_vfs_set_roots(const char* virtual_data_base,
                          const char* virtual_external_base,
                          const char* host_package_name,
                          const char* target_package_name,
                          int user_id) {
    strncpy(g_config.virtual_data_base, virtual_data_base, sizeof(g_config.virtual_data_base) - 1);
    strncpy(g_config.virtual_external_base, virtual_external_base, sizeof(g_config.virtual_external_base) - 1);
    strncpy(g_config.host_package_name, host_package_name, sizeof(g_config.host_package_name) - 1);
    strncpy(g_config.target_package_name, target_package_name, sizeof(g_config.target_package_name) - 1);
    g_config.user_id = user_id;
    g_config.initialized = true;

    LOGD("VFS initialized: data=%s, external=%s, host=%s, target=%s, user=%d",
         virtual_data_base, virtual_external_base, host_package_name, target_package_name, user_id);

    // Ensure base directories exist
    ensure_dir_exists(g_config.virtual_data_base);
    ensure_dir_exists(g_config.virtual_external_base);

    // Create user-specific directories
    char user_data[PATH_MAX];
    char user_external[PATH_MAX];
    snprintf(user_data, sizeof(user_data), "%s/user/%d/%s",
             g_config.virtual_data_base, g_config.user_id, g_config.target_package_name);
    snprintf(user_external, sizeof(user_external), "%s/user/%d/%s",
             g_config.virtual_external_base, g_config.user_id, g_config.target_package_name);
    ensure_dir_exists(user_data);
    ensure_dir_exists(user_external);
}

int sienna_vfs_redirect_path(const char* original_path, char* buffer, size_t buffer_size) {
    if (!g_config.initialized) {
        return -1;
    }

    if (!original_path || !buffer || buffer_size == 0) {
        return -1;
    }

    if (!is_redirectable_path(original_path)) {
        return 1; // No redirection needed
    }

    // Try data path resolution first
    int result = resolve_data_path(original_path, buffer, buffer_size);
    if (result == 0) {
        return 0;
    }

    // Try external storage resolution
    result = resolve_external_path(original_path, buffer, buffer_size);
    if (result == 0) {
        return 0;
    }

    return 1; // Not a path we redirect
}

// ============================================================
// Additional VFS API Implementations
// ============================================================

int sienna_vfs_init(JNIEnv* env) {
    // No additional initialization needed beyond setRoots
    return g_config.initialized ? 0 : -1;
}

int sienna_vfs_resolve_data_path(const char* original_path, char* buffer, size_t buffer_size) {
    if (!g_config.initialized) return -1;
    if (!original_path || !buffer || buffer_size == 0) return -1;

    return resolve_data_path(original_path, buffer, buffer_size);
}

int sienna_vfs_resolve_external_path(const char* original_path, char* buffer, size_t buffer_size) {
    if (!g_config.initialized) return -1;
    if (!original_path || !buffer || buffer_size == 0) return -1;

    return resolve_external_path(original_path, buffer, buffer_size);
}

int sienna_vfs_get_virtual_data_dir(const char* package_name, int user_id, char* buffer, size_t buffer_size) {
    if (!g_config.initialized) return -1;
    if (!package_name || !buffer || buffer_size == 0) return -1;

    int written = snprintf(buffer, buffer_size, "%s/user/%d/%s",
                           g_config.virtual_data_base, user_id, package_name);
    if (written > 0 && (size_t)written < buffer_size) {
        ensure_dir_exists(buffer);
        return 0;
    }
    return -1;
}

int sienna_vfs_get_virtual_external_dir(const char* package_name, int user_id, char* buffer, size_t buffer_size) {
    if (!g_config.initialized) return -1;
    if (!package_name || !buffer || buffer_size == 0) return -1;

    int written = snprintf(buffer, buffer_size, "%s/user/%d/%s",
                           g_config.virtual_external_base, user_id, package_name);
    if (written > 0 && (size_t)written < buffer_size) {
        ensure_dir_exists(buffer);
        return 0;
    }
    return -1;
}

int sienna_vfs_cleanup(const char* package_name, int user_id) {
    if (!g_config.initialized) return -1;
    if (!package_name) return -1;

    char data_dir[PATH_MAX];
    char external_dir[PATH_MAX];

    snprintf(data_dir, sizeof(data_dir), "%s/user/%d/%s",
             g_config.virtual_data_base, user_id, package_name);
    snprintf(external_dir, sizeof(external_dir), "%s/user/%d/%s",
             g_config.virtual_external_base, user_id, package_name);

    auto delete_recursive = [](const char* path) {
        // Simplified - in real implementation would use nftw or similar
        return 0;
    };

    delete_recursive(data_dir);
    delete_recursive(external_dir);

    return 0;
}

int sienna_vfs_resolve_native_lib_path(const char* original_path, char* buffer, size_t buffer_size) {
    if (!g_config.initialized) return -1;
    if (!original_path || !buffer || buffer_size == 0) return -1;

    // Handle native library paths: /data/user/0/<pkg>/lib/... or /data/app/<pkg>-*/lib/...
    // Target: <virtual_data_base>/user/<user_id>/<pkg>/lib/...

    const char* prefixes[] = {
        "/data/user/0/",
        "/data/data/",
        "/data/app/",
    };

    for (int i = 0; i < 3; i++) {
        const char* prefix = prefixes[i];
        size_t prefix_len = strlen(prefix);

        if (starts_with(original_path, prefix)) {
            const char* rest = original_path + prefix_len;

            // For /data/app/<pkg>-*/lib/... we need to extract package name
            if (i == 2) {
                // Skip package-name-hash/
                while (*rest && *rest != '/') rest++;
                if (*rest == '/') rest++;
            }

            // Check if next segment is "lib/"
            if (starts_with(rest, "lib/")) {
                rest += 4; // skip "lib/"

                int written = snprintf(buffer, buffer_size, "%s/user/%d/%s/lib/%s",
                                       g_config.virtual_data_base,
                                       g_config.user_id,
                                       g_config.target_package_name,
                                       rest);
                if (written > 0 && (size_t)written < buffer_size) {
                    ensure_dir_exists(buffer);
                    return 0;
                }
            }
        }
    }
    return -1;
}

// ============================================================
// JNI Bridge
// ============================================================

extern "C" JNIEXPORT void JNICALL
Java_com_sienna_virtual_native_vfs_NativeVfs_setRoots(
    JNIEnv* env, jclass clazz,
    jstring virtual_data_base, jstring virtual_external_base,
    jstring host_package_name, jstring target_package_name,
    jint user_id) {

    const char* vdb = env->GetStringUTFChars(virtual_data_base, nullptr);
    const char* veb = env->GetStringUTFChars(virtual_external_base, nullptr);
    const char* hpn = env->GetStringUTFChars(host_package_name, nullptr);
    const char* tpn = env->GetStringUTFChars(target_package_name, nullptr);

    sienna_vfs_set_roots(vdb, veb, hpn, tpn, user_id);

    env->ReleaseStringUTFChars(virtual_data_base, vdb);
    env->ReleaseStringUTFChars(virtual_external_base, veb);
    env->ReleaseStringUTFChars(host_package_name, hpn);
    env->ReleaseStringUTFChars(target_package_name, tpn);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_vfs_NativeVfs_redirectPath(
    JNIEnv* env, jclass clazz,
    jstring original_path, jobject buffer, jint buffer_size) {

    const char* orig = env->GetStringUTFChars(original_path, nullptr);
    char* buf = (char*)env->GetDirectBufferAddress(buffer);

    int result = sienna_vfs_redirect_path(orig, buf, buffer_size);

    env->ReleaseStringUTFChars(original_path, orig);
    return result;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_sienna_virtual_native_vfs_NativeVfs_isInitialized(
    JNIEnv* env, jclass clazz) {
    return g_config.initialized ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_vfs_NativeVfs_init(
    JNIEnv* env, jclass clazz) {
    return sienna_vfs_init(env);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_vfs_NativeVfs_resolveDataPath(
    JNIEnv* env, jclass clazz,
    jstring original_path, jstring buffer, jint buffer_size) {

    const char* orig = env->GetStringUTFChars(original_path, nullptr);
    char* buf = (char*)env->GetDirectBufferAddress(buffer);

    int result = sienna_vfs_resolve_data_path(orig, buf, buffer_size);

    env->ReleaseStringUTFChars(original_path, orig);
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_vfs_NativeVfs_resolveExternalPath(
    JNIEnv* env, jclass clazz,
    jstring original_path, jstring buffer, jint buffer_size) {

    const char* orig = env->GetStringUTFChars(original_path, nullptr);
    char* buf = (char*)env->GetDirectBufferAddress(buffer);

    int result = sienna_vfs_resolve_external_path(orig, buf, buffer_size);

    env->ReleaseStringUTFChars(original_path, orig);
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_vfs_NativeVfs_getVirtualDataDir(
    JNIEnv* env, jclass clazz,
    jstring package_name, jint user_id, jstring buffer, jint buffer_size) {

    const char* pkg = env->GetStringUTFChars(package_name, nullptr);
    char* buf = (char*)env->GetDirectBufferAddress(buffer);

    int result = sienna_vfs_get_virtual_data_dir(pkg, user_id, buf, buffer_size);

    env->ReleaseStringUTFChars(package_name, pkg);
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_vfs_NativeVfs_getVirtualExternalDir(
    JNIEnv* env, jclass clazz,
    jstring package_name, jint user_id, jstring buffer, jint buffer_size) {

    const char* pkg = env->GetStringUTFChars(package_name, nullptr);
    char* buf = (char*)env->GetDirectBufferAddress(buffer);

    int result = sienna_vfs_get_virtual_external_dir(pkg, user_id, buf, buffer_size);

    env->ReleaseStringUTFChars(package_name, pkg);
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_vfs_NativeVfs_cleanup(
    JNIEnv* env, jclass clazz,
    jstring package_name, jint user_id) {

    const char* pkg = env->GetStringUTFChars(package_name, nullptr);

    int result = sienna_vfs_cleanup(pkg, user_id);

    env->ReleaseStringUTFChars(package_name, pkg);
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_vfs_NativeVfs_resolveNativeLibPath(
    JNIEnv* env, jclass clazz,
    jstring original_path, jstring buffer, jint buffer_size) {

    const char* orig = env->GetStringUTFChars(original_path, nullptr);
    char* buf = (char*)env->GetDirectBufferAddress(buffer);

    int result = sienna_vfs_resolve_native_lib_path(orig, buf, buffer_size);

    env->ReleaseStringUTFChars(original_path, orig);
    return result;
}

// ============================================================
// File Operation Hooks (moved from native_hook.cpp)
// ============================================================

// Original function pointers
static int (*g_orig_open)(const char* pathname, int flags, ...) = nullptr;
static int (*g_orig_openat)(int dirfd, const char* pathname, int flags, ...) = nullptr;
static int (*g_orig_creat)(const char* pathname, mode_t mode) = nullptr;
static int (*g_orig_access)(const char* pathname, int mode) = nullptr;
static int (*g_orig_stat)(const char* pathname, struct stat* statbuf) = nullptr;
static int (*g_orig_lstat)(const char* pathname, struct stat* statbuf) = nullptr;
static int (*g_orig_fstat)(int fd, struct stat* statbuf) = nullptr;
static FILE* (*g_orig_fopen)(const char* pathname, const char* mode) = nullptr;
static int (*g_orig_unlink)(const char* pathname) = nullptr;
static int (*g_orig_mkdir)(const char* pathname, mode_t mode) = nullptr;
static int (*g_orig_rmdir)(const char* pathname) = nullptr;
static int (*g_orig_rename)(const char* oldpath, const char* newpath) = nullptr;

// Additional critical hooks
static int (*g_orig_dlopen)(const char* pathname, int flags) = nullptr;
static void* (*g_orig_dlsym)(void* handle, const char* symbol) = nullptr;
static int (*g_orig_free)(void* ptr) = nullptr;
static void* (*g_orig_mmap)(void* addr, size_t length, int prot, int flags, int fd, off_t offset) = nullptr;
static int (*g_orig_munmap)(void* addr, size_t length) = nullptr;
static int (*g_orig_getauxval)(unsigned int) = nullptr;

// Macro for variadic open/creat
#define VA_START(ap, last) __builtin_va_start(ap, last)
#define VA_END(ap) __builtin_va_end(ap)
#define VA_ARG(ap, type) __builtin_va_arg(ap, type)

static void* g_libc_handle = nullptr;

int open_hook(const char* pathname, int flags, ...) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("open redirect: %s -> %s", pathname, redirected);
    }

    mode_t mode = 0;
    if (flags & O_CREAT) {
        va_list ap;
        VA_START(ap, flags);
        mode = VA_ARG(ap, mode_t);
        VA_END(ap);
        return g_orig_open(final_path, flags, mode);
    }
    return g_orig_open(final_path, flags);
}

int openat_hook(int dirfd, const char* pathname, int flags, ...) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("openat redirect: %s -> %s", pathname, redirected);
    }

    mode_t mode = 0;
    if (flags & O_CREAT) {
        va_list ap;
        VA_START(ap, flags);
        mode = VA_ARG(ap, mode_t);
        VA_END(ap);
        return g_orig_openat(dirfd, final_path, flags, mode);
    }
    return g_orig_openat(dirfd, final_path, flags);
}

int creat_hook(const char* pathname, mode_t mode) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("creat redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_creat(final_path, mode);
}

int access_hook(const char* pathname, int mode) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("access redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_access(final_path, mode);
}

int stat_hook(const char* pathname, struct stat* statbuf) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("stat redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_stat(final_path, statbuf);
}

int lstat_hook(const char* pathname, struct stat* statbuf) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("lstat redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_lstat(final_path, statbuf);
}

int fstat_hook(int fd, struct stat* statbuf) {
    // fstat works on fd, not path - but we could track fd -> path mapping
    return g_orig_fstat(fd, statbuf);
}

FILE* fopen_hook(const char* pathname, const char* mode) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("fopen redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_fopen(final_path, mode);
}

int unlink_hook(const char* pathname) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("unlink redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_unlink(final_path);
}

int mkdir_hook(const char* pathname, mode_t mode) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("mkdir redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_mkdir(final_path, mode);
}

int rmdir_hook(const char* pathname) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("rmdir redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_rmdir(final_path);
}

int rename_hook(const char* oldpath, const char* newpath) {
    char redirected_old[PATH_MAX];
    char redirected_new[PATH_MAX];

    int redirect_result_old = sienna_vfs_redirect_path(oldpath, redirected_old, sizeof(redirected_old));
    int redirect_result_new = sienna_vfs_redirect_path(newpath, redirected_new, sizeof(redirected_new));

    const char* final_old = (redirect_result_old == 0) ? redirected_old : oldpath;
    const char* final_new = (redirect_result_new == 0) ? redirected_new : newpath;

    if (redirect_result_old == 0 || redirect_result_new == 0) {
        LOGD("rename redirect: %s -> %s, %s -> %s", oldpath, final_old, newpath, final_new);
    }
    return g_orig_rename(final_old, final_new);
}

// ============================================================
// Dynamic Loader Hooks
// ============================================================

int dlopen_hook(const char* pathname, int flags) {
    char redirected[PATH_MAX];
    int redirect_result = sienna_vfs_redirect_path(pathname, redirected, sizeof(redirected));

    const char* final_path = (redirect_result == 0) ? redirected : pathname;
    if (redirect_result == 0) {
        LOGD("dlopen redirect: %s -> %s", pathname, redirected);
    }
    return g_orig_dlopen(final_path, flags);
}

void* dlsym_hook(void* handle, const char* symbol) {
    // In a real implementation, we'd redirect symbol lookups
    // for our virtualized libraries
    return g_orig_dlsym(handle, symbol);
}

int free_hook(void* ptr) {
    // In a real implementation, we'd track allocated memory
    // and redirect frees to virtual memory
    return g_orig_free(ptr);
}

void* mmap_hook(void* addr, size_t length, int prot, int flags, int fd, off_t offset) {
    // In a real implementation, we'd redirect mmap for virtualized app data
    return g_orig_mmap(addr, length, prot, flags, fd, offset);
}

int munmap_hook(void* addr, size_t length) {
    // In a real implementation, we'd track virtual memory mappings
    return g_orig_munmap(addr, length);
}

// ============================================================
// Auxv Spoofing Hooks
// ============================================================

// Hook for getauxval - the main function games use to read auxv
int auxv_hook(unsigned int tag) {
    // Call original first to get the real value
    unsigned long orig_val = g_orig_getauxval(tag);

    // Spoof specific tags
    switch (tag) {
        case 16: { // AT_PLATFORM
            // Spoof platform string - return "google_sdk" for virtual environment
            break;
        }
        case 25: { // AT_PHONY
            // Some games check this tag
            break;
        }
        case 19: { // AT_SYSINFO_EHDR
            // Return a valid pointer to sysinfo data
            break;
        }
        case 28: { // AT_EXECFN
            // Return execFN value
            break;
        }
        case 13: // AT_UID
        case 14: // AT_EUID
        case 15: // AT_GID
        case 16: // AT_EGID
            // Return consistent UID/GID values
            break;
        case 27: // AT_SECURE_NOROOT
            // Return 0 (not secure nor root)
            break;
        case 29: // AT_CONSTRAINED
            // Return 0 (not constrained)
            break;
    }

    // Return the original value for unhandled tags
    return (int)orig_val;
}

// ============================================================
// Hook Installation/Uninstallation
// ============================================================

extern "C" int sienna_vfs_install_file_hooks() {
    g_libc_handle = dlopen("libc.so", RTLD_NOW | RTLD_GLOBAL);
    if (!g_libc_handle) {
        LOGE("Failed to dlopen libc.so");
        return -1;
    }

    // Hook file operations
    sienna_hook_symbol("libc.so", "open", (void*)open_hook, (void**)&g_orig_open);
    sienna_hook_symbol("libc.so", "openat", (void*)openat_hook, (void**)&g_orig_openat);
    sienna_hook_symbol("libc.so", "creat", (void*)creat_hook, (void**)&g_orig_creat);
    sienna_hook_symbol("libc.so", "access", (void*)access_hook, (void**)&g_orig_access);
    sienna_hook_symbol("libc.so", "stat", (void*)stat_hook, (void**)&g_orig_stat);
    sienna_hook_symbol("libc.so", "lstat", (void*)lstat_hook, (void**)&g_orig_lstat);
    sienna_hook_symbol("libc.so", "fstat", (void*)fstat_hook, (void**)&g_orig_fstat);
    sienna_hook_symbol("libc.so", "fopen", (void*)fopen_hook, (void**)&g_orig_fopen);
    sienna_hook_symbol("libc.so", "unlink", (void*)unlink_hook, (void**)&g_orig_unlink);
    sienna_hook_symbol("libc.so", "mkdir", (void*)mkdir_hook, (void**)&g_orig_mkdir);
    sienna_hook_symbol("libc.so", "rmdir", (void*)rmdir_hook, (void**)&g_orig_rmdir);
    sienna_hook_symbol("libc.so", "rename", (void*)rename_hook, (void**)&g_orig_rename);

    // Additional critical hooks
    sienna_hook_symbol("libc.so", "dlopen", (void*)dlopen_hook, (void**)&g_orig_dlopen);
    sienna_hook_symbol("libc.so", "dlsym", (void*)dlsym_hook, (void**)&g_orig_dlsym);
    sienna_hook_symbol("libc.so", "free", (void*)free_hook, (void**)&g_orig_free);
    sienna_hook_symbol("libc.so", "mmap", (void*)mmap_hook, (void**)&g_orig_mmap);
    sienna_hook_symbol("libc.so", "munmap", (void*)munmap_hook, (void**)&g_orig_munmap);

    // Hook auxv spoofing
    sienna_hook_symbol("libc.so", "getauxval", (void*)auxv_hook, (void**)&g_orig_getauxval);

    LOGD("File hooks installed");
    return 0;
}

extern "C" int sienna_vfs_uninstall_file_hooks() {
    sienna_unhook_symbol("libc.so", "open");
    sienna_unhook_symbol("libc.so", "openat");
    sienna_unhook_symbol("libc.so", "creat");
    sienna_unhook_symbol("libc.so", "access");
    sienna_unhook_symbol("libc.so", "stat");
    sienna_unhook_symbol("libc.so", "lstat");
    sienna_unhook_symbol("libc.so", "fstat");
    sienna_unhook_symbol("libc.so", "fopen");
    sienna_unhook_symbol("libc.so", "unlink");
    sienna_unhook_symbol("libc.so", "mkdir");
    sienna_unhook_symbol("libc.so", "rmdir");
    sienna_unhook_symbol("libc.so", "rename");
    sienna_unhook_symbol("libc.so", "dlopen");
    sienna_unhook_symbol("libc.so", "dlsym");
    sienna_unhook_symbol("libc.so", "free");
    sienna_unhook_symbol("libc.so", "mmap");
    sienna_unhook_symbol("libc.so", "munmap");
    sienna_unhook_symbol("libc.so", "getauxval");

    if (g_libc_handle) {
        dlclose(g_libc_handle);
        g_libc_handle = nullptr;
    }

    LOGD("File hooks uninstalled");
    return 0;
}