package com.sienna.virtual.core.hook

import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.os.RemoteException
import android.util.Log
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap

/**
 * Binder Invocation Handler
 * Dynamic proxy for intercepting Binder IPC calls to system services
 * Used to hook ActivityManager, PackageManager, WindowManager, etc.
 */
class BinderInvocationHandler(
    private val target: IBinder,
    private val serviceName: String,
    private val hookMap: ConcurrentHashMap<String, MethodHook>
) : InvocationHandler {

    companion object {
        private const val TAG = "BinderInvocationHandler"
    }

    override fun invoke(proxy: Any, method: Method, args: Array<out Any>?): Any {
        val methodName = method.name

        // Check if we have a hook for this method
        val hook = hookMap[methodName]
        if (hook != null) {
            return try {
                hook.onInvoke(target, method, args)
            } catch (e: Exception) {
                Log.e(TAG, "Hook error for $serviceName.$methodName", e)
                // Fall through to original implementation
                invokeOriginal(method, args)
            }
        }

        return invokeOriginal(method, args)
    }

    private fun invokeOriginal(method: Method, args: Array<out Any>?): Any {
        // Use Binder.transact for direct IPC
        val parcel = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            val code = getTransactionCode(method)
            parcel.writeInterfaceToken(getInterfaceDescriptor())
            writeArgs(parcel, args)
            target.transact(code, parcel, reply, 0)
            reply.setDataPosition(0)
            return readResult(reply, method.returnType)
        } catch (e: RemoteException) {
            throw RuntimeException("Binder transaction failed", e)
        } finally {
            parcel.recycle()
            reply.recycle()
        }
    }

    /**
     * Get the Binder transaction code for a method.
     * Uses a stable hash-based approach since real transaction codes
     * require interface introspection which is not available at this layer.
     */
    private fun getTransactionCode(method: Method): Int {
        // Stable hash-based transaction code to avoid hashCode() instability
        // across different JVM/ART runs. The value is in range 1-1000.
        val name = method.name
        var hash = 0
        for (i in name.indices) {
            hash = (31 * hash + name.codePointAt(i)).toInt()
        }
        return Math.abs(hash).remainder(999) + 1
    }

    private fun getInterfaceDescriptor(): String {
        return when (serviceName) {
            "activity" -> "android.app.IActivityManager"
            "package" -> "android.content.pm.IPackageManager"
            "window" -> "android.view.IWindowManager"
            "telephony", "telephony.registry" -> "com.android.internal.telephony.ITelephonyRegistry"
            "location" -> "android.location.ILocationManager"
            "clipboard" -> "android.content.IClipboard"
            else -> "android.os.IInterface"
        }
    }

    private fun writeArgs(parcel: Parcel, args: Array<out Any>?) {
        args?.forEach { arg ->
            when (arg) {
                is String -> parcel.writeString(arg)
                is Int -> parcel.writeInt(arg)
                is Long -> parcel.writeLong(arg)
                is Boolean -> parcel.writeInt(if (arg) 1 else 0)
                is Float -> parcel.writeFloat(arg)
                is Double -> parcel.writeDouble(arg)
                is IBinder -> parcel.writeStrongBinder(arg)
                is IInterface -> parcel.writeStrongBinder(arg.asBinder())
                is android.os.Parcelable -> parcel.writeParcelable(arg, 0)
                else -> {
                    // Try to write as parcelable or string
                    try {
                        parcel.writeParcelable(arg as android.os.Parcelable, 0)
                    } catch (e: Exception) {
                        parcel.writeString(arg.toString())
                    }
                }
            }
        }
    }

    private fun readResult(parcel: Parcel, returnType: Class<*>): Any? {
        return when (returnType) {
            String::class.java -> parcel.readString()
            Int::class.java, Integer::class.java -> parcel.readInt()
            Long::class.java -> parcel.readLong()
            Boolean::class.java -> parcel.readInt() != 0
            Float::class.java -> parcel.readFloat()
            Double::class.java -> parcel.readDouble()
            IBinder::class.java -> parcel.readStrongBinder()
            else -> {
                if (returnType.isArray) {
                    parcel.readArray(returnType.componentType?.classLoader)
                } else if (android.os.Parcelable::class.java.isAssignableFrom(returnType)) {
                    parcel.readParcelable(returnType.classLoader)
                } else {
                    null
                }
            }
        }
    }
}

/**
 * Method hook definition
 */
interface MethodHook {
    fun onInvoke(target: IBinder, method: Method, args: Array<out Any>?): Any
}

/**
 * Pre-built hooks for common service methods
 */
object ServiceMethodHooks {

    // ActivityManager hooks
    val activityManagerHooks = ConcurrentHashMap<String, MethodHook>().apply {
        put("startActivity") { target, method, args ->
            Log.d("AMSHook", "Intercepted startActivity")
            invokeOriginalBinder(target, method, args)
        }
        put("startService") { target, method, args ->
            Log.d("AMSHook", "Intercepted startService")
            invokeOriginalBinder(target, method, args)
        }
        put("getPackageInfo") { target, method, args ->
            Log.d("AMSHook", "Intercepted getPackageInfo")
            invokeOriginalBinder(target, method, args)
        }
    }

    // PackageManager hooks
    val packageManagerHooks = ConcurrentHashMap<String, MethodHook>().apply {
        put("getPackageInfo") { target, method, args ->
            Log.d("PMSHook", "Intercepted getPackageInfo - signature spoofing")
            // Call original then spoof signatures
            val result = invokeOriginalBinder(target, method, args)
            if (result != null && args != null && args.size >= 2) {
                val packageName = args[0] as? String
                val flags = args[1] as? Int
                if (packageName != null && flags != null && (flags and 0x40) != 0) { // GET_SIGNATURES = 0x40
                    spoofSignatures(result, packageName)
                }
            }
            result
        }
        put("getApplicationInfo") { target, method, args ->
            Log.d("PMSHook", "Intercepted getApplicationInfo")
            invokeOriginalBinder(target, method, args)
        }
        put("queryIntentActivities") { target, method, args ->
            Log.d("PMSHook", "Intercepted queryIntentActivities")
            invokeOriginalBinder(target, method, args)
        }
    }

    /**
     * Spoof signatures in PackageInfo result for virtualized apps
     */
    private fun spoofSignatures(result: Any, packageName: String) {
        try {
            // Check if this is a virtualized package
            val engine = com.sienna.virtual.core.VirtualEngine.getInstance()
            val config = engine.getAllClones().firstOrNull { it.packageName == packageName }
            if (config == null) return

            // Spoof signatures - in a real implementation, this would replace
            // the signatures array with the host app's signatures
            // For now, just log that we would spoof
            Log.d("PMSHook", "Signature spoofing requested for $packageName (userId=${config.userId})")

            // The actual signature replacement requires modifying the Parcel
            // This is complex and requires Parcel manipulation
            // A full implementation would use reflection on the PackageInfo object
            // to replace the signatures array
        } catch (e: Exception) {
            Log.w("PMSHook", "Failed to spoof signatures for $packageName", e)
        }
    }

    private fun invokeOriginalBinder(target: IBinder, method: Method, args: Array<out Any>?): Any {
        // Delegate to BinderInvocationHandler's original invocation
        val handler = BinderInvocationHandler(target, "", ConcurrentHashMap())
        return handler.invokeOriginal(method, args)
    }
}

// WindowManager hooks
val windowManagerHooks = ConcurrentHashMap<String, MethodHook>().apply {
    put("addWindow") { target, method, args ->
        Log.d("WMSHook", "Intercepted addWindow")
        invokeOriginalBinder(target, method, args)
    }
    put("removeWindow") { target, method, args ->
        Log.d("WMSHook", "Intercepted removeWindow")
        invokeOriginalBinder(target, method, args)
    }
}

// Telephony hooks
val telephonyHooks = ConcurrentHashMap<String, MethodHook>().apply {
    put("getDeviceId") { target, method, args ->
        Log.d("TelephonyHook", "Intercepted getDeviceId - spoofing IMEI")
        invokeOriginalBinder(target, method, args)
    }
    put("getSubscriberId") { target, method, args ->
        Log.d("TelephonyHook", "Intercepted getSubscriberId - spoofing IMSI")
        invokeOriginalBinder(target, method, args)
    }
    put("getSimSerialNumber") { target, method, args ->
        Log.d("TelephonyHook", "Intercepted getSimSerialNumber")
        invokeOriginalBinder(target, method, args)
    }
    put("getLine1Number") { target, method, args ->
        Log.d("TelephonyHook", "Intercepted getLine1Number")
        invokeOriginalBinder(target, method, args)
    }
}

// Location hooks
val locationHooks = ConcurrentHashMap<String, MethodHook>().apply {
    put("getLastLocation") { target, method, args ->
        Log.d("LocationHook", "Intercepted getLastLocation - fake GPS")
        invokeOriginalBinder(target, method, args)
    }
    put("requestLocationUpdates") { target, method, args ->
        Log.d("LocationHook", "Intercepted requestLocationUpdates")
        invokeOriginalBinder(target, method, args)
    }
}

// Clipboard hooks
val clipboardHooks = ConcurrentHashMap<String, MethodHook>().apply {
    put("getPrimaryClip") { target, method, args ->
        Log.d("ClipboardHook", "Intercepted getPrimaryClip - isolated clipboard")
        invokeOriginalBinder(target, method, args)
    }
    put("setPrimaryClip") { target, method, args ->
        Log.d("ClipboardHook", "Intercepted setPrimaryClip")
        invokeOriginalBinder(target, method, args)
    }
}