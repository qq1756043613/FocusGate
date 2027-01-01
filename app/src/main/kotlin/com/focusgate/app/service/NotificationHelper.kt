package com.focusgate.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.focusgate.app.MainActivity
import com.focusgate.app.domain.ClockSnapshot
import com.focusgate.app.domain.GateStateCalculator
import com.focusgate.app.domain.ManagedApp

class NotificationHelper(private val context: Context) {

    private val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannels() {
        val activeChannel = NotificationChannel(
            CHANNEL_TIMER,
            "使用倒计时与冷却状态",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "常驻展示当前使用目的、剩余倒计时及提前结束按钮"
            setShowBadge(false)
        }

        val warningChannel = NotificationChannel(
            CHANNEL_WARNING,
            "到期前 30 秒提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "使用时间剩余 30 秒时弹出轻量提醒，方便保存草稿或截屏"
            enableVibration(true)
        }

        nm.createNotificationChannel(activeChannel)
        nm.createNotificationChannel(warningChannel)
    }

    fun buildTimerNotification(
        activeApps: List<ManagedApp>,
        cooldownApps: List<ManagedApp>,
        clock: ClockSnapshot
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_TIMER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        val primaryActive = activeApps.minByOrNull { GateStateCalculator.remainingActiveMs(it, clock) }
        if (primaryActive != null) {
            val remStr = GateStateCalculator.formatDurationMmSs(
                GateStateCalculator.remainingActiveMs(primaryActive, clock)
            )
            val purpose = primaryActive.activePurpose.orEmpty()
            val extra = if (activeApps.size > 1) "（另有 ${activeApps.size - 1} 个使用中）" else ""
            builder
                .setContentTitle("${primaryActive.appName} · 剩余 $remStr$extra")
                .setContentText("目的：$purpose")
                .setStyle(
                    NotificationCompat.BigTextStyle()
                        .bigText("本次目的：$purpose\n时间结束后将自动锁定并进入 ${primaryActive.cooldownMinutes} 分钟冷却。")
                )

            val finishIntent = Intent(context, FocusTimerService::class.java).apply {
                action = FocusTimerService.ACTION_FINISH_EARLY
                putExtra(FocusTimerService.EXTRA_PACKAGE_NAME, primaryActive.packageName)
            }
            val finishPending = PendingIntent.getService(
                context,
                primaryActive.packageName.hashCode(),
                finishIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "已完成，提前结束",
                finishPending
            )
        } else if (cooldownApps.isNotEmpty()) {
            val soonest = cooldownApps.minByOrNull { GateStateCalculator.remainingCooldownMs(it, clock) }!!
            val remStr = GateStateCalculator.formatDurationMmSs(
                GateStateCalculator.remainingCooldownMs(soonest, clock)
            )
            val title = if (cooldownApps.size == 1) {
                "${soonest.appName} 冷却锁定中 · 剩余 $remStr"
            } else {
                "${cooldownApps.size} 个应用冷却中 · 最快解锁 $remStr"
            }
            builder
                .setContentTitle(title)
                .setContentText("冷却期内不可延长，系统设置保护已开启")
        } else {
            builder
                .setContentTitle("念止 FocusGate 运行中")
                .setContentText("正在守护受管应用")
        }

        return builder.build()
    }

    fun showThirtySecondWarning(app: ManagedApp) {
        if (!PermissionHelper.isNotificationGranted(context)) return
        val notif = NotificationCompat.Builder(context, CHANNEL_WARNING)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("${app.appName} 还剩 30 秒")
            .setContentText("请及时收尾或截屏，时间到将直接锁定 ${app.cooldownMinutes} 分钟")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setTimeoutAfter(8_000L)
            .build()
        nm.notify(WARNING_NOTIF_BASE_ID + (app.packageName.hashCode() and 0x0FFF), notif)
    }

    fun notifyTimerUpdate(notification: Notification) {
        nm.notify(FOREGROUND_NOTIF_ID, notification)
    }

    companion object {
        const val CHANNEL_TIMER = "focus_gate_timer"
        const val CHANNEL_WARNING = "focus_gate_warning"
        const val FOREGROUND_NOTIF_ID = 4101
        private const val WARNING_NOTIF_BASE_ID = 4200
    }
}
