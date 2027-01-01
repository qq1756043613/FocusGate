package com.focusgate.app.ui.screens

import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.focusgate.app.domain.AppThemeMode
import com.focusgate.app.domain.CurfewConfig
import com.focusgate.app.service.PermissionHelper
import com.focusgate.app.service.PermissionStatusSnapshot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuardSetupScreen(
    permissions: PermissionStatusSnapshot,
    settingsGuardEnabled: Boolean,
    hideFromRecents: Boolean,
    curfewConfig: CurfewConfig,
    themeMode: AppThemeMode,
    curfewActiveNow: Boolean,
    hasActiveOrCooldownApp: Boolean,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onToggleSettingsGuard: (Boolean) -> Unit,
    onToggleHideFromRecents: (Boolean) -> Unit,
    onUpdateCurfew: (CurfewConfig) -> Unit
) {
    val context = LocalContext.current
    val brandGuide = remember { PermissionHelper.currentBrandGuide() }
    var showOemGuide by remember { mutableStateOf(!permissions.coreReady) }

    fun pickTime(initialMinute: Int, onPicked: (Int) -> Unit) {
        val h = (initialMinute / 60) % 24
        val m = initialMinute % 60
        TimePickerDialog(context, { _, hour, minute ->
            onPicked(hour * 60 + minute)
        }, h, m, true).show()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "权限与保护",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "开启核心权限即可在后台静默守护",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Appearance theme switcher (Light / Dark / System)
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "外观主题",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "同步应用于应用界面、门禁弹窗、星图与桌面小组件",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            AppThemeMode.entries.forEach { mode ->
                                val selected = themeMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.surface else Color.Transparent
                                        )
                                        .clickable { onSelectThemeMode(mode) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Unified sleek permission checklist
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    PermissionRow(
                        title = "无障碍服务",
                        subtitle = "必选 · 检测打开受管应用并拦截",
                        granted = permissions.accessibilityEnabled,
                        onClick = { PermissionHelper.openAccessibilitySettings(context) }
                    )
                    InsetDivider()
                    PermissionRow(
                        title = "悬浮窗权限",
                        subtitle = "必选 · 弹出全屏目的门禁与冷却锁",
                        granted = permissions.overlayGranted,
                        onClick = { PermissionHelper.openOverlaySettings(context) }
                    )
                    InsetDivider()
                    PermissionRow(
                        title = "通知权限",
                        subtitle = "推荐 · 倒计时常驻与提前结束按钮",
                        granted = permissions.notificationGranted,
                        onClick = {
                            if (permissions.notificationGranted) {
                                PermissionHelper.openNotificationSettings(context)
                            } else {
                                onRequestNotificationPermission()
                            }
                        }
                    )
                    InsetDivider()
                    PermissionRow(
                        title = "电池无限制",
                        subtitle = "保活 · 防止后台冷却倒计时被系统杀掉",
                        granted = permissions.batteryOptimizationIgnored,
                        onClick = { PermissionHelper.requestIgnoreBatteryOptimizations(context) }
                    )
                    InsetDivider()
                    PermissionRow(
                        title = "防卸载保护（设备管理器）",
                        subtitle = "可选 · 防止冷却期冲动一键卸载",
                        granted = permissions.deviceAdminActive,
                        onClick = { PermissionHelper.openDeviceAdminActivation(context) }
                    )
                }
            }
        }

        // Night Curfew Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "深夜宵禁（时段全锁）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (curfewActiveNow) {
                                    "宵禁生效中（${curfewConfig.formatWindow()}），可随时手动调节时段"
                                } else {
                                    "进入设定时段后受管应用直接锁定不放行，可随时手动开关与调时"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = curfewConfig.enabled,
                            onCheckedChange = { enabled ->
                                onUpdateCurfew(curfewConfig.copy(enabled = enabled))
                            }
                        )
                    }

                    if (curfewConfig.enabled) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    pickTime(curfewConfig.startMinuteOfDay) { m ->
                                        onUpdateCurfew(curfewConfig.copy(startMinuteOfDay = m))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "开始 ${CurfewConfig.formatMinute(curfewConfig.startMinuteOfDay)}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    pickTime(curfewConfig.endMinuteOfDay) { m ->
                                        onUpdateCurfew(curfewConfig.copy(endMinuteOfDay = m))
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "结束 ${CurfewConfig.formatMinute(curfewConfig.endMinuteOfDay)}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val presets = listOf(
                                Triple("22:30–06:30", 22 * 60 + 30, 6 * 60 + 30),
                                Triple("23:00–07:00", 23 * 60, 7 * 60),
                                Triple("23:30–07:00", 23 * 60 + 30, 7 * 60),
                                Triple("00:00–07:30", 0, 7 * 60 + 30)
                            )
                            presets.forEach { (label, s, e) ->
                                FilterChip(
                                    selected = curfewConfig.startMinuteOfDay == s && curfewConfig.endMinuteOfDay == e,
                                    onClick = {
                                        onUpdateCurfew(curfewConfig.copy(startMinuteOfDay = s, endMinuteOfDay = e))
                                    },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Background hiding & Anti-bypass switches grouped cleanly
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "在最近任务中隐藏卡片",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "从多任务列表自动隐藏，后台静默守护且防随手划掉",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = hideFromRecents,
                            onCheckedChange = onToggleHideFromRecents
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "冷却期保护系统设置",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (hasActiveOrCooldownApp) {
                                    "保护生效中，待恢复空闲后可调整"
                                } else {
                                    "仅在使用中、冷却期或宵禁内拦截强停/关闭无障碍"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = settingsGuardEnabled,
                            onCheckedChange = onToggleSettingsGuard
                        )
                    }
                }
            }
        }

        // Collapsible Brand-Adaptive OEM guide
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showOemGuide = !showOemGuide }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = brandGuide.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (showOemGuide) "收起" else "展开",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (showOemGuide) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = brandGuide.tips,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { PermissionHelper.openAppDetailsSettings(context) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("打开应用信息", style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = { PermissionHelper.openOemAutoStartSettings(context) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("自启动管理", style = MaterialTheme.typography.labelMedium)
                            }
                            if (brandGuide.showMiuiPermButton) {
                                TextButton(
                                    onClick = { PermissionHelper.openOemPermissionEditor(context) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("小米权限管理", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quiet privacy caption
        item {
            Text(
                text = "念止 v1.4.2 · 纯本地运行 · 零联网权限",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 8.dp)
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(
                    if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                )
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(10.dp))
        Surface(
            shape = RoundedCornerShape(99.dp),
            color = if (granted) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ) {
            Text(
                text = if (granted) "已就绪" else "去开启",
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun InsetDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(start = 36.dp, end = 16.dp)
    )
}
