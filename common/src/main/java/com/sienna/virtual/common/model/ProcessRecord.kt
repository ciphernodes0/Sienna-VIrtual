package com.sienna.virtual.common.model

import android.os.Parcel
import android.os.Parcelable
import kotlinx.serialization.Serializable

/**
 * Runtime information about a virtual process hosting a clone.
 */
@Serializable
data class ProcessRecord(
    val userId: Int,
    val processName: String, // e.g., ":p0"
    val pid: Int = 0, // Actual OS PID when running
    val packageName: String, // Target app package name
    val cloneId: String, // Associated CloneConfig.id
    val state: ProcessState = ProcessState.STOPPED,
    val startedAt: Long = 0,
    val lastActivityAt: Long = 0,
    val componentCount: Int = 0, // Number of loaded components (activities, services, etc.)
    val memoryUsageKb: Long = 0,
    val cpuTimeMs: Long = 0,
    val threadCount: Int = 0,
    val isPersistent: Boolean = false,
    val adj: Int = 100, // OOM adj
    val schedulerGroup: Int = 0,
) : Parcelable {

    constructor(parcel: Parcel) : this(
        userId = parcel.readInt(),
        processName = parcel.readString() ?: "",
        pid = parcel.readInt(),
        packageName = parcel.readString() ?: "",
        cloneId = parcel.readString() ?: "",
        state = ProcessState.valueOf(parcel.readString() ?: "STOPPED"),
        startedAt = parcel.readLong(),
        lastActivityAt = parcel.readLong(),
        componentCount = parcel.readInt(),
        memoryUsageKb = parcel.readLong(),
        cpuTimeMs = parcel.readLong(),
        threadCount = parcel.readInt(),
        isPersistent = parcel.readInt() != 0,
        adj = parcel.readInt(),
        schedulerGroup = parcel.readInt(),
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeInt(userId)
        parcel.writeString(processName)
        parcel.writeInt(pid)
        parcel.writeString(packageName)
        parcel.writeString(cloneId)
        parcel.writeString(state.name)
        parcel.writeLong(startedAt)
        parcel.writeLong(lastActivityAt)
        parcel.writeInt(componentCount)
        parcel.writeLong(memoryUsageKb)
        parcel.writeLong(cpuTimeMs)
        parcel.writeInt(threadCount)
        parcel.writeInt(if (isPersistent) 1 else 0)
        parcel.writeInt(adj)
        parcel.writeInt(schedulerGroup)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<ProcessRecord> = object : Parcelable.Creator<ProcessRecord> {
            override fun createFromParcel(parcel: Parcel): ProcessRecord = ProcessRecord(parcel)
            override fun newArray(size: Int): Array<ProcessRecord?> = arrayOfNulls(size)
        }
    }
}

/**
 * Process lifecycle states
 */
enum class ProcessState {
    STOPPED,       // Not running
    STARTING,      // Process creation in progress
    RUNNING,       // Actively running
    BACKGROUND,    // Running but not foreground
    RESTARTING,    // Crashed, waiting to restart
    CRASHED,       // Crashed, not restarting
    KILLING,       // Being killed
    FROZEN,        // Frozen (cached but not running)
}

/**
 * Virtual component record for tracking loaded components
 */
@Serializable
data class ComponentRecord(
    val componentName: String, // Full component class name
    val componentType: ComponentType,
    val packageName: String,
    val userId: Int,
    val processName: String,
    val isStub: Boolean = false, // Whether this is a stub component
    val realComponentName: String? = null, // Real target if stub
    val enabled: Boolean = true,
    val lastUsedAt: Long = 0,
) : Parcelable {

    constructor(parcel: Parcel) : this(
        componentName = parcel.readString() ?: "",
        componentType = ComponentType.valueOf(parcel.readString() ?: "ACTIVITY"),
        packageName = parcel.readString() ?: "",
        userId = parcel.readInt(),
        processName = parcel.readString() ?: "",
        isStub = parcel.readInt() != 0,
        realComponentName = parcel.readString(),
        enabled = parcel.readInt() != 0,
        lastUsedAt = parcel.readLong(),
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(componentName)
        parcel.writeString(componentType.name)
        parcel.writeString(packageName)
        parcel.writeInt(userId)
        parcel.writeString(processName)
        parcel.writeInt(if (isStub) 1 else 0)
        parcel.writeString(realComponentName)
        parcel.writeInt(if (enabled) 1 else 0)
        parcel.writeLong(lastUsedAt)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<ComponentRecord> = object : Parcelable.Creator<ComponentRecord> {
            override fun createFromParcel(parcel: Parcel): ComponentRecord = ComponentRecord(parcel)
            override fun newArray(size: Int): Array<ComponentRecord?> = arrayOfNulls(size)
        }
    }
}

enum class ComponentType {
    ACTIVITY,
    SERVICE,
    RECEIVER,
    PROVIDER,
}