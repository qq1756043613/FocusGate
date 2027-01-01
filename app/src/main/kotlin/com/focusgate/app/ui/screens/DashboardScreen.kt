package com.focusgate.app.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focusgate.app.domain.AppGateState
import com.focusgate.app.domain.ClockSnapshot
import com.focusgate.app.domain.CurfewConfig
import com.focusgate.app.domain.GateStateCalculator
import com.focusgate.app.domain.ManagedApp
import com.focusgate.app.service.PermissionHelper
import com.focusgate.app.service.PermissionStatusSnapshot
import com.focusgate.app.ui.FocusGateViewModel
import com.focusgate.app.ui.InstalledAppInfo
import com.focusgate.app.ui.components.AppIconImage
import com.focusgate.app.ui.components.AppIcons
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    managedApps: List<ManagedApp>,
    clock: ClockSnapshot,
    permissions: PermissionStatusSnapshot,
    curfewConfig: CurfewConfig,
    installedApps: List<InstalledAppInfo>,
    loadingInstalled: Boolean,
    onNavigateToPermissions: () -> Unit,
    onRefreshInstalledApps: () -> Unit,
    onAddApp: (InstalledAppInfo) -> Unit,
    onAddByPackage: (String, String) -> Unit,
    onUpdateAppConfig: (String, Boolean, Int, Int, String?) -> Unit,
    onRemoveApp: (String) -> Unit,
    onFinishEarly: (String) -> Unit
) {
    var showAddSheet by remember { mutableStateOf(false) }
    var editingApp by remember { mutableStateOf<ManagedApp?>(null) }

    val curfewActive = GateStateCalculator.isCurfewActiveNow(curfewConfig, clock.wallMs)

    val activeApps = remember(managedApps) {
        managedApps.filter { it.isEnabled && it.state == AppGateState.ACTIVE }
    }
    val cooldownApps = remember(managedApps) {
        managedApps.filter { it.isEnabled && it.state == AppGateState.COOLDOWN }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimalist editorial header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "念止",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.width(10.dp))
                    StatusDotPill(
                        text = if (permissions.coreReady) "守护中" else "待授权",
                        dotColor = if (permissions.coreReady) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        onClick = onNavigateToPermissions
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable {
                            onRefreshInstalledApps()
                            showAddSheet = true
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Add, contentDescription = "添加应用", modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        if (!permissions.coreReady) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToPermissions() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.error)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "开启无障碍与悬浮窗后开始守护",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "点击前往分步配置 →",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (curfewActive) {
            item {
                val remCurfew = GateStateCalculator.remainingCurfewMs(curfewConfig, clock.wallMs)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "深夜宵禁生效中 · ${curfewConfig.formatWindow()}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "所有受管应用已全锁 · 剩余 ${GateStateCalculator.formatDurationMmSs(remCurfew)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (activeApps.isNotEmpty()) {
            item { SubtleSectionTitle("使用中") }
            items(activeApps, key = { "active_${it.packageName}" }) { app ->
                ActiveSessionCard(
                    app = app,
                    clock = clock,
                    onFinishEarly = { onFinishEarly(app.packageName) }
                )
            }
        }

        if (cooldownApps.isNotEmpty()) {
            item { SubtleSectionTitle("冷却锁定") }
            items(cooldownApps, key = { "cooldown_${it.packageName}" }) { app ->
                CooldownCard(app = app, clock = clock)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SubtleSectionTitle("受管应用 · ${managedApps.size}")
                if (managedApps.isNotEmpty()) {
                    Text(
                        text = "点击调整规则",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (managedApps.isEmpty()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.HourglassTop,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "尚未添加受管应用",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "添加抖音、小红书等应用，打开前先写目的并限时。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = {
                                onRefreshInstalledApps()
                                showAddSheet = true
                            },
                            shape = RoundedCornerShape(99.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            Text("添加应用", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        } else {
            // Unified sleek grouped list (iOS / Linear style)
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        managedApps.forEachIndexed { index, app ->
                            ManagedAppRow(
                                app = app,
                                clock = clock,
                                onClick = { editingApp = app }
                            )
                            if (index < managedApps.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(start = 68.dp, end = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddAppBottomSheet(
            installedApps = installedApps,
            loading = loadingInstalled,
            managedPackages = managedApps.map { it.packageName }.toSet(),
            onDismiss = { showAddSheet = false },
            onRefresh = onRefreshInstalledApps,
            onSelect = onAddApp,
            onAddByPackage = onAddByPackage
        )
    }

    editingApp?.let { selected ->
        val latest = managedApps.firstOrNull { it.packageName == selected.packageName }
        if (latest == null) {
            editingApp = null
        } else {
            AppRuleBottomSheet(
                app = latest,
                clock = clock,
                onDismiss = { editingApp = null },
                onSave = { enabled, maxMin, coolMin, groupId ->
                    onUpdateAppConfig(latest.packageName, enabled, maxMin, coolMin, groupId)
                    editingApp = null
                },
                onRemove = {
                    onRemoveApp(latest.packageName)
                    editingApp = null
                }
            )
        }
    }
}

@Composable
private fun SubtleSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp)
    )
}

@Composable
private fun StatusDotPill(
    text: String,
    dotColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ActiveSessionCard(
    app: ManagedApp,
    clock: ClockSnapshot,
    onFinishEarly: () -> Unit
) {
    val remaining = GateStateCalculator.remainingActiveMs(app, clock)
    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconImage(app.packageName, app.appName, size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "本次 ${app.activeDurationMinutes} 分钟窗口",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = GateStateCalculator.formatDurationMmSs(remaining),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = (-0.5).sp
                    ),
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            if (!app.activePurpose.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = app.activePurpose,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onFinishEarly,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text("提前结束并冷却", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun CooldownCard(
    app: ManagedApp,
    clock: ClockSnapshot
) {
    val remaining = GateStateCalculator.remainingCooldownMs(app, clock)
    val unlockFmt = remember { SimpleDateFormat("HH:mm", Locale.CHINA) }
    val unlockAt = unlockFmt.format(Date(clock.wallMs + remaining))

    Surface(
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconImage(app.packageName, app.appName, size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "预计 $unlockAt 恢复 · 不可延长",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = GateStateCalculator.formatDurationMmSs(remaining),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = (-0.5).sp
                    ),
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (!app.activePurpose.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "上次目的 · ${app.activePurpose}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ManagedAppRow(
    app: ManagedApp,
    clock: ClockSnapshot,
    onClick: () -> Unit
) {
    val coolLabel = if (app.cooldownMinutes % 60 == 0) {
        "${app.cooldownMinutes / 60}h"
    } else {
        "${app.cooldownMinutes}m"
    }

    val (statusText, statusColor) = when {
        !app.isEnabled -> "已暂停" to MaterialTheme.colorScheme.onSurfaceVariant
        app.state == AppGateState.ACTIVE -> GateStateCalculator.formatDurationMmSs(
            GateStateCalculator.remainingActiveMs(app, clock)
        ) to MaterialTheme.colorScheme.secondary
        app.state == AppGateState.COOLDOWN -> "锁 ${
            GateStateCalculator.formatDurationMmSs(
                GateStateCalculator.remainingCooldownMs(app, clock)
            )
        }" to MaterialTheme.colorScheme.error
        else -> "待命" to MaterialTheme.colorScheme.primary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIconImage(app.packageName, app.appName, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(1.dp))
            val groupTag = if (!app.groupId.isNullOrBlank()) " · ${app.groupId}组" else ""
            Text(
                text = "上限 ${app.maxSessionMinutes}m · 冷却 $coolLabel$groupTag",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = if (app.state != AppGateState.IDLE) FontFamily.Monospace else FontFamily.SansSerif
                ),
                color = statusColor
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AddAppBottomSheet(
    installedApps: List<InstalledAppInfo>,
    loading: Boolean,
    managedPackages: Set<String>,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSelect: (InstalledAppInfo) -> Unit,
    onAddByPackage: (String, String) -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var showManualInput by remember { mutableStateOf(false) }
    var manualPkg by remember { mutableStateOf("") }
    var manualName by remember { mutableStateOf("") }

    val filtered = remember(installedApps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) installedApps
        else installedApps.filter {
            it.appName.lowercase().contains(q) ||
                it.packageName.lowercase().contains(q) ||
                it.searchKeywords.lowercase().contains(q)
        }
    }

    val matchingQuickPresets = remember(query, installedApps, managedPackages) {
        val q = query.trim().lowercase()
        val existingPkgs = installedApps.map { it.packageName }.toSet()
        FocusGateViewModel.POPULAR_APPS.filter { preset ->
            preset.packageName !in existingPkgs &&
                (q.isEmpty() ||
                    preset.defaultName.lowercase().contains(q) ||
                    preset.packageName.lowercase().contains(q) ||
                    preset.aliases.lowercase().contains(q))
        }.take(if (q.isEmpty()) 6 else 10)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "添加受管应用",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row {
                    TextButton(onClick = { showManualInput = !showManualInput }) {
                        Text(if (showManualInput) "收起" else "输包名", style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick = onRefresh) {
                        Text("刷新", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (installedApps.size < 20) {
                Spacer(Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { PermissionHelper.openAppDetailsSettings(context) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "未看到全部应用？",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "点此前往应用信息 → 权限开启「读取应用列表」，或点下方快捷添加",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (showManualInput) {
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = manualName,
                        onValueChange = { manualName = it },
                        placeholder = { Text("应用名称（如 抖音）") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualPkg,
                        onValueChange = { manualPkg = it },
                        placeholder = { Text("包名（如 com.ss.android.ugc.aweme）") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (manualPkg.isNotBlank()) {
                                onAddByPackage(manualPkg, manualName)
                                manualPkg = ""
                                manualName = ""
                                showManualInput = false
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("按包名加入")
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索应用名、简称（dy / xhs / b站）") },
                leadingIcon = { Icon(AppIcons.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))

            if (matchingQuickPresets.isNotEmpty()) {
                Text(
                    text = "常用快捷直添",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    matchingQuickPresets.forEach { preset ->
                        val added = preset.packageName in managedPackages
                        FilterChip(
                            selected = added,
                            onClick = {
                                if (!added) onAddByPackage(preset.packageName, preset.defaultName)
                            },
                            label = {
                                Text(
                                    text = if (added) "${preset.defaultName} ✓" else "+ ${preset.defaultName}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (loading && installedApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    items(filtered, key = { it.packageName }) { info ->
                        val added = info.packageName in managedPackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !added) { onSelect(info) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AppIconImage(info.packageName, info.appName, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = info.appName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = info.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (added) {
                                Text(
                                    text = "已添加",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Text(
                                    text = "添加",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AppRuleBottomSheet(
    app: ManagedApp,
    clock: ClockSnapshot,
    onDismiss: () -> Unit,
    onSave: (Boolean, Int, Int, String?) -> Unit,
    onRemove: () -> Unit
) {
    val editable = GateStateCalculator.canEditOrRemove(app)
    var enabled by remember(app.packageName) { mutableStateOf(app.isEnabled) }
    var maxSession by remember(app.packageName) { mutableIntStateOf(app.maxSessionMinutes) }
    var cooldown by remember(app.packageName) { mutableIntStateOf(app.cooldownMinutes) }
    var selectedGroup by remember(app.packageName) { mutableStateOf(app.groupId) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIconImage(app.packageName, app.appName, size = 42.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = app.appName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            if (!editable) {
                val remText = if (app.state == AppGateState.ACTIVE) {
                    "使用倒计时剩余 ${GateStateCalculator.formatDurationMmSs(GateStateCalculator.remainingActiveMs(app, clock))}"
                } else {
                    "冷却倒计时剩余 ${GateStateCalculator.formatDurationMmSs(GateStateCalculator.remainingCooldownMs(app, clock))}"
                }
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "规则已锁定",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "$remText。使用或冷却期间不可修改上限、缩短冷却或移出列表。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("知道了")
                }
                return@Column
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("启用门禁", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "打开前须填目的并选择时长",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }

            Spacer(Modifier.height(18.dp))
            Text("单次最长时长", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ManagedApp.MAX_SESSION_OPTIONS.forEach { mins ->
                    FilterChip(
                        selected = maxSession == mins,
                        onClick = { maxSession = mins },
                        label = { Text("${mins} 分钟") }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("冷却锁定时间", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ManagedApp.COOLDOWN_OPTIONS.forEach { mins ->
                    val label = if (mins % 60 == 0) "${mins / 60} 小时" else "$mins 分钟"
                    FilterChip(
                        selected = cooldown == mins,
                        onClick = { cooldown = mins },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("联动冷却分组（防轮流刷）", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "同组任一应用到期后，组内全部应用同步进入冷却",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ManagedApp.PRESET_GROUPS.forEach { (groupKey, label) ->
                    FilterChip(
                        selected = selectedGroup == groupKey,
                        onClick = { selectedGroup = groupKey },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRemove,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("移出")
                }
                Button(
                    onClick = { onSave(enabled, maxSession, cooldown, selectedGroup) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f)
                ) {
                    Text("保存")
                }
            }
        }
    }
}
