package com.focusgate.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import com.focusgate.app.FocusGateApp
import com.focusgate.app.domain.AppGateState
import com.focusgate.app.domain.GateStateCalculator
import java.util.concurrent.ConcurrentHashMap

class FocusGateAccessibilityService : AccessibilityService() {

    private var cachedImePackages: Set<String> = emptySet()
    private var lastImeRefreshElapsedMs: Long = 0L
    private var lastGuardBounceElapsedMs: Long = 0L
    private var lastSuppressHomeElapsedMs: Long = 0L

    // Suppresses bounce-back window focus events right after pressing "算了，不看了" / "返回桌面"
    private val exitSuppressedUntilElapsedMs = ConcurrentHashMap<String, Long>()

    private val appInstance: FocusGateApp
        get() = application as FocusGateApp

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        refreshImeCache()
        appInstance.repository.reconcileAllStates()
        if (appInstance.repository.hasAnyActiveOrCooldownApp()) {
            FocusTimerService.ensureRunning(this)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg.isBlank() || pkg == packageName || pkg == "com.android.systemui") return
        if (isInputMethodPackage(pkg)) return

        val isWindowChange = event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        if (isWindowChange) {
            currentForegroundPackage = pkg
        }

        val repo = appInstance.repository
        val overlays = appInstance.overlayController

        // 1. Anti-bypass Settings guard (ONLY active while ACTIVE, COOLDOWN, or CURFEW)
        if (pkg in PROTECTED_SETTINGS_PACKAGES && repo.isSystemSettingsProtectionActiveNow()) {
            if (isTargetingFocusGateDangerSettings()) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastGuardBounceElapsedMs > 800L) {
                    lastGuardBounceElapsedMs = now
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    overlays.showGuardNotice("使用中、冷却期或宵禁内已锁定系统设置保护")
                }
                return
            }
        }

        if (!isWindowChange) return

        // 2. Exit suppression check (fixes double-popup / re-open right after tapping "算了，不看了")
        val nowElapsed = SystemClock.elapsedRealtime()
        val suppressedUntil = exitSuppressedUntilElapsedMs[pkg] ?: 0L
        if (nowElapsed < suppressedUntil) {
            if (nowElapsed - lastSuppressHomeElapsedMs > 280L) {
                lastSuppressHomeElapsedMs = nowElapsed
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
            return
        }

        // 3. Managed app gate, curfew & cooldown enforcement
        repo.reconcileAllStates()
        val managed = repo.getManagedApp(pkg)

        if (managed == null || !managed.isEnabled) {
            if (!overlays.isBlockingPackage(pkg)) {
                overlays.dismissBlockingOverlay()
            }
            return
        }

        // 3a. Night Curfew overrides everything for managed apps
        if (repo.isCurfewActiveNow()) {
            val curfew = repo.curfewConfig.value
            val remMs = repo.remainingCurfewMs()
            repo.recordBlockedAttempt(managed, remMs, "深夜宵禁（${curfew.formatWindow()}）")
            overlays.showCurfewLock(
                app = managed,
                curfew = curfew,
                remainingProvider = { repo.remainingCurfewMs() },
                onGoHome = { exitPackageToHome(pkg) }
            )
            return
        }

        when (managed.state) {
            AppGateState.IDLE -> {
                overlays.showIntentGate(
                    app = managed,
                    onConfirm = { purpose, durationMinutes ->
                        val started = repo.startSession(pkg, purpose, durationMinutes).isSuccess
                        if (started) {
                            FocusTimerService.ensureRunning(this)
                        }
                    },
                    onCancel = {
                        repo.recordSavedImpulse(managed)
                        exitPackageToHome(pkg)
                    }
                )
            }

            AppGateState.ACTIVE -> {
                overlays.dismissBlockingOverlay()
                FocusTimerService.ensureRunning(this)
            }

            AppGateState.COOLDOWN -> {
                val remMs = GateStateCalculator.remainingCooldownMs(managed, repo.currentClock())
                if (remMs <= 0L) {
                    repo.reconcileAllStates()
                    return
                }
                repo.recordBlockedAttempt(managed, remMs)
                FocusTimerService.ensureRunning(this)
                overlays.showCooldownLock(
                    app = managed,
                    clockProvider = { repo.currentClock() },
                    onGoHome = { exitPackageToHome(pkg) }
                )
            }
        }
    }

    private fun exitPackageToHome(pkg: String) {
        val now = SystemClock.elapsedRealtime()
        exitSuppressedUntilElapsedMs[pkg] = now + EXIT_SUPPRESS_MS
        lastSuppressHomeElapsedMs = now
        performGlobalAction(GLOBAL_ACTION_HOME)
    }

    override fun onInterrupt() {
        // No-op
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    private fun isInputMethodPackage(pkg: String): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastImeRefreshElapsedMs > 60_000L) {
            refreshImeCache()
        }
        return pkg in cachedImePackages
    }

    private fun refreshImeCache() {
        lastImeRefreshElapsedMs = SystemClock.elapsedRealtime()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
        cachedImePackages = runCatching {
            imm.enabledInputMethodList.map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun isTargetingFocusGateDangerSettings(): Boolean {
        val root = rootInActiveWindow ?: return false
        var mentionsSelf = false
        var mentionsDangerAction = false
        var visited = 0

        fun dfs(node: AccessibilityNodeInfo?) {
            if (node == null || visited >= 140 || (mentionsSelf && mentionsDangerAction)) return
            visited++
            val combined = buildString {
                node.text?.let { append(it).append(' ') }
                node.contentDescription?.let { append(it) }
            }
            if (combined.isNotBlank()) {
                val lower = combined.lowercase()
                if (!mentionsSelf && (
                        lower.contains("focusgate") ||
                            combined.contains("念止") ||
                            lower.contains("com.focusgate.app")
                        )
                ) {
                    mentionsSelf = true
                }
                if (!mentionsDangerAction && DANGER_KEYWORDS.any { lower.contains(it) }) {
                    mentionsDangerAction = true
                }
            }
            for (i in 0 until node.childCount) {
                dfs(node.getChild(i))
            }
        }

        return runCatching {
            dfs(root)
            mentionsSelf && mentionsDangerAction
        }.getOrDefault(false)
    }

    companion object {
        private const val EXIT_SUPPRESS_MS = 1_600L

        @Volatile
        var instance: FocusGateAccessibilityService? = null
            private set

        @Volatile
        var currentForegroundPackage: String? = null
            private set

        fun requestGoHome(pkg: String? = null) {
            val svc = instance ?: return
            if (pkg != null) {
                svc.exitPackageToHome(pkg)
            } else {
                svc.performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }

        private val PROTECTED_SETTINGS_PACKAGES = setOf(
            // AOSP & Google
            "com.android.settings",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            // OPPO / OnePlus / Realme (ColorOS)
            "com.coloros.safecenter",
            "com.oplus.safecenter",
            "com.oplus.appdetail",
            "com.oplus.securitypermission",
            // vivo / iQOO (OriginOS)
            "com.iqoo.secure",
            "com.vivo.permissionmanager",
            "com.vivo.appfilter",
            // Xiaomi / Redmi (MIUI / HyperOS)
            "com.miui.securitycenter",
            "com.lbe.security.miui",
            "com.miui.packageinstaller",
            // Huawei & Honor (HarmonyOS 4 / EMUI / MagicOS)
            "com.huawei.systemmanager",
            "com.hihonor.systemmanager",
            // Samsung (OneUI)
            "com.samsung.android.lool",
            "com.samsung.android.sm_cn",
            "com.samsung.android.packageinstaller",
            // Meizu (Flyme)
            "com.meizu.safe"
        )

        private val DANGER_KEYWORDS = listOf(
            "强行停止",
            "强制停止",
            "结束运行",
            "停止运行",
            "强停",
            "卸载",
            "停用",
            "禁用",
            "无障碍",
            "应用时间门禁",
            "设备管理",
            "取消激活",
            "清除数据",
            "清除存储",
            "force stop",
            "uninstall",
            "accessibility",
            "deactivate",
            "device admin"
        )
    }
}
