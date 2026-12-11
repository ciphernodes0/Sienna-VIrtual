package com.sienna.virtual.core.service

import android.content.Context
import android.telephony.TelephonyManager
import android.util.Log
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.native.hook.NativeHook
import java.util.Random
import java.util.concurrent.ConcurrentHashMap

/**
 * Virtual Telephony Manager
 * Spoofs device identifiers (IMEI, IMSI, SIM serial, etc.) for privacy
 */
object VTelephonyManager {

    private const val TAG = "VTelephonyManager"

    private val sDeviceIdCache = ConcurrentHashMap<String, TelephonyIds>()
    private val sRandom = Random()

    data class TelephonyIds(
        val imei: String,
        val meid: String,
        val imsi: String,
        val simSerial: String,
        val deviceId: String,
        val subscriberId: String,
        val line1Number: String,
        val networkOperator: String,
        val networkOperatorName: String,
        val simOperator: String,
        val simOperatorName: String,
        val simCountryIso: String,
        val networkCountryIso: String,
    )

    fun getService(context: Context): TelephonyManager {
        val config = findCloneConfig(context)
        if (config != null && config.randomizeDeviceId) {
            return createVirtualTelephonyManager(config)
        }
        return context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    }

    private fun findCloneConfig(context: Context): CloneConfig? {
        if (context is com.sienna.virtual.core.client.VContextWrapper) {
            return VirtualEngine.getInstance().getCloneByPackage(context.packageName)
        }
        return null
    }

    private fun createVirtualTelephonyManager(config: CloneConfig): TelephonyManager {
        val baseManager = VirtualEngine.getInstance().hostContext.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val ids = getOrCreateIds(config)

        // Create a proxy that overrides device identifiers
        return java.lang.reflect.Proxy.newProxyInstance(
            TelephonyManager::class.java.classLoader,
            arrayOf(TelephonyManager::class.java),
            TelephonyInvocationHandler(baseManager, ids)
        ) as TelephonyManager
    }

    private fun getOrCreateIds(config: CloneConfig): TelephonyIds {
        return sDeviceIdCache.getOrPut(config.id) {
            generateRandomIds(config)
        }
    }

    private fun generateRandomIds(config: CloneConfig): TelephonyIds {
        // Generate valid-looking but random identifiers
        return TelephonyIds(
            imei = generateImei(),
            meid = generateMeid(),
            imsi = generateImsi(),
            simSerial = generateSimSerial(),
            deviceId = generateDeviceId(),
            subscriberId = generateImsi(),
            line1Number = generatePhoneNumber(),
            networkOperator = "310260", // T-Mobile US
            networkOperatorName = "T-Mobile",
            simOperator = "310260",
            simOperatorName = "T-Mobile",
            simCountryIso = "us",
            networkCountryIso = "us",
        )
    }

    private fun generateImei(): String {
        // Generate a valid IMEI (15 digits with Luhn check)
        val digits = IntArray(14) { sRandom.nextInt(10) }
        var sum = 0
        for (i in 0 until 14) {
            var digit = digits[i]
            if (i % 2 == 0) {
                digit *= 2
                if (digit > 9) digit -= 9
            }
            sum += digit
        }
        val checkDigit = (10 - (sum % 10)) % 10
        return digits.joinToString("") + checkDigit
    }

    private fun generateMeid(): String {
        // MEID is 14 hex digits
        return (0 until 14).map { "0123456789ABCDEF"[sRandom.nextInt(16)] }.joinToString("")
    }

    private fun generateImsi(): String {
        // IMSI: MCC (3) + MNC (2-3) + MSIN (up to 10)
        return "310260" + (0 until 10).map { "0123456789"[sRandom.nextInt(10)] }.joinToString("")
    }

    private fun generateSimSerial(): String {
        // ICCID: 19-20 digits
        return "890123456789" + (0 until 8).map { "0123456789"[sRandom.nextInt(10)] }.joinToString("")
    }

    private fun generateDeviceId(): String {
        // Android ID - 16 hex chars
        return (0 until 16).map { "0123456789abcdef"[sRandom.nextInt(16)] }.joinToString("")
    }

    private fun generatePhoneNumber(): String {
        return "+1${(0 until 10).map { "0123456789"[sRandom.nextInt(10)] }.joinToString("")}"
    }

    private class TelephonyInvocationHandler(
        private val base: TelephonyManager,
        private val ids: TelephonyIds
    ) : java.lang.reflect.InvocationHandler {

        override fun invoke(proxy: Any, method: java.lang.reflect.Method, args: Array<out Any>?): Any {
            return when (method.name) {
                "getImei" -> ids.imei
                "getMeid" -> ids.meid
                "getImsi" -> ids.imsi
                "getSimSerialNumber" -> ids.simSerial
                "getDeviceId" -> ids.deviceId
                "getSubscriberId" -> ids.subscriberId
                "getLine1Number" -> ids.line1Number
                "getNetworkOperator" -> ids.networkOperator
                "getNetworkOperatorName" -> ids.networkOperatorName
                "getSimOperator" -> ids.simOperator
                "getSimOperatorName" -> ids.simOperatorName
                "getSimCountryIso" -> ids.simCountryIso
                "getNetworkCountryIso" -> ids.networkCountryIso
                "getPhoneType" -> base.phoneType
                "getSimState" -> base.simState
                "getVoiceMailNumber" -> base.voiceMailNumber
                else -> method.invoke(base, *args?.toTypedArray() ?: emptyArray())
            }
        }
    }

    fun applySpoofedIds(config: CloneConfig) {
        val ids = getOrCreateIds(config)
        NativeHook.setSpoofedImei(ids.imei)
        NativeHook.setSpoofedImsi(ids.imsi)
        NativeHook.setSpoofedDeviceId(ids.deviceId)
        Log.d(TAG, "Applied spoofed IDs for ${config.displayName}: IMEI=${ids.imei}, IMSI=${ids.imsi}")
    }

    init {
        Log.i(TAG, "VTelephonyManager initialized")
    }
}