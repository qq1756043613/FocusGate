package com.focusgate.app.service

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat

data class PermissionStatusSnapshot(
    val accessibilityEnabled: Boolean,
    val overlayGranted: Boolean,
    val notificationGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val deviceAdminActive: Boolean
) {
    val coreReady: Boolean
        get() = accessibilityEnabled && overlayGranted
}

data class BrandGuideInfo(
    val title: String,
    val tips: String,
    val showMiuiPermButton: Boolean = false
)

object PermissionHelper {

    fun snapshot(context: Context): PermissionStatusSnapshot {
        return PermissionStatusSnapshot(
            accessibilityEnabled = isAccessibilityServiceEnabled(context),
            overlayGranted = Settings.canDrawOverlays(context),
            notificationGranted = isNotificationGranted(context),
            batteryOptimizationIgnored = isIgnoringBatteryOptimizations(context),
            deviceAdminActive = isDeviceAdminActive(context)
        )
    }

    fun currentBrandGuide(): BrandGuideInfo {
        val brand = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
        return when {
            brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco") -> BrandGuideInfo(
                title = "小米 / HyperOS 配置与小组件指引",
                tips = "1. 无障碍受限：应用信息 → 右上角 ⋮ → 允许受限设置。\n" +
                    "2. 小米必开两项：点下方【权限管理】打开「后台弹出界面」与「读取应用列表」。\n" +
                    "3. 去掉侧边悬浮球：无障碍里只开主开关，关闭下方「快捷方式」。\n" +
                    "4. 后台保活：省电策略选「无限制」+ 开启自启动；桌面双指捏合可添加「念止」小组件。",
                showMiuiPermButton = true
            )
            brand.contains("huawei") || brand.contains("honor") -> BrandGuideInfo(
                title = "华为 / 荣耀保活与小组件指引",
                tips = "1. 无障碍受限：应用信息 → 右上角 ⋮ → 允许受限设置。\n" +
                    "2. 后台保活必做：点下方【自启动管理】，将「念止」改为「手动管理」并全勾允许自启动、关联启动、后台活动。\n" +
                    "3. 去掉侧边悬浮球：无障碍里只开主开关，关闭下方「快捷方式」。\n" +
                    "4. 添加桌面小组件：桌面双指捏合 → 服务卡片/窗口小工具 → 搜索「念止」。"
            )
            brand.contains("oppo") || brand.contains("oneplus") || brand.contains("realme") ||
                brand.contains("vivo") || brand.contains("iqoo") -> BrandGuideInfo(
                title = "ColorOS / OriginOS 配置与小组件指引",
                tips = "1. 无障碍受限：应用信息 → 右上角 ⋮ → 允许受限设置。\n" +
                    "2. 去掉侧边悬浮球：无障碍里只开主开关，关闭下方「快捷方式」。\n" +
                    "3. 搜不到已装软件：应用信息 → 权限 → 允许「读取应用列表」。\n" +
                    "4. 后台保活与小组件：开启自启动与电池无限制；桌面双指捏合可添加「念止」小组件。"
            )
            brand.contains("samsung") -> BrandGuideInfo(
                title = "三星 OneUI 配置与小组件指引",
                tips = "1. 无障碍受限：应用信息 → 右上角 ⋮ → 允许受限设置。\n" +
                    "2. 去掉侧边悬浮球：无障碍里只开主开关，关闭下方「快捷方式」。\n" +
                    "3. 后台保活：电池设为「不受限制」，避免加入深度休眠列表。\n" +
                    "4. 添加桌面小组件：长按桌面空白处 → 小组件 → 搜索「念止」。"
            )
            else -> BrandGuideInfo(
                title = "安卓权限保活与小组件指引",
                tips = "1. Android 13+ 无障碍受限：应用信息 → 右上角 ⋮ → 允许受限设置。\n" +
                    "2. 去掉侧边悬浮球：无障碍里只开主开关，关闭下方「快捷方式」。\n" +
                    "3. 搜不到已装软件：在应用权限中允许「读取应用列表」，或使用弹窗内快捷直添。\n" +
                    "4. 后台保活与小组件：关闭电池优化、允许自启动；长按桌面可添加「念止」小组件。"
            )
        }
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val expectedId = "${context.packageName}/${FocusGateAccessibilityService::class.java.name}"
        val shortExpectedId = "${context.packageName}/.service.FocusGateAccessibilityService"
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        if (enabledServices.any {
                it.id.equals(expectedId, ignoreCase = true) ||
                    it.id.equals(shortExpectedId, ignoreCase = true) ||
                    it.resolveInfo?.serviceInfo?.packageName == context.packageName
            }
        ) {
            return true
        }
        val raw = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull().orEmpty()
        return raw.contains(context.packageName)
    }

    fun isNotificationGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            ?: return false
        val admin = ComponentName(context, FocusGateDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(admin)
    }

    fun openAccessibilitySettings(context: Context) {
        launchSafe(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        launchSafe(context, intent)
    }

    fun openOemPermissionEditor(context: Context) {
        val miuiIntent = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            putExtra("extra_pkgname", context.packageName)
        }
        if (launchSafe(context, miuiIntent)) return
        openAppDetailsSettings(context)
    }

    fun openOverlaySettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        launchSafe(context, intent)
    }

    fun openNotificationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        launchSafe(context, intent)
    }

    fun requestIgnoreBatteryOptimizations(context: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        if (!launchSafe(context, direct)) {
            launchSafe(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    fun openDeviceAdminActivation(context: Context) {
        val admin = ComponentName(context, FocusGateDeviceAdminReceiver::class.java)
        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
            putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
            putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "开启后可防止冷却期冲动一键卸载「念止 FocusGate」，不会获取锁屏或清除数据权限。"
            )
        }
        launchSafe(context, intent)
    }

    fun openOemAutoStartSettings(context: Context) {
        val candidates = listOf(
            // Xiaomi / Redmi (MIUI / HyperOS)
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            // Huawei (EMUI / HarmonyOS 4)
            Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
            Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity")),
            // Honor (MagicOS)
            Intent().setComponent(ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity")),
            Intent().setComponent(ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.appcontrol.activity.StartupAppControlActivity")),
            // OPPO / OnePlus / Realme (ColorOS)
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity")),
            Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity")),
            // vivo / iQOO (OriginOS)
            Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager")),
            Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")),
            Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")),
            // Samsung (OneUI)
            Intent().setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")),
            Intent().setComponent(ComponentName("com.samsung.android.sm_cn", "com.samsung.android.sm.ui.battery.BatteryActivity")),
            // Meizu (Flyme)
            Intent().setComponent(ComponentName("com.meizu.safe", "com.meizu.safe.permission.SmartBGActivity"))
        )
        for (candidate in candidates) {
            if (launchSafe(context, candidate)) return
        }
        openAppDetailsSettings(context)
    }

    private fun launchSafe(context: Context, intent: Intent): Boolean {
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
