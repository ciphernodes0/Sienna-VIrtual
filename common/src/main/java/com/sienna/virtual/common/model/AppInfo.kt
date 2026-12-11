package com.sienna.virtual.common.model

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.graphics.drawable.Drawable
import android.os.Parcel
import android.os.Parcelable
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable

/**
 * Represents information about an installed or cloneable application.
 * Used for displaying apps in the launcher and for clone creation.
 */
@Serializable
data class AppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val icon: Drawable? = null, // Not serialized, loaded at runtime
    val sourceDir: String, // Path to base APK
    val splitSourceDirs: List<String> = emptyList(),
    val nativeLibraryDir: String? = null,
    val primaryCpuAbi: String? = null,
    val secondaryCpuAbi: String? = null,
    val targetSdkVersion: Int,
    val minSdkVersion: Int,
    val flags: Int = 0, // ApplicationInfo flags
    val isSystemApp: Boolean = false,
    val isUpdatedSystemApp: Boolean = false,
    val installLocation: Int = 0,
    val installTime: Long = 0,
    val updateTime: Long = 0,
    val sharedUserId: String? = null,
    val sharedUserLabel: Int = 0,
    val permissions: List<String> = emptyList(),
    val activities: List<ComponentInfo> = emptyList(),
    val services: List<ComponentInfo> = emptyList(),
    val receivers: List<ComponentInfo> = emptyList(),
    val providers: List<ProviderInfo> = emptyList(),
) : Parcelable {

    constructor(parcel: Parcel) : this(
        packageName = parcel.readString() ?: "",
        appName = parcel.readString() ?: "",
        versionName = parcel.readString() ?: "",
        versionCode = parcel.readLong(),
        icon = null, // Drawable not parcelable directly
        sourceDir = parcel.readString() ?: "",
        splitSourceDirs = parcel.createStringArrayList() ?: emptyList(),
        nativeLibraryDir = parcel.readString(),
        primaryCpuAbi = parcel.readString(),
        secondaryCpuAbi = parcel.readString(),
        targetSdkVersion = parcel.readInt(),
        minSdkVersion = parcel.readInt(),
        flags = parcel.readInt(),
        isSystemApp = parcel.readInt() != 0,
        isUpdatedSystemApp = parcel.readInt() != 0,
        installLocation = parcel.readInt(),
        installTime = parcel.readLong(),
        updateTime = parcel.readLong(),
        sharedUserId = parcel.readString(),
        sharedUserLabel = parcel.readInt(),
        permissions = parcel.createStringArrayList() ?: emptyList(),
        activities = parcel.createTypedArrayList(ComponentInfo.CREATOR) ?: emptyList(),
        services = parcel.createTypedArrayList(ComponentInfo.CREATOR) ?: emptyList(),
        receivers = parcel.createTypedArrayList(ComponentInfo.CREATOR) ?: emptyList(),
        providers = parcel.createTypedArrayList(ProviderInfo.CREATOR) ?: emptyList(),
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(packageName)
        parcel.writeString(appName)
        parcel.writeString(versionName)
        parcel.writeLong(versionCode)
        parcel.writeString(sourceDir)
        parcel.writeStringList(splitSourceDirs)
        parcel.writeString(nativeLibraryDir)
        parcel.writeString(primaryCpuAbi)
        parcel.writeString(secondaryCpuAbi)
        parcel.writeInt(targetSdkVersion)
        parcel.writeInt(minSdkVersion)
        parcel.writeInt(this.flags)
        parcel.writeInt(if (isSystemApp) 1 else 0)
        parcel.writeInt(if (isUpdatedSystemApp) 1 else 0)
        parcel.writeInt(installLocation)
        parcel.writeLong(installTime)
        parcel.writeLong(updateTime)
        parcel.writeString(sharedUserId)
        parcel.writeInt(sharedUserLabel)
        parcel.writeStringList(permissions)
        parcel.writeTypedList(activities)
        parcel.writeTypedList(services)
        parcel.writeTypedList(receivers)
        parcel.writeTypedList(providers)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<AppInfo> = object : Parcelable.Creator<AppInfo> {
            override fun createFromParcel(parcel: Parcel): AppInfo = AppInfo(parcel)
            override fun newArray(size: Int): Array<AppInfo?> = arrayOfNulls(size)
        }

        /**
         * Create AppInfo from PackageManager data
         */
        fun fromPackageInfo(
            pkgInfo: PackageInfo,
            appInfo: ApplicationInfo,
            label: CharSequence,
            icon: Drawable?
        ): AppInfo {
            return AppInfo(
                packageName = pkgInfo.packageName,
                appName = label.toString(),
                versionName = pkgInfo.versionName ?: "1.0",
                versionCode = pkgInfo.longVersionCode,
                icon = icon,
                sourceDir = appInfo.sourceDir,
                splitSourceDirs = appInfo.splitSourceDirs?.toList() ?: emptyList(),
                nativeLibraryDir = appInfo.nativeLibraryDir,
                primaryCpuAbi = appInfo.primaryCpuAbi,
                secondaryCpuAbi = appInfo.secondaryCpuAbi,
                targetSdkVersion = appInfo.targetSdkVersion,
                minSdkVersion = appInfo.minSdkVersion,
                flags = appInfo.flags,
                isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                isUpdatedSystemApp = (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0,
                installLocation = appInfo.installLocation,
                installTime = pkgInfo.firstInstallTime,
                updateTime = pkgInfo.lastUpdateTime,
                sharedUserId = appInfo.sharedUserId,
                sharedUserLabel = appInfo.sharedUserLabel,
                permissions = pkgInfo.requestedPermissions?.toList() ?: emptyList(),
                activities = pkgInfo.activities?.map { ComponentInfo.fromActivityInfo(it) } ?: emptyList(),
                services = pkgInfo.services?.map { ComponentInfo.fromServiceInfo(it) } ?: emptyList(),
                receivers = pkgInfo.receivers?.map { ComponentInfo.fromReceiverInfo(it) } ?: emptyList(),
                providers = pkgInfo.providers?.map { ProviderInfo.fromProviderInfo(it) } ?: emptyList(),
            )
        }
    }
}

/**
 * Generic component information (Activity, Service, Receiver)
 */
@Serializable
data class ComponentInfo(
    val name: String,
    val label: String,
    val icon: Int,
    val theme: Int,
    val enabled: Boolean = true,
    val exported: Boolean = false,
    val permission: String? = null,
    val processName: String? = null,
    val metaData: Map<String, String> = emptyMap(),
) : Parcelable {

    constructor(parcel: Parcel) : this(
        name = parcel.readString() ?: "",
        label = parcel.readString() ?: "",
        icon = parcel.readInt(),
        theme = parcel.readInt(),
        enabled = parcel.readInt() != 0,
        exported = parcel.readInt() != 0,
        permission = parcel.readString(),
        processName = parcel.readString(),
        metaData = parcel.readHashMap(String::class.java.classLoader)?.map { (it.key as String) to (it.value as String) }?.toMap() ?: emptyMap()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(name)
        parcel.writeString(label)
        parcel.writeInt(icon)
        parcel.writeInt(theme)
        parcel.writeInt(if (enabled) 1 else 0)
        parcel.writeInt(if (exported) 1 else 0)
        parcel.writeString(permission)
        parcel.writeString(processName)
        parcel.writeMap(metaData)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<ComponentInfo> = object : Parcelable.Creator<ComponentInfo> {
            override fun createFromParcel(parcel: Parcel): ComponentInfo = ComponentInfo(parcel)
            override fun newArray(size: Int): Array<ComponentInfo?> = arrayOfNulls(size)
        }

        fun fromActivityInfo(info: android.content.pm.ActivityInfo): ComponentInfo {
            return ComponentInfo(
                name = info.name,
                label = info.loadLabel(null)?.toString() ?: info.name,
                icon = info.icon,
                theme = info.theme,
                enabled = info.enabled,
                exported = info.exported,
                permission = info.permission,
                processName = info.processName,
                metaData = info.metaData?.let { bundle ->
                    bundle.keySet().associate { key -> key to bundle.getString(key) ?: "" }
                } ?: emptyMap(),
            )
        }

        fun fromServiceInfo(info: android.content.pm.ServiceInfo): ComponentInfo {
            return ComponentInfo(
                name = info.name,
                label = info.loadLabel(null)?.toString() ?: info.name,
                icon = info.icon,
                theme = info.theme,
                enabled = info.enabled,
                exported = info.exported,
                permission = info.permission,
                processName = info.processName,
                metaData = info.metaData?.let { bundle ->
                    bundle.keySet().associate { key -> key to bundle.getString(key) ?: "" }
                } ?: emptyMap(),
            )
        }

        fun fromReceiverInfo(info: android.content.pm.ActivityInfo): ComponentInfo {
            return ComponentInfo(
                name = info.name,
                label = info.loadLabel(null)?.toString() ?: info.name,
                icon = info.icon,
                theme = info.theme,
                enabled = info.enabled,
                exported = info.exported,
                permission = info.permission,
                processName = info.processName,
                metaData = info.metaData?.let { bundle ->
                    bundle.keySet().associate { key -> key to bundle.getString(key) ?: "" }
                } ?: emptyMap(),
            )
        }
    }
}

/**
 * Content Provider specific information
 */
@Serializable
data class ProviderInfo(
    val name: String,
    val authority: String,
    val readPermission: String? = null,
    val writePermission: String? = null,
    val permission: String? = null,
    val grantUriPermissions: Boolean = false,
    val enabled: Boolean = true,
    val exported: Boolean = false,
    val processName: String? = null,
    val multiprocess: Boolean = false,
    val initOrder: Int = 0,
    val metaData: Map<String, String> = emptyMap(),
) : Parcelable {

    constructor(parcel: Parcel) : this(
        name = parcel.readString() ?: "",
        authority = parcel.readString() ?: "",
        readPermission = parcel.readString(),
        writePermission = parcel.readString(),
        permission = parcel.readString(),
        grantUriPermissions = parcel.readInt() != 0,
        enabled = parcel.readInt() != 0,
        exported = parcel.readInt() != 0,
        processName = parcel.readString(),
        multiprocess = parcel.readInt() != 0,
        initOrder = parcel.readInt(),
        metaData = parcel.readHashMap(String::class.java.classLoader)?.map { (it.key as String) to (it.value as String) }?.toMap() ?: emptyMap()
    )

    override fun writeToParcel(parcel: Parcel, flags: Int) {
        parcel.writeString(name)
        parcel.writeString(authority)
        parcel.writeString(readPermission)
        parcel.writeString(writePermission)
        parcel.writeString(permission)
        parcel.writeInt(if (grantUriPermissions) 1 else 0)
        parcel.writeInt(if (enabled) 1 else 0)
        parcel.writeInt(if (exported) 1 else 0)
        parcel.writeString(processName)
        parcel.writeInt(if (multiprocess) 1 else 0)
        parcel.writeInt(initOrder)
        parcel.writeMap(metaData)
    }

    override fun describeContents(): Int = 0

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<ProviderInfo> = object : Parcelable.Creator<ProviderInfo> {
            override fun createFromParcel(parcel: Parcel): ProviderInfo = ProviderInfo(parcel)
            override fun newArray(size: Int): Array<ProviderInfo?> = arrayOfNulls(size)
        }

        fun fromProviderInfo(info: android.content.pm.ProviderInfo): ProviderInfo {
            return ProviderInfo(
                name = info.name,
                authority = info.authority ?: "",
                readPermission = info.readPermission,
                writePermission = info.writePermission,
                permission = info.permission,
                grantUriPermissions = info.grantUriPermissions,
                enabled = info.enabled,
                exported = info.exported,
                processName = info.processName,
                multiprocess = info.multiprocess,
                initOrder = info.initOrder,
                metaData = info.metaData?.let { bundle ->
                    bundle.keySet().associate { key -> key to bundle.getString(key) ?: "" }
                } ?: emptyMap(),
            )
        }
    }
}