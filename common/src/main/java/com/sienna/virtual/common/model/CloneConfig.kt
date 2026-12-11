package com.sienna.virtual.common.model

import android.os.Parcel
import android.os.Parcelable
import kotlinx.serialization.Serializable

/**
 * Configuration for a cloned app instance.
 * Each clone gets a unique userId and isolated storage.
 */
@Serializable
data class CloneConfig(
    val id: String, // Unique clone identifier (UUID)
    val packageName: String, // Target app package name
    val displayName: String, // User-visible name (e.g., "WhatsApp Clone 1")
    val userId: Int, // Virtual user ID (0-19 for :p0-:p19)
    val processName: String, // Process name (e.g., ":p0")
    val iconBadge: IconBadge = IconBadge.NONE,
    val storagePath: String = "", // Auto-generated if empty
    val externalStoragePath: String = "", // Auto-generated if empty
    val spoofSignature: Boolean = true,
    val randomizeDeviceId: Boolean = true,
    val fakeGpsEnabled: Boolean = false,
    val fakeGpsLocation: GpsLocation? = null,
    val networkIsolation: Boolean = false,
    val allowedNetworkTypes: Set<NetworkType> = setOf(NetworkType.WIFI, NetworkType.MOBILE),
    val autoStart: Boolean = false,
    val keepAlive: Boolean = false,
    val resourceLimits: ResourceLimits = ResourceLimits(),
    val customEnvVars: Map<String, String> = emptyMap(),
    val createdAt: Long = System.currentTimeMillis(),
    val lastLaunchedAt: Long = 0,
    val launchCount: Int = 0,
    val isEnabled: Boolean = true,
) : Parcelable {

    constructor(parcel: Parcel) : this(
        id = parcel.readString() ?: "",
        packageName = parcel.readString() ?: "",
        displayName = parcel.readString() ?: "",
        userId = parcel.readInt(),
        processName = parcel.readString() ?: "",
        iconBadge = IconBadge.valueOf(parcel.readString() ?: "NONE"),
        storagePath = parcel.readString() ?: "",
        externalStoragePath = parcel.readString() ?: "",
        spoofSignature = parcel.readInt() != 0,
        randomizeDeviceId = parcel.readInt() != 0,
        fakeGpsEnabled = parcel.readInt() != 0,
        fakeGpsLocation = parcel.readParcelable(GpsLocation::class.java.classLoader),
        networkIsolation = parcel.readInt() != 0,
        allowedNetworkTypes = parcel.readArraySet(NetworkType::class.java.classLoader)?.toSet() ?: setOf(NetworkType.WIFI, NetworkType.MOBILE),
        autoStart = parcel.readInt() != 0,
        keepAlive = parcel.readInt() != 0,
        resourceLimits = parcel.readParcelable(ResourceLimits::class.java.classLoader) ?: ResourceLimits(),
        customEnvVars = parcel.readHashMap(String::class.java.classLoader)?.map { (it.key as String) to (it.value as String) }?.toMap() ?: emptyMap(),
        createdAt = parcel.readLong(),
        lastLaunchedAt = parcel.readLong(),
        launchCount = parcel.readInt(),
        isEnabled = parcel.readInt() != 0,
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(id)
        parcel.writeString(packageName)
        parcel.writeString(displayName)
        parcel.writeInt(userId)
        parcel.writeString(processName)
        parcel.writeString(iconBadge.name)
        parcel.writeString(storagePath)
        parcel.writeString(externalStoragePath)
        parcel.writeInt(if (spoofSignature) 1 else 0)
        parcel.writeInt(if (randomizeDeviceId) 1 else 0)
        parcel.writeInt(if (fakeGpsEnabled) 1 else 0)
        parcel.writeParcelable(fakeGpsLocation, flags)
        parcel.writeInt(if (networkIsolation) 1 else 0)
        parcel.writeArraySet(allowedNetworkTypes.toTypedArray())
        parcel.writeInt(if (autoStart) 1 else 0)
        parcel.writeInt(if (keepAlive) 1 else 0)
        parcel.writeParcelable(resourceLimits, flags)
        parcel.writeMap(customEnvVars)
        parcel.writeLong(createdAt)
        parcel.writeLong(lastLaunchedAt)
        parcel.writeInt(launchCount)
        parcel.writeInt(if (isEnabled) 1 else 0)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<CloneConfig> = object : Parcelable.Creator<CloneConfig> {
            override fun createFromParcel(parcel: Parcel): CloneConfig = CloneConfig(parcel)
            override fun newArray(size: Int): Array<CloneConfig?> = arrayOfNulls(size)
        }

        /**
         * Generate default storage paths for a clone
         */
        fun generatePaths(hostPackageName: String, config: CloneConfig): CloneConfig {
            val baseDataPath = "/data/data/$hostPackageName/virtual/data/user/${config.userId}/${config.packageName}"
            val baseExternalPath = "/sdcard/Android/data/$hostPackageName/virtual/sdcard/user/${config.userId}/${config.packageName}"
            return config.copy(
                storagePath = baseDataPath,
                externalStoragePath = baseExternalPath,
            )
        }

        /**
         * Create a new clone config with auto-assigned userId
         */
        fun createNew(
            packageName: String,
            displayName: String,
            nextUserId: Int,
            hostPackageName: String,
            spoofSignature: Boolean = true,
            randomizeDeviceId: Boolean = true,
            fakeGpsEnabled: Boolean = false,
            fakeGpsLocation: GpsLocation? = null,
            networkIsolation: Boolean = false,
            iconBadge: IconBadge = IconBadge.NONE
        ): CloneConfig {
            val processName = ":p$nextUserId"
            val config = CloneConfig(
                id = java.util.UUID.randomUUID().toString(),
                packageName = packageName,
                displayName = displayName,
                userId = nextUserId,
                processName = processName,
                iconBadge = iconBadge,
                spoofSignature = spoofSignature,
                randomizeDeviceId = randomizeDeviceId,
                fakeGpsEnabled = fakeGpsEnabled,
                fakeGpsLocation = fakeGpsLocation,
                networkIsolation = networkIsolation,
            )
            return generatePaths(hostPackageName, config)
        }
    }
}

/**
 * Icon badge options for clone identification
 */
enum class IconBadge {
    NONE,
    NUMBER_1,
    NUMBER_2,
    NUMBER_3,
    NUMBER_4,
    NUMBER_5,
    LETTER_A,
    LETTER_B,
    LETTER_C,
    CUSTOM,
}

/**
 * GPS location for fake location spoofing
 */
@Serializable
data class GpsLocation(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double = 0.0,
    val accuracy: Float = 10.0f,
    val bearing: Float = 0.0f,
    val speed: Float = 0.0f,
    val timestamp: Long = System.currentTimeMillis(),
) : Parcelable {

    constructor(parcel: Parcel) : this(
        latitude = parcel.readDouble(),
        longitude = parcel.readDouble(),
        altitude = parcel.readDouble(),
        accuracy = parcel.readFloat(),
        bearing = parcel.readFloat(),
        speed = parcel.readFloat(),
        timestamp = parcel.readLong(),
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeDouble(latitude)
        parcel.writeDouble(longitude)
        parcel.writeDouble(altitude)
        parcel.writeFloat(accuracy)
        parcel.writeFloat(bearing)
        parcel.writeFloat(speed)
        parcel.writeLong(timestamp)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<GpsLocation> = object : Parcelable.Creator<GpsLocation> {
            override fun createFromParcel(parcel: Parcel): GpsLocation = GpsLocation(parcel)
            override fun newArray(size: Int): Array<GpsLocation?> = arrayOfNulls(size)
        }
    }
}

/**
 * Network type restrictions
 */
enum class NetworkType {
    WIFI,
    MOBILE,
    ETHERNET,
    VPN,
}

/**
 * Resource limits for clone process
 */
@Serializable
data class ResourceLimits(
    val maxMemoryMb: Int = 512, // Max Java heap
    val maxCpuPercent: Int = 100, // CPU quota
    val maxFds: Int = 1024, // Max file descriptors
    val maxThreads: Int = 100,
) : Parcelable {

    constructor(parcel: Parcel) : this(
        maxMemoryMb = parcel.readInt(),
        maxCpuPercent = parcel.readInt(),
        maxFds = parcel.readInt(),
        maxThreads = parcel.readInt(),
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeInt(maxMemoryMb)
        parcel.writeInt(maxCpuPercent)
        parcel.writeInt(maxFds)
        parcel.writeInt(maxThreads)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<ResourceLimits> = object : Parcelable.Creator<ResourceLimits> {
            override fun createFromParcel(parcel: Parcel): ResourceLimits = ResourceLimits(parcel)
            override fun newArray(size: Int): Array<ResourceLimits?> = arrayOfNulls(size)
        }
    }
}