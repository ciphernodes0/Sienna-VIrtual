/**
 * JNI Bridge Implementation
 * Provides JNI registration and bridge functions for native components
 */

#include "sienna_hook.h"
#include <jni.h>
#include <android/log.h>

#define LOG_TAG "SiennaJniBridge"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// ============================================================
// JNI Registration
// ============================================================

static JNINativeMethod g_hook_methods[] = {
    {"nativeInit", "(Ljava/lang/ClassLoader;)I", (void*)Java_com_sienna_virtual_native_hook_NativeHook_init},
    {"nativeHookSymbol", "(Ljava/lang/String;Ljava/lang/String;J[J)I", (void*)Java_com_sienna_virtual_native_hook_NativeHook_hookSymbol},
    {"nativeUnhookSymbol", "(Ljava/lang/String;Ljava/lang/String;)I", (void*)Java_com_sienna_virtual_native_hook_NativeHook_unhookSymbol},
    {"nativeInstallFileHooks", "()I", (void*)Java_com_sienna_virtual_native_hook_NativeHook_installFileHooks},
    {"nativeUninstallFileHooks", "()I", (void*)Java_com_sienna_virtual_native_hook_NativeHook_uninstallFileHooks},
    {"nativeInstallBinderHooks", "()I", (void*)Java_com_sienna_virtual_native_hook_NativeHook_installBinderHooks},
    {"nativeHookService", "(Ljava/lang/String;J)I", (void*)Java_com_sienna_virtual_native_hook_NativeHook_hookService},
    {"nativeUnhookService", "(Ljava/lang/String;)I", (void*)Java_com_sienna_virtual_native_hook_NativeHook_unhookService},
};

static JNINativeMethod g_vfs_methods[] = {
    {"nativeInit", "()I", (void*)Java_com_sienna_virtual_native_vfs_NativeVfs_init},
    {"nativeSetRoots", "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;I)V", (void*)Java_com_sienna_virtual_native_vfs_NativeVfs_setRoots},
    {"nativeRedirectPath", "(Ljava/lang/String;Ljava/nio/ByteBuffer;I)I", (void*)Java_com_sienna_virtual_native_vfs_NativeVfs_redirectPath},
    {"nativeIsInitialized", "()Z", (void*)Java_com_sienna_virtual_native_vfs_NativeVfs_isInitialized},
    {"nativeResolveDataPath", "(Ljava/lang/String;Ljava/nio/ByteBuffer;I)I", (void*)Java_com_sienna_virtual_native_vfs_NativeVfs_resolveDataPath},
    {"nativeResolveExternalPath", "(Ljava/lang/String;Ljava/nio/ByteBuffer;I)I", (void*)Java_com_sienna_virtual_native_vfs_NativeVfs_resolveExternalPath},
    {"nativeGetVirtualDataDir", "(Ljava/lang/String;ILjava/nio/ByteBuffer;I)I", (void*)Java_com_sienna_virtual_native_vfs_NativeVfs_getVirtualDataDir},
    {"nativeGetVirtualExternalDir", "(Ljava/lang/String;ILjava/nio/ByteBuffer;I)I", (void*)Java_com_sienna_virtual_native_vfs_NativeVfs_getVirtualExternalDir},
    {"nativeCleanup", "(Ljava/lang/String;I)I", (void*)Java_com_sienna_virtual_native_vfs_NativeVfs_cleanup},
    {"nativeResolveNativeLibPath", "(Ljava/lang/String;Ljava/nio/ByteBuffer;I)I", (void*)Java_com_sienna_virtual_native_vfs_NativeVfs_resolveNativeLibPath},
};

static int register_native_methods(JNIEnv* env, const char* class_name, JNINativeMethod* methods, int num_methods) {
    jclass clazz = env->FindClass(class_name);
    if (!clazz) {
        LOGE("Failed to find class: %s", class_name);
        return JNI_FALSE;
    }

    if (env->RegisterNatives(clazz, methods, num_methods) < 0) {
        LOGE("Failed to register natives for: %s", class_name);
        return JNI_FALSE;
    }

    LOGD("Registered %d native methods for %s", num_methods, class_name);
    return JNI_TRUE;
}

// ============================================================
// JNI_OnLoad
// ============================================================

static JavaVM* g_jvm = nullptr;
static jclass g_vfs_callback_class = nullptr;
static jmethodID g_on_path_redirected_method = nullptr;

static void cache_vfs_callbacks(JNIEnv* env) {
    jclass cls = env->FindClass("com/sienna/virtual/native/vfs/VfsCallback");
    if (cls) {
        g_vfs_callback_class = (jclass)env->NewGlobalRef(cls);
        g_on_path_redirected_method = env->GetStaticMethodID(g_vfs_callback_class,
                                                              "onPathRedirected",
                                                              "(Ljava/lang/String;Ljava/lang/String;)V");
        if (!g_on_path_redirected_method) {
            LOGD("onPathRedirected method not found");
        }
    }
}

static void uncache_vfs_callbacks(JNIEnv* env) {
    if (g_vfs_callback_class) {
        env->DeleteGlobalRef(g_vfs_callback_class);
        g_vfs_callback_class = nullptr;
        g_on_path_redirected_method = nullptr;
    }
}

extern "C" JNIEXPORT jint JNICALL
JNI_OnLoad(JavaVM* vm, void* reserved) {
    g_jvm = vm;
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        LOGE("Failed to get JNIEnv");
        return JNI_ERR;
    }

    // Register NativeHook methods
    if (!register_native_methods(env,
            "com/sienna/virtual/native/hook/NativeHook",
            g_hook_methods,
            sizeof(g_hook_methods) / sizeof(g_hook_methods[0]))) {
        return JNI_ERR;
    }

    // Register NativeVfs methods
    if (!register_native_methods(env,
            "com/sienna/virtual/native/vfs/NativeVfs",
            g_vfs_methods,
            sizeof(g_vfs_methods) / sizeof(g_vfs_methods[0]))) {
        return JNI_ERR;
    }

    // Cache VFS callback class
    cache_vfs_callbacks(env);

    LOGD("JNI_OnLoad completed successfully");
    return JNI_VERSION_1_6;
}

extern "C" JNIEXPORT void JNICALL
JNI_OnUnload(JavaVM* vm, void* reserved) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) == JNI_OK) {
        uncache_vfs_callbacks(env);
    }
    LOGD("JNI_OnUnload");
}

// ============================================================
// VFS Callback Helpers (called from native VFS)
// ============================================================

static JNIEnv* get_jni_env() {
    JNIEnv* env;
    jint result = g_jvm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6);
    if (result == JNI_EDETACHED) {
        if (g_jvm->AttachCurrentThread(&env, nullptr) != JNI_OK) {
            return nullptr;
        }
    }
    return env;
}

extern "C" void sienna_vfs_notify_redirect(const char* original, const char* redirected) {
    JNIEnv* env = get_jni_env();
    if (env && g_vfs_callback_class && g_on_path_redirected_method) {
        jstring j_original = env->NewStringUTF(original);
        jstring j_redirected = env->NewStringUTF(redirected);
        env->CallStaticVoidMethod(g_vfs_callback_class, g_on_path_redirected_method,
                                  j_original, j_redirected);
        env->DeleteLocalRef(j_original);
        env->DeleteLocalRef(j_redirected);
    }
}

extern "C" void sienna_vfs_detach_thread() {
    if (g_jvm) {
        g_jvm->DetachCurrentThread();
    }
}