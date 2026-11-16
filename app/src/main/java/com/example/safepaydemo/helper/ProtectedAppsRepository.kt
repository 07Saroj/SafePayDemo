package com.example.safepaydemo.helper

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

data class ProtectedAppInfo(
    val packageName: String,
    val appName: String,
    val isDemoApp: Boolean = false,
)

object ProtectedAppsRepository {
    private const val PREFS_NAME = "safepay_demo_prefs"
    private const val KEY_PACKAGES = "protected_app_packages"
    private const val KEY_KNOWN_PACKAGES = "known_target_packages"

    val KNOWN_UPI_PACKAGES = setOf(
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "com.whatsapp",
        "com.dreamplug.androidapp",
        "in.amazon.mShop.android.shopping",
        "com.naviapp",
        "money.super.payments",
        "com.slice",
        "com.jupiter.money",
        "com.fi.money",
        "com.freecharge.android",
        "com.mobikwik_new",
        "com.sbi.lotusintouch",
        "com.csam.icici.bank.imobile",
        "com.snapwork.hdfc",
        "com.axis.mobile",
        "com.phonepe.app.business",
        "com.google.android.apps.nbu.paisa.merchant",
        "com.paytm.business",
    )

    fun getAvailableTargetApps(context: Context): List<ProtectedAppInfo> {
        val pm = context.packageManager
        val discoveredPackages = mutableSetOf<String>()

        val intentsToQuery = listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay")),
            Intent(Intent.ACTION_VIEW, Uri.parse("upi://")),
        )

        for (intent in intentsToQuery) {
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            resolveInfos.mapNotNull { it.activityInfo?.packageName }.forEach { pkg ->
                if (pkg.isNotBlank() && pkg != context.packageName) {
                    discoveredPackages.add(pkg)
                }
            }
        }

        for (pkg in KNOWN_UPI_PACKAGES) {
            val installed = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
            }.isSuccess
            if (installed && pkg != context.packageName) {
                discoveredPackages.add(pkg)
            }
        }

        val upiApps = discoveredPackages.map { pkg ->
            val label = try {
                val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(pkg, 0)
                }
                pm.getApplicationLabel(appInfo).toString()
            } catch (_: Exception) {
                pkg
            }
            ProtectedAppInfo(packageName = pkg, appName = label, isDemoApp = false)
        }.sortedBy { it.appName.lowercase() }.toMutableList()

        val isYouTubeInstalled = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo("com.google.android.youtube", PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo("com.google.android.youtube", 0)
            }
        }.isSuccess

        if (isYouTubeInstalled) {
            upiApps.add(
                ProtectedAppInfo(
                    packageName = "com.google.android.youtube",
                    appName = "YouTube (Demo Testing)",
                    isDemoApp = true,
                ),
            )
        }

        return upiApps
    }

    fun getEnabledPackages(context: Context): Set<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val knownPackages = prefs.getStringSet(KEY_KNOWN_PACKAGES, emptySet())?.toMutableSet() ?: mutableSetOf()
        val enabledPackages = prefs.getStringSet(KEY_PACKAGES, emptySet())?.toMutableSet() ?: mutableSetOf()

        val currentAvailable = getAvailableTargetApps(context).map { it.packageName }
        var hasNewDiscovered = false

        for (pkg in currentAvailable) {
            if (!knownPackages.contains(pkg)) {
                knownPackages.add(pkg)
                enabledPackages.add(pkg)
                hasNewDiscovered = true
            }
        }

        if (hasNewDiscovered || !prefs.contains(KEY_KNOWN_PACKAGES)) {
            prefs.edit()
                .putStringSet(KEY_KNOWN_PACKAGES, knownPackages)
                .putStringSet(KEY_PACKAGES, enabledPackages)
                .apply()
        }

        return enabledPackages
    }

    fun setPackageEnabled(context: Context, packageName: String, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = prefs.getStringSet(KEY_PACKAGES, emptySet())?.toMutableSet() ?: mutableSetOf()

        if (enabled) {
            current.add(packageName)
        } else {
            current.remove(packageName)
        }

        prefs.edit().putStringSet(KEY_PACKAGES, current).apply()
    }
}
