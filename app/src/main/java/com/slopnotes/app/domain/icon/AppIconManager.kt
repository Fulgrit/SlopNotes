package com.slopnotes.app.domain.icon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.slopnotes.app.data.prefs.AppIconPreset

/**
 * Switches the active launcher `<activity-alias>` safely by enabling the target alias first
 * and disabling the remaining aliases afterwards with [PackageManager.DONT_KILL_APP].
 */
object AppIconManager {

    fun applyIconPreset(context: Context, preset: AppIconPreset) {
        val pm = context.packageManager
        val packageName = context.packageName

        pm.setComponentEnabledSetting(
            ComponentName(packageName, preset.aliasClassName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )

        AppIconPreset.entries
            .filter { it != preset }
            .forEach { other ->
                pm.setComponentEnabledSetting(
                    ComponentName(packageName, other.aliasClassName),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
    }
}
