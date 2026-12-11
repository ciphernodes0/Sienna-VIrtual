package com.sienna.virtual.core.service

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.model.GpsLocation
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.native.hook.NativeHook
import java.lang.reflect.Proxy

/**
 * Virtual Location Manager
 * Provides fake GPS location for clones that enable location spoofing
 */
object VLocationManager {

    private const val TAG = "VLocationManager"

    fun getService(context: Context): LocationManager {
        val config = findCloneConfig(context)
        if (config != null && config.fakeGpsEnabled) {
            return createVirtualLocationManager(config)
        }
        return context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    }

    private fun findCloneConfig(context: Context): CloneConfig? {
        if (context is com.sienna.virtual.core.client.VContextWrapper) {
            return VirtualEngine.getInstance().getCloneByPackage(context.packageName)
        }
        return null
    }

    private fun createVirtualLocationManager(config: CloneConfig): LocationManager {
        val baseManager = VirtualEngine.getInstance().hostContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val fakeLocation = config.fakeGpsLocation ?: GpsLocation(0.0, 0.0)

        // Also set native hook for fake GPS
        NativeHook.setFakeLocation(
            fakeLocation.latitude,
            fakeLocation.longitude,
            fakeLocation.altitude,
            fakeLocation.accuracy
        )

        return Proxy.newProxyInstance(
            LocationManager::class.java.classLoader,
            arrayOf(LocationManager::class.java),
            LocationInvocationHandler(baseManager, fakeLocation)
        ) as LocationManager
    }

    private class LocationInvocationHandler(
        private val base: LocationManager,
        private val fakeLocation: GpsLocation
    ) : java.lang.reflect.InvocationHandler {

        private val sFakeLocation = createFakeLocation(fakeLocation)

        override fun invoke(proxy: Any, method: java.lang.reflect.Method, args: Array<out Any>?): Any {
            return when (method.name) {
                "getLastKnownLocation" -> {
                    sFakeLocation
                }
                "getCurrentLocation" -> {
                    // Async - would need callback handling
                    sFakeLocation
                }
                "requestLocationUpdates" -> {
                    // Return dummy pending intent or handle specially
                    Log.d(TAG, "requestLocationUpdates called - using fake GPS")
                    base.requestLocationUpdates(*args?.toTypedArray() ?: emptyArray())
                }
                "removeUpdates" -> {
                    base.removeUpdates(*args?.toTypedArray() ?: emptyArray())
                }
                "getProviders" -> {
                    base.providers
                }
                "getProvider" -> {
                    base.getProvider(*args?.toTypedArray() ?: emptyArray())
                }
                "getBestProvider" -> {
                    "gps"
                }
                "isProviderEnabled" -> {
                    true
                }
                else -> method.invoke(base, *args?.toTypedArray() ?: emptyArray())
            }
        }

        private fun createFakeLocation(gps: GpsLocation): Location {
            return Location("gps").apply {
                latitude = gps.latitude
                longitude = gps.longitude
                altitude = gps.altitude
                accuracy = gps.accuracy
                bearing = gps.bearing
                speed = gps.speed
                time = gps.timestamp
                elapsedRealtimeNanos = System.nanoTime()
            }
        }
    }

    init {
        Log.i(TAG, "VLocationManager initialized")
    }
}