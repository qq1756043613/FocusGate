package com.focusgate.app.ui

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.focusgate.app.FocusGateApp
import com.focusgate.app.data.ReviewRange
import com.focusgate.app.domain.AppThemeMode
import com.focusgate.app.domain.ClockSnapshot
import com.focusgate.app.domain.CurfewConfig
import com.focusgate.app.domain.ManagedApp
import com.focusgate.app.domain.ReviewExporter
import com.focusgate.app.domain.ReviewSnapshot
import com.focusgate.app.domain.ReviewSummary
import com.focusgate.app.service.FocusTimerService
import com.focusgate.app.service.PermissionHelper
import com.focusgate.app.service.PermissionStatusSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val searchKeywords: String = ""
)

data class PresetPopularApp(
    val packageName: String,
    val defaultName: String,
    val aliases: String
)

class FocusGateViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FocusGateApp
    private val repo = app.repository

    val managedApps: StateFlow<List<ManagedApp>> = repo.managedApps
    val settingsGuardEnabled: StateFlow<Boolean> = repo.settingsGuardEnabled
    val hideFromRecents: StateFlow<Boolean> = repo.hideFromRecents
    val curfewConfig: StateFlow<CurfewConfig> = repo.curfewConfig
    val themeMode: StateFlow<AppThemeMode> = repo.themeMode

    private val _clock = MutableStateFlow(repo.currentClock())
    val clock: StateFlow<ClockSnapshot> = _clock.asStateFlow()

    private val _permissions = MutableStateFlow(PermissionHelper.snapshot(app))
    val permissions: StateFlow<PermissionStatusSnapshot> = _permissions.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _loadingInstalled = MutableStateFlow(false)
    val loadingInstalled: StateFlow<Boolean> = _loadingInstalled.asStateFlow()

    private val _selectedRange = MutableStateFlow(ReviewRange.LAST_7_DAYS)
    val selectedRange: StateFlow<ReviewRange> = _selectedRange.asStateFlow()

    private val _reviewSnapshot = MutableStateFlow(
        ReviewSnapshot(
            rangeLabel = ReviewRange.LAST_7_DAYS.label,
            sessions = emptyList(),
            blockedAttempts = emptyList(),
            summary = ReviewSummary(0, 0L, 0, 0, 0, perAppBreakdown = emptyList())
        )
    )
    val reviewSnapshot: StateFlow<ReviewSnapshot> = _reviewSnapshot.asStateFlow()

    init {
        startClockTicker()
        observeReviewUpdates()
        loadInstalledApps()
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (isActive) {
                repo.reconcileAllStates()
                _clock.value = repo.currentClock()
                delay(1000L)
            }
        }
    }

    private fun observeReviewUpdates() {
        viewModelScope.launch {
            combine(_selectedRange, repo.reviewVersion) { range, _ -> range }
                .collect { range ->
                    val snapshot = withContext(Dispatchers.IO) {
                        repo.queryReviewSnapshot(range)
                    }
                    _reviewSnapshot.value = snapshot
                }
        }
    }

    fun refreshOnResume() {
        _permissions.value = PermissionHelper.snapshot(app)
        repo.reconcileAllStates()
        _clock.value = repo.currentClock()
        if (repo.hasAnyActiveOrCooldownApp()) {
            FocusTimerService.ensureRunning(app)
        }
        // Re-scan if user just granted "读取应用列表" in system settings
        if (_installedApps.value.size < 20) {
            loadInstalledApps()
        }
    }

    fun loadInstalledApps() {
        if (_loadingInstalled.value) return
        viewModelScope.launch {
            _loadingInstalled.value = true
            val list = withContext(Dispatchers.IO) {
                val pm = app.packageManager
                val selfPkg = app.packageName
                val byPkg = LinkedHashMap<String, InstalledAppInfo>()
                val aliasByPkg = POPULAR_APPS.associateBy { it.packageName }

                // Source 1: Launchable activities with MATCH_ALL
                runCatching {
                    val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    val resolved = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
                    for (info in resolved) {
                        val pkg = info.activityInfo?.packageName ?: continue
                        if (pkg == selfPkg) continue
                        val label = info.loadLabel(pm).toString().trim().ifBlank { pkg }
                        val extra = aliasByPkg[pkg]?.aliases.orEmpty()
                        byPkg[pkg] = InstalledAppInfo(pkg, label, extra)
                    }
                }

                // Source 2: Installed applications that have a launch intent
                runCatching {
                    val installed = pm.getInstalledApplications(PackageManager.MATCH_ALL)
                    for (ai in installed) {
                        val pkg = ai.packageName
                        if (pkg == selfPkg || byPkg.containsKey(pkg)) continue
                        if (pm.getLaunchIntentForPackage(pkg) == null) continue
                        val label = pm.getApplicationLabel(ai).toString().trim().ifBlank { pkg }
                        val extra = aliasByPkg[pkg]?.aliases.orEmpty()
                        byPkg[pkg] = InstalledAppInfo(pkg, label, extra)
                    }
                }

                // Source 3: Direct probe of common apps declared in <queries>
                // Works on ColorOS/OriginOS even before "读取应用列表" is enabled!
                for (preset in POPULAR_APPS) {
                    if (byPkg.containsKey(preset.packageName)) continue
                    runCatching {
                        val ai = pm.getApplicationInfo(preset.packageName, 0)
                        val label = pm.getApplicationLabel(ai).toString().trim().ifBlank { preset.defaultName }
                        byPkg[preset.packageName] = InstalledAppInfo(
                            packageName = preset.packageName,
                            appName = label,
                            searchKeywords = preset.aliases
                        )
                    }
                }

                byPkg.values.sortedBy { it.appName.lowercase() }
            }
            _installedApps.value = list
            _loadingInstalled.value = false
        }
    }

    fun addManagedApp(info: InstalledAppInfo): Boolean {
        return repo.addManagedApp(info.packageName, info.appName)
    }

    fun addManagedAppByPackage(packageName: String, displayName: String): Boolean {
        val cleanPkg = packageName.trim()
        if (cleanPkg.isEmpty()) return false
        val resolvedName = runCatching {
            val ai = app.packageManager.getApplicationInfo(cleanPkg, 0)
            app.packageManager.getApplicationLabel(ai).toString().trim().ifBlank { displayName }
        }.getOrDefault(displayName.trim().ifBlank { cleanPkg })
        return repo.addManagedApp(cleanPkg, resolvedName)
    }

    fun updateManagedAppConfig(
        packageName: String,
        isEnabled: Boolean,
        maxSessionMinutes: Int,
        cooldownMinutes: Int,
        groupId: String?
    ): Result<ManagedApp> {
        return repo.updateManagedAppConfig(packageName, isEnabled, maxSessionMinutes, cooldownMinutes, groupId)
    }

    fun removeManagedApp(packageName: String): Result<Unit> {
        return repo.removeManagedApp(packageName)
    }

    fun finishSessionEarly(packageName: String): Result<ManagedApp> {
        val result = repo.finishSessionEarly(packageName)
        if (result.isSuccess) {
            FocusTimerService.ensureRunning(app)
        }
        return result
    }

    fun setSettingsGuardEnabled(enabled: Boolean): Result<Unit> {
        return repo.setSettingsGuardEnabled(enabled)
    }

    fun setHideFromRecents(hide: Boolean) {
        repo.setHideFromRecents(hide)
    }

    fun updateCurfewConfig(config: CurfewConfig): Result<CurfewConfig> {
        return repo.updateCurfewConfig(config)
    }

    fun setThemeMode(mode: AppThemeMode) {
        repo.setThemeMode(mode)
    }

    fun selectReviewRange(range: ReviewRange) {
        _selectedRange.value = range
    }

    fun buildSuggestedFilename(extension: String): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.CHINA).format(Date())
        return "FocusGate_复盘_${stamp}.$extension"
    }

    fun exportCurrentReviewAsMarkdown(): String {
        return ReviewExporter.toMarkdown(_reviewSnapshot.value)
    }

    fun exportCurrentReviewAsCsv(): String {
        return ReviewExporter.toCsv(_reviewSnapshot.value)
    }

    suspend fun writeToUri(uri: Uri, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            app.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(content.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("无法打开目标文件")
        }
    }

    suspend fun createShareableExportFile(isMarkdown: Boolean): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(app.cacheDir, "exports").apply { mkdirs() }
            val ext = if (isMarkdown) "md" else "csv"
            val file = File(dir, buildSuggestedFilename(ext))
            val content = if (isMarkdown) exportCurrentReviewAsMarkdown() else exportCurrentReviewAsCsv()
            file.writeText(content, Charsets.UTF_8)
            FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        }
    }

    companion object {
        val POPULAR_APPS = listOf(
            PresetPopularApp("com.ss.android.ugc.aweme", "抖音", "douyin dy 短视频 tiktok"),
            PresetPopularApp("com.ss.android.ugc.aweme.lite", "抖音极速版", "douyin dy 极速版"),
            PresetPopularApp("com.ss.android.ugc.live", "抖音火山版", "douyin huoshan 火山"),
            PresetPopularApp("com.xingin.xhs", "小红书", "xiaohongshu xhs rednote"),
            PresetPopularApp("tv.danmaku.bili", "哔哩哔哩", "bilibili b站 bz"),
            PresetPopularApp("com.bilibili.app.in", "哔哩哔哩国际版", "bilibili b站 国际"),
            PresetPopularApp("com.smile.gifmaker", "快手", "kuaishou ks"),
            PresetPopularApp("com.kuaishou.nebula", "快手极速版", "kuaishou ks 极速版"),
            PresetPopularApp("com.sina.weibo", "微博", "weibo wb"),
            PresetPopularApp("com.weico.international", "微博轻享版", "weibo weico"),
            PresetPopularApp("com.zhihu.android", "知乎", "zhihu zh"),
            PresetPopularApp("com.ss.android.article.news", "今日头条", "toutiao jrtt"),
            PresetPopularApp("com.ss.android.article.video", "西瓜视频", "xigua"),
            PresetPopularApp("com.baidu.tieba", "百度贴吧", "tieba tb"),
            PresetPopularApp("com.douban.frodo", "豆瓣", "douban db"),
            PresetPopularApp("com.taobao.taobao", "淘宝", "taobao tb"),
            PresetPopularApp("com.xunmeng.pinduoduo", "拼多多", "pinduoduo pdd"),
            PresetPopularApp("com.jingdong.app.mall", "京东", "jingdong jd"),
            PresetPopularApp("com.taobao.idlefish", "闲鱼", "xianyu"),
            PresetPopularApp("com.tencent.qqlive", "腾讯视频", "tengxunshipin"),
            PresetPopularApp("com.qiyi.video", "爱奇艺", "iqiyi aqy"),
            PresetPopularApp("com.youku.phone", "优酷视频", "youku yk"),
            PresetPopularApp("com.hunantv.imgo.activity", "芒果TV", "mangguo mgtv"),
            PresetPopularApp("com.hupu.games", "虎扑", "hupu hp"),
            PresetPopularApp("com.taptap", "TapTap", "taptap 游戏"),
            PresetPopularApp("com.google.android.youtube", "YouTube", "youtube yt 油管"),
            PresetPopularApp("com.twitter.android", "X (Twitter)", "twitter x 推特"),
            PresetPopularApp("com.instagram.android", "Instagram", "instagram ins"),
            PresetPopularApp("com.zhiliaoapp.musically", "TikTok", "tiktok 国际抖音")
        )
    }
}
