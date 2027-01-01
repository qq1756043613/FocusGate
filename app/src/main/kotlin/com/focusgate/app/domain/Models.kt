package com.focusgate.app.domain

enum class AppGateState {
    IDLE,
    ACTIVE,
    COOLDOWN
}

enum class AppThemeMode(val label: String) {
    LIGHT("浅色"),
    DARK("深色"),
    SYSTEM("跟随系统")
}

enum class SessionEndReason {
    TIME_UP,
    EARLY_FINISH
}

data class ManagedApp(
    val packageName: String,
    val appName: String,
    val isEnabled: Boolean = true,
    val maxSessionMinutes: Int = DEFAULT_MAX_SESSION_MINUTES,
    val cooldownMinutes: Int = DEFAULT_COOLDOWN_MINUTES,
    val groupId: String? = null,
    val state: AppGateState = AppGateState.IDLE,
    val activePurpose: String? = null,
    val activeDurationMinutes: Int = 0,
    val sessionStartWallMs: Long = 0L,
    val sessionEndWallMs: Long = 0L,
    val sessionEndElapsedMs: Long = 0L,
    val cooldownStartWallMs: Long = 0L,
    val cooldownEndWallMs: Long = 0L,
    val cooldownEndElapsedMs: Long = 0L,
    val anchorBootCount: Int = 0,
    val warningShownForSessionStartMs: Long = 0L,
    val createdAtMs: Long = 0L
) {
    companion object {
        const val DEFAULT_MAX_SESSION_MINUTES = 15
        const val DEFAULT_COOLDOWN_MINUTES = 60
        val ALL_DURATION_PRESETS = listOf(1, 3, 5, 10, 15, 20, 30)
        val MAX_SESSION_OPTIONS = listOf(3, 5, 10, 15, 20, 30)
        val COOLDOWN_OPTIONS = listOf(15, 30, 45, 60, 90, 120)
        val PRESET_GROUPS = listOf(
            null to "独立冷却",
            "短视频" to "短视频组",
            "图文社交" to "图文社交组",
            "综合娱乐" to "综合娱乐组"
        )
    }
}

data class CurfewConfig(
    val enabled: Boolean = false,
    val startMinuteOfDay: Int = 23 * 60 + 30, // 23:30
    val endMinuteOfDay: Int = 7 * 60          // 07:00
) {
    fun formatWindow(): String {
        return "${formatMinute(startMinuteOfDay)} – ${formatMinute(endMinuteOfDay)}"
    }

    companion object {
        fun formatMinute(minuteOfDay: Int): String {
            val m = ((minuteOfDay % 1440) + 1440) % 1440
            return "%02d:%02d".format(m / 60, m % 60)
        }
    }
}

data class UsageSessionRecord(
    val id: Long = 0L,
    val packageName: String,
    val appName: String,
    val purpose: String,
    val requestedMinutes: Int,
    val actualDurationSeconds: Long,
    val startWallMs: Long,
    val endWallMs: Long,
    val endReason: SessionEndReason
)

data class BlockedAttemptRecord(
    val id: Long = 0L,
    val packageName: String,
    val appName: String,
    val timestampWallMs: Long,
    val remainingCooldownMs: Long,
    val lastPurpose: String?
)

data class SavedImpulseRecord(
    val id: Long = 0L,
    val packageName: String,
    val appName: String,
    val timestampWallMs: Long
)

data class DailyStarCount(
    val dayKey: String, // yyyy-MM-dd
    val starCount: Int
)

data class AppReviewBreakdown(
    val packageName: String,
    val appName: String,
    val sessionCount: Int,
    val totalActualSeconds: Long,
    val totalRequestedMinutes: Int,
    val earlyFinishCount: Int,
    val blockedAttemptCount: Int,
    val savedImpulseCount: Int = 0
)

data class ReviewSummary(
    val totalSessions: Int,
    val totalActualSeconds: Long,
    val totalRequestedMinutes: Int,
    val earlyFinishCount: Int,
    val totalBlockedAttempts: Int,
    val totalSavedImpulses: Int = 0,
    val totalMindfulStars: Int = 0,
    val perAppBreakdown: List<AppReviewBreakdown>
)

data class ReviewSnapshot(
    val rangeLabel: String,
    val sessions: List<UsageSessionRecord>,
    val blockedAttempts: List<BlockedAttemptRecord>,
    val savedImpulses: List<SavedImpulseRecord> = emptyList(),
    val heatmap28Days: List<DailyStarCount> = emptyList(),
    val summary: ReviewSummary
)
