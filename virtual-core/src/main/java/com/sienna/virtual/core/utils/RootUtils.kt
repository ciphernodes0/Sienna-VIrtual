package com.sienna.virtual.core.utils

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.io.File

/**
 * Root Detection & Capability Checker
 * Determines what advanced virtualization features are available
 */
object RootUtils {

    private const val TAG = "RootUtils"

    data class RootCapabilities(
        val hasRoot: Boolean = false,
        val hasMagisk: Boolean = false,
        val hasKernelSU: Boolean = false,
        val hasZygisk: Boolean = false,
        val canCreateNamespaces: Boolean = false,
        val canSetUid: Boolean = false,
        val hasSafetyNetCompatibility: Boolean = false,
        val canSpoofSignaturesSystemLevel: Boolean = false,
        val details: String = ""
    )

    /**
     * Comprehensive root capability detection
     */
    fun checkCapabilities(context: Context): RootCapabilities {
        val builder = StringBuilder()
        var hasRoot = false
        var hasMagisk = false
        var hasKernelSU = false
        var hasZygisk = false
        var canCreateNamespaces = false
        var canSetUid = false
        var hasSafetyNetCompatibility = false
        var canSpoofSignaturesSystemLevel = false

        // Check for common root binaries
        val rootPaths = arrayOf(
            "/system/bin/su", "/system/xbin/su", "/sbin/su",
            "/system/sbin/su", "/vendor/bin/su", "/su/bin/su",
            "/data/local/su", "/data/local/bin/su", "/data/local/xbin/su"
        )

        for (path in rootPaths) {
            if (File(path).exists()) {
                hasRoot = true
                builder.append("Found su at: $path\n")
                break
            }
        }

        // Check Magisk
        if (isMagiskInstalled(context)) {
            hasMagisk = true
            hasZygisk = isZygiskEnabled()
            hasRoot = true
            builder.append("Magisk detected${if (hasZygisk) " (Zygisk enabled)" else ""}\n")
        }

        // Check KernelSU
        if (isKernelSUInstalled()) {
            hasKernelSU = true
            hasRoot = true
            builder.append("KernelSU detected\n")
        }

        // Check if we can create namespaces (requires root + CAP_SYS_ADMIN)
        canCreateNamespaces = hasRoot && checkCapability("CAP_SYS_ADMIN")
        if (canCreateNamespaces) builder.append("Can create namespaces (mount/net/pid/user)\n")

        // Check if we can set UID (requires root + CAP_SETUID)
        canSetUid = hasRoot && checkCapability("CAP_SETUID")
        if (canSetUid) builder.append("Can set UID (real UID isolation)\n")

        // Check SafetyNet bypass capability
        hasSafetyNetCompatibility = checkSafetyNetBypass(context)
        if (hasSafetyNetCompatibility) builder.append("SafetyNet/Play Integrity bypass available\n")

        // Check system-level signature spoofing
        canSpoofSignaturesSystemLevel = checkSystemSignatureSpoofing(context)
        if (canSpoofSignaturesSystemLevel) builder.append("System-level signature spoofing available\n")

        return RootCapabilities(
            hasRoot = hasRoot,
            hasMagisk = hasMagisk,
            hasKernelSU = hasKernelSU,
            hasZygisk = hasZygisk,
            canCreateNamespaces = canCreateNamespaces,
            canSetUid = canSetUid,
            hasSafetyNetCompatibility = hasSafetyNetCompatibility,
            canSpoofSignaturesSystemLevel = canSpoofSignaturesSystemLevel,
            details = builder.toString()
        )
    }

    private fun isMagiskInstalled(context: Context): Boolean {
        // Check Magisk Manager package
        val magiskPackages = arrayOf(
            "com.topjohnwu.magisk",
            "io.github.vvb2060.magisk",
            "com.koushikdutta.superuser"
        )
        val pm = context.packageManager
        for (pkg in magiskPackages) {
            try {
                pm.getPackageInfo(pkg, 0)
                return true
            } catch (e: PackageManager.NameNotFoundException) {
                // Not found
            }
        }
        // Check Magisk binary
        return File("/sbin/magisk").exists() || File("/data/adb/magisk").exists()
    }

    private fun isZygiskEnabled(): Boolean {
        // Check Zygisk via Magisk props
        return try {
            Runtime.getRuntime().exec("getprop ro.zygisk.enable").inputStream.use { it.readText().trim() == "1" }
        } catch (e: Exception) {
            false
        }
    }

    private fun isKernelSUInstalled(): Boolean {
        return File("/data/adb/ksu").exists() || File("/data/local/tmp/ksu").exists()
    }

    private fun checkCapability(cap: String): Boolean {
        return try {
            val process = Runtime.getRuntime().exec("getpcaps $$")
            val output = process.inputStream.readText()
            output.contains(cap)
        } catch (e: Exception) {
            false
        }
    }

    private fun checkSafetyNetBypass(context: Context): Boolean {
        // Check for known bypass modules
        val bypassPackages = arrayOf(
            "com.osom.atsu.safetynetfix",
            "com.kdrag0n.safetynet-fix",
            "com.chiteroman.playintegrityfix",
            "me.weishu.shamiko"
        )
        val pm = context.packageManager
        for (pkg in bypassPackages) {
            try {
                pm.getPackageInfo(pkg, 0)
                return true
            } catch (e: PackageManager.NameNotFoundException) {
                // Not found
            }
        }
        // Check Magisk + Shamiko
        if (isMagiskInstalled(context)) {
            return File("/data/adb/modules/shamiko").exists() ||
                   File("/data/adb/modules/playintegrityfix").exists()
        }
        return false
    }

    private fun checkSystemSignatureSpoofing(context: Context): Boolean {
        // Check for Xposed/EdXposed with signature spoofing module
        val xposedPackages = arrayOf(
            "de.robv.android.xposed.installer",
            "org.meowcat.edxposed.manager",
            "io.github.libxposed.api"
        )
        val pm = context.packageManager
        for (pkg in xposedPackages) {
            try {
                pm.getPackageInfo(pkg, 0)
                return true
            } catch (e: PackageManager.NameNotFoundException) {
                // Not found
            }
        }
        return false
    }

    /**
     * Get user-friendly summary of capabilities
     */
    fun getCapabilitiesSummary(capabilities: RootCapabilities): String {
        return if (capabilities.hasRoot) {
            val features = mutableListOf<String>()
            if (capabilities.hasMagisk) features.add("Magisk${if (capabilities.hasZygisk) " + Zygisk" else ""}")
            if (capabilities.hasKernelSU) features.add("KernelSU")
            if (capabilities.canCreateNamespaces) features.add("Namespaces (mount/net/pid/user)")
            if (capabilities.canSetUid) features.add("Real UID isolation")
            if (capabilities.hasSafetyNetCompatibility) features.add("SafetyNet/Play Integrity bypass")
            if (capabilities.canSpoofSignaturesSystemLevel) features.add("System-level signature spoofing")

            "✅ Root available (${features.joinToString(", ")})"
        } else {
            "❌ No root access - limited to userspace virtualization only"
        }
    }

    /**
     * Get detailed recommendation for user
     */
    fun getRecommendation(capabilities: RootCapabilities): String {
        return if (!capabilities.hasRoot) {
            """
            ⚠️ **No Root Detected**

            Sienna Virtual runs in userspace mode with these limitations:
            • No real UID isolation (apps see host UID)
            • No mount/network/PID namespaces
            • SafetyNet/Play Integrity will detect virtualization
            • System-level APK signature verification cannot be bypassed

            **To unlock full virtualization:**
            1. Root your device (Magisk recommended)
            2. Install these Magisk modules:
               • **Play Integrity Fix** (bypass SafetyNet)
               • **Shamiko** (hide root from apps)
               • **Zygisk** (enable Zygisk in Magisk settings)
            3. For system-level signature spoofing:
               • Install **Xposed/EdXposed** + **FakeGApps** module
               • Or use a custom ROM with signature spoofing
            """
        } else {
            val missing = mutableListOf<String>()
            if (!capabilities.canCreateNamespaces) missing.add("Namespaces (CAP_SYS_ADMIN)")
            if (!capabilities.canSetUid) missing.add("UID isolation (CAP_SETUID)")
            if (!capabilities.hasSafetyNetCompatibility) missing.add("SafetyNet bypass (install Play Integrity Fix)")
            if (!capabilities.canSpoofSignaturesSystemLevel) missing.add("System signature spoofing (install Xposed + FakeGApps)")

            if (missing.isEmpty()) {
                "✅ **Full virtualization capabilities available!** All advanced features unlocked."
            } else {
                """
                ⚠️ **Root available but missing capabilities:**
                ${missing.joinToString("\n• ")}

                **To fix:**
                ${if (missing.any { it.contains("Namespaces") || it.contains("UID") }) "• Ensure Magisk has full root permissions (not just shell root)"}
                ${if (missing.any { it.contains("SafetyNet") }) "• Install 'Play Integrity Fix' Magisk module + enable Zygisk + Shamiko"}
                ${if (missing.any { it.contains("signature") }) "• Install EdXposed + FakeGApps module"}
                """
            }
        }
    }
}