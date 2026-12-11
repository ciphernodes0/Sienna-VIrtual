/**
 * VFS JNI Bridge
 * Java/Kotlin <-> Native VFS communication
 */

#include "sienna_hook.h"
#include <jni.h>
#include <android/log.h>

#define LOG_TAG "SiennaVFSJNI"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)

static JavaVM* g_jvm = nullptr;

// Cache Java method IDs for callbacks
static jclass g_vfs_callback_class = nullptr;
static jmethodID g_on_path_redirected_method = nullptr;

// VFS JNI initialization is handled in jni_bridge.cpp JNI_OnLoad
// This file just provides VFS-specific JNI exports

// Helper to call Java callback
static void notify_path_redirected(JNIEnv* env, const char* original, const char* redirected) {
    if (g_vfs_callback_class && g_on_path_redirected_method) {
        jstring j_original = env->NewStringUTF(original);
        jstring j_redirected = env->NewStringUTF(redirected);
        env->CallStaticVoidMethod(g_vfs_callback_class, g_on_path_redirected_method,
                                  j_original, j_redirected);
        env->DeleteLocalRef(j_original);
        env->DeleteLocalRef(j_redirected);
    }
}

// Attach current thread if needed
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

// This can be called from native hooks to notify Java layer
extern "C" void sienna_vfs_notify_redirect(const char* original, const char* redirected) {
    JNIEnv* env = get_jni_env();
    if (env) {
        notify_path_redirected(env, original, redirected);
    }
}

// Detach thread if we attached it
extern "C" void sienna_vfs_detach_thread() {
    if (g_jvm) {
        g_jvm->DetachCurrentThread();
    }
}