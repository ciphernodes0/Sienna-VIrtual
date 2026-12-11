#ifndef SIENNA_VFS_H
#define SIENNA_VFS_H

#include <jni.h>
#include <stdint.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

// ============================================================
// Virtual File System Interface
// ============================================================

/**
 * Initialize the VFS system.
 * Must be called before any other VFS functions.
 * @param env JNI environment
 * @return 0 on success, negative error code on failure
 */
int sienna_vfs_init(JNIEnv* env);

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

/**
 * Check if VFS is initialized.
 * @return true if initialized, false otherwise
 */
int sienna_vfs_is_initialized();

/**
 * Resolve a data path to its virtualized equivalent.
 * @param original_path Original data path (e.g., /data/user/0/com.target.app/files/...)
 * @param buffer Output buffer for redirected path
 * @param buffer_size Size of output buffer
 * @return 0 on success, -1 if not a target path or error
 */
int sienna_vfs_resolve_data_path(const char* original_path, char* buffer, size_t buffer_size);

/**
 * Resolve an external storage path to its virtualized equivalent.
 * @param original_path Original external path (e.g., /sdcard/Android/data/com.target.app/...)
 * @param buffer Output buffer for redirected path
 * @param buffer_size Size of output buffer
 * @return 0 on success, -1 if not a target path or error
 */
int sienna_vfs_resolve_external_path(const char* original_path, char* buffer, size_t buffer_size);

/**
 * Get the virtual data directory for a package and user.
 * @param package_name Target package name
 * @param user_id Virtual user ID
 * @param buffer Output buffer
 * @param buffer_size Size of output buffer
 * @return 0 on success, negative on error
 */
int sienna_vfs_get_virtual_data_dir(const char* package_name, int user_id, char* buffer, size_t buffer_size);

/**
 * Get the virtual external directory for a package and user.
 * @param package_name Target package name
 * @param user_id Virtual user ID
 * @param buffer Output buffer
 * @param buffer_size Size of output buffer
 * @return 0 on success, negative on error
 */
int sienna_vfs_get_virtual_external_dir(const char* package_name, int user_id, char* buffer, size_t buffer_size);

/**
 * Cleanup virtual storage for a package and user.
 * @param package_name Target package name
 * @param user_id Virtual user ID
 * @return 0 on success, negative on error
 */
int sienna_vfs_cleanup(const char* package_name, int user_id);

/**
 * Resolve a native library path to its virtualized equivalent.
 * @param original_path Original native lib path (e.g., /data/app/com.target.app-*/lib/arm64/libfoo.so)
 * @param buffer Output buffer for redirected path
 * @param buffer_size Size of output buffer
 * @return 0 on success, -1 if not a target path or error
 */
int sienna_vfs_resolve_native_lib_path(const char* original_path, char* buffer, size_t buffer_size);

#ifdef __cplusplus
}
#endif

#endif // SIENNA_VFS_H