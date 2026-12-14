package com.example.domain

object SettingsGuardHelper {

    private val GUARDED_PACKAGES = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        // Xiaomi / MIUI / HyperOS Security & Permissions
        "com.miui.securitycenter",
        "com.miui.securityadd",
        "com.miui.packageinstaller",
        // Samsung Device Care & App Manager
        "com.samsung.android.lool",
        "com.samsung.android.sm",
        "com.samsung.android.sm.devicesecurity",
        "com.samsung.android.packageinstaller",
        // OnePlus / Oppo / Realme ColorOS Security
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.coloros.appdetail",
        "com.oplus.appdetail",
        // Vivo / iQOO FuntouchOS Security
        "com.vivo.permissionmanager",
        "com.iqoo.secure",
        // Huawei / Honor EMUI & MagicOS System Manager
        "com.huawei.systemmanager",
        "com.hihonor.systemmanager",
        "com.hihonor.packageinstaller",
        // Transsion (Tecno/Infinix)
        "com.transsion.phonemaster",
        // Asus
        "com.asus.mobilemanager"
    )

    fun isGuardedSettingsPackage(packageName: String?): Boolean {
        if (packageName == null || packageName.isBlank()) return false
        val lower = packageName.lowercase()
        return GUARDED_PACKAGES.contains(lower) ||
            lower.endsWith(".settings") ||
            lower.endsWith(".packageinstaller")
    }
}
