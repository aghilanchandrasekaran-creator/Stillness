package com.example.domain

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.example.data.preferences.AppAccentPalette

object LauncherIconManager {

    private val aliasMap = mapOf(
        AppAccentPalette.SAGE to "com.example.MainActivitySage",
        AppAccentPalette.MIST to "com.example.MainActivityMist",
        AppAccentPalette.SAND to "com.example.MainActivitySand",
        AppAccentPalette.DUSK to "com.example.MainActivityDusk",
        AppAccentPalette.STONE to "com.example.MainActivityStone"
    )

    @Volatile
    private var pendingPalette: AppAccentPalette? = null

    fun scheduleAccentIcon(palette: AppAccentPalette) {
        pendingPalette = palette
    }

    fun scheduleIfOutOfSync(context: Context, palette: AppAccentPalette) {
        if (needsIconSwitch(context, palette)) {
            pendingPalette = palette
        }
    }

    fun applyPendingIconIfNeeded(context: Context) {
        val target = pendingPalette ?: return
        pendingPalette = null
        applyAccentIcon(context, target)
    }

    private fun needsIconSwitch(context: Context, palette: AppAccentPalette): Boolean {
        val pm = context.packageManager
        val pkgName = context.packageName
        val targetClass = aliasMap[palette] ?: return false

        val targetComponent = ComponentName(pkgName, targetClass)
        val targetState = runCatching { pm.getComponentEnabledSetting(targetComponent) }.getOrNull()
        val isTargetAlreadyEnabled = targetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (palette == AppAccentPalette.SAGE && targetState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

        val anyOtherActive = aliasMap.any { (otherPalette, otherClass) ->
            if (otherPalette == palette) {
                false
            } else {
                val comp = ComponentName(pkgName, otherClass)
                val state = runCatching { pm.getComponentEnabledSetting(comp) }.getOrNull()
                state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                    (otherPalette == AppAccentPalette.SAGE && state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            }
        }
        return !isTargetAlreadyEnabled || anyOtherActive
    }

    fun applyAccentIcon(context: Context, palette: AppAccentPalette) {
        if (!needsIconSwitch(context, palette)) return

        val pm = context.packageManager
        val pkgName = context.packageName
        val targetClass = aliasMap[palette] ?: return
        val targetComponent = ComponentName(pkgName, targetClass)

        val targetState = runCatching { pm.getComponentEnabledSetting(targetComponent) }.getOrNull()
        val isTargetAlreadyEnabled = targetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (palette == AppAccentPalette.SAGE && targetState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

        // Enable desired launcher alias first so the app always has an active launcher entry
        if (!isTargetAlreadyEnabled) {
            runCatching {
                pm.setComponentEnabledSetting(
                    targetComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }

        // Disable all other launcher aliases
        aliasMap.forEach { (otherPalette, otherClass) ->
            if (otherPalette != palette) {
                val comp = ComponentName(pkgName, otherClass)
                val state = runCatching { pm.getComponentEnabledSetting(comp) }.getOrNull()
                if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    runCatching {
                        pm.setComponentEnabledSetting(
                            comp,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                }
            }
        }
    }
}
