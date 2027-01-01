package com.focusgate.app.data

import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import android.provider.Settings
import com.focusgate.app.domain.AppGateState
import com.focusgate.app.domain.AppReviewBreakdown
import com.focusgate.app.domain.AppThemeMode
import com.focusgate.app.domain.BlockedAttemptRecord
import com.focusgate.app.domain.ClockSnapshot
import com.focusgate.app.domain.CurfewConfig
import com.focusgate.app.domain.DailyStarCount
import com.focusgate.app.domain.GateStateCalculator
import com.focusgate.app.domain.ManagedApp
import com.focusgate.app.domain.ReviewSnapshot
import com.focusgate.app.domain.ReviewSummary
import com.focusgate.app.domain.SavedImpulseRecord
import com.focusgate.app.domain.SessionEndReason
import com.focusgate.app.widget.FocusGateWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class FocusGateRepository(
    private val context: Context,
    private val db: FocusGateDatabaseHelper
) {
    private val lock = Any()
    private val lastBlockedLogElapsedMs = ConcurrentHashMap<String, Long>()
    private val lastSavedLogElapsedMs = ConcurrentHashMap<String, Long>()

    private val _managedApps = MutableStateFlow<List<ManagedApp>>(emptyList())
    val managedApps: StateFlow<List<ManagedApp>> = _managedApps.asStateFlow()

    private val _reviewVersion = MutableStateFlow(0L)
    val reviewVersion: StateFlow<Long> = _reviewVersion.asStateFlow()

    private val _settingsGuardEnabled = MutableStateFlow(true)
    val settingsGuardEnabled: StateFlow<Boolean> = _settingsGuardEnabled.asStateFlow()

    private val _hideFromRecents = MutableStateFlow(true)
    val hideFromRecents: StateFlow<Boolean> = _hideFromRecents.asStateFlow()

    private val _curfewConfig = MutableStateFlow(CurfewConfig())
    val curfewConfig: StateFlow<CurfewConfig> = _curfewConfig.asStateFlow()

    private val _themeMode = MutableStateFlow(AppThemeMode.LIGHT)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    init {
        synchronized(lock) {
            _settingsGuardEnabled.value = db.getMeta(META_SETTINGS_GUARD)?.toBooleanStrictOrNull() ?: true
            _hideFromRecents.value = db.getMeta(META_HIDE_FROM_RECENTS)?.toBooleanStrictOrNull() ?: true
            _curfewConfig.value = CurfewConfig(
                enabled = db.getMeta(META_CURFEW_ENABLED)?.toBooleanStrictOrNull() ?: false,
                startMinuteOfDay = db.getMeta(META_CURFEW_START)?.toIntOrNull() ?: (23 * 60 + 30),
                endMinuteOfDay = db.getMeta(META_CURFEW_END)?.toIntOrNull() ?: (7 * 60)
            )
            _themeMode.value = db.getMeta(META_THEME_MODE)
                ?.let { runCatching { AppThemeMode.valueOf(it) }.getOrNull() }
                ?: AppThemeMode.LIGHT
            _managedApps.value = db.getAllManagedApps()
        }
        reconcileAllStates()
    }

    fun currentClock(): ClockSnapshot {
        val bootCount = runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
        }.getOrDefault(0)
        return ClockSnapshot(
            wallMs = System.currentTimeMillis(),
            elapsedRealtimeMs = SystemClock.elapsedRealtime(),
            bootCount = bootCount
        )
    }

    fun isCurfewActiveNow(): Boolean {
        return GateStateCalculator.isCurfewActiveNow(_curfewConfig.value, System.currentTimeMillis())
    }

    fun remainingCurfewMs(): Long {
        return GateStateCalculator.remainingCurfewMs(_curfewConfig.value, System.currentTimeMillis())
    }

    fun reconcileAllStates(): List<ManagedApp> {
        val newlyExpired = mutableListOf<ManagedApp>()
        var shouldRefreshWidget = false
        synchronized(lock) {
            val clock = currentClock()
            val apps = db.getAllManagedApps()
            var anyChanged = false
            var anyHistoryAdded = false
            val intermediate = apps.map { app ->
                val outcome = GateStateCalculator.reconcile(app, clock)
                if (outcome.changed) {
                    anyChanged = true
                    db.upsertManagedApp(outcome.updatedApp)
                    if (outcome.completedSession != null) {
                        db.insertUsageSession(outcome.completedSession)
                        anyHistoryAdded = true
                        if (outcome.updatedApp.state == AppGateState.COOLDOWN) {
                            newlyExpired.add(outcome.updatedApp)
                        }
                    }
                }
                outcome.updatedApp
            }.toMutableList()

            // Propagate group-linked cooldown for any app that just entered COOLDOWN
            if (newlyExpired.isNotEmpty()) {
                for (source in newlyExpired) {
                    if (source.groupId.isNullOrBlank()) continue
                    for (i in intermediate.indices) {
                        val linked = GateStateCalculator.applyGroupLinkedCooldown(intermediate[i], source, clock)
                        if (linked != null) {
                            intermediate[i] = linked
                            db.upsertManagedApp(linked)
                            anyChanged = true
                        }
                    }
                }
            }

            if (anyChanged || _managedApps.value != intermediate) {
                _managedApps.value = intermediate
                shouldRefreshWidget = true
            }
            if (anyHistoryAdded) {
                _reviewVersion.value = _reviewVersion.value + 1L
                shouldRefreshWidget = true
            }
        }
        if (shouldRefreshWidget) {
            FocusGateWidgetProvider.requestUpdate(context)
        }
        return newlyExpired
    }

    fun getManagedApp(packageName: String): ManagedApp? {
        synchronized(lock) {
            return db.getManagedApp(packageName)
        }
    }

    fun addManagedApp(
        packageName: String,
        appName: String,
        maxSessionMinutes: Int = ManagedApp.DEFAULT_MAX_SESSION_MINUTES,
        cooldownMinutes: Int = ManagedApp.DEFAULT_COOLDOWN_MINUTES,
        groupId: String? = null
    ): Boolean {
        val added = synchronized(lock) {
            if (db.getManagedApp(packageName) != null) return@synchronized false
            val app = ManagedApp(
                packageName = packageName,
                appName = appName,
                isEnabled = true,
                maxSessionMinutes = maxSessionMinutes.coerceIn(1, 60),
                cooldownMinutes = cooldownMinutes.coerceIn(5, 240),
                groupId = groupId?.trim()?.takeIf { it.isNotEmpty() },
                createdAtMs = System.currentTimeMillis()
            )
            db.upsertManagedApp(app)
            _managedApps.value = db.getAllManagedApps()
            true
        }
        if (added) FocusGateWidgetProvider.requestUpdate(context)
        return added
    }

    fun updateManagedAppConfig(
        packageName: String,
        isEnabled: Boolean,
        maxSessionMinutes: Int,
        cooldownMinutes: Int,
        groupId: String?
    ): Result<ManagedApp> {
        val res = synchronized(lock) {
            reconcileAllStates()
            val existing = db.getManagedApp(packageName)
                ?: return@synchronized Result.failure(IllegalArgumentException("未找到该应用"))
            if (!GateStateCalculator.canEditOrRemove(existing)) {
                return@synchronized Result.failure(IllegalStateException("应用处于使用中或冷却期，暂不可修改规则"))
            }
            val updated = existing.copy(
                isEnabled = isEnabled,
                maxSessionMinutes = maxSessionMinutes.coerceIn(1, 60),
                cooldownMinutes = cooldownMinutes.coerceIn(5, 240),
                groupId = groupId?.trim()?.takeIf { it.isNotEmpty() }
            )
            db.upsertManagedApp(updated)
            _managedApps.value = db.getAllManagedApps()
            Result.success(updated)
        }
        if (res.isSuccess) FocusGateWidgetProvider.requestUpdate(context)
        return res
    }

    fun removeManagedApp(packageName: String): Result<Unit> {
        val res = synchronized(lock) {
            reconcileAllStates()
            val existing = db.getManagedApp(packageName)
                ?: return@synchronized Result.failure(IllegalArgumentException("未找到该应用"))
            if (!GateStateCalculator.canEditOrRemove(existing)) {
                return@synchronized Result.failure(IllegalStateException("应用处于使用中或冷却期，无法移出管控列表"))
            }
            db.deleteManagedApp(packageName)
            _managedApps.value = db.getAllManagedApps()
            Result.success(Unit)
        }
        if (res.isSuccess) FocusGateWidgetProvider.requestUpdate(context)
        return res
    }

    fun startSession(packageName: String, purpose: String, durationMinutes: Int): Result<ManagedApp> {
        val res = synchronized(lock) {
            reconcileAllStates()
            val existing = db.getManagedApp(packageName)
                ?: return@synchronized Result.failure(IllegalArgumentException("该应用未受管控"))
            if (existing.state != AppGateState.IDLE) {
                return@synchronized Result.failure(IllegalStateException("当前状态不允许开始新会话"))
            }
            val updated = GateStateCalculator.startSession(
                app = existing,
                purpose = purpose,
                durationMinutes = durationMinutes,
                clock = currentClock()
            )
            db.upsertManagedApp(updated)
            _managedApps.value = db.getAllManagedApps()
            Result.success(updated)
        }
        if (res.isSuccess) FocusGateWidgetProvider.requestUpdate(context)
        return res
    }

    fun finishSessionEarly(packageName: String): Result<ManagedApp> {
        val res = synchronized(lock) {
            reconcileAllStates()
            val existing = db.getManagedApp(packageName)
                ?: return@synchronized Result.failure(IllegalArgumentException("该应用未受管控"))
            val clock = currentClock()
            val result = GateStateCalculator.finishSessionEarly(existing, clock)
                ?: return@synchronized Result.failure(IllegalStateException("该应用当前未处于使用中"))
            val (updated, record) = result
            db.upsertManagedApp(updated)
            db.insertUsageSession(record)

            // Propagate group-linked cooldown immediately when finishing early
            if (!updated.groupId.isNullOrBlank()) {
                val all = db.getAllManagedApps()
                for (sibling in all) {
                    val linked = GateStateCalculator.applyGroupLinkedCooldown(sibling, updated, clock)
                    if (linked != null) {
                        db.upsertManagedApp(linked)
                    }
                }
            }

            _managedApps.value = db.getAllManagedApps()
            _reviewVersion.value = _reviewVersion.value + 1L
            Result.success(updated)
        }
        if (res.isSuccess) FocusGateWidgetProvider.requestUpdate(context)
        return res
    }

    fun markWarningShown(packageName: String, sessionStartWallMs: Long) {
        synchronized(lock) {
            val existing = db.getManagedApp(packageName) ?: return
            if (existing.sessionStartWallMs == sessionStartWallMs &&
                existing.warningShownForSessionStartMs != sessionStartWallMs
            ) {
                db.upsertManagedApp(existing.copy(warningShownForSessionStartMs = sessionStartWallMs))
                _managedApps.value = db.getAllManagedApps()
            }
        }
    }

    fun recordBlockedAttempt(app: ManagedApp, remainingMs: Long, customNote: String? = null) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val prevElapsed = lastBlockedLogElapsedMs[app.packageName] ?: 0L
        if (nowElapsed - prevElapsed < BLOCKED_DEBOUNCE_MS) return
        lastBlockedLogElapsedMs[app.packageName] = nowElapsed

        synchronized(lock) {
            db.insertBlockedAttempt(
                BlockedAttemptRecord(
                    packageName = app.packageName,
                    appName = app.appName,
                    timestampWallMs = System.currentTimeMillis(),
                    remainingCooldownMs = remainingMs,
                    lastPurpose = customNote ?: app.activePurpose
                )
            )
            _reviewVersion.value = _reviewVersion.value + 1L
        }
    }

    fun recordSavedImpulse(app: ManagedApp): Boolean {
        val nowElapsed = SystemClock.elapsedRealtime()
        val prevElapsed = lastSavedLogElapsedMs[app.packageName] ?: 0L
        if (nowElapsed - prevElapsed < SAVED_DEBOUNCE_MS) return false
        lastSavedLogElapsedMs[app.packageName] = nowElapsed

        synchronized(lock) {
            db.insertSavedImpulse(
                SavedImpulseRecord(
                    packageName = app.packageName,
                    appName = app.appName,
                    timestampWallMs = System.currentTimeMillis()
                )
            )
            _reviewVersion.value = _reviewVersion.value + 1L
        }
        FocusGateWidgetProvider.requestUpdate(context)
        return true
    }

    fun setSettingsGuardEnabled(enabled: Boolean): Result<Unit> {
        synchronized(lock) {
            reconcileAllStates()
            if (!enabled && GateStateCalculator.shouldProtectSystemSettings(_managedApps.value, isCurfewActiveNow())) {
                return Result.failure(IllegalStateException("当前处于使用中、冷却期或宵禁时段，暂不可关闭系统设置保护"))
            }
            db.setMeta(META_SETTINGS_GUARD, enabled.toString())
            _settingsGuardEnabled.value = enabled
            return Result.success(Unit)
        }
    }

    fun setHideFromRecents(hide: Boolean) {
        synchronized(lock) {
            db.setMeta(META_HIDE_FROM_RECENTS, hide.toString())
            _hideFromRecents.value = hide
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        synchronized(lock) {
            db.setMeta(META_THEME_MODE, mode.name)
            _themeMode.value = mode
        }
        FocusGateWidgetProvider.requestUpdate(context)
    }

    fun isDarkThemeEffective(): Boolean {
        return when (_themeMode.value) {
            AppThemeMode.LIGHT -> false
            AppThemeMode.DARK -> true
            AppThemeMode.SYSTEM -> {
                val nightFlags = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                nightFlags == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    fun updateCurfewConfig(newConfig: CurfewConfig): Result<CurfewConfig> {
        val res = synchronized(lock) {
            db.setMeta(META_CURFEW_ENABLED, newConfig.enabled.toString())
            db.setMeta(META_CURFEW_START, newConfig.startMinuteOfDay.toString())
            db.setMeta(META_CURFEW_END, newConfig.endMinuteOfDay.toString())
            _curfewConfig.value = newConfig
            Result.success(newConfig)
        }
        if (res.isSuccess) FocusGateWidgetProvider.requestUpdate(context)
        return res
    }

    fun isSystemSettingsProtectionActiveNow(): Boolean {
        return _settingsGuardEnabled.value &&
            GateStateCalculator.shouldProtectSystemSettings(_managedApps.value, isCurfewActiveNow())
    }

    fun hasAnyActiveOrCooldownApp(): Boolean {
        return _managedApps.value.any {
            it.isEnabled && (it.state == AppGateState.ACTIVE || it.state == AppGateState.COOLDOWN)
        }
    }

    fun queryTodayStarAndSavedCounts(): Pair<Int, Int> {
        val todayStart = ReviewRange.TODAY.sinceWallMs()
        val saved = db.querySavedImpulsesSince(todayStart).size
        val early = db.querySessionsSince(todayStart).count { it.endReason == SessionEndReason.EARLY_FINISH }
        return (saved + early) to saved
    }

    fun queryReviewSnapshot(range: ReviewRange): ReviewSnapshot {
        val sinceWallMs = range.sinceWallMs()
        val sessions = db.querySessionsSince(sinceWallMs)
        val blocked = db.queryBlockedAttemptsSince(sinceWallMs)
        val saved = db.querySavedImpulsesSince(sinceWallMs)

        val appKeys = (
            sessions.map { it.packageName to it.appName } +
                blocked.map { it.packageName to it.appName } +
                saved.map { it.packageName to it.appName }
            ).distinctBy { it.first }

        val breakdown = appKeys.map { (pkg, name) ->
            val pkgSessions = sessions.filter { it.packageName == pkg }
            val pkgBlocked = blocked.filter { it.packageName == pkg }
            val pkgSaved = saved.filter { it.packageName == pkg }
            AppReviewBreakdown(
                packageName = pkg,
                appName = name,
                sessionCount = pkgSessions.size,
                totalActualSeconds = pkgSessions.sumOf { it.actualDurationSeconds },
                totalRequestedMinutes = pkgSessions.sumOf { it.requestedMinutes },
                earlyFinishCount = pkgSessions.count { it.endReason == SessionEndReason.EARLY_FINISH },
                blockedAttemptCount = pkgBlocked.size,
                savedImpulseCount = pkgSaved.size
            )
        }.sortedByDescending { it.totalActualSeconds + (it.blockedAttemptCount + it.savedImpulseCount) * 60L }

        val earlyCount = sessions.count { it.endReason == SessionEndReason.EARLY_FINISH }
        val summary = ReviewSummary(
            totalSessions = sessions.size,
            totalActualSeconds = sessions.sumOf { it.actualDurationSeconds },
            totalRequestedMinutes = sessions.sumOf { it.requestedMinutes },
            earlyFinishCount = earlyCount,
            totalBlockedAttempts = blocked.size,
            totalSavedImpulses = saved.size,
            totalMindfulStars = saved.size + earlyCount,
            perAppBreakdown = breakdown
        )

        // Build 28-day heatmap (always last 28 calendar days)
        val heatmap = build28DayHeatmap()

        return ReviewSnapshot(
            rangeLabel = range.label,
            sessions = sessions,
            blockedAttempts = blocked,
            savedImpulses = saved,
            heatmap28Days = heatmap,
            summary = summary
        )
    }

    private fun build28DayHeatmap(): List<DailyStarCount> {
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -27)
        }
        val since28 = cal.timeInMillis
        val counts = HashMap<String, Int>()

        db.querySavedImpulsesSince(since28).forEach { sv ->
            val k = dayFmt.format(Date(sv.timestampWallMs))
            counts[k] = (counts[k] ?: 0) + 1
        }
        db.querySessionsSince(since28)
            .filter { it.endReason == SessionEndReason.EARLY_FINISH }
            .forEach { s ->
                val k = dayFmt.format(Date(s.startWallMs))
                counts[k] = (counts[k] ?: 0) + 1
            }

        val result = ArrayList<DailyStarCount>(28)
        for (i in 0 until 28) {
            val key = dayFmt.format(cal.time)
            result.add(DailyStarCount(dayKey = key, starCount = counts[key] ?: 0))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return result
    }

    companion object {
        private const val META_SETTINGS_GUARD = "settings_guard_enabled"
        private const val META_HIDE_FROM_RECENTS = "hide_from_recents"
        private const val META_CURFEW_ENABLED = "curfew_enabled"
        private const val META_CURFEW_START = "curfew_start_minute"
        private const val META_CURFEW_END = "curfew_end_minute"
        private const val META_THEME_MODE = "theme_mode"
        private const val BLOCKED_DEBOUNCE_MS = 8_000L
        private const val SAVED_DEBOUNCE_MS = 3_000L
    }
}

enum class ReviewRange(val label: String) {
    TODAY("今日"),
    LAST_7_DAYS("近 7 天"),
    LAST_30_DAYS("近 30 天"),
    ALL("全部记录");

    fun sinceWallMs(): Long? {
        val cal = Calendar.getInstance()
        return when (this) {
            TODAY -> {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }
            LAST_7_DAYS -> System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
            LAST_30_DAYS -> System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
            ALL -> null
        }
    }
}
