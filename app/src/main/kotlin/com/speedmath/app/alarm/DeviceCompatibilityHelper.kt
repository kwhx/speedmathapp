package com.speedmath.app.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

data class DeviceAlarmReadiness(
    val manufacturer: String,
    val model: String,
    val sdkInt: Int,
    val notificationsGranted: Boolean,
    val exactAlarmAllowed: Boolean,
    val fullScreenIntentAllowed: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val dndOverrideGranted: Boolean,
    val isAggressiveOem: Boolean,
    val oemGuidanceTitle: String?,
    val oemGuidanceSteps: List<String>,
    val hasOemAutoStartActivity: Boolean
) {
    val allCoreReady: Boolean
        get() = notificationsGranted &&
            exactAlarmAllowed &&
            fullScreenIntentAllowed &&
            batteryOptimizationIgnored &&
            dndOverrideGranted
}

object DeviceCompatibilityHelper {
    private val oemIntents = listOf(
        // ASUS PowerMaster / Auto-start Manager (ASUS_X00TD)
        ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.powersaver.PowerSaverSettings"),
        ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"),
        ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.MainActivity"),
        // Xiaomi / Redmi / Poco
        ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
        // Oppo / Realme / OnePlus
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
        ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
        ComponentName("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity"),
        // Vivo
        ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
        // Huawei / Honor
        ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
    )

    fun inspectReadiness(context: Context): DeviceAlarmReadiness {
        val mfg = Build.MANUFACTURER.orEmpty()
        val lowerMfg = mfg.lowercase()
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactAlarmAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val fullScreenIntentAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager.canUseFullScreenIntent()
        } else {
            true
        }

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryIgnored = powerManager.isIgnoringBatteryOptimizations(context.packageName)
        val dndOverrideGranted = notificationManager.isNotificationPolicyAccessGranted

        val autoStartIntent = findAutoStartIntent(context)
        val isAggressive = lowerMfg.contains("asus") ||
            lowerMfg.contains("xiaomi") ||
            lowerMfg.contains("redmi") ||
            lowerMfg.contains("oppo") ||
            lowerMfg.contains("realme") ||
            lowerMfg.contains("vivo") ||
            lowerMfg.contains("huawei") ||
            lowerMfg.contains("oneplus") ||
            autoStartIntent != null

        val (title, steps) = when {
            lowerMfg.contains("asus") -> "ASUS PowerMaster / Auto-start" to listOf(
                "Open Mobile Manager → PowerMaster → Auto-start Manager and allow SpeedMath.",
                "In Android Settings → Apps → SpeedMath → Battery, choose 'Don't optimize'.",
                "Keep SpeedMath unblocked from background cleanup so alarms survive reboot."
            )
            isAggressive -> "$mfg background protection" to listOf(
                "Allow SpeedMath in your phone's Auto-start / App Launch manager.",
                "Set Battery usage to Unrestricted / Don't optimize."
            )
            else -> null to emptyList()
        }

        return DeviceAlarmReadiness(
            manufacturer = mfg,
            model = Build.MODEL.orEmpty(),
            sdkInt = Build.VERSION.SDK_INT,
            notificationsGranted = notificationsGranted,
            exactAlarmAllowed = exactAlarmAllowed,
            fullScreenIntentAllowed = fullScreenIntentAllowed,
            batteryOptimizationIgnored = batteryIgnored,
            dndOverrideGranted = dndOverrideGranted,
            isAggressiveOem = isAggressive,
            oemGuidanceTitle = title,
            oemGuidanceSteps = steps,
            hasOemAutoStartActivity = autoStartIntent != null
        )
    }

    fun buildBatteryOptimizationIntent(context: Context): Intent {
        return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun buildAppBatterySettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun buildExactAlarmSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            buildAppBatterySettingsIntent(context)
        }
    }

    fun buildFullScreenIntentSettings(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            buildAppBatterySettingsIntent(context)
        }
    }

    fun buildDndPolicySettingsIntent(): Intent {
        return Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
    }

    fun findAutoStartIntent(context: Context): Intent? {
        val pm = context.packageManager
        for (component in oemIntents) {
            val intent = Intent().setComponent(component)
            if (pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null) {
                return intent
            }
        }
        return null
    }
}

