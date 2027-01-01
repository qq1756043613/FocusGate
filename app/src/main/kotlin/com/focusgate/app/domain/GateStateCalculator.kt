package com.focusgate.app.domain

import java.util.Calendar

data class ClockSnapshot(
    val wallMs: Long,
    val elapsedRealtimeMs: Long,
    val bootCount: Int
)

data class ReconciliationOutcome(
    val updatedApp: ManagedApp,
    val completedSession: UsageSessionRecord? = null,
    val changed: Boolean = false
)

object GateStateCalculator {

    const val WARNING_THRESHOLD_MS = 30_000L

    fun availableDurationPresets(maxSessionMinutes: Int): List<Int> {
        val clampedMax = maxSessionMinutes.coerceAtLeast(1)
        val filtered = ManagedApp.ALL_DURATION_PRESETS.filter { it <= clampedMax }
        return if (filtered.isEmpty()) {
            listOf(clampedMax)
        } else if (clampedMax !in filtered) {
            (filtered + clampedMax).sorted()
        } else {
            filtered
        }
    }

    fun canEditOrRemove(app: ManagedApp): Boolean = app.state == AppGateState.IDLE

    fun shouldProtectSystemSettings(
        apps: List<ManagedApp>,
        curfewActiveNow: Boolean = false
    ): Boolean {
        return curfewActiveNow || apps.any {
            it.isEnabled && (it.state == AppGateState.ACTIVE || it.state == AppGateState.COOLDOWN)
        }
    }

    fun isCurfewActiveAt(config: CurfewConfig, minuteOfDay: Int): Boolean {
        if (!config.enabled) return false
        val start = ((config.startMinuteOfDay % 1440) + 1440) % 1440
        val end = ((config.endMinuteOfDay % 1440) + 1440) % 1440
        val now = ((minuteOfDay % 1440) + 1440) % 1440
        if (start == end) return false
        return if (start < end) {
            now in start until end
        } else {
            // Crosses midnight, e.g. 23:30 .. 07:00
            now >= start || now < end
        }
    }

    fun isCurfewActiveNow(config: CurfewConfig, nowWallMs: Long): Boolean {
        if (!config.enabled) return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowWallMs }
        val minuteOfDay = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return isCurfewActiveAt(config, minuteOfDay)
    }

    fun remainingCurfewMs(config: CurfewConfig, nowWallMs: Long): Long {
        if (!config.enabled) return 0L
        val cal = Calendar.getInstance().apply { timeInMillis = nowWallMs }
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val nowSec = cal.get(Calendar.SECOND)
        if (!isCurfewActiveAt(config, nowMin)) return 0L
        val endMin = ((config.endMinuteOfDay % 1440) + 1440) % 1440
        val diffMinutes = if (endMin > nowMin) {
            endMin - nowMin
        } else {
            (1440 - nowMin) + endMin
        }
        return (diffMinutes * 60L - nowSec).coerceAtLeast(1L) * 1000L
    }

    fun remainingActiveMs(app: ManagedApp, clock: ClockSnapshot): Long {
        if (app.state != AppGateState.ACTIVE) return 0L
        return if (clock.bootCount == app.anchorBootCount && app.sessionEndElapsedMs > 0L) {
            (app.sessionEndElapsedMs - clock.elapsedRealtimeMs).coerceAtLeast(0L)
        } else {
            (app.sessionEndWallMs - clock.wallMs).coerceAtLeast(0L)
        }
    }

    fun remainingCooldownMs(app: ManagedApp, clock: ClockSnapshot): Long {
        if (app.state != AppGateState.COOLDOWN) return 0L
        return if (clock.bootCount == app.anchorBootCount && app.cooldownEndElapsedMs > 0L) {
            (app.cooldownEndElapsedMs - clock.elapsedRealtimeMs).coerceAtLeast(0L)
        } else {
            (app.cooldownEndWallMs - clock.wallMs).coerceAtLeast(0L)
        }
    }

    fun startSession(
        app: ManagedApp,
        purpose: String,
        durationMinutes: Int,
        clock: ClockSnapshot
    ): ManagedApp {
        val safeDuration = durationMinutes.coerceIn(1, app.maxSessionMinutes.coerceAtLeast(1))
        val durationMs = safeDuration * 60_000L
        return app.copy(
            state = AppGateState.ACTIVE,
            activePurpose = purpose,
            activeDurationMinutes = safeDuration,
            sessionStartWallMs = clock.wallMs,
            sessionEndWallMs = clock.wallMs + durationMs,
            sessionEndElapsedMs = clock.elapsedRealtimeMs + durationMs,
            cooldownStartWallMs = 0L,
            cooldownEndWallMs = 0L,
            cooldownEndElapsedMs = 0L,
            anchorBootCount = clock.bootCount,
            warningShownForSessionStartMs = 0L
        )
    }

    fun finishSessionEarly(
        app: ManagedApp,
        clock: ClockSnapshot
    ): Pair<ManagedApp, UsageSessionRecord>? {
        if (app.state != AppGateState.ACTIVE) return null
        val cooldownMs = app.cooldownMinutes.coerceAtLeast(1) * 60_000L
        val remainingMs = remainingActiveMs(app, clock)
        val allocatedMs = app.activeDurationMinutes.coerceAtLeast(1) * 60_000L
        val actualElapsedSeconds = ((allocatedMs - remainingMs).coerceAtLeast(1_000L)) / 1_000L

        val record = UsageSessionRecord(
            packageName = app.packageName,
            appName = app.appName,
            purpose = app.activePurpose.orEmpty(),
            requestedMinutes = app.activeDurationMinutes,
            actualDurationSeconds = actualElapsedSeconds,
            startWallMs = app.sessionStartWallMs,
            endWallMs = clock.wallMs,
            endReason = SessionEndReason.EARLY_FINISH
        )

        val updated = app.copy(
            state = AppGateState.COOLDOWN,
            cooldownStartWallMs = clock.wallMs,
            cooldownEndWallMs = clock.wallMs + cooldownMs,
            cooldownEndElapsedMs = clock.elapsedRealtimeMs + cooldownMs,
            anchorBootCount = clock.bootCount
        )
        return updated to record
    }

    /**
     * Applies group-linked cooldown to a sibling app in the same group when
     * another app in the group enters COOLDOWN.
     */
    fun applyGroupLinkedCooldown(
        sibling: ManagedApp,
        sourceApp: ManagedApp,
        clock: ClockSnapshot
    ): ManagedApp? {
        if (!sibling.isEnabled || sibling.packageName == sourceApp.packageName) return null
        if (sibling.groupId.isNullOrBlank() || sibling.groupId != sourceApp.groupId) return null
        if (sibling.state == AppGateState.ACTIVE) return null
        val sourceRem = remainingCooldownMs(sourceApp, clock)
        if (sourceRem <= 0L) return null
        val existingRem = remainingCooldownMs(sibling, clock)
        if (sibling.state == AppGateState.COOLDOWN && existingRem >= sourceRem) return null

        return sibling.copy(
            state = AppGateState.COOLDOWN,
            activePurpose = "同组「${sibling.groupId}」联动冷却（源自 ${sourceApp.appName}）",
            cooldownStartWallMs = clock.wallMs,
            cooldownEndWallMs = clock.wallMs + sourceRem,
            cooldownEndElapsedMs = clock.elapsedRealtimeMs + sourceRem,
            anchorBootCount = clock.bootCount
        )
    }

    fun reconcile(app: ManagedApp, clock: ClockSnapshot): ReconciliationOutcome {
        return when (app.state) {
            AppGateState.IDLE -> ReconciliationOutcome(app, changed = false)

            AppGateState.ACTIVE -> {
                val remActive = remainingActiveMs(app, clock)
                if (remActive > 0L) {
                    if (clock.bootCount != app.anchorBootCount) {
                        val reanchored = app.copy(
                            sessionEndElapsedMs = clock.elapsedRealtimeMs + remActive,
                            anchorBootCount = clock.bootCount
                        )
                        ReconciliationOutcome(reanchored, changed = true)
                    } else {
                        ReconciliationOutcome(app, changed = false)
                    }
                } else {
                    val cooldownMs = app.cooldownMinutes.coerceAtLeast(1) * 60_000L
                    val sessionDurationSec = app.activeDurationMinutes.coerceAtLeast(1) * 60L
                    val expectedSessionEndWall = app.sessionEndWallMs.takeIf { it > 0L } ?: clock.wallMs
                    val record = UsageSessionRecord(
                        packageName = app.packageName,
                        appName = app.appName,
                        purpose = app.activePurpose.orEmpty(),
                        requestedMinutes = app.activeDurationMinutes,
                        actualDurationSeconds = sessionDurationSec,
                        startWallMs = app.sessionStartWallMs,
                        endWallMs = expectedSessionEndWall,
                        endReason = SessionEndReason.TIME_UP
                    )

                    val overrunMs = if (clock.bootCount == app.anchorBootCount && app.sessionEndElapsedMs > 0L) {
                        (clock.elapsedRealtimeMs - app.sessionEndElapsedMs).coerceAtLeast(0L)
                    } else {
                        (clock.wallMs - expectedSessionEndWall).coerceAtLeast(0L)
                    }

                    val remainingCooldownAfterOverrun = (cooldownMs - overrunMs).coerceAtLeast(0L)
                    if (remainingCooldownAfterOverrun == 0L) {
                        val idleApp = app.copy(
                            state = AppGateState.IDLE,
                            activePurpose = null,
                            activeDurationMinutes = 0,
                            sessionStartWallMs = 0L,
                            sessionEndWallMs = 0L,
                            sessionEndElapsedMs = 0L,
                            cooldownStartWallMs = 0L,
                            cooldownEndWallMs = 0L,
                            cooldownEndElapsedMs = 0L,
                            anchorBootCount = clock.bootCount
                        )
                        ReconciliationOutcome(idleApp, completedSession = record, changed = true)
                    } else {
                        val cooldownApp = app.copy(
                            state = AppGateState.COOLDOWN,
                            cooldownStartWallMs = expectedSessionEndWall,
                            cooldownEndWallMs = clock.wallMs + remainingCooldownAfterOverrun,
                            cooldownEndElapsedMs = clock.elapsedRealtimeMs + remainingCooldownAfterOverrun,
                            anchorBootCount = clock.bootCount
                        )
                        ReconciliationOutcome(cooldownApp, completedSession = record, changed = true)
                    }
                }
            }

            AppGateState.COOLDOWN -> {
                val remCooldown = remainingCooldownMs(app, clock)
                if (remCooldown > 0L) {
                    if (clock.bootCount != app.anchorBootCount) {
                        val reanchored = app.copy(
                            cooldownEndElapsedMs = clock.elapsedRealtimeMs + remCooldown,
                            anchorBootCount = clock.bootCount
                        )
                        ReconciliationOutcome(reanchored, changed = true)
                    } else {
                        ReconciliationOutcome(app, changed = false)
                    }
                } else {
                    val idleApp = app.copy(
                        state = AppGateState.IDLE,
                        activePurpose = null,
                        activeDurationMinutes = 0,
                        sessionStartWallMs = 0L,
                        sessionEndWallMs = 0L,
                        sessionEndElapsedMs = 0L,
                        cooldownStartWallMs = 0L,
                        cooldownEndWallMs = 0L,
                        cooldownEndElapsedMs = 0L,
                        anchorBootCount = clock.bootCount
                    )
                    ReconciliationOutcome(idleApp, changed = true)
                }
            }
        }
    }

    fun formatDurationMmSs(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) + 999L) / 1000L
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    fun formatHumanMinutes(totalSeconds: Long): String {
        if (totalSeconds <= 0L) return "0 分钟"
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return when {
            minutes >= 60 -> {
                val h = minutes / 60
                val m = minutes % 60
                if (m == 0L) "${h} 小时" else "${h} 小时 ${m} 分钟"
            }
            minutes > 0 -> if (seconds > 0) "${minutes} 分 ${seconds} 秒" else "${minutes} 分钟"
            else -> "${seconds} 秒"
        }
    }
}
