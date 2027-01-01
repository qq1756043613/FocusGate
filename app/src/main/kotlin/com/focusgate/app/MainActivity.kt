package com.focusgate.app

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.focusgate.app.domain.AppThemeMode
import com.focusgate.app.domain.GateStateCalculator
import com.focusgate.app.service.PermissionHelper
import com.focusgate.app.ui.FocusGateViewModel
import com.focusgate.app.ui.components.AppIcons
import com.focusgate.app.ui.screens.DashboardScreen
import com.focusgate.app.ui.screens.GuardSetupScreen
import com.focusgate.app.ui.screens.ReviewScreen
import com.focusgate.app.ui.theme.FocusGateTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as FocusGateApp
        applyExcludeFromRecents(app.repository.hideFromRecents.value)
        setContent {
            FocusGateRoot(
                onApplyHideFromRecents = { hide -> applyExcludeFromRecents(hide) },
                onApplySystemBarStyle = { darkTheme ->
                    val controller = WindowInsetsControllerCompat(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val app = application as FocusGateApp
        applyExcludeFromRecents(app.repository.hideFromRecents.value)
    }

    override fun onPause() {
        val app = application as FocusGateApp
        applyExcludeFromRecents(app.repository.hideFromRecents.value)
        super.onPause()
    }

    private fun applyExcludeFromRecents(exclude: Boolean) {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return
        runCatching {
            am.appTasks.forEach { it.setExcludeFromRecents(exclude) }
        }
    }
}

@Composable
private fun FocusGateRoot(
    onApplyHideFromRecents: (Boolean) -> Unit,
    onApplySystemBarStyle: (Boolean) -> Unit,
    vm: FocusGateViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val managedApps by vm.managedApps.collectAsStateWithLifecycle()
    val clock by vm.clock.collectAsStateWithLifecycle()
    val permissions by vm.permissions.collectAsStateWithLifecycle()
    val settingsGuardEnabled by vm.settingsGuardEnabled.collectAsStateWithLifecycle()
    val hideFromRecents by vm.hideFromRecents.collectAsStateWithLifecycle()
    val curfewConfig by vm.curfewConfig.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val installedApps by vm.installedApps.collectAsStateWithLifecycle()

    val isSystemDark = isSystemInDarkTheme()
    val effectiveDark = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemDark
    }

    SideEffect {
        onApplySystemBarStyle(effectiveDark)
    }

    FocusGateTheme(darkTheme = effectiveDark) {
        FocusGateContent(
            vm = vm,
            context = context,
            lifecycleOwner = lifecycleOwner,
            scope = scope,
            snackbarHostState = snackbarHostState,
            managedApps = managedApps,
            clock = clock,
            permissions = permissions,
            settingsGuardEnabled = settingsGuardEnabled,
            hideFromRecents = hideFromRecents,
            curfewConfig = curfewConfig,
            themeMode = themeMode,
            installedApps = installedApps,
            onApplyHideFromRecents = onApplyHideFromRecents
        )
    }
}

@Composable
private fun FocusGateContent(
    vm: FocusGateViewModel,
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    scope: kotlinx.coroutines.CoroutineScope,
    snackbarHostState: SnackbarHostState,
    managedApps: List<com.focusgate.app.domain.ManagedApp>,
    clock: com.focusgate.app.domain.ClockSnapshot,
    permissions: com.focusgate.app.service.PermissionStatusSnapshot,
    settingsGuardEnabled: Boolean,
    hideFromRecents: Boolean,
    curfewConfig: com.focusgate.app.domain.CurfewConfig,
    themeMode: AppThemeMode,
    installedApps: List<com.focusgate.app.ui.InstalledAppInfo>,
    onApplyHideFromRecents: (Boolean) -> Unit
) {

    LaunchedEffect(hideFromRecents) {
        onApplyHideFromRecents(hideFromRecents)
    }
    val loadingInstalled by vm.loadingInstalled.collectAsStateWithLifecycle()
    val selectedRange by vm.selectedRange.collectAsStateWithLifecycle()
    val reviewSnapshot by vm.reviewSnapshot.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        vm.refreshOnResume()
        if (!granted) {
            PermissionHelper.openNotificationSettings(context)
        }
    }

    val markdownExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = vm.writeToUri(uri, vm.exportCurrentReviewAsMarkdown())
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "已导出 Markdown 复盘日志" else "导出失败：${res.exceptionOrNull()?.message}"
                )
            }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = vm.writeToUri(uri, vm.exportCurrentReviewAsCsv())
                snackbarHostState.showSnackbar(
                    if (res.isSuccess) "已导出 CSV 表格数据" else "导出失败：${res.exceptionOrNull()?.message}"
                )
            }
        }
    }

    val navColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.primary,
        selectedTextColor = MaterialTheme.colorScheme.primary,
        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Column {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    NavigationBarItem(
                        selected = currentTab == 0,
                        onClick = { currentTab = 0 },
                        colors = navColors,
                        icon = { Icon(AppIcons.HourglassTop, contentDescription = null, modifier = Modifier.size(21.dp)) },
                        label = { Text("管控", style = MaterialTheme.typography.labelSmall) }
                    )
                    NavigationBarItem(
                        selected = currentTab == 1,
                        onClick = { currentTab = 1 },
                        colors = navColors,
                        icon = { Icon(AppIcons.Assessment, contentDescription = null, modifier = Modifier.size(21.dp)) },
                        label = { Text("复盘", style = MaterialTheme.typography.labelSmall) }
                    )
                    NavigationBarItem(
                        selected = currentTab == 2,
                        onClick = { currentTab = 2 },
                        colors = navColors,
                        icon = { Icon(AppIcons.Security, contentDescription = null, modifier = Modifier.size(21.dp)) },
                        label = { Text("权限", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                0 -> DashboardScreen(
                    managedApps = managedApps,
                    clock = clock,
                    permissions = permissions,
                    curfewConfig = curfewConfig,
                    installedApps = installedApps,
                    loadingInstalled = loadingInstalled,
                    onNavigateToPermissions = { currentTab = 2 },
                    onRefreshInstalledApps = { vm.loadInstalledApps() },
                    onAddApp = { info ->
                        val added = vm.addManagedApp(info)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (added) "已添加「${info.appName}」" else "该应用已在列表中"
                            )
                        }
                    },
                    onAddByPackage = { pkg, name ->
                        val added = vm.addManagedAppByPackage(pkg, name)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (added) "已添加「${name.ifBlank { pkg }}」" else "该应用已在列表中或包名无效"
                            )
                        }
                    },
                    onUpdateAppConfig = { pkg, enabled, maxMin, coolMin, groupId ->
                        val res = vm.updateManagedAppConfig(pkg, enabled, maxMin, coolMin, groupId)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (res.isSuccess) "规则已保存" else res.exceptionOrNull()?.message ?: "修改失败"
                            )
                        }
                    },
                    onRemoveApp = { pkg ->
                        val res = vm.removeManagedApp(pkg)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (res.isSuccess) "已移出管控" else res.exceptionOrNull()?.message ?: "移除失败"
                            )
                        }
                    },
                    onFinishEarly = { pkg ->
                        val res = vm.finishSessionEarly(pkg)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (res.isSuccess) "已提前结束并进入冷却" else res.exceptionOrNull()?.message ?: "操作失败"
                            )
                        }
                    }
                )

                1 -> ReviewScreen(
                    selectedRange = selectedRange,
                    snapshot = reviewSnapshot,
                    onSelectRange = { vm.selectReviewRange(it) },
                    onSaveMarkdown = {
                        markdownExportLauncher.launch(vm.buildSuggestedFilename("md"))
                    },
                    onSaveCsv = {
                        csvExportLauncher.launch(vm.buildSuggestedFilename("csv"))
                    },
                    onShareMarkdown = {
                        scope.launch {
                            val uriRes = vm.createShareableExportFile(isMarkdown = true)
                            val uri = uriRes.getOrNull()
                            if (uri != null) {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/markdown"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, "念止 FocusGate 使用复盘日志")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "分享 Markdown 复盘日志"))
                            } else {
                                snackbarHostState.showSnackbar("生成分享文件失败")
                            }
                        }
                    }
                )

                2 -> GuardSetupScreen(
                    permissions = permissions,
                    settingsGuardEnabled = settingsGuardEnabled,
                    hideFromRecents = hideFromRecents,
                    curfewConfig = curfewConfig,
                    themeMode = themeMode,
                    curfewActiveNow = GateStateCalculator.isCurfewActiveNow(curfewConfig, clock.wallMs),
                    hasActiveOrCooldownApp = GateStateCalculator.shouldProtectSystemSettings(
                        managedApps,
                        GateStateCalculator.isCurfewActiveNow(curfewConfig, clock.wallMs)
                    ),
                    onSelectThemeMode = { mode -> vm.setThemeMode(mode) },
                    onRequestNotificationPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PermissionHelper.openNotificationSettings(context)
                        }
                    },
                    onToggleSettingsGuard = { enabled ->
                        val res = vm.setSettingsGuardEnabled(enabled)
                        if (res.isFailure) {
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    res.exceptionOrNull()?.message ?: "当前无法修改保护设置"
                                )
                            }
                        }
                    },
                    onToggleHideFromRecents = { hide ->
                        vm.setHideFromRecents(hide)
                        onApplyHideFromRecents(hide)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (hide) "已开启后台隐藏，切回桌面后将从最近任务消失" else "已关闭后台隐藏，最近任务将显示卡片"
                            )
                        }
                    },
                    onUpdateCurfew = { cfg ->
                        val res = vm.updateCurfewConfig(cfg)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (res.isSuccess) {
                                    if (cfg.enabled) "深夜宵禁已设为 ${cfg.formatWindow()}" else "已关闭深夜宵禁"
                                } else {
                                    res.exceptionOrNull()?.message ?: "当前无法修改宵禁"
                                }
                            )
                        }
                    }
                )
            }
        }
    }
}
