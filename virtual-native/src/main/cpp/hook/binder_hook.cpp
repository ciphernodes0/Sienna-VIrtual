/**
 * Binder Hook Implementation
 * Intercepts Binder IPC transactions for system service hooking
 * Supports TelephonyManager, LocationManager, PackageManager, ActivityManager, etc.
 */

#include "sienna_hook.h"
#include <jni.h>
#include <android/log.h>
#include <binder/IPCThreadState.h>
#include <binder/ProcessState.h>
#include <binder/IServiceManager.h>
#include <binder/Parcel.h>
#include <string.h>

#define LOG_TAG "SiennaBinderHook"
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// ============================================================
// Service-specific Transaction Codes (from AOSP)
// ============================================================

// ITelephony (android.telephony.ITelephony)
#define TELEPHONY_GET_DEVICE_ID        1
#define TELEPHONY_GET_SUBSCRIBER_ID    2
#define TELEPHONY_GET_SIM_SERIAL       3
#define TELEPHONY_GET_LINE1_NUMBER     4
#define TELEPHONY_GET_IMEI             5
#define TELEPHONY_GET_MEID             6
#define TELEPHONY_GET_IMSI             7

// ILocationManager (android.location.ILocationManager)
#define LOCATION_GET_LAST_LOCATION     1
#define LOCATION_REQUEST_UPDATES       2
#define LOCATION_REMOVE_UPDATES        3

// IPackageManager (android.content.pm.IPackageManager)
#define PKG_GET_PACKAGE_INFO           1
#define PKG_GET_APPLICATION_INFO       2
#define PKG_QUERY_INTENT_ACTIVITIES    3
#define PKG_GET_INSTALLED_PACKAGES     4

// IActivityManager (android.app.IActivityManager)
#define AM_START_ACTIVITY              1
#define AM_START_SERVICE               2
#define AM_STOP_SERVICE                3

// ============================================================
// Global State
// ============================================================

static bool g_binder_hooks_installed = false;
static JavaVM* g_jvm = nullptr;

// Spoofed values cache
struct SpoofedValues {
    char imei[32] = "351234567890123";
    char meid[32] = "A0000012345678";
    char imsi[32] = "310260123456789";
    char sim_serial[32] = "8901234567891234567";
    char device_id[32] = "a1b2c3d4e5f6g7h8";
    char subscriber_id[32] = "310260123456789";
    char line1_number[32] = "+15551234567";
    double fake_latitude = 37.7749;
    double fake_longitude = -122.4194;
    double fake_altitude = 0.0;
    float fake_accuracy = 10.0f;
    bool has_fake_location = false;
} g_spoofed_values;

// Per-service hook callbacks
struct ServiceHook {
    const char* service_name;
    int (*hook_callback)(uint32_t code, void* data, void* reply, uint32_t flags);
};

static ServiceHook g_service_hooks[16];
static int g_service_hook_count = 0;

// Original transact function
static status_t (*g_orig_transact)(android::IBinder*, uint32_t, const android::Parcel&, android::Parcel*, uint32_t) = nullptr;

// ============================================================
// Helper Functions
// ============================================================

static void write_string_to_parcel(android::Parcel* parcel, const char* str) {
    if (str) {
        parcel->writeString16(android::String16(str));
    } else {
        parcel->writeString16(android::String16(""));
    }
}

static void write_int_to_parcel(android::Parcel* parcel, int val) {
    parcel->writeInt32(val);
}

static void write_double_to_parcel(android::Parcel* parcel, double val) {
    parcel->writeDouble(val);
}

static void write_location_to_parcel(android::Parcel* parcel, double lat, double lon, double alt, float acc) {
    // Write a Location object
    parcel->writeDouble(lat);      // latitude
    parcel->writeDouble(lon);      // longitude
    parcel->writeDouble(alt);      // altitude
    parcel->writeFloat(acc);       // accuracy
    parcel->writeInt64(0);         // time
    parcel->writeInt64(0);         // elapsedRealtimeNanos
    parcel->writeInt32(0);         // provider name index (we'll skip string for simplicity)
}

// ============================================================
// Telephony Hook Handler
// ============================================================

static int handle_telephony_hook(uint32_t code, void* data, void* reply, uint32_t flags) {
    android::Parcel* data_parcel = reinterpret_cast<android::Parcel*>(data);
    android::Parcel* reply_parcel = reinterpret_cast<android::Parcel*>(reply);

    // Read interface token
    data_parcel->readString16();

    switch (code) {
        case TELEPHONY_GET_DEVICE_ID:
        case TELEPHONY_GET_IMEI:
        case TELEPHONY_GET_MEID:
            LOGD("Telephony hook: getDeviceId/IMEI/MEID");
            write_string_to_parcel(reply_parcel, g_spoofed_values.imei);
            return 1; // Handled

        case TELEPHONY_GET_SUBSCRIBER_ID:
        case TELEPHONY_GET_IMSI:
            LOGD("Telephony hook: getSubscriberId/IMSI");
            write_string_to_parcel(reply_parcel, g_spoofed_values.imsi);
            return 1;

        case TELEPHONY_GET_SIM_SERIAL:
            LOGD("Telephony hook: getSimSerialNumber");
            write_string_to_parcel(reply_parcel, g_spoofed_values.sim_serial);
            return 1;

        case TELEPHONY_GET_LINE1_NUMBER:
            LOGD("Telephony hook: getLine1Number");
            write_string_to_parcel(reply_parcel, g_spoofed_values.line1_number);
            return 1;
    }
    return 0; // Not handled, continue with original
}

// ============================================================
// Location Hook Handler
// ============================================================

static int handle_location_hook(uint32_t code, void* data, void* reply, uint32_t flags) {
    android::Parcel* data_parcel = reinterpret_cast<android::Parcel*>(data);
    android::Parcel* reply_parcel = reinterpret_cast<android::Parcel*>(reply);

    data_parcel->readString16();

    if (code == LOCATION_GET_LAST_LOCATION && g_spoofed_values.has_fake_location) {
        LOGD("Location hook: getLastKnownLocation -> fake GPS");
        write_location_to_parcel(reply_parcel,
            g_spoofed_values.fake_latitude,
            g_spoofed_values.fake_longitude,
            g_spoofed_values.fake_altitude,
            g_spoofed_values.fake_accuracy);
        return 1;
    }
    return 0;
}

// ============================================================
// Package Manager Hook Handler (Signature Spoofing)
// ============================================================

static int handle_package_manager_hook(uint32_t code, void* data, void* reply, uint32_t flags) {
    // For GET_SIGNATURES, we'd need to modify the PackageInfo parcel
    // This is complex - simplified for now
    return 0;
}

// ============================================================
// Master Transaction Hook
// ============================================================

static status_t transact_hook(android::IBinder* binder, uint32_t code,
                              const android::Parcel& data, android::Parcel* reply, uint32_t flags) {
    // Check if we have a hook for this service
    for (int i = 0; i < g_service_hook_count; i++) {
        ServiceHook* hook = &g_service_hooks[i];
        if (hook->hook_callback) {
            int result = hook->hook_callback(code,
                const_cast<android::Parcel*>(&data), reply, flags);
            if (result != 0) {
                return android::NO_ERROR; // Handled
            }
        }
    }

    // Call original transact
    if (g_orig_transact) {
        return g_orig_transact(binder, code, data, reply, flags);
    }
    return android::NO_ERROR;
}

// ============================================================
// PLT Hook Installation for libbinder.so
// ============================================================

extern "C" int sienna_binder_install_hooks(JNIEnv* env) {
    if (g_binder_hooks_installed) return 0;

    env->GetJavaVM(&g_jvm);
    LOGD("Installing binder hooks...");

    // Register our service hooks
    g_service_hooks[g_service_hook_count++] = {"telephony", handle_telephony_hook};
    g_service_hooks[g_service_hook_count++] = {"location", handle_location_hook};
    g_service_hooks[g_service_hook_count++] = {"package", handle_package_manager_hook};

    // Hook IBinder::transact via PLT hooking
    // This uses the PLT hooking framework from plt_hook.cpp
    extern "C" int sienna_hook_symbol(const char* library_name, const char* symbol_name,
                       void* replacement, void** original_out);

    // Hook the transact method in libbinder.so
    // The symbol is _ZN7android7IBinder8transactEjRKNS_6ParcelEPS1_j
    // But we'll use the C++ mangled name
    int result = sienna_hook_symbol("libbinder.so",
        "_ZN7android7IBinder8transactEjRKNS_6ParcelEPS1_j",
        (void*)transact_hook, (void**)&g_orig_transact);

    if (result != 0) {
        LOGW("Failed to hook IBinder::transact, trying alternative...");
        // Try alternative symbol
        result = sienna_hook_symbol("libbinder.so", "transact",
            (void*)transact_hook, (void**)&g_orig_transact);
    }

    g_binder_hooks_installed = true;
    LOGD("Binder hooks installed (result=%d)", result);
    return result;
}

// ============================================================
// Service-specific Hook Registration
// ============================================================

extern "C" int sienna_binder_hook_service(const char* service_name, void* hook_callback) {
    if (!g_binder_hooks_installed) {
        sienna_binder_install_hooks(nullptr);
    }

    // Register the callback for this service
    for (int i = 0; i < g_service_hook_count; i++) {
        if (strcmp(g_service_hooks[i].service_name, service_name) == 0) {
            g_service_hooks[i].hook_callback =
                reinterpret_cast<int (*)(uint32_t, void*, void*, uint32_t)>(hook_callback);
            LOGD("Updated hook for service: %s", service_name);
            return 0;
        }
    }

    // Add new service hook
    if (g_service_hook_count < 16) {
        g_service_hooks[g_service_hook_count].service_name = service_name;
        g_service_hooks[g_service_hook_count].hook_callback =
            reinterpret_cast<int (*)(uint32_t, void*, void*, uint32_t)>(hook_callback);
        g_service_hook_count++;
        LOGD("Registered new hook for service: %s", service_name);
    }

    return 0;
}

extern "C" int sienna_binder_unhook_service(const char* service_name) {
    for (int i = 0; i < g_service_hook_count; i++) {
        if (strcmp(g_service_hooks[i].service_name, service_name) == 0) {
            g_service_hooks[i].hook_callback = nullptr;
            LOGD("Unhooked service: %s", service_name);
            return 0;
        }
    }
    return -1;
}

// ============================================================
// Public API for Setting Spoofed Values (called from Java)
// ============================================================

extern "C" void sienna_binder_set_spoofed_imei(const char* imei) {
    if (imei) strncpy(g_spoofed_values.imei, imei, sizeof(g_spoofed_values.imei) - 1);
}

extern "C" void sienna_binder_set_spoofed_imsi(const char* imsi) {
    if (imsi) strncpy(g_spoofed_values.imsi, imsi, sizeof(g_spoofed_values.imsi) - 1);
}

extern "C" void sienna_binder_set_spoofed_device_id(const char* device_id) {
    if (device_id) strncpy(g_spoofed_values.device_id, device_id, sizeof(g_spoofed_values.device_id) - 1);
}

extern "C" void sienna_binder_set_fake_location(double lat, double lon, double alt, float acc) {
    g_spoofed_values.fake_latitude = lat;
    g_spoofed_values.fake_longitude = lon;
    g_spoofed_values.fake_altitude = alt;
    g_spoofed_values.fake_accuracy = acc;
    g_spoofed_values.has_fake_location = true;
}

// ============================================================
// JNI Exports
// ============================================================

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

// JNI methods for setting spoofed values
extern "C" JNIEXPORT void JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_setSpoofedImei(
    JNIEnv* env, jclass clazz, jstring imei) {
    const char* c_imei = env->GetStringUTFChars(imei, nullptr);
    sienna_binder_set_spoofed_imei(c_imei);
    env->ReleaseStringUTFChars(imei, c_imei);
}

extern "C" JNIEXPORT void JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_setSpoofedImsi(
    JNIEnv* env, jclass clazz, jstring imsi) {
    const char* c_imsi = env->GetStringUTFChars(imsi, nullptr);
    sienna_binder_set_spoofed_imsi(c_imsi);
    env->ReleaseStringUTFChars(imsi, c_imsi);
}

extern "C" JNIEXPORT void JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_setSpoofedDeviceId(
    JNIEnv* env, jclass clazz, jstring device_id) {
    const char* c_device_id = env->GetStringUTFChars(device_id, nullptr);
    sienna_binder_set_spoofed_device_id(c_device_id);
    env->ReleaseStringUTFChars(device_id, c_device_id);
}

extern "C" JNIEXPORT void JNICALL
Java_com_sienna_virtual_native_hook_NativeHook_setFakeLocation(
    JNIEnv* env, jclass clazz, jdouble lat, jdouble lon, jdouble alt, jfloat acc) {
    sienna_binder_set_fake_location(lat, lon, alt, acc);
}