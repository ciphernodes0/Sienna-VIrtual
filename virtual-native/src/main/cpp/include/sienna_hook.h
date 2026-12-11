#ifndef SIENNA_HOOK_H
#define SIENNA_HOOK_H

#include <jni.h>
#include <stdint.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

// ============================================================
// PLT Hooking Interface
// ============================================================

/**
 * Initialize the PLT hooking system.
 * Must be called before any other hook functions.
 * @param env JNI environment
 * @param classLoader Class loader for target app
 * @return 0 on success, negative error code on failure
 */
int sienna_hook_init(JNIEnv* env, jobject classLoader);

/**
 * Hook a function in a shared library via PLT/GOT modification.
 * @param library_name Target library name (e.g., "libc.so", "libart.so")
 * @param symbol_name Symbol name to hook (e.g., "open", "openat", "read")
 * @param replacement Pointer to replacement function
 * @param original_out Output parameter for original function pointer
 * @return 0 on success, negative error code on failure
 */
int sienna_hook_symbol(const char* library_name, const char* symbol_name,
                       void* replacement, void** original_out);

/**
 * Unhook a previously hooked symbol.
 * @param library_name Target library name
 * @param symbol_name Symbol name
 * @return 0 on success, negative error code on failure
 */
int sienna_unhook_symbol(const char* library_name, const char* symbol_name);

// ============================================================
// File Redirection Hooks
// ============================================================

/**
 * Set the virtualization root paths for file redirection.
 * Called from Java VFileSystem.init()
 * @param virtual_data_base Base path for virtual data (e.g., /data/data/com.sienna.virtual/virtual/data)
 * @param virtual_external_base Base path for virtual external storage
 * @param host_package_name Host package name
 * @param target_package_name Target app package name
 * @param user_id Virtual user ID
 */
void sienna_vfs_set_roots(const char* virtual_data_base,
                          const char* virtual_external_base,
                          const char* host_package_name,
                          const char* target_package_name,
                          int user_id);

/**
 * Get the redirected path for a given original path.
 * @param original_path Original path requested by app
 * @param buffer Output buffer for redirected path
 * @param buffer_size Size of output buffer
 * @return 0 on success (path redirected), 1 if no redirection needed, negative on error
 */
int sienna_vfs_redirect_path(const char* original_path, char* buffer, size_t buffer_size);

// ============================================================
// Binder Hooking Interface
// ============================================================

/**
 * Install binder proxy hooks for service interception.
 * @param env JNI environment
 * @return 0 on success, negative on failure
 */
int sienna_binder_install_hooks(JNIEnv* env);

/**
 * Hook a specific binder service.
 * @param service_name Service name (e.g., "activity", "package", "window")
 * @param hook_callback Callback function for intercepted transactions
 * @return 0 on success, negative on failure
 */
int sienna_binder_hook_service(const char* service_name, void* hook_callback);

/**
 * Remove binder hook for a service.
 * @param service_name Service name
 * @return 0 on success, negative on failure
 */
int sienna_binder_unhook_service(const char* service_name);

// ============================================================
// Native Callback Types
// ============================================================

/**
 * File operation hook callback signature.
 * Return 0 to allow operation with redirected path, -1 to deny, 1 to pass through.
 */
typedef int (*sienna_file_hook_t)(int fd, const char* path, int flags, mode_t mode, char* redirected_path, size_t path_size);

/**
 * Binder transaction hook callback signature.
 * Return 0 to allow transaction, -1 to block, 1 to modify and continue.
 */
typedef int (*sienna_binder_hook_t)(uint32_t code, void* data, void* reply, uint32_t flags);

#ifdef __cplusplus
}
#endif

// ============================================================
// VFS Callback Functions (for native VFS -> Java notifications)
// ============================================================

/**
 * Notify Java layer of path redirection for debugging/monitoring.
 * Can be called from native file hooks.
 */
void sienna_vfs_notify_redirect(const char* original, const char* redirected);

/**
 * Detach current thread from JVM if it was attached.
 */
void sienna_vfs_detach_thread();

#ifdef __cplusplus
}
#endif

#endif // SIENNA_HOOK_H