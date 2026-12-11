package com.sienna.virtual.core.hook

import android.os.IBinder
import android.os.IInterface
import android.os.Parcel
import android.util.Log
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap

/**
 * MethodProxy - VirtualApp-style method proxying for binder hooks
 * Clean interface for intercepting specific binder transactions
 */
interface MethodProxy {
    fun onMethod(target: IBinder, method: Method, args: Array<out Any>?): Any?
}

/**
 * MethodInvocationProxy - Abstract base for service-specific proxies
 * Similar to VirtualApp's MethodInvocationProxy
 */
abstract class MethodInvocationProxy(
    private val target: IBinder,
    private val serviceName: String
) : InvocationHandler {

    private val methodProxies = ConcurrentHashMap<String, MethodProxy>()
    private val interfaceClass: Class<*>

    init {
        interfaceClass = getInterfaceClass(serviceName)
    }

    fun inject() {
        val proxy = Proxy.newProxyInstance(
            interfaceClass.classLoader,
            arrayOf(interfaceClass),
            this
        ) as IInterface
        replaceServiceInCache(serviceName, proxy.asBinder())
        Log.d("MethodInvocationProxy", "Injected proxy for $serviceName")
    }

    override fun invoke(proxy: Any, method: Method, args: Array<out Any>?): Any {
        val methodName = method.name
        val methodProxy = methodProxies[methodName]

        if (methodProxy != null) {
            return try {
                val result = methodProxy.onMethod(target, method, args)
                if (result != null) result else invokeOriginal(target, method, args)
            } catch (e: Exception) {
                Log.e("MethodInvocationProxy", "Hook error for $serviceName.$methodName", e)
                invokeOriginal(target, method, args)
            }
        }

        return invokeOriginal(target, method, args)
    }

    fun addMethodProxy(name: String, proxy: MethodProxy) {
        methodProxies[name] = proxy
    }

    protected fun getTarget(): IBinder = target

    protected fun invokeOriginal(target: IBinder, method: Method, args: Array<out Any>?): Any {
        val parcel = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            val code = getTransactionCode(method)
            parcel.writeInterfaceToken(getInterfaceDescriptor())
            writeArgs(parcel, args)
            target.transact(code, parcel, reply, 0)
            reply.setDataPosition(0)
            return readResult(reply, method.returnType)
        } catch (e: Exception) {
            throw RuntimeException("Binder transaction failed", e)
        } finally {
            parcel.recycle()
            reply.recycle()
        }
    }

    private fun getTransactionCode(method: Method): Int {
        val name = method.name
        var hash = 0
        for (i in name.indices) {
            hash = (31 * hash + name.codePointAt(i)).toInt()
        }
        return Math.abs(hash).remainder(999) + 1
    }

    private fun getInterfaceDescriptor(): String {
        return when (interfaceClass.simpleName) {
            "IActivityManager" -> "android.app.IActivityManager"
            "IPackageManager" -> "android.content.pm.IPackageManager"
            "IWindowManager" -> "android.view.IWindowManager"
            "ITelephonyRegistry" -> "com.android.internal.telephony.ITelephonyRegistry"
            "ILocationManager" -> "android.location.ILocationManager"
            "IClipboard" -> "android.content.IClipboard"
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

    private fun getInterfaceClass(serviceName: String): Class<*> {
        return when (serviceName) {
            "activity" -> Class.forName("android.app.IActivityManager")
            "package" -> Class.forName("android.content.pm.IPackageManager")
            "window" -> Class.forName("android.view.IWindowManager")
            "telephony.registry" -> Class.forName("com.android.internal.telephony.ITelephonyRegistry")
            "location" -> Class.forName("android.location.ILocationManager")
            "clipboard" -> Class.forName("android.content.IClipboard")
            else -> Class.forName("android.os.IInterface")
        }
    }

    private fun replaceServiceInCache(name: String, binder: IBinder) {
        try {
            val serviceManagerClass = Class.forName("android.os.ServiceManager")
            val cacheField = serviceManagerClass.getDeclaredField("sCache")
            cacheField.isAccessible = true
            val cache = cacheField.get(null) as? java.util.Map<*, *>
            cache?.put(name, binder)
        } catch (e: Exception) {
            Log.w("MethodInvocationProxy", "Failed to replace service in cache: $name", e)
        }
    }
}

/**
 * Static method proxy for VirtualApp-style ResultStaticMethodProxy
 */
class ResultStaticMethodProxy<T>(
    private val staticResult: T
) : MethodProxy {
    override fun onMethod(target: IBinder, method: Method, args: Array<out Any>?): Any? = staticResult
}

/**
 * Replace package name in method arguments
 */
class ReplacePkgMethodProxy(
    private val targetPkg: String
) : MethodProxy {
    override fun onMethod(target: IBinder, method: Method, args: Array<out Any>?): Any? {
        args?.forEachIndexed { index, arg ->
            if (arg is String && arg != targetPkg) {
                // Could replace package name in args
            }
        }
        return null // Continue to original
    }
}

/**
 * Replace UID in method arguments
 */
class ReplaceUidMethodProxy(
    private val virtualUid: Int
) : MethodProxy {
    override fun onMethod(target: IBinder, method: Method, args: Array<out Any>?): Any? {
        args?.forEachIndexed { index, arg ->
            if (arg is Int) {
                // Could replace UID
            }
        }
        return null
    }
}