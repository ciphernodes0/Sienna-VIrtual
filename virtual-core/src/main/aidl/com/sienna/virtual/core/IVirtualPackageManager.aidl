// IVirtualPackageManager.aidl
// Interface for the virtual package manager service running in server process

package com.sienna.virtual.core;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ResolveInfo;
import android.os.Parcel;
import android.os.Parcelable;
import com.sienna.virtual.common.model.CloneConfig;
import com.sienna.virtual.common.model.ProcessRecord;

/**
 * Interface for the Virtual Package Manager Service
 * Runs in the server process and provides virtualized package management
 */
interface IVirtualPackageManager {

    /**
     * Get package info for a virtualized package
     */
    PackageInfo getPackageInfo(String packageName, int flags, int userId);

    /**
     * Get application info for a virtualized package
     */
    ApplicationInfo getApplicationInfo(String packageName, int flags, int userId);

    /**
     * Get package UID for a virtualized package
     */
    int getPackageUid(String packageName, int flags, int userId);

    /**
     * Check permission for a virtualized package
     */
    int checkPermission(String permName, String pkgName, int userId);

    /**
     * Query intent activities for virtualized packages
     */
    List<ResolveInfo> queryIntentActivities(Intent intent, int flags, int userId);

    /**
     * Query intent services for virtualized packages
     */
    List<ResolveInfo> queryIntentServices(Intent intent, int flags, int userId);

    /**
     * Query intent receivers for virtualized packages
     */
    List<ResolveInfo> queryIntentReceivers(Intent intent, int flags, int userId);

    /**
     * Resolve activity for virtualized packages
     */
    ResolveInfo resolveActivity(Intent intent, int flags, int userId);

    /**
     * Get all installed packages (system + virtual)
     */
    List<PackageInfo> getInstalledPackages(int flags, int userId);

    /**
     * Get all installed applications (system + virtual)
     */
    List<ApplicationInfo> getInstalledApplications(int flags, int userId);

    /**
     * Install a package into virtual environment
     */
    boolean installPackage(String packageName, String apkPath, int userId);

    /**
     * Uninstall a package from virtual environment
     */
    boolean uninstallPackage(String packageName, int userId);
}