/**
 * Native Hook Entry Points
 * JNI bridge for hook management from Java/Kotlin
 * This file contains ONLY PLT/binder hook management, NOT file hooks
 * File hooks are in vfs/file_redirector.cpp
 */

#include "sienna_hook.h"
#include <jni.h>
#include <android/log.h>

#define LOG_TAG "SiennaNativeHook"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// ============================================================
// PLT Hooking Framework (delegates to plt_hook.cpp)
// ============================================================

// Forward declarations from plt_hook.cpp
extern "C" int sienna_hook_init(JNIEnv* env, jobject classLoader);
extern "C" int sienna_hook_symbol(const char* library_name, const char* symbol_name,
                       void* replacement, void** original_out);
extern "C" int sienna_unhook_symbol(const char* library_name, const char* symbol_name);

// ============================================================
// Binder Hooking (from binder_hook.cpp)
// ============================================================

extern "C" int sienna_binder_install_hooks(JNIEnv* env);
extern "C" int sienna_binder_hook_service(const char* service_name, void* hook_callback);
extern "C" int sienna_binder_unhook_service(const char* service_name);

// ============================================================
// JNI Exports for NativeHook class
// ============================================================

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_init(
    JNIEnv* env, jclass clazz, jobject classLoader) {
    return sienna_hook_init(env, classLoader);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_hookSymbol(
    JNIEnv* env, jclass clazz,
    jstring library_name, jstring symbol_name,
    jlong replacement_addr, jlongArray original_out) {

    const char* lib_name = env->GetStringUTFChars(library_name, nullptr);
    const char* sym_name = env->GetStringUTFChars(symbol_name, nullptr);

    void* replacement = reinterpret_cast<void*>(replacement_addr);
    void* original = nullptr;

    int result = sienna_hook_symbol(lib_name, sym_name, replacement, &original);

    env->ReleaseStringUTFChars(library_name, lib_name);
    env->ReleaseStringUTFChars(symbol_name, sym_name);

    if (original_out && original) {
        jlong orig_val = reinterpret_cast<jlong>(original);
        env->SetLongArrayRegion(original_out, 0, 1, &orig_val);
    }

    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_unhookSymbol(
    JNIEnv* env, jclass clazz,
    jstring library_name, jstring symbol_name) {

    const char* lib_name = env->GetStringUTFChars(library_name, nullptr);
    const char* sym_name = env->GetStringUTFChars(symbol_name, nullptr);

    int result = sienna_unhook_symbol(lib_name, sym_name);

    env->ReleaseStringUTFChars(library_name, lib_name);
    env->ReleaseStringUTFChars(symbol_name, sym_name);

    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_installFileHooks(
    JNIEnv* env, jclass clazz) {
    // Delegate to VFS layer
    extern "C" int sienna_vfs_install_file_hooks();
    return sienna_vfs_install_file_hooks();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_uninstallFileHooks(
    JNIEnv* env, jclass clazz) {
    // Delegate to VFS layer
    extern "C" int sienna_vfs_uninstall_file_hooks();
    return sienna_vfs_uninstall_file_hooks();
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_installBinderHooks(
    JNIEnv* env, jclass clazz) {
    return sienna_binder_install_hooks(env);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_hookService(
    JNIEnv* env, jclass clazz,
    jstring service_name, jlong hook_callback) {

    const char* name = env->GetStringUTFChars(service_name, nullptr);
    void* callback = reinterpret_cast<void*>(hook_callback);

    int result = sienna_binder_hook_service(name, callback);

    env->ReleaseStringUTFChars(service_name, name);
    return result;
}

extern "C" JNIEXPORT jint JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_unhookService(
    JNIEnv* env, jclass clazz,
    jstring service_name) {

    const char* name = env->GetStringUTFChars(service_name, nullptr);
    int result = sienna_binder_unhook_service(name);
    env->ReleaseStringUTFChars(service_name, name);
    return result;
}