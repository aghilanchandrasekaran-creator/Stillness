package com.example.domain

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Immutable
import java.util.Locale

enum class PhoneBrand(val displayName: String) {
    XIAOMI("Xiaomi (HyperOS / MIUI)"),
    SAMSUNG("Samsung (One UI)"),
    ONEPLUS("OnePlus (OxygenOS)"),
    OPPO("Oppo / Realme (ColorOS)"),
    VIVO("Vivo / iQOO (Funtouch OS)"),
    HONOR("Honor (MagicOS)"),
    HUAWEI("Huawei (EMUI)"),
    ASUS("Asus (ZenUI / ROG)"),
    GOOGLE("Google Pixel"),
    GENERIC("Android Device");

    companion object {
        fun detect(rawManufacturer: String? = Build.MANUFACTURER, rawBrand: String? = Build.BRAND): PhoneBrand {
            val m = rawManufacturer.orEmpty().lowercase(Locale.US)
            val b = rawBrand.orEmpty().lowercase(Locale.US)
            val combined = "$m $b"
            return when {
                combined.contains("xiaomi") || combined.contains("redmi") || combined.contains("poco") -> XIAOMI
                combined.contains("samsung") -> SAMSUNG
                combined.contains("oneplus") -> ONEPLUS
                combined.contains("oppo") || combined.contains("realme") -> OPPO
                combined.contains("vivo") || combined.contains("iqoo") -> VIVO
                combined.contains("honor") || combined.contains("hihonor") -> HONOR
                combined.contains("huawei") -> HUAWEI
                combined.contains("asus") -> ASUS
                combined.contains("google") -> GOOGLE
                else -> GENERIC
            }
        }
    }
}

@Immutable
data class DeviceInfo(
    val brand: PhoneBrand,
    val manufacturer: String,
    val model: String,
    val brandLabel: String,
    val androidVersion: String
)

@Immutable
data class BrandReliabilityGuide(
    val brand: PhoneBrand,
    val title: String,
    val summary: String,
    val steps: List<String>,
    val actionButtonLabel: String
)

object ManufacturerCompat {

    fun getDeviceInfo(
        rawManufacturer: String? = Build.MANUFACTURER,
        rawBrand: String? = Build.BRAND,
        rawModel: String? = Build.MODEL,
        releaseVersion: String? = Build.VERSION.RELEASE,
        sdkInt: Int = Build.VERSION.SDK_INT
    ): DeviceInfo {
        val safeManufacturer = rawManufacturer?.ifBlank { "Android" } ?: "Android"
        val safeBrand = rawBrand?.ifBlank { safeManufacturer } ?: safeManufacturer
        val safeModel = rawModel?.ifBlank { "Device" } ?: "Device"
        val brand = PhoneBrand.detect(safeManufacturer, safeBrand)
        val formattedManufacturer = safeManufacturer.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
        }
        val version = "Android ${releaseVersion ?: "14"} (API $sdkInt)"
        return DeviceInfo(
            brand = brand,
            manufacturer = formattedManufacturer,
            model = safeModel,
            brandLabel = brand.displayName,
            androidVersion = version
        )
    }

    fun getGuide(brand: PhoneBrand = PhoneBrand.detect()): BrandReliabilityGuide {
        return when (brand) {
            PhoneBrand.XIAOMI -> BrandReliabilityGuide(
                brand = brand,
                title = "Xiaomi / Redmi / POCO Background Guarantee",
                summary = "MIUI and HyperOS aggressively terminate background timers and VPN shields unless Autostart and Battery Saver are tailored.",
                steps = listOf(
                    "1. Tap the button below to open Autostart settings and switch Stillness ON.",
                    "2. In App Info -> Battery Saver, choose \"No Restrictions\".",
                    "3. Open the Recent Apps screen, long-press Stillness, and tap the Lock icon so it stays in memory."
                ),
                actionButtonLabel = "Open Xiaomi Autostart & Battery"
            )
            PhoneBrand.SAMSUNG -> BrandReliabilityGuide(
                brand = brand,
                title = "Samsung One UI Background Guarantee",
                summary = "One UI puts background services to sleep unless Stillness is placed in \"Never Sleeping Apps\" and battery usage is set to Unrestricted.",
                steps = listOf(
                    "1. Tap the button below -> App battery usage -> select \"Unrestricted\".",
                    "2. Open Settings -> Battery -> Background usage limits -> Never sleeping apps -> add Stillness (+).",
                    "3. Ensure \"Put unused apps to sleep\" does not include Stillness."
                ),
                actionButtonLabel = "Open Samsung Battery Settings"
            )
            PhoneBrand.ONEPLUS -> BrandReliabilityGuide(
                brand = brand,
                title = "OnePlus OxygenOS Background Guarantee",
                summary = "OxygenOS restricts apps from running in the background unless \"Auto-launch\" and \"Run in background\" are permitted.",
                steps = listOf(
                    "1. Tap the button below -> Battery -> enable \"Allow background activity\".",
                    "2. Open Settings -> Apps -> Auto-launch -> toggle Stillness ON.",
                    "3. In Recent Apps, tap the three dots above Stillness and select \"Lock\"."
                ),
                actionButtonLabel = "Open OnePlus Background Settings"
            )
            PhoneBrand.OPPO -> BrandReliabilityGuide(
                brand = brand,
                title = "Oppo / Realme ColorOS Background Guarantee",
                summary = "ColorOS freezes background monitors unless Startup permissions and background activities are explicitly allowed.",
                steps = listOf(
                    "1. Tap the button below -> enable \"Allow background activity\" and \"Allow auto-launch\".",
                    "2. In Phone Manager -> Privacy permissions -> Startup manager -> allow Stillness.",
                    "3. Lock Stillness in the Recent Apps overview."
                ),
                actionButtonLabel = "Open Oppo / Realme Startup Settings"
            )
            PhoneBrand.VIVO -> BrandReliabilityGuide(
                brand = brand,
                title = "Vivo / iQOO Funtouch OS Background Guarantee",
                summary = "Funtouch OS / OriginOS requires enabling high background power consumption for timer and VPN services.",
                steps = listOf(
                    "1. Tap below -> Battery -> High background power consumption -> allow Stillness.",
                    "2. Open iManager -> App manager -> Autostart manager -> toggle Stillness ON.",
                    "3. Swipe down on Stillness in Recent Apps to lock it."
                ),
                actionButtonLabel = "Open Vivo Autostart Settings"
            )
            PhoneBrand.HONOR -> BrandReliabilityGuide(
                brand = brand,
                title = "Honor MagicOS Background Guarantee",
                summary = "Honor MagicOS and PowerGenie stop background services after ~30 minutes of idle unless App Launch is set to Manual and battery is Unrestricted.",
                steps = listOf(
                    "1. Tap \"Open Honor App Launch Settings\" -> find Stillness -> switch from Automatic to \"Manage manually\".",
                    "2. Keep Auto-launch, Secondary launch, and Run in background all enabled.",
                    "3. Set App battery usage to \"Unrestricted\" and lock Stillness in Recent Apps (swipe down or tap Lock)."
                ),
                actionButtonLabel = "Open Honor App Launch Settings"
            )
            PhoneBrand.HUAWEI -> BrandReliabilityGuide(
                brand = brand,
                title = "Huawei EMUI Background Guarantee",
                summary = "EMUI closes background services unless Manual Launch is configured in System Manager.",
                steps = listOf(
                    "1. Open Settings -> Battery -> App launch (or System Manager -> App launch).",
                    "2. Find Stillness, switch from \"Manage automatically\" to \"Manage manually\".",
                    "3. Ensure Auto-launch, Secondary launch, and Run in background are all enabled."
                ),
                actionButtonLabel = "Open Huawei App Launch Settings"
            )
            PhoneBrand.ASUS -> BrandReliabilityGuide(
                brand = brand,
                title = "Asus ZenUI / ROG Background Guarantee",
                summary = "Asus Mobile Manager Auto-start manager stops background focus guards unless allowed.",
                steps = listOf(
                    "1. Tap below to open Auto-start Manager and enable Stillness.",
                    "2. In Battery -> PowerMaster, ensure Stillness is allowed in background.",
                    "3. Lock Stillness in the Recent Apps switcher."
                ),
                actionButtonLabel = "Open Asus Mobile Manager"
            )
            PhoneBrand.GOOGLE, PhoneBrand.GENERIC -> BrandReliabilityGuide(
                brand = brand,
                title = "Android Background Guarantee",
                summary = "Standard Android battery optimization may delay wake alarms and background watchdogs when the phone is idle.",
                steps = listOf(
                    "1. Tap the button below to set App battery usage to \"Unrestricted\".",
                    "2. Keep the Stillness Focus Guard notification active for sticky foreground priority.",
                    "3. Stillness uses dual-layer AlarmManager and JobScheduler watchdogs to stay alive."
                ),
                actionButtonLabel = "Allow Unrestricted Battery"
            )
        }
    }

    fun openManufacturerSettings(context: Context): Boolean {
        val brand = PhoneBrand.detect()
        val candidateIntents = buildCandidateIntents(context, brand)

        for (intent in candidateIntents) {
            val resolved = runCatching {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (resolved) return true
        }

        return openStandardBatterySettings(context)
    }

    fun requestIgnoreBatteryOptimizations(context: Context): Boolean {
        val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.startActivity(requestIntent)
            true
        }.getOrDefault(false)

        if (opened) return true

        return openStandardBatterySettings(context)
    }

    fun openExactAlarmSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun openStandardBatterySettings(context: Context): Boolean {
        val batterySettingsIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedBattery = runCatching {
            context.startActivity(batterySettingsIntent)
            true
        }.getOrDefault(false)

        if (openedBattery) return true

        val detailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(detailsIntent)
            true
        }.getOrDefault(false)
    }

    private fun buildCandidateIntents(context: Context, brand: PhoneBrand): List<Intent> {
        val list = ArrayList<Intent>(8)
        when (brand) {
            PhoneBrand.XIAOMI -> {
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.miui.securitycenter",
                            "com.miui.permcenter.autostart.AutoStartManagementActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.miui.powerkeeper",
                            "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
                        )
                    ).putExtra("package_name", context.packageName)
                )
                list.add(
                    Intent().setComponent(
                        ComponentName("com.miui.securitycenter", "com.miui.securityscan.MainActivity")
                    )
                )
            }
            PhoneBrand.SAMSUNG -> {
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.samsung.android.lool",
                            "com.samsung.android.sm.battery.ui.BatteryActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.samsung.android.sm",
                            "com.samsung.android.sm.app.dashboard.SmartManagerDashBoardActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.samsung.android.sm",
                            "com.samsung.android.sm.ui.battery.BatteryActivity"
                        )
                    )
                )
            }
            PhoneBrand.ONEPLUS -> {
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.coloros.safecenter",
                            "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.oneplus.security",
                            "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName("com.oplus.battery", "com.oplus.battery.OplusBatteryActivity")
                    )
                )
            }
            PhoneBrand.OPPO -> {
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.coloros.safecenter",
                            "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.oppo.safe",
                            "com.oppo.safe.permission.startup.StartupAppListActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName("com.oplus.battery", "com.oplus.battery.OplusBatteryActivity")
                    )
                )
            }
            PhoneBrand.VIVO -> {
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.vivo.permissionmanager",
                            "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.iqoo.secure",
                            "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.vivo.abe",
                            "com.vivo.abe.feature.moneval.auto.ui.AutoStartActivity"
                        )
                    )
                )
            }
            PhoneBrand.HONOR -> {
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.hihonor.systemmanager",
                            "com.hihonor.systemmanager.appcontrol.activity.StartupAppControlActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.hihonor.systemmanager",
                            "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.hihonor.systemmanager",
                            "com.hihonor.systemmanager.optimize.process.ProtectActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.hihonor.systemmanager",
                            "com.hihonor.systemmanager.power.ui.PowerOptimizeMainActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.huawei.systemmanager",
                            "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.huawei.systemmanager",
                            "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                        )
                    )
                )
            }
            PhoneBrand.HUAWEI -> {
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.huawei.systemmanager",
                            "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.huawei.systemmanager",
                            "com.huawei.systemmanager.optimize.process.ProtectActivity"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.huawei.systemmanager",
                            "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"
                        )
                    )
                )
            }
            PhoneBrand.ASUS -> {
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.asus.mobilemanager",
                            "com.asus.mobilemanager.powersaver.PowerSaverSettings"
                        )
                    )
                )
                list.add(
                    Intent().setComponent(
                        ComponentName(
                            "com.asus.mobilemanager",
                            "com.asus.mobilemanager.autostart.AutoStartActivity"
                        )
                    )
                )
            }
            PhoneBrand.GOOGLE, PhoneBrand.GENERIC -> Unit
        }
        return list
    }
}
